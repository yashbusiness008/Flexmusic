// Adapted from SponsorBlock by ajayyy and contributors, GPL-3.0.
// Port of src/utils.ts getMergedTimestamps/getTimestampsDuration to sorted Long ranges.
// See THIRD_PARTY_NOTICES.md. Only locally entered ranges are used.
package com.flex.music.upstream

internal data class SkipSegment(val startMs: Long, val endMs: Long)

internal fun mergeSkipSegments(segments: List<SkipSegment>): List<SkipSegment> {
    val deduped = mutableListOf<SkipSegment>()
    for (range in segments.filter { it.startMs >= 0L && it.endMs > it.startMs }.sortedBy { it.startMs }) {
        val other = deduped.lastOrNull()
        // No overlap, push a copy; otherwise extend the overlapping segment.
        if (other == null || range.startMs > other.endMs) deduped.add(range)
        else deduped[deduped.lastIndex] = SkipSegment(other.startMs, maxOf(other.endMs, range.endMs))
    }
    return deduped
}

internal fun totalSkippedMs(segments: List<SkipSegment>): Long =
    mergeSkipSegments(segments).sumOf { it.endMs - it.startMs }
