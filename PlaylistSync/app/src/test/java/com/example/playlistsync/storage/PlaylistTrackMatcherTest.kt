package com.example.playlistsync.storage

import com.example.playlistsync.model.IndexedTrack
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTrackMatcherTest {
    private val track = IndexedTrack(
        spotifyTrackId = "fixture",
        title = "Northern Lights",
        artist = "Example Artist",
        durationMs = 180_000,
        filename = "fixture.mp3"
    )

    @Test fun matchesIgnoringCaseAndOuterWhitespace() {
        assertTrue(PlaylistTrackMatcher.matches(track, " northern lights ", " EXAMPLE ARTIST "))
    }

    @Test fun rejectsDifferentArtistForSameTitle() {
        assertFalse(PlaylistTrackMatcher.matches(track, "Northern Lights", "Another Artist"))
    }

    @Test fun acceptsMissingArtistAndKnownPlaceholders() {
        listOf("", "YouTube", "Online-Vorschlag").forEach { artist ->
            assertTrue(PlaylistTrackMatcher.matches(track, "Northern Lights", artist))
        }
    }

    @Test fun partialTitleRequiresAtLeastSixCharacters() {
        assertTrue(PlaylistTrackMatcher.matches(track, "Lights"))
        assertFalse(PlaylistTrackMatcher.matches(track, "Light"))
    }

    @Test fun rejectsUnrelatedTitle() {
        assertFalse(PlaylistTrackMatcher.matches(track, "Southern Sky", "Example Artist"))
    }
}
