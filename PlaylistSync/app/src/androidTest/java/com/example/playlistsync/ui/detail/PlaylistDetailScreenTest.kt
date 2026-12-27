package com.example.playlistsync.ui.detail

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlaylistDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun finalDeleteInAllSongsRemovesDirectlyWithoutSecondDialog() {
        var removedIndex = -1
        val track = Track(
            id = "a.mp3",
            title = "Lied",
            artist = "Band",
            filename = "a.mp3"
        )
        compose.setContent {
            PlaylistSyncTheme {
                PlaylistDetailScreen(
                    playlist = Playlist(
                        id = "__all_songs__",
                        name = "Alle Songs",
                        tracks = listOf(track)
                    ),
                    localTracks = listOf(
                        LibraryTrack(
                            id = "a.mp3",
                            filename = "a.mp3",
                            uri = "file:///a.mp3",
                            title = "Lied",
                            artist = "Band",
                            durationMs = 1000L
                        )
                    ),
                    isBusy = false,
                    progressCurrent = 0,
                    progressTotal = 0,
                    currentSong = null,
                    statusLines = emptyList(),
                    playingFilename = null,
                    isPlaying = false,
                    isAllSongs = true,
                    onBack = {},
                    onPlayTrack = {},
                    onRemoveTrack = { removedIndex = it },
                    onMoveTrack = { _, _ -> },
                    onAddLocalTrack = {},
                    onRename = {},
                    onDelete = {},
                    onSyncPlaylist = {}
                )
            }
        }

        compose.onNodeWithContentDescription("Song endgültig löschen").performClick()
        compose.runOnIdle { assertEquals(0, removedIndex) }
        compose.onAllNodesWithText("Endgültig löschen?").assertCountEquals(0)
    }
}
