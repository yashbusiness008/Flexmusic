// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music

import android.content.Context
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.flex.music.upstream.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** In-process settings bridge. The foreground playback service owns all audio effects and timers. */
internal object PlaybackTools {
    private const val PREF = "flex_playback_tools"
    private val _profile = MutableStateFlow<GraphicEqProfile?>(null)
    val profile = _profile.asStateFlow()
    private val _eqStatus = MutableStateFlow("Off")
    val eqStatus = _eqStatus.asStateFlow()
    private val _segments = MutableStateFlow<Map<String, List<SkipSegment>>>(emptyMap())
    val segments = _segments.asStateFlow()
    private val _sleep = MutableStateFlow(SleepState())
    val sleep = _sleep.asStateFlow()
    private var timer: SleepTimer? = null

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _profile.value = runCatching { prefs.getString("eq", null)?.let(::parseGraphicEq) }.getOrNull()
        _segments.value = runCatching {
            val json = JSONObject(prefs.getString("segments", "{}") ?: "{}")
            json.keys().asSequence().take(100).associateWith { key ->
                val list = json.getJSONArray(key)
                mergeSkipSegments((0 until minOf(list.length(), 20)).map { i ->
                    val item = list.getJSONArray(i)
                    SkipSegment(item.getLong(0), item.getLong(1))
                })
            }
        }.getOrDefault(emptyMap())
    }

    fun setProfile(context: Context, profile: GraphicEqProfile?) {
        _profile.value = profile
        val editor = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        if (profile == null) editor.remove("eq") else editor.putString("eq", profile.serialize())
        editor.apply()
    }

    fun setSegments(context: Context, trackId: String, ranges: List<SkipSegment>) {
        val map = LinkedHashMap(_segments.value)
        map.remove(trackId)
        val merged = mergeSkipSegments(ranges).take(20)
        if (merged.isNotEmpty()) {
            if (map.size >= 100) map.remove(map.keys.first())
            map[trackId] = merged
        }
        _segments.value = map.toMap()
        val json = JSONObject()
        for ((id, list) in map) {
            val array = JSONArray()
            for (segment in list) array.put(JSONArray().put(segment.startMs).put(segment.endMs))
            json.put(id, array)
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("segments", json.toString()).apply()
    }

    fun attachTimer(value: SleepTimer) { timer = value; _sleep.value = value.state.value }
    fun publishSleep(value: SleepState) { _sleep.value = value }
    fun detachTimer(value: SleepTimer) { if (timer === value) { timer = null; _sleep.value = SleepState() } }
    fun startTimer(minutes: Int) { timer?.start(minutes) }
    fun clearTimer() { timer?.clear() }
    fun publishEqStatus(value: String) { _eqStatus.value = value }
}

/** Runs only while the service exists. Does not collect UI playback position. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class PlaybackEnhancements(
    private val context: Context,
    private val player: ExoPlayer,
    private val scope: CoroutineScope
) : Player.Listener, AnalyticsListener {
    private val timer = SleepTimer(scope, player)
    private var skipJob: Job? = null
    private var eq: Equalizer? = null
    private var sessionId: Int = player.audioSessionId
    private val observers = mutableListOf<Job>()

    fun start() {
        PlaybackTools.load(context)
        player.addListener(this)
        player.addListener(timer)
        player.addAnalyticsListener(this)
        PlaybackTools.attachTimer(timer)
        observers += scope.launch { timer.state.collect { PlaybackTools.publishSleep(it) } }
        observers += scope.launch { PlaybackTools.profile.collect { applyEq(it) } }
        observers += scope.launch { PlaybackTools.segments.collect { scheduleSkip() } }
    }

    override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
        sessionId = audioSessionId
        applyEq(PlaybackTools.profile.value)
    }

    private fun applyEq(profile: GraphicEqProfile?) {
        eq?.release()
        eq = null
        if (profile == null) { PlaybackTools.publishEqStatus("Off"); return }
        if (sessionId <= 0) { PlaybackTools.publishEqStatus("Ready for playback"); return }
        try {
            val effect = Equalizer(0, sessionId)
            eq = effect
            val bands = (0 until effect.numberOfBands.toInt()).map { it.toShort() }
            require(bands.isNotEmpty())
            val centers = bands.map { effect.getCenterFreq(it) / 1000.0 }
            val range = effect.bandLevelRange
            val gains = profile.normalizedGains(centers)
            for ((index, band) in bands.withIndex()) {
                effect.setBandLevel(band, (gains[index] * 100).roundToInt()
                    .coerceIn(range[0].toInt(), minOf(0, range[1].toInt())).toShort())
            }
            check(effect.setEnabled(true) == AudioEffect.SUCCESS)
            PlaybackTools.publishEqStatus("Active · ${bands.size} device bands")
        } catch (_: Exception) {
            eq?.release()
            eq = null
            PlaybackTools.publishEqStatus("Unavailable on this audio output")
        }
    }

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = scheduleSkip()
    override fun onIsPlayingChanged(isPlaying: Boolean) = scheduleSkip()

    private fun scheduleSkip() {
        skipJob?.cancel()
        skipJob = null
        val id = player.currentMediaItem?.mediaId ?: return
        val ranges = PlaybackTools.segments.value[id].orEmpty()
        if (!player.isPlaying || ranges.isEmpty()) return
        skipJob = scope.launch {
            var lastSkipped: SkipSegment? = null
            while (isActive && player.isPlaying && player.currentMediaItem?.mediaId == id) {
                val position = player.currentPosition
                val match = ranges.firstOrNull { position >= it.startMs && position < it.endMs }
                if (match == null) lastSkipped = null
                else if (match != lastSkipped) {
                    val duration = player.duration
                    if (duration > 0 && match.endMs <= duration) {
                        lastSkipped = match
                        player.seekTo(match.endMs)
                    }
                }
                delay(180L)
            }
        }
    }

    fun release() {
        skipJob?.cancel()
        observers.forEach { it.cancel() }
        timer.clear()
        PlaybackTools.detachTimer(timer)
        player.removeListener(timer)
        player.removeListener(this)
        player.removeAnalyticsListener(this)
        eq?.release()
        eq = null
        PlaybackTools.publishEqStatus(if (PlaybackTools.profile.value == null) "Off" else "Ready for playback")
    }
}
