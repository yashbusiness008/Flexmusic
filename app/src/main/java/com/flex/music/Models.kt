package com.flex.music

import com.flex.music.upstream.fuzzySearchFields

data class OnlineMedia(val licenseCode: String, val source: String, val landingUrl: String, val licenseUrl: String) {
    val licenseLabel: String get() = if (licenseCode == "cc0") "CC0" else "Public domain"
}

data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long = 0L,
    val online: OnlineMedia? = null
)
data class FlexPlaylist(val id: String, val name: String, val trackIds: List<String> = emptyList())
data class Album(val key: String, val name: String, val artist: String, val tracks: List<Track>)
enum class SortOrder(val label: String) { DEFAULT("Added"), TITLE("Title"), ARTIST("Artist") }
enum class Accent(val label: String) { MINT("Mint"), LAVENDER("Lavender") }

fun albumsOf(tracks: List<Track>): List<Album> =
    tracks.groupBy { "${it.album}\u0000${it.artist}" }.map { (key, group) ->
        Album(key, group.first().album, group.first().artist, group)
    }.sortedBy { it.name.lowercase() }

/** Immutable catalog: indexes are built on the background library worker, not on UI frames. */
data class MusicCatalog(
    val tracks: List<Track>,
    val byId: Map<String, Track>,
    val albums: List<Album>
) {
    companion object {
        val EMPTY = MusicCatalog(emptyList(), emptyMap(), emptyList())
    }
}
fun catalogOf(tracks: List<Track>): MusicCatalog =
    MusicCatalog(tracks, tracks.associateBy { it.id }, albumsOf(tracks))

fun searchTracks(tracks: List<Track>, query: String): List<Track> {
    val q = query.trim()
    if (q.isEmpty()) return tracks
    val exact = tracks.filter { it.title.contains(q, ignoreCase = true) ||
        it.artist.contains(q, ignoreCase = true) || it.album.contains(q, ignoreCase = true) }
    if (exact.isNotEmpty()) return exact
    // Existing callers perform this fallback on a background worker.
    return tracks.mapNotNull { track ->
        fuzzySearchFields(q, listOf(track.title, track.artist, track.album))?.let { it to track }
    }.sortedBy { it.first }.map { it.second }
}

fun sortTracks(tracks: List<Track>, order: SortOrder): List<Track> = when (order) {
    SortOrder.DEFAULT -> tracks
    SortOrder.TITLE -> tracks.sortedBy { it.title.lowercase() }
    SortOrder.ARTIST -> tracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
}

fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, (seconds / 60) % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
}
