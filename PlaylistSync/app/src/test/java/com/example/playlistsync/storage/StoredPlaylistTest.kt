package com.example.playlistsync.storage

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoredPlaylistTest {
    @Test fun legacyMissingFieldsUseSafeDefaults() {
        val playlist = Gson().fromJson(
            """{"id":"legacy-id"}""",
            AppPlaylistStore.StoredPlaylist::class.java
        )
        assertEquals("legacy-id", playlist.safeId)
        assertEquals("legacy-id", playlist.safeName)
        assertEquals("spotify", playlist.safeSource)
        assertTrue(playlist.safeTracks.isEmpty())
    }

    @Test fun explicitSourceSurvivesJsonRoundTrip() {
        val original = AppPlaylistStore.StoredPlaylist(id = "id", name = "List", source = "deezer")
        val gson = Gson()
        val restored = gson.fromJson(gson.toJson(original), AppPlaylistStore.StoredPlaylist::class.java)
        assertEquals("id", restored.safeId)
        assertEquals("List", restored.safeName)
        assertEquals("deezer", restored.safeSource)
    }

    @Test fun malformedTrackFieldsAreNormalizedOnParse() {
        val parsed = AppPlaylistStore.parseStored(
            """[{"id":"p1","name":"Alt","source":"spotify","tracks":[
                {"spotifyTrackId":"t1"},
                {"spotifyTrackId":"t2","title":"Song","artist":"Artist","durationMs":-5,
                 "filename":null,"youtubeId":null,"coverUrl":null},
                null
            ]}]"""
        )
        assertEquals(1, parsed.size)
        val tracks = parsed.first().safeTracks
        assertEquals(2, tracks.size)
        val legacy = tracks[0]
        assertEquals("t1", legacy.spotifyTrackId)
        assertEquals("Unbekannter Titel", legacy.title)
        assertEquals("", legacy.artist)
        assertEquals(0L, legacy.durationMs)
        assertEquals("", legacy.filename)
        val complete = tracks[1]
        assertEquals("t2", complete.spotifyTrackId)
        assertEquals("Song", complete.title)
        assertEquals("Artist", complete.artist)
        assertEquals(0L, complete.durationMs)
        assertEquals("", complete.filename)
        assertEquals(null, complete.youtubeId)
    }

    @Test fun invalidJsonAndEmptyIdsAreIgnored() {
        assertTrue(AppPlaylistStore.parseStored("").isEmpty())
        assertTrue(AppPlaylistStore.parseStored("kein json").isEmpty())
        assertTrue(AppPlaylistStore.parseStored("""[{"id":""},{"id":"ok"}]""").none { it.safeId.isBlank() })
    }
}
