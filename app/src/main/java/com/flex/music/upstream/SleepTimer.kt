/*
 * Adapted from InnerTune (z-huang and contributors), GPL-3.0.
 * Original: app/src/main/java/com/zionhuang/music/playback/SleepTimer.kt.
 * Modified for service ownership, monotonic deadlines and mutually exclusive modes.
 */
package com.flex.music.upstream

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class SleepState(val deadlineMs: Long = -1L, val pauseWhenSongEnd: Boolean = false) {
    val isActive: Boolean get() = deadlineMs != -1L || pauseWhenSongEnd
}

internal class SleepTimer(private val scope: CoroutineScope, private val player: Player) : Player.Listener {
    private var sleepTimerJob: Job? = null
    private val _state = MutableStateFlow(SleepState())
    val state = _state.asStateFlow()

    fun start(minute: Int) {
        clear()
        if (minute == -1) {
            _state.value = SleepState(pauseWhenSongEnd = true)
        } else {
            require(minute in 1..120)
            val waitMs = minute * 60_000L
            _state.value = SleepState(deadlineMs = SystemClock.elapsedRealtime() + waitMs)
            sleepTimerJob = scope.launch {
                delay(waitMs)
                player.pause()
                _state.value = SleepState()
                sleepTimerJob = null
            }
        }
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.value = SleepState()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (_state.value.pauseWhenSongEnd &&
            (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)) {
            clear()
            player.pause()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED && _state.value.pauseWhenSongEnd) {
            clear()
            player.pause()
        }
    }
}
