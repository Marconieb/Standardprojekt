package com.example.playlistsync.ui.player

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.model.Track
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Rule
import org.junit.Test

class PlayerScreenTest {
    @get:Rule val compose = createComposeRule()

    private val track = Track(
        id = "a.mp3",
        title = "Mein Lied",
        artist = "Meine Band",
        filename = "a.mp3"
    )

    private fun state() = PlaybackState(
        track = track,
        queue = listOf(track),
        queueIndex = 0,
        durationMs = 200_000L,
        positionMs = 30_000L
    )

    private fun controller() =
        ApplicationProvider.getApplicationContext<PlaylistSyncApp>().playback

    @Test fun smokeShowsTrackAndPlayerControls() {
        compose.setContent {
            PlaylistSyncTheme {
                PlayerScreen(
                    playback = state(),
                    controller = controller(),
                    onClose = {},
                    onOpenQueue = {}
                )
            }
        }
        compose.onNodeWithText("Jetzt läuft").assertExists()
        compose.onNodeWithText("Mein Lied").assertExists()
        compose.onNodeWithText("Meine Band").assertExists()
        compose.onNodeWithText("Tempo 1.0×").assertExists()
        compose.onNodeWithText("Sleep-Timer").assertExists()
    }

    @Test fun speedDialogOpensFromTempoButton() {
        compose.setContent {
            PlaylistSyncTheme {
                PlayerScreen(
                    playback = state(),
                    controller = controller(),
                    onClose = {},
                    onOpenQueue = {}
                )
            }
        }
        compose.onNodeWithText("Tempo 1.0×").performClick()
        compose.onNodeWithText("Wiedergabegeschwindigkeit").assertExists()
        compose.onNodeWithText("Normal (1×)").assertExists()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText("Wiedergabegeschwindigkeit").assertDoesNotExist()
    }

    @Test fun sleepTimerDialogOffersDurations() {
        compose.setContent {
            PlaylistSyncTheme {
                PlayerScreen(
                    playback = state(),
                    controller = controller(),
                    onClose = {},
                    onOpenQueue = {}
                )
            }
        }
        compose.onNodeWithText("Sleep-Timer").performClick()
        compose.onNodeWithText("15 Minuten").assertExists()
        compose.onNodeWithText("30 Minuten").assertExists()
        compose.onNodeWithText("60 Minuten").assertExists()
        compose.onNodeWithText("Abbrechen").performClick()
    }
}
