package com.example.playlistsync.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun smokeShowsSettingsCardsAndBackupButtons() {
        val app = ApplicationProvider.getApplicationContext<PlaylistSyncApp>()
        val viewModel = HomeViewModel(app)
        compose.setContent {
            PlaylistSyncTheme {
                SettingsScreen(viewModel = viewModel, onPickStorageFolder = {}, onRescan = {})
            }
        }
        compose.onNodeWithText("Einstellungen").assertExists()
        compose.onNodeWithText("Sicherung").performScrollTo().assertExists()
        compose.onNodeWithText("Daten exportieren").assertExists()
        compose.onNodeWithText("Daten importieren").assertExists()
        compose.onNodeWithText("Equalizer").performScrollTo().assertExists()
    }

    @Test fun wlanSwitchTogglesSetting() {
        val app = ApplicationProvider.getApplicationContext<PlaylistSyncApp>()
        val viewModel = HomeViewModel(app)
        viewModel.onDownloadWlanOnlyChanged(false)
        compose.setContent {
            PlaylistSyncTheme {
                SettingsScreen(viewModel = viewModel, onPickStorageFolder = {}, onRescan = {})
            }
        }
        val switch = compose.onNodeWithContentDescription("Download nur über WLAN")
        switch.performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(viewModel.uiState.value.downloadWlanOnly) }
        switch.performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(false, viewModel.uiState.value.downloadWlanOnly) }
    }

    @Test fun equalizerAndLoudnessSwitchesToggle() {
        val app = ApplicationProvider.getApplicationContext<PlaylistSyncApp>()
        val viewModel = HomeViewModel(app)
        viewModel.onEqEnabled(false)
        viewModel.onLoudnessNormalizationChanged(false)
        compose.setContent {
            PlaylistSyncTheme {
                SettingsScreen(viewModel = viewModel, onPickStorageFolder = {}, onRescan = {})
            }
        }
        compose.onNodeWithContentDescription("Equalizer").performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(viewModel.uiState.value.let { AudioState.eqEnabled() }) }
        compose.onNodeWithContentDescription("Lautstärke normalisieren")
            .performScrollTo().performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(AudioState.loudness()) }
        // Aufraeumen, damit Folge-Tests den Aus-Zustand sehen.
        viewModel.onEqEnabled(false)
        viewModel.onLoudnessNormalizationChanged(false)
    }
}

private object AudioState {
    fun eqEnabled(): Boolean = com.example.playlistsync.player.AudioFx.state.value.enabled
    fun loudness(): Boolean = com.example.playlistsync.player.AudioFx.state.value.loudnessNormalization
}
