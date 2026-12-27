package com.example.playlistsync.storage

import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.TrackMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLibraryTest {

    @Test
    fun supportsCommonAudioFormatsCaseInsensitive() {
        listOf("song.mp3", "song.WAV", "a.flac", "b.m4a", "c.aac", "d.ogg", "e.opus", "f.webm")
            .forEach { assertTrue(it, LocalLibrary.isSupportedAudio(it)) }
        assertFalse(LocalLibrary.isSupportedAudio("cover.jpg"))
        assertFalse(LocalLibrary.isSupportedAudio("video.mp4"))
        assertFalse(LocalLibrary.isSupportedAudio(".mp3"))
        assertFalse(LocalLibrary.isSupportedAudio(""))
    }

    @Test
    fun parsesArtistAndTitleFromFilename() {
        assertEquals("Titel" to "Interpret", LocalLibrary.parseFilename("Interpret - Titel.mp3"))
        assertEquals("Titel" to "Interpret", LocalLibrary.parseFilename("Unterordner/Interpret - Titel.flac"))
        assertEquals("Nur Titel" to "Unbekannter Interpret", LocalLibrary.parseFilename("Nur Titel.ogg"))
        assertEquals("Unbekannter Titel" to "Unbekannter Interpret", LocalLibrary.parseFilename(".mp3"))
    }

    @Test
    fun buildTrackPrefersCachedMetaThenTagsThenFilename() {
        val scanned = ScannedAudio(
            filename = "Folder/Interpret - Titel.mp3",
            uri = "content://x",
            mimeType = "audio/mpeg",
            title = "Tag Titel",
            artist = "Tag Interpret",
            durationMs = 123_000L
        )
        val fromTags = LocalLibrary.buildTrack(scanned, emptyMap())
        assertEquals("Tag Titel", fromTags.title)
        assertEquals("Tag Interpret", fromTags.artist)
        assertEquals(123_000L, fromTags.durationMs)

        val fromFilename = LocalLibrary.buildTrack(
            scanned.copy(title = null, artist = null), emptyMap()
        )
        assertEquals("Titel", fromFilename.title)
        assertEquals("Interpret", fromFilename.artist)
        assertEquals("Folder/Interpret - Titel.mp3", fromFilename.filename)

        val meta = mapOf("Folder/Interpret - Titel.mp3" to TrackMeta(
            title = "Cache Titel",
            artist = "Cache Interpret",
            durationMs = 222_000L,
            coverUrl = "https://example.test/cover.jpg",
            youtubeId = "abc",
            source = "spotify"
        ))
        val cached = LocalLibrary.buildTrack(scanned, meta)
        assertEquals("Cache Titel", cached.title)
        assertEquals("Cache Interpret", cached.artist)
        assertEquals(222_000L, cached.durationMs)
        assertEquals("https://example.test/cover.jpg", cached.coverUrl)
        assertEquals("spotify", cached.source)
    }

    @Test
    fun buildTrackPrefersCoverFromMusicFolderOverCachedOnlineCover() {
        val scanned = ScannedAudio(
            filename = "Folder/Interpret - Titel.mp3",
            uri = "content://x",
            mimeType = "audio/mpeg",
            coverUrl = "file:///cache/cover_cache/abc.img"
        )
        val meta = mapOf("Folder/Interpret - Titel.mp3" to TrackMeta(
            title = "Cache Titel",
            artist = "Cache Interpret",
            durationMs = 222_000L,
            coverUrl = "https://example.test/cover.jpg"
        ))
        val track = LocalLibrary.buildTrack(scanned, meta)
        assertEquals("file:///cache/cover_cache/abc.img", track.coverUrl)

        val withoutLocalCover = LocalLibrary.buildTrack(scanned.copy(coverUrl = null), meta)
        assertEquals("https://example.test/cover.jpg", withoutLocalCover.coverUrl)
    }

    @Test
    fun libraryTrackToTrackKeepsRemoteIdOptional() {
        val library = LibraryTrack(
            id = "a.mp3", filename = "a.mp3", uri = "file:///a.mp3",
            title = "Titel", artist = "Interpret", durationMs = 1000L,
            coverUrl = "cover", youtubeId = "vid", source = "spotify"
        )
        val local = library.toTrack()
        assertEquals("a.mp3", local.filename)
        assertEquals("spotify", local.source)
        assertEquals(null, local.remoteTrackId)
        assertEquals("r1", library.toTrack("r1").remoteTrackId)
    }

    @Test
    fun sanitizeBaseNameRemovesFilesystemCharacters() {
        assertEquals("A_B_C", LocalLibrary.sanitizeBaseName("A/B:C"))
        assertEquals("Song", LocalLibrary.sanitizeBaseName("   "))
        assertEquals("Song", LocalLibrary.sanitizeBaseName("..."))
        assertTrue(LocalLibrary.sanitizeBaseName("x".repeat(500)).toByteArray().size <= 150)
    }

    @Test
    fun uniqueFilenameAvoidsCollisions() {
        assertEquals("Interpret - Titel.mp3",
            LocalLibrary.uniqueFilename("Interpret - Titel", "mp3", "vid123", emptySet()))
        assertEquals("Interpret - Titel [vid123].mp3",
            LocalLibrary.uniqueFilename("Interpret - Titel", "mp3", "vid123", setOf("interpret - titel.mp3")))
        var taken = setOf("interpret - titel.mp3")
        val second = LocalLibrary.uniqueFilename("Interpret - Titel", ".MP3", "vid123", taken)
        taken = taken + second.lowercase()
        val third = LocalLibrary.uniqueFilename("Interpret - Titel", "mp3", "vid123", taken)
        assertTrue(third != second)
        assertEquals("Interpret - Titel [vid123 1].mp3", third)
    }

    @Test
    fun truncateUtf8NeverSplitsMultiByteCharacter() {
        val text = "ä".repeat(100) // 200 Bytes
        val truncated = LocalLibrary.truncateUtf8(text, 10)
        assertEquals(5, truncated.length)
        assertTrue(truncated.toByteArray().size <= 10)
        assertEquals("abc", LocalLibrary.truncateUtf8("abc", 10))
    }

    @Test
    fun mimeTypeMatchesFormatAndExtension() {
        assertEquals("audio/mpeg", LocalLibrary.mimeType(AudioFormat.MP3, "mp3"))
        assertEquals("audio/wav", LocalLibrary.mimeType(AudioFormat.WAV, "wav"))
        assertEquals("audio/flac", LocalLibrary.mimeType(AudioFormat.FLAC, "flac"))
        assertEquals("audio/webm", LocalLibrary.mimeTypeForExtension("song.webm"))
        assertEquals("audio/ogg", LocalLibrary.mimeTypeForExtension("song.opus"))
        assertEquals("audio/mp4", LocalLibrary.mimeTypeForExtension("song.m4a"))
        assertEquals("audio/mpeg", LocalLibrary.mimeTypeForExtension("SONG.MP3"))
        assertEquals("audio/ogg", LocalLibrary.mimeTypeForExtension("song.ogg"))
    }
}
