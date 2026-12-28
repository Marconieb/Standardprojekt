package com.example.playlistsync.ui.player

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.playlistsync.model.Track
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class QueueScreenTest {
    @get:Rule val compose = createComposeRule()

    private val tracks = listOf(
        Track(id = "a", title = "Eins", artist = "Band A", filename = "a.mp3"),
        Track(id = "b", title = "Zwei", artist = "Band B", filename = "b.mp3")
    )

    @Test fun smokeShowsQueueAndCurrentTrack() {
        compose.setContent {
            PlaylistSyncTheme {
                QueueScreen(
                    playback = PlaybackState(
                        track = tracks[0],
                        queue = tracks,
                        queueIndex = 0,
                        isPlaying = true
                    ),
                    onBack = {},
                    onAddTrack = {},
                    onMove = { _, _ -> },
                    onRemove = {},
                    onPlayAt = {}
                )
            }
        }
        compose.onNodeWithText("Warteschlange").assertExists()
        compose.onNodeWithText("2 Titel").assertExists()
        compose.onNodeWithText("Eins").assertExists()
        compose.onNodeWithText("Band A · Läuft gerade").assertExists()
    }

    @Test fun emptyQueueShowsHint() {
        compose.setContent {
            PlaylistSyncTheme {
                QueueScreen(
                    playback = PlaybackState(),
                    onBack = {},
                    onAddTrack = {},
                    onMove = { _, _ -> },
                    onRemove = {},
                    onPlayAt = {}
                )
            }
        }
        compose.onNodeWithText("Die Warteschlange ist leer.").assertExists()
    }

    @Test fun removeAndPlayAtReportCorrectIndex() {
        var removed = -1
        var played = -1
        compose.setContent {
            PlaylistSyncTheme {
                QueueScreen(
                    playback = PlaybackState(queue = tracks, queueIndex = 0),
                    onBack = {},
                    onAddTrack = {},
                    onMove = { _, _ -> },
                    onRemove = { removed = it },
                    onPlayAt = { played = it }
                )
            }
        }
        compose.onAllNodesWithContentDescription("Aus Warteschlange entfernen")[0].performClick()
        compose.onNodeWithText("Zwei").performClick()
        compose.runOnIdle {
            assertEquals(0, removed)
            assertEquals(1, played)
        }
    }
}
