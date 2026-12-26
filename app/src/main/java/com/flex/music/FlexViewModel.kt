package com.flex.music

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

data class LibraryState(
    val catalog: MusicCatalog = MusicCatalog.EMPTY,
    val likes: Set<String> = emptySet(),
    val recents: List<String> = emptyList(),
    val playlists: List<FlexPlaylist> = emptyList(),
    val accent: Accent = Accent.MINT,
    val loading: Boolean = false
) {
    val tracks: List<Track> get() = catalog.tracks
    val byId: Map<String, Track> get() = catalog.byId
    val albums: List<Album> get() = catalog.albums
}
data class PlaybackState(
    val ready: Boolean = false, val track: Track? = null, val playing: Boolean = false,
    val duration: Long = 0, val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF, val queue: List<Track> = emptyList(), val index: Int = -1,
    val buffering: Boolean = false
)

fun audioPermission(): String = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
else Manifest.permission.READ_EXTERNAL_STORAGE

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class FlexViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = LocalLibrary(application)
    private val mutex = Mutex()
    private val _library = MutableStateFlow(LibraryState(likes = repo.likes(), recents = repo.recents(),
        playlists = repo.playlists(), accent = repo.accent()))
    val library = _library.asStateFlow()
    private val _playback = MutableStateFlow(PlaybackState())
    val playback = _playback.asStateFlow()
    // High-frequency seek ticks are separate so only the progress widgets recompose.
    private val _position = MutableStateFlow(0L)
    val position = _position.asStateFlow()
    private var playJob: Job? = null
    private var onlineSearchJob: Job? = null
    private var popularSearchJob: Job? = null
    private val _popularSearch = MutableStateFlow(PopularSearchState())
    internal val popularSearch = _popularSearch.asStateFlow()
    private val _onlineSearch = MutableStateFlow(OpenMusicResult())
    internal val onlineSearch = _onlineSearch.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private var controller: MediaController? = null
    private val future = MediaController.Builder(application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java))).buildAsync()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncPlayback(rebuildQueue = events.contains(Player.EVENT_TIMELINE_CHANGED))
        }
        override fun onPlayerError(error: PlaybackException) {
            _message.value = if (playback.value.track?.online != null)
                "Couldn't stream this recording. Check the connection or try another source."
                else "Can't play this audio file. Check that it is available and supported."
        }
    }

    init {
        future.addListener({
            runCatching { future.get() }.onSuccess {
                controller = it
                it.addListener(listener)
                syncPlayback(rebuildQueue = true)
            }.onFailure { _message.value = "Audio service unavailable. Restart Flex to reconnect." }
        }, ContextCompat.getMainExecutor(application))
        refresh()
        viewModelScope.launch {
            // No position polling when the Activity has no visible progress collectors.
            _position.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { observed ->
                if (observed) {
                    while (true) {
                        val p = controller
                        if (p?.isPlaying == true) updatePosition(p)
                        delay(if (p?.isPlaying == true) 250L else 750L)
                    }
                }
            }
        }
    }

    fun hasPermission() = ContextCompat.checkSelfPermission(getApplication<Application>(), audioPermission()) == PackageManager.PERMISSION_GRANTED

    fun refresh() = viewModelScope.launch {
        mutex.withLock {
            _library.update { it.copy(loading = true) }
            val result = withContext(Dispatchers.IO) {
                val imports = repo.imported()
                val device = if (hasPermission()) runCatching { repo.scanDevice() } else Result.success(emptyList())
                Pair(catalogOf((imports + device.getOrDefault(emptyList()) + repo.onlineTracks()).distinctBy { it.id }), device.isFailure)
            }
            _library.update { it.copy(catalog = result.first, loading = false) }
            syncPlayback(rebuildQueue = true)
            if (result.second) _message.value = "Couldn't scan device music. You can still import files."
        }
    }

    fun importFiles(uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        mutex.withLock {
            _library.update { it.copy(loading = true) }
            val result = withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                val existing = repo.imported()
                val existingByUri = existing.associateBy { it.uri }
                val existingIds = existing.mapTo(HashSet()) { it.id }
                val added = uris.distinct().mapNotNull { uri ->
                    existingByUri[uri.toString()]?.let { return@mapNotNull it }
                    runCatching {
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        repo.readDocument(uri)
                    }.getOrNull()
                }
                val imports = (added + existing).distinctBy { it.id }
                repo.saveImports(imports)
                val device = if (hasPermission()) runCatching { repo.scanDevice() }.getOrDefault(emptyList()) else emptyList()
                Triple(catalogOf((imports + device + repo.onlineTracks()).distinctBy { it.id }), added.count { it.id !in existingIds }, uris.distinct().size - added.size)
            }
            _library.update { it.copy(catalog = result.first, loading = false) }
            syncPlayback(rebuildQueue = true)
            _message.value = when {
                result.third > 0 -> "${result.second} imported; ${result.third} could not be opened."
                result.second == 0 -> "These files are already in your library."
                else -> "${result.second} audio file(s) imported."
            }
        }
    }

    fun searchPopular(query: String) {
        val q = query.trim().take(120)
        if (q.isBlank()) return
        popularSearchJob?.cancel()
        _popularSearch.value = PopularSearchState(query = q, loading = true)
        popularSearchJob = viewModelScope.launch {
            try {
                _popularSearch.value = PopularSearchState(query = q, songs = PopularMusicCatalog.search(q))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _popularSearch.value = PopularSearchState(query = q,
                    error = "Music catalog unavailable. Check your connection or try again later.")
            }
        }
    }

    fun searchOnline(query: String) {
        val q = query.trim().take(120)
        if (q.isBlank()) return
        onlineSearchJob?.cancel()
        _onlineSearch.value = OpenMusicResult(query = q, loading = true)
        onlineSearchJob = viewModelScope.launch {
            try {
                _onlineSearch.value = OpenMusicResult(tracks = OpenMusicCatalog.search(q), query = q)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _onlineSearch.value = OpenMusicResult(query = q,
                    error = "Online search unavailable. Check your connection or wait before retrying.")
            }
        }
    }

    private suspend fun rememberOnlineTrack(track: Track) {
        mutex.withLock {
            val catalog = withContext(Dispatchers.IO) {
                val stored = (listOf(track) + repo.onlineTracks()).distinctBy { it.id }
                repo.saveOnlineTracks(stored)
                catalogOf((_library.value.tracks.filter { it.online == null } + stored).distinctBy { it.id })
            }
            _library.update { it.copy(catalog = catalog) }
        }
    }

    private suspend fun verifiedOnlineTrack(track: Track): Track? {
        _message.value = "Checking online recording and license…"
        return try {
            val verified = OpenMusicCatalog.resolve(track)
            rememberOnlineTrack(verified)
            _message.value = null
            verified
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _message.value = "This recording is unavailable or its public-domain / CC0 status could not be verified."
            null
        }
    }

    private fun toMediaItem(track: Track): MediaItem = MediaItem.Builder().setMediaId(track.id)
        .setUri(Uri.parse(track.uri)).setMediaMetadata(MediaMetadata.Builder()
            .setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album).build()).build()

    private fun fromMediaItem(item: MediaItem): Track {
        return _library.value.byId[item.mediaId] ?: Track(
            item.mediaId, item.localConfiguration?.uri?.toString() ?: item.mediaId,
            item.mediaMetadata.title?.toString() ?: "Untitled",
            item.mediaMetadata.artist?.toString() ?: "Unknown artist",
            item.mediaMetadata.albumTitle?.toString() ?: "Unknown album"
        )
    }

    private fun updatePosition(p: Player) {
        _position.value = p.currentPosition.coerceAtLeast(0L)
    }

    private fun syncPlayback(rebuildQueue: Boolean = false) {
        val p = controller ?: return
        val previous = _playback.value
        val track = p.currentMediaItem?.let(::fromMediaItem)
        val duration = p.duration.takeUnless { it == C.TIME_UNSET || it <= 0 } ?: track?.durationMs ?: 0L
        // Re-read the playlist only on timeline or catalog changes, using O(1) ID lookups.
        val queue = if (rebuildQueue || previous.queue.size != p.mediaItemCount)
            (0 until p.mediaItemCount).map { fromMediaItem(p.getMediaItemAt(it)) }
        else previous.queue
        _playback.value = PlaybackState(true, track, p.isPlaying,
            duration, p.shuffleModeEnabled, p.repeatMode, queue, if (track == null) -1 else p.currentMediaItemIndex,
            buffering = p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        updatePosition(p)
        if (p.isPlaying && track != null && _library.value.recents.firstOrNull() != track.id) {
            val list = (listOf(track.id) + _library.value.recents.filterNot { it == track.id }).take(100)
            repo.saveRecents(list)
            _library.update { it.copy(recents = list) }
        }
    }

    fun play(tracks: List<Track>, index: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val p = controller ?: run { _message.value = "Audio service is connecting. Try again shortly."; return }
        playJob?.cancel()
        playJob = viewModelScope.launch {
            val selected = if (shuffle) tracks.filter { it.online == null }.ifEmpty { tracks }.random()
                else tracks[index.coerceIn(tracks.indices)]
            // Check the current catalog license before each explicitly selected online track.
            // Bulk local queues never silently enqueue stale online URLs.
            val playable = if (selected.online != null) {
                listOf(verifiedOnlineTrack(selected) ?: return@launch)
            } else tracks.filter { it.online == null }
            if (playable.isEmpty()) return@launch
            val items = withContext(Dispatchers.Default) {
                (if (shuffle && playable.size > 1) playable.shuffled() else playable).map(::toMediaItem)
            }
            p.shuffleModeEnabled = shuffle && playable.size > 1
            val start = if (shuffle) 0 else playable.indexOfFirst { it.id == selected.id }.coerceAtLeast(0)
            p.setMediaItems(items, start, 0L)
            p.prepare()
            p.play()
            syncPlayback(rebuildQueue = true)
        }
    }
    fun togglePlay() {
        controller?.let {
            if (it.isPlaying || it.playWhenReady) it.pause() else {
                if (it.playbackState == Player.STATE_ENDED) it.seekTo(0L)
                if (it.playbackState == Player.STATE_IDLE) it.prepare()
                it.play()
            }
        }
    }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPrevious() }
    fun seek(position: Long) {
        controller?.let {
            val target = position.coerceIn(0L, playback.value.duration)
            it.seekTo(target)
            _position.value = target
        }
    }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() { controller?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun playQueueIndex(index: Int) {
        controller?.let { if (index in 0 until it.mediaItemCount) { it.seekToDefaultPosition(index); it.prepare(); it.play() } }
    }
    fun addToQueue(t: Track) {
        val p = controller ?: run { _message.value = "Audio service is connecting."; return }
        if (t.online == null) {
            p.addMediaItem(toMediaItem(t))
            _message.value = "Added to queue"
        } else viewModelScope.launch {
            val verified = verifiedOnlineTrack(t) ?: return@launch
            if (controller === p) {
                p.addMediaItem(toMediaItem(verified))
                _message.value = "Added online recording to queue"
            }
        }
    }
    fun toggleLike(t: Track) {
        val ids = _library.value.likes.toMutableSet().apply { if (!add(t.id)) remove(t.id) }.toSet()
        repo.saveLikes(ids)
        _library.update { it.copy(likes = ids) }
    }
    fun createPlaylist(name: String, track: Track? = null) {
        val title = name.trim().take(80)
        if (title.isEmpty()) return
        val list = _library.value.playlists + FlexPlaylist(UUID.randomUUID().toString(), title, listOfNotNull(track?.id))
        savePlaylists(list)
    }
    fun addToPlaylist(id: String, track: Track) {
        savePlaylists(_library.value.playlists.map { if (it.id == id) it.copy(trackIds = (it.trackIds + track.id).distinct()) else it })
        _message.value = "Added to playlist"
    }
    fun removeFromPlaylist(id: String, track: Track) {
        savePlaylists(_library.value.playlists.map { if (it.id == id) it.copy(trackIds = it.trackIds - track.id) else it })
    }
    fun deletePlaylist(id: String) { savePlaylists(_library.value.playlists.filterNot { it.id == id }) }
    private fun savePlaylists(list: List<FlexPlaylist>) {
        repo.savePlaylists(list)
        _library.update { it.copy(playlists = list) }
    }
    fun setAccent(accent: Accent) {
        repo.saveAccent(accent)
        _library.update { it.copy(accent = accent) }
    }
    fun clearMessage() { _message.value = null }
    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
        controller = null
        super.onCleared()
    }
}
