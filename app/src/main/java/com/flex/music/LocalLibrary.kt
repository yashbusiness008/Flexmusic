package com.flex.music

import android.content.Context
import android.content.ContentUris
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

/** Local-only index; persisted document grants survive normal app restarts. */
class LocalLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("flex_library", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    fun imported(): List<Track> = jsonArray("imports").let { array ->
        (0 until array.length()).mapNotNull { i -> runCatching { decodeTrack(array.getJSONObject(i)) }.getOrNull() }
    }

    fun onlineTracks(): List<Track> = jsonArray("online_tracks").let { array ->
        (0 until array.length()).mapNotNull { i -> runCatching { decodeTrack(array.getJSONObject(i)) }.getOrNull() }
            .filter { it.online != null && it.id.startsWith("openverse:") }
    }

    fun saveOnlineTracks(tracks: List<Track>) {
        prefs.edit().putString("online_tracks", JSONArray().apply {
            tracks.filter { it.online != null }.forEach { put(encodeTrack(it)) }
        }.toString()).apply()
    }

    fun scanDevice(): List<Track> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION)
        return resolver.query(collection, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null, "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString()
                    add(Track(uri, uri, clean(cursor.getString(1), "Untitled"),
                        clean(cursor.getString(2), "Unknown artist"), clean(cursor.getString(3), "Unknown album"),
                        cursor.getLong(4).coerceAtLeast(0L)))
                }
            }
        } ?: emptyList()
    }

    fun readDocument(uri: Uri): Track {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Untitled"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val title = clean(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE), name.substringBeforeLast('.'))
            val artist = clean(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST), "Unknown artist")
            val album = clean(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM), "Unknown album")
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            return Track(uri.toString(), uri.toString(), title, artist, album, duration.coerceAtLeast(0L))
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun saveImports(tracks: List<Track>) {
        prefs.edit().putString("imports", JSONArray().apply { tracks.forEach { put(encodeTrack(it)) } }.toString()).apply()
    }

    fun likes(): Set<String> = prefs.getStringSet("likes", emptySet())?.toSet() ?: emptySet()
    fun saveLikes(ids: Set<String>) { prefs.edit().putStringSet("likes", ids).apply() }

    fun recents(): List<String> = jsonStrings(jsonArray("recents"))
    fun saveRecents(ids: List<String>) { prefs.edit().putString("recents", JSONArray(ids).toString()).apply() }

    fun playlists(): List<FlexPlaylist> = jsonArray("playlists").let { array ->
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val obj = array.getJSONObject(i)
                FlexPlaylist(obj.getString("id"), obj.getString("name"), jsonStrings(obj.getJSONArray("tracks")))
            }.getOrNull()
        }
    }
    fun savePlaylists(list: List<FlexPlaylist>) {
        prefs.edit().putString("playlists", JSONArray().apply {
            list.forEach { p -> put(JSONObject().put("id", p.id).put("name", p.name).put("tracks", JSONArray(p.trackIds))) }
        }.toString()).apply()
    }

    fun accent(): Accent = runCatching { Accent.valueOf(prefs.getString("accent", "MINT") ?: "MINT") }.getOrDefault(Accent.MINT)
    fun saveAccent(accent: Accent) { prefs.edit().putString("accent", accent.name).apply() }

    private fun jsonArray(key: String): JSONArray = runCatching {
        JSONArray(prefs.getString(key, "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    private fun jsonStrings(array: JSONArray) = (0 until array.length()).mapNotNull { i ->
        runCatching { array.getString(i) }.getOrNull()
    }

    private fun encodeTrack(t: Track) = JSONObject().put("id", t.id).put("uri", t.uri).put("title", t.title)
        .put("artist", t.artist).put("album", t.album).put("duration", t.durationMs).apply {
            t.online?.let { put("online", JSONObject().put("license", it.licenseCode)
                .put("source", it.source).put("landing", it.landingUrl).put("licenseUrl", it.licenseUrl)) }
        }
    private fun decodeTrack(j: JSONObject): Track {
        val online = j.optJSONObject("online")?.let {
            OnlineMedia(it.getString("license"), it.getString("source"), it.getString("landing"), it.getString("licenseUrl"))
        }
        return Track(j.getString("id"), j.getString("uri"), j.getString("title"),
            j.getString("artist"), j.getString("album"), j.optLong("duration"), online)
    }
    private fun clean(value: String?, fallback: String) = value?.takeUnless { it.isBlank() || it == "<unknown>" } ?: fallback
}
