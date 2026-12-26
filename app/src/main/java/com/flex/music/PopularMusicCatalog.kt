// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

internal data class CatalogSong(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val officialUrl: String
)
internal data class PopularSearchState(
    val query: String = "",
    val songs: List<CatalogSong> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

/** The official Apple search endpoint supplies metadata, not music streams. */
internal object PopularMusicCatalog {
    private const val MAX_RESPONSE_BYTES = 1_500_000
    private const val ENDPOINT = "https://itunes.apple.com/search"
    private val hosts = setOf("music.apple.com", "itunes.apple.com")

    suspend fun search(query: String): List<CatalogSong> = withContext(Dispatchers.IO) {
        val q = query.trim().take(120)
        if (q.isBlank()) return@withContext emptyList()
        val term = URLEncoder.encode(q, "UTF-8")
        val address = "$ENDPOINT?term=$term&country=IN&media=music&entity=song&limit=25&explicit=No"
        val connection = URI.create(address).toURL().openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "FlexMusic/2.3.0")
            if (connection.responseCode !in 200..299) throw IOException("Catalog unavailable")
            val bytes = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (n > MAX_RESPONSE_BYTES - out.size()) throw IOException("Catalog response too large")
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            parse(JSONObject(bytes.toString(Charsets.UTF_8)))
        } finally { connection.disconnect() }
    }

    internal fun parse(json: JSONObject): List<CatalogSong> {
        val results = json.optJSONArray("results") ?: return emptyList()
        return (0 until minOf(results.length(), 40)).mapNotNull { i ->
            results.optJSONObject(i)?.let(::parseSong)
        }.distinctBy { it.id }
    }

    private fun JSONObject.string(key: String): String =
        if (isNull(key)) "" else optString(key).trim()

    internal fun parseSong(row: JSONObject): CatalogSong? {
        if (row.string("kind") != "song" || row.string("wrapperType") != "track") return null
        // Only entries with an affirmative non-explicit or clean rating are included.
        if (row.string("trackExplicitness").lowercase() !in setOf("notexplicit", "cleaned")) return null
        val id = row.optLong("trackId", -1)
        if (id <= 0) return null
        val title = row.string("trackCensoredName").ifBlank { row.string("trackName") }.take(200)
        if (title.isBlank()) return null
        val url = row.string("trackViewUrl")
        if (!officialLink(url)) return null
        // Never read, store or play previewUrl or any returned media URL.
        return CatalogSong(id, title, row.string("artistName").take(160).ifBlank { "Unknown artist" },
            row.string("collectionCensoredName").ifBlank { row.string("collectionName") }.take(200),
            row.optLong("trackTimeMillis", 0).coerceIn(0L, 86_400_000L), url)
    }

    internal fun officialLink(value: String): Boolean {
        if (value.length !in 10..4096) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return uri.scheme == "https" && uri.host in hosts && uri.userInfo == null &&
            uri.port in listOf(-1, 443) && !uri.rawPath.isNullOrBlank()
    }
}
