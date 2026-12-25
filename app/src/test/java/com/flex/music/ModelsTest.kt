package com.flex.music

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {
    private val songs = listOf(
        Track("1", "content://1", "Midnight", "Atlas", "Horizon", 62000L),
        Track("2", "content://2", "Afterglow", "Atlas", "Horizon", 2000L),
        Track("3", "content://3", "Waves", "Nova", "Ocean", 4000L)
    )
    @Test fun searchIsCaseInsensitiveAcrossFields() {
        assertEquals(listOf("1", "2"), searchTracks(songs, "  ATLAS ").map { it.id })
        assertEquals(listOf("3"), searchTracks(songs, "ocean").map { it.id })
        assertEquals(songs, searchTracks(songs, ""))
    }
    @Test fun sortByTitle() {
        assertEquals(listOf("2", "1", "3"), sortTracks(songs, SortOrder.TITLE).map { it.id })
    }
    @Test fun groupsAlbums() {
        assertEquals(2, albumsOf(songs).size)
        assertEquals(listOf("1", "2"), albumsOf(songs).first().tracks.map { it.id })
    }
    @Test fun catalogIndexMatchesSongOrderAndAlbums() {
        val catalog = catalogOf(songs)
        assertEquals(songs, catalog.tracks)
        assertEquals(songs[1], catalog.byId["2"])
        assertEquals(null, catalog.byId["missing"])
        assertEquals(albumsOf(songs), catalog.albums)
        assertEquals(emptyList<Track>(), MusicCatalog.EMPTY.tracks)
    }
    @Test fun searchLargeCatalogMatchesExpectedSubset() {
        val tracks = (0 until 2000).map { i ->
            Track(i.toString(), "content://$i", "Song $i", if (i % 2 == 0) "Atlas" else "Nova", "Horizon")
        }
        val catalog = catalogOf(tracks)
        assertEquals(2000, catalog.byId.size)
        assertEquals(1000, searchTracks(catalog.tracks, "atlas").size)
        assertEquals(tracks[1500], catalog.byId["1500"])
    }
    @Test fun formatsDuration() {
        assertEquals("1:02", formatTime(62000L))
        assertEquals("1:01:01", formatTime(3661000L))
        assertEquals("0:00", formatTime(-1))
    }
}
