package com.example.playlistsync.ui.profile

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun smokeShowsProfileAndSavesNameLocally() {
        val app = ApplicationProvider.getApplicationContext<PlaylistSyncApp>()
        val viewModel = HomeViewModel(app)
        compose.setContent {
            PlaylistSyncTheme { ProfileScreen(viewModel = viewModel) }
        }
        compose.onNodeWithText("Profil").assertExists()
        compose.onNodeWithText("Namen speichern").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("Testprofil")
        compose.onNodeWithText("Namen speichern").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("Testprofil", viewModel.uiState.value.profileName) }
    }
}
