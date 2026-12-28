package com.example.playlistsync.storage

import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLogicTest {

    private fun track(
        filename: String,
        title: String = filename.substringBeforeLast('.'),
        artist: String = "Interpret",
        album: String = "",
        durationMs: Long = 0L,
        dateAddedMs: Long = 0L
    ) = LibraryTrack(
        id = filename,
        filename = filename,
        uri = "file:///$filename",
        title = title,
        artist = artist,
        durationMs = durationMs,
        album = album,
        dateAddedMs = dateAddedMs
    )

    @Test
    fun duplicateKeyNormalizesWhitespaceAndCaseAndRejectsIncomplete() {
        assertEquals(
            LibraryLogic.duplicateKey("  Mein   Titel ", "Die Band"),
            LibraryLogic.duplicateKey("mein titel", "DIE BAND")
        )
        assertNull(LibraryLogic.duplicateKey("", "Band"))
        assertNull(LibraryLogic.duplicateKey("Titel", "  "))
        assertNull(LibraryLogic.duplicateKey(null, "Band"))
    }

    @Test
    fun findDuplicateUsesTagsFromScannedFileLikePcCopiedMusic() {
        val scanned = listOf(
            ScannedAudio(
                filename = "irgendwas_123.mp3",
                uri = "content://x",
                mimeType = "audio/mpeg",
                title = "Mein Titel",
                artist = "Die Band"
            )
        )
        val duplicate = LibraryLogic.findDuplicate(scanned, "mein titel", "DIE BAND")
        assertNotNull(duplicate)
        assertEquals("irgendwas_123.mp3", duplicate?.filename)
        assertNull(LibraryLogic.findDuplicate(scanned, "Anderer Titel", "Die Band"))
        // Unvollstaendige Suchangaben fuehren nie zu einem Duplikat.
        assertNull(LibraryLogic.findDuplicate(scanned, "", "Die Band"))
    }

    @Test
    fun findDuplicateFallsBackToFilenameWhenTagsAreMissing() {
        val scanned = listOf(
            ScannedAudio(
                filename = "Interpret - Titel.mp3",
                uri = "content://x",
                mimeType = "audio/mpeg"
            )
        )
        assertEquals(
            "Interpret - Titel.mp3",
            LibraryLogic.findDuplicate(scanned, "Titel", "Interpret")?.filename
        )
    }

    @Test
    fun filterAndSortSearchesAllRelevantFields() {
        val tracks = listOf(
            track("a.mp3", title = "Alpha", artist = "Zulu", album = "Erstes"),
            track("b.flac", title = "Beta", artist = "Anton", album = "Zweites"),
            track("c.wav", title = "Gamma", artist = "Mitte", album = "Werk")
        )
        assertEquals(listOf("Alpha", "Beta", "Gamma"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.TITLE).map { it.title })
        assertEquals(listOf("b.flac"),
            LibraryLogic.filterAndSort(tracks, "zweites", LibrarySort.TITLE).map { it.filename })
        assertEquals(listOf("a.mp3"),
            LibraryLogic.filterAndSort(tracks, "zulu", LibrarySort.TITLE).map { it.filename })
        assertEquals(listOf("c.wav"),
            LibraryLogic.filterAndSort(tracks, "gamma", LibrarySort.TITLE).map { it.filename })
        assertEquals(listOf("b.flac"),
            LibraryLogic.filterAndSort(tracks, ".FLAC", LibrarySort.TITLE).map { it.filename })
    }

    @Test
    fun filterAndSortOrdersByArtistAlbumDurationFormatAndAdded() {
        val tracks = listOf(
            track("e.mp3", title = "Eins", artist = "B", album = "Z", durationMs = 300, dateAddedMs = 10),
            track("a.flac", title = "Zwei", artist = "A", album = "A", durationMs = 100, dateAddedMs = 30),
            track("d.wav", title = "Drei", artist = "A", album = "M", durationMs = 200, dateAddedMs = 20)
        )
        assertEquals(listOf("d.wav", "a.flac", "e.mp3"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.ARTIST).map { it.filename })
        assertEquals(listOf("a.flac", "d.wav", "e.mp3"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.ALBUM).map { it.filename })
        assertEquals(listOf("a.flac", "d.wav", "e.mp3"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.DURATION).map { it.filename })
        assertEquals(listOf("a.flac", "e.mp3", "d.wav"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.FORMAT).map { it.filename })
        assertEquals(listOf("a.flac", "d.wav", "e.mp3"),
            LibraryLogic.filterAndSort(tracks, "", LibrarySort.ADDED).map { it.filename })
    }

    @Test
    fun formatFilterMatchesKnownFormatsAndOthers() {
        val mp3 = track("a.mp3")
        val flac = track("b.flac")
        val ogg = track("c.ogg")
        assertTrue(LibraryLogic.matchesFormat(mp3, null))
        assertTrue(LibraryLogic.matchesFormat(mp3, "ALLE"))
        assertTrue(LibraryLogic.matchesFormat(mp3, "mp3"))
        assertTrue(LibraryLogic.matchesFormat(flac, "FLAC"))
        assertTrue(!LibraryLogic.matchesFormat(flac, "WAV"))
        assertTrue(LibraryLogic.matchesFormat(ogg, "ANDERE"))
        assertTrue(!LibraryLogic.matchesFormat(mp3, "ANDERE"))
    }

    @Test
    fun orphanTracksAreLocalFilesMissingFromEveryPlaylist() {
        val local = listOf(track("a.mp3"), track("b.mp3"), track("c.mp3"))
        val playlists = listOf(
            Playlist(
                id = "p1",
                name = "Eins",
                tracks = listOf(Track(id = "x", filename = "a.mp3"), Track(id = "B.MP3", filename = ""))
            )
        )
        val orphans = LibraryLogic.orphanTracks(local, playlists)
        assertEquals(listOf("c.mp3"), orphans.map { it.filename })
        assertEquals(3, LibraryLogic.orphanTracks(local, emptyList()).size)
    }
}
