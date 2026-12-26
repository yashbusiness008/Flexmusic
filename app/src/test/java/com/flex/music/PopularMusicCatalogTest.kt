package com.flex.music

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PopularMusicCatalogTest {
    private fun row() = JSONObject().put("kind","song").put("wrapperType","track")
        .put("trackId",12345L).put("trackName","Test track").put("trackCensoredName","Clean test track")
        .put("artistName","Test creator").put("collectionName","Test collection")
        .put("trackExplicitness","notExplicit").put("trackTimeMillis",100000L)
        .put("trackViewUrl","https://music.apple.com/in/album/test/100?i=12345")
        .put("previewUrl","https://example.org/unused-test.mp3")

    @Test fun mapsOnlyMetadataAndOfficialLink() {
        val t = requireNotNull(PopularMusicCatalog.parseSong(row()))
        assertEquals("Clean test track", t.title)
        assertEquals("Test creator", t.artist)
        assertEquals(100000L, t.durationMs)
        assertTrue(t.officialUrl.startsWith("https://music.apple.com/"))
    }

    @Test fun excludesExplicitAndUnknownRatings() {
        assertNull(PopularMusicCatalog.parseSong(row().put("trackExplicitness","explicit")))
        assertNull(PopularMusicCatalog.parseSong(row().apply { remove("trackExplicitness") }))
        assertNotNull(PopularMusicCatalog.parseSong(row().put("trackExplicitness","cleaned")))
    }

    @Test fun excludesNonSongAndUntrustedLinks() {
        assertNull(PopularMusicCatalog.parseSong(row().put("kind","music-video")))
        assertNull(PopularMusicCatalog.parseSong(row().put("trackViewUrl","https://music.apple.com.example.org/test")))
        assertNull(PopularMusicCatalog.parseSong(row().put("trackViewUrl","http://music.apple.com/in/test")))
        assertFalse(PopularMusicCatalog.officialLink("https://example.org/test"))
    }

    @Test fun deduplicatesResults() {
        val input = JSONObject().put("results",JSONArray().put(row()).put(row()).put(row().put("trackExplicitness","explicit")))
        assertEquals(1, PopularMusicCatalog.parse(input).size)
    }
}
