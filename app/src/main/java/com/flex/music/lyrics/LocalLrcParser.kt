/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

// Adapted for Flex: standalone LRC only, no network or MLX document dependencies.
// See THIRD_PARTY_NOTICES.md for the source revisions and modifications.
package com.flex.music.lyrics

import com.flex.music.upstream.LocalText

private val lrcOffset =
    Regex("""^[ \t]*\[offset:[ \t]*([+-]?\d+)[ \t]*][ \t]*\r?$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

internal fun lrcOffsetMs(text: String): Long =
    lrcOffset
        .findAll(text)
        .lastOrNull()
        ?.groupValues
        ?.get(1)
        ?.toLongOrNull() ?: 0L

internal data class LyricLine(val timeMs: Long, val text: String)

internal object LocalLrcParser {
    private const val MAX_LINES = 5_000
    private const val MAX_LINE_CHARS = 16 * 1024
    const val MAX_FILE_BYTES = 256 * 1024

    // Restricted to ordinary LRC headers; minute length is bounded to prevent overflow.
    private val LINE_HEADER =
        """\[(\d{1,6}:\d{2}(?:[.:]\d{1,3})?)\]""".toRegex()
    private val WORD_TS = """<(\d+):(\d{2})(?:[.:](\d{1,3}))?>""".toRegex()
    private val LRC_METADATA = """^\[(?:ar|al|ti|au|by|re|ve|length|offset):.*\]$""".toRegex(RegexOption.IGNORE_CASE)

    fun parse(text: String): List<LyricLine> {
        require(text.length <= MAX_FILE_BYTES) { "Lyrics file is too large" }
        val cleaned = LocalText.removeUTF8BOM(text)
        val offset = lrcOffsetMs(cleaned)
        val result = mutableListOf<LyricLine>()
        cleaned.lineSequence().forEachIndexed { index, rawLine ->
            require(index < MAX_LINES && rawLine.length <= MAX_LINE_CHARS) { "Lyrics file is too large" }
            val trimmed = rawLine.trim()
            if (trimmed.isBlank() || trimmed.startsWith("//") || LRC_METADATA.matches(trimmed)) return@forEachIndexed

            // Consecutive timestamps are handled as separate entries, as in Metrolist.
            val headers = mutableListOf<MatchResult>()
            var contentStart = 0
            while (true) {
                val header = LINE_HEADER.matchAt(trimmed, contentStart) ?: break
                headers.add(header)
                contentStart = header.range.last + 1
                while (contentStart < trimmed.length && trimmed[contentStart].isWhitespace()) contentStart++
            }
            if (headers.isEmpty()) return@forEachIndexed
            val lyric = WORD_TS.replace(trimmed.substring(contentStart), "").trim()
            for (header in headers) {
                val time = tsToMs(header.groupValues[1])
                require(result.size < MAX_LINES) { "Too many timed lines" }
                result.add(LyricLine(time + offset.coerceIn(-time, Long.MAX_VALUE - time), lyric))
            }
        }
        require(result.any { it.text.isNotBlank() }) { "No timed lyrics found in this LRC file" }
        return result.sortedBy { it.timeMs }
    }

    fun tsToMs(ts: String): Long {
        val normalized = ts.trim()
        val colonIdx = normalized.indexOf(':')
        if (colonIdx < 0) return 0L
        val min = normalized.substring(0, colonIdx).toLongOrNull() ?: 0L

        val rest = normalized.substring(colonIdx + 1)
        val msSepDot = rest.lastIndexOf('.')
        val msSepColon = rest.lastIndexOf(':')
        val msSep = maxOf(msSepDot, msSepColon)

        val sec = if (msSep > 0) rest.substring(0, msSep).toLongOrNull() ?: 0L else rest.toLongOrNull() ?: 0L
        val msStr = if (msSep >= 0 && msSep + 1 < rest.length) rest.substring(msSep + 1) else "0"
        val ms = msStr.toLongOrNull() ?: 0L
        val msNorm =
            when (msStr.length) {
                1 -> ms * 100L
                2 -> ms * 10L
                else -> ms
            }

        return min * 60_000L + sec * 1_000L + msNorm
    }
}

// Adapted from LyricsUtils.findCurrentLineIndex: same 100 ms look-ahead,
// using binary search in place of a linear scan for sorted LRC lines.
internal fun activeLyricIndex(lines: List<LyricLine>, position: Long): Int {
    val boundary = position.coerceIn(0L, Long.MAX_VALUE - 100L) + 100L
    var low = 0
    var high = lines.size
    while (low < high) {
        val mid = low + (high - low) / 2
        if (lines[mid].timeMs < boundary) low = mid + 1 else high = mid
    }
    return low - 1
}
