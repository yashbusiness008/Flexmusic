package com.flex.music

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class OpenMusicCatalogTest {
    private fun sample() = JSONObject()
        .put("id", "b1e7a290-2407-4abb-93e2-499dd5201f87")
        .put("title", "Test recording")
        .put("creator", "Test creator")
        .put("category", "music")
        .put("license", "cc0")
        .put("license_url", "https://creativecommons.org/publicdomain/zero/1.0/")
        .put("url", "https://audio.example.org/sample.ogg")
        .put("foreign_landing_url", "https://audio.example.org/recording")
        .put("source", "Test catalog")
        .put("filetype", "ogg")
        .put("duration", 62000)
        .put("mature", false)
        .put("unstable__sensitivity", JSONObject().put("any", false))

    @Test fun validPublicDomainRecordingMapsToTrack() {
        val track = requireNotNull(OpenMusicCatalog.parseTrack(sample()))
        assertEquals("Test recording", track.title)
        assertEquals(62000L, track.durationMs)
        assertEquals("CC0", track.online?.licenseLabel)
        assertTrue(track.id.startsWith("openverse:"))
        val pdm = sample().put("license", "pdm").put("license_url", "http://creativecommons.org/publicdomain/mark/1.0/")
        assertEquals("Public domain", OpenMusicCatalog.parseTrack(pdm)?.online?.licenseLabel)
    }

    @Test fun filtersOtherLicensesAndMissingEvidence() {
        assertNull(OpenMusicCatalog.parseTrack(sample().put("license", "by")))
        assertNull(OpenMusicCatalog.parseTrack(sample().put("license_url", "https://example.org/license")))
        val missing = sample().apply { remove("license_url") }
        assertNull(OpenMusicCatalog.parseTrack(missing))
    }

    @Test fun filtersSensitiveAndNonMusicResults() {
        assertNull(OpenMusicCatalog.parseTrack(sample().put("mature", true)))
        assertNull(OpenMusicCatalog.parseTrack(sample().put("unstable__sensitivity", JSONObject().put("any", true))))
        assertNull(OpenMusicCatalog.parseTrack(sample().put("category", "podcast")))
    }

    @Test fun rejectsInsecureOrNonFileLinks() {
        assertNull(OpenMusicCatalog.parseTrack(sample().put("url", "http://audio.example.org/sample.ogg")))
        assertNull(OpenMusicCatalog.parseTrack(sample().put("url", "https://127.0.0.1/song.mp3")))
        assertNull(OpenMusicCatalog.parseTrack(sample().put("url", "https://audio.example.org/watch").put("filetype", "html")))
        assertFalse(OpenMusicCatalog.publicHttpsUrl("https://user:password@audio.example.org/sample.ogg"))
        assertFalse(OpenMusicCatalog.publicHttpsUrl("https://audio.example.org:3456/sample.ogg"))
    }

    @Test fun searchDeduplicatesAndFiltersInvalidRows() {
        val json = JSONObject().put("results", JSONArray().put(sample()).put(sample()).put(sample().put("license", "by")))
        assertEquals(1, OpenMusicCatalog.parseSearch(json).size)
    }
}
