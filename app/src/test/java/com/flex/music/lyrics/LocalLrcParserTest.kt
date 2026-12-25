// SPDX-License-Identifier: GPL-3.0-only
package com.flex.music.lyrics

import org.junit.Assert.*
import org.junit.Test

class LocalLrcParserTest {
    @Test fun timestampsAndMultipleHeaders() {
        val lines = LocalLrcParser.parse("[ar:Test]\n[00:03.45][00:01.2] Test marker A\n[00:02.003] Test marker B")
        assertEquals(listOf(1200L, 2003L, 3450L), lines.map { it.timeMs })
        assertEquals(listOf("Test marker A", "Test marker B", "Test marker A"), lines.map { it.text })
    }

    @Test fun offsetAndWordMarkers() {
        val lines = LocalLrcParser.parse("\uFEFF[offset:-50]\n[OFFSET: -200]\r\n[00:00.1]<00:00.10>Marker\n[00:01:234] Next")
        assertEquals(listOf(0L, 1034L), lines.map { it.timeMs })
        assertEquals("Marker", lines.first().text)
    }

    @Test fun activeIndexMatchesLookAheadAndSeeking() {
        val lines = LocalLrcParser.parse("[00:01] A\n[00:03] B\n[00:05] C")
        assertEquals(-1, activeLyricIndex(lines, 0L))
        assertEquals(-1, activeLyricIndex(lines, 900L))
        assertEquals(0, activeLyricIndex(lines, 901L))
        assertEquals(2, activeLyricIndex(lines, 5000L))
        assertEquals(0, activeLyricIndex(lines, 1200L))
        assertEquals(-1, activeLyricIndex(emptyList(), 2000L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUntimedText() { LocalLrcParser.parse("Plain test text only") }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversize() { LocalLrcParser.parse("x".repeat(LocalLrcParser.MAX_FILE_BYTES + 1)) }
}
