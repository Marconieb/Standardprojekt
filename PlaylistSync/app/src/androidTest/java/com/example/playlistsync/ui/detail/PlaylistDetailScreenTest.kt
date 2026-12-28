package com.example.playlistsync.ui.detail

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlaylistDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private val localTracks = listOf(
        LibraryTrack(
            id = "a.mp3", filename = "a.mp3", uri = "file:///a.mp3",
            title = "Eins", artist = "Band A", durationMs = 1000L
        ),
        LibraryTrack(
            id = "b.mp3", filename = "b.mp3", uri = "file:///b.mp3",
            title = "Zwei", artist = "Band B", durationMs = 2000L
        )
    )

    private fun playlist() = Playlist(
        id = "p1",
        name = "Mein Mix",
        tracks = listOf(
            Track(id = "a.mp3", title = "Eins", artist = "Band A", filename = "a.mp3"),
            Track(id = "b.mp3", title = "Zwei", artist = "Band B", filename = "b.mp3")
        )
    )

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

    @Test
    fun allSongsShowsSearchSortAndFormatFilters() {
        compose.setContent {
            PlaylistSyncTheme {
                PlaylistDetailScreen(
                    playlist = Playlist(id = "__all_songs__", name = "Alle Songs", tracks = playlist().tracks),
                    localTracks = localTracks,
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
                    onRemoveTrack = {},
                    onMoveTrack = { _, _ -> },
                    onAddLocalTrack = {},
                    onRename = {},
                    onDelete = {},
                    onSyncPlaylist = {}
                )
            }
        }
        compose.onNodeWithText("Songs durchsuchen").assertExists()
        compose.onNodeWithText("Sortieren").assertExists()
        compose.onNodeWithText("Interpret").assertExists()
        compose.onNodeWithText("Dauer").assertExists()
        compose.onAllNodesWithText("Format").assertCountEquals(2)
        compose.onNodeWithText("Hinzugefügt").assertExists()
        compose.onNodeWithText("Eins").assertExists()
        compose.onNodeWithText("Zwei").assertExists()
    }

    @Test
    fun searchInsidePlaylistFiltersTracks() {
        compose.setContent {
            PlaylistSyncTheme {
                PlaylistDetailScreen(
                    playlist = playlist(),
                    localTracks = localTracks,
                    isBusy = false,
                    progressCurrent = 0,
                    progressTotal = 0,
                    currentSong = null,
                    statusLines = emptyList(),
                    playingFilename = null,
                    isPlaying = false,
                    onBack = {},
                    onPlayTrack = {},
                    onRemoveTrack = {},
                    onMoveTrack = { _, _ -> },
                    onAddLocalTrack = {},
                    onRename = {},
                    onDelete = {},
                    onSyncPlaylist = {}
                )
            }
        }
        compose.onNodeWithText("Eins").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("zwei")
        compose.onNodeWithText("Zwei").assertExists()
        compose.onNodeWithText("Eins").assertDoesNotExist()
    }

    @Test
    fun multiSelectionRemovesSelectedTracksByOriginalIndex() {
        var removedIndices: Set<Int>? = null
        compose.setContent {
            PlaylistSyncTheme {
                PlaylistDetailScreen(
                    playlist = playlist(),
                    localTracks = localTracks,
                    isBusy = false,
                    progressCurrent = 0,
                    progressTotal = 0,
                    currentSong = null,
                    statusLines = emptyList(),
                    playingFilename = null,
                    isPlaying = false,
                    onBack = {},
                    onPlayTrack = {},
                    onRemoveTrack = {},
                    onRemoveTracks = { removedIndices = it },
                    onMoveTrack = { _, _ -> },
                    onAddLocalTrack = {},
                    onRename = {},
                    onDelete = {},
                    onSyncPlaylist = {}
                )
            }
        }
        compose.onNodeWithText("Mehrfachauswahl").performClick()
        compose.onNodeWithText("Zwei").performClick()
        compose.onNodeWithText("Entfernen (1)").performClick()
        compose.runOnIdle { assertEquals(setOf(1), removedIndices) }
    }

    @Test
    fun multiSelectionMovesSelectedTracks() {
        var moved: Pair<Set<Int>, Int>? = null
        compose.setContent {
            PlaylistSyncTheme {
                PlaylistDetailScreen(
                    playlist = playlist(),
                    localTracks = localTracks,
                    isBusy = false,
                    progressCurrent = 0,
                    progressTotal = 0,
                    currentSong = null,
                    statusLines = emptyList(),
                    playingFilename = null,
                    isPlaying = false,
                    onBack = {},
                    onPlayTrack = {},
                    onRemoveTrack = {},
                    onMoveTrack = { _, _ -> },
                    onMoveSelected = { indices, direction -> moved = indices to direction },
                    onAddLocalTrack = {},
                    onRename = {},
                    onDelete = {},
                    onSyncPlaylist = {}
                )
            }
        }
        compose.onNodeWithText("Mehrfachauswahl").performClick()
        compose.onNodeWithText("Zwei").performClick()
        compose.onNodeWithContentDescription("Auswahl nach oben").performClick()
        compose.runOnIdle { assertEquals(setOf(1) to -1, moved) }
    }
}
