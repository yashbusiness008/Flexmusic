// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class OpenMusicResult(
    val tracks: List<Track> = emptyList(),
    val query: String = "",
    val loading: Boolean = false,
    val error: String? = null
)

/** Openverse catalog metadata; audio is played by Media3 only after user selection. */
internal object OpenMusicCatalog {
    private const val BASE = "https://api.openverse.org/v1/audio/"
    private const val MAX_JSON_BYTES = 1_500_000
    private val supportedTypes = setOf("mp3", "ogg", "oga", "opus", "flac", "wav", "m4a", "aac", "webm")
    private val uuidPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val q = query.trim().take(120)
        if (q.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        parseSearch(request("$BASE?q=$encoded&category=music&license=cc0%2Cpdm&page_size=20&unstable__include_sensitive_results=false"))
    }

    suspend fun resolve(track: Track): Track = withContext(Dispatchers.IO) {
        val id = track.id.removePrefix("openverse:")
        if (!uuidPattern.matches(id)) throw IOException("Invalid catalog item")
        // Refresh license, sensitivity and direct-file URI for an explicitly selected song.
        val verified = parseTrack(request("$BASE$id/"))
            ?: throw IOException("This recording is no longer available with an accepted license.")
        if (verified.id != track.id) throw IOException("Unexpected catalog item")
        verified
    }

    private fun request(url: String): JSONObject {
        val connection = URI.create(url).toURL().openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "FlexMusic/2.2.0 (+https://github.com/yashbusiness008/Flexmusic)")
            val status = connection.responseCode
            if (status == 429) throw IOException("Too many searches. Please wait a moment.")
            if (status == 404) throw IOException("This recording is no longer available.")
            if (status !in 200..299) throw IOException("Online catalog is temporarily unavailable.")
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val length = input.read(buffer)
                    if (length < 0) break
                    if (length > MAX_JSON_BYTES - output.size()) throw IOException("Catalog response too large.")
                    output.write(buffer, 0, length)
                }
                output.toByteArray()
            }
            return JSONObject(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseSearch(json: JSONObject): List<Track> {
        val results = json.optJSONArray("results") ?: return emptyList()
        return (0 until minOf(results.length(), 40)).mapNotNull {
            results.optJSONObject(it)?.let(::parseTrack)
        }.distinctBy { it.id }
    }

    private fun JSONObject.text(key: String): String =
        if (isNull(key)) "" else optString(key).trim()

    internal fun parseTrack(json: JSONObject): Track? {
        val id = json.text("id")
        if (!uuidPattern.matches(id)) return null
        if (json.text("category").lowercase() != "music") return null
        if (json.optBoolean("mature", false) || json.optBoolean("sensitive", false) ||
            json.optBoolean("unstable__sensitivity", false)) return null
        val sensitivity = json.optJSONObject("unstable__sensitivity")
        if (sensitivity != null && sensitivity.keys().asSequence().any { sensitivity.optBoolean(it, false) }) return null

        val license = json.text("license").lowercase()
        val licensePath = when (license) {
            "cc0" -> "/publicdomain/zero/1.0"
            "pdm" -> "/publicdomain/mark/1.0"
            else -> return null
        }
        val providedLicense = runCatching { URI(json.text("license_url")) }.getOrNull() ?: return null
        if (providedLicense.scheme !in listOf("http", "https") ||
            providedLicense.host?.lowercase() !in listOf("creativecommons.org", "www.creativecommons.org") ||
            providedLicense.path?.trimEnd('/') != licensePath) return null

        val audioUrl = json.text("url")
        val landingUrl = json.text("foreign_landing_url")
        if (!publicHttpsUrl(audioUrl) || !publicHttpsUrl(landingUrl)) return null
        val extension = runCatching { URI(audioUrl).path.substringAfterLast('.', "").lowercase() }.getOrDefault("")
        val filetype = json.text("filetype").lowercase()
        if (extension !in supportedTypes && filetype !in supportedTypes) return null

        val title = json.text("title").take(200).ifBlank { "Untitled recording" }
        val artist = json.text("creator").take(160).ifBlank { "Unknown creator" }
        val source = json.text("source").ifBlank { json.text("provider") }.take(100).ifBlank { "Openverse" }
        val duration = json.optLong("duration", 0L).coerceIn(0L, 86_400_000L)
        return Track(
            id = "openverse:$id", uri = audioUrl, title = title, artist = artist,
            album = "Online · $source", durationMs = duration,
            online = OnlineMedia(license, source, landingUrl, "https://creativecommons.org$licensePath/")
        )
    }

    internal fun publicHttpsUrl(value: String): Boolean {
        if (value.length !in 10..4096) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) &&
            host.contains('.') && !host.endsWith(".local") && !host.endsWith(".localhost") &&
            !host.endsWith(".internal") && !host.endsWith(".lan") && host.any { it.isLetter() } &&
            !host.contains(':') && host != "localhost"
    }
}
