package com.example.playlistsync.ui.library

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryScreenTest {
    @get:Rule val compose = createComposeRule()

    private val localTracks = listOf(
        LibraryTrack(
            id = "a.mp3", filename = "a.mp3", uri = "file:///a.mp3",
            title = "Drin", artist = "Band A", durationMs = 1000L
        ),
        LibraryTrack(
            id = "c.mp3", filename = "c.mp3", uri = "file:///c.mp3",
            title = "Waise", artist = "Band C", durationMs = 2000L
        )
    )

    @Test fun smokeShowsPlaylistsAndAllSongs() {
        val state = HomeUiState(
            playlists = listOf(
                Playlist(
                    id = "p1",
                    name = "Mein Mix",
                    tracks = listOf(Track(id = "a.mp3", title = "Drin", filename = "a.mp3"))
                )
            ),
            localTracks = localTracks
        )
        compose.setContent {
            PlaylistSyncTheme {
                LibraryScreen(state = state, onOpenPlaylist = {}, onCreatePlaylist = {})
            }
        }
        compose.onNodeWithText("Playlists").assertExists()
        compose.onNodeWithText("Alle Songs").assertExists()
        compose.onNodeWithText("Mein Mix").assertExists()
    }

    @Test fun orphanFilesCanBeShownAndDeleted() {
        var deleted: String? = null
        val state = HomeUiState(
            playlists = listOf(
                Playlist(
                    id = "p1",
                    name = "Mein Mix",
                    tracks = listOf(Track(id = "a.mp3", title = "Drin", filename = "a.mp3"))
                )
            ),
            localTracks = localTracks
        )
        compose.setContent {
            PlaylistSyncTheme {
                LibraryScreen(
                    state = state,
                    onOpenPlaylist = {},
                    onCreatePlaylist = {},
                    onDeleteLocalTrack = { deleted = it }
                )
            }
        }
        compose.onNodeWithText("Verwaiste Dateien").assertExists()
        compose.onNodeWithText("1 Datei(en) in keiner Playlist").assertExists()
        compose.onNodeWithText("Anzeigen").performClick()
        compose.onNodeWithText("Waise").assertExists()
        compose.onNodeWithContentDescription("Verwaiste Datei löschen").performClick()
        compose.runOnIdle { assertEquals("c.mp3", deleted) }
    }
}
