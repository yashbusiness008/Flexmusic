package com.flex.music.upstream

import com.flex.music.*
import org.junit.Assert.*
import org.junit.Test

class UpstreamComponentsTest {
    @Test fun fuzzySearchNormalizesPunctuationAndTypos() {
        val tracks = listOf(
            Track("a", "content://a", "Studio-Night", "Example", "Test"),
            Track("b", "content://b", "Signal", "Sample", "Other"))
        assertEquals(listOf("a"), searchTracks(tracks, "studio night").map { it.id })
        assertEquals(listOf("b"), searchTracks(tracks, "signl").map { it.id })
        assertEquals("dont test", normalizeSearchText("Don't Test!"))
        assertEquals("???", normalizeSearchText("???"))
        assertEquals(1, levenshtein("abc", "abd"))
    }

    @Test fun bomIsRemovedAtBothEnds() {
        assertEquals("local", LocalText.removeUTF8BOM("\uFEFFlocal\uFEFF"))
        assertEquals("", LocalText.removeUTF8BOM("\uFEFF"))
    }

    @Test fun graphicEqInterpolatesAndNeverBoosts() {
        val profile = parseGraphicEq("\uFEFFGraphicEQ: 100 0; 10000 6\n")
        assertEquals(3.0, profile.gainAt(1000.0), 0.00001)
        val gains = profile.normalizedGains(listOf(100.0, 1000.0, 10000.0))
        assertEquals(-6.0, gains[0], 0.00001)
        assertEquals(-3.0, gains[1], 0.00001)
        assertEquals(0.0, gains[2], 0.00001)
        assertEquals(profile, parseGraphicEq(profile.serialize()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidProfileRejected() { parseGraphicEq("GraphicEQ: 0 5; 100 3") }

    @Test fun overlappingSkipSegmentsMerge() {
        val result = mergeSkipSegments(listOf(SkipSegment(5000, 8000),
            SkipSegment(0, 2000), SkipSegment(1500, 6000), SkipSegment(10000, 11000)))
        assertEquals(listOf(SkipSegment(0,8000), SkipSegment(10000,11000)), result)
        assertEquals(9000L, totalSkippedMs(result))
    }
}
