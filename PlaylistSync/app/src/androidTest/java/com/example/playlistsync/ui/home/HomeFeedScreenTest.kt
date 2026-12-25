package com.example.playlistsync.ui.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeFeedScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun emptyHomeOpensSearchFromPrimaryButton() {
        var searches = 0
        compose.setContent {
            PlaylistSyncTheme {
                HomeFeedScreen(
                    state = HomeUiState(),
                    onOpenPlaylist = {},
                    onOpenSearch = { searches++ },
                    onPlayLastPlayed = {},
                    onCreatePlaylist = {}
                )
            }
        }
        compose.onNodeWithText("Songs suchen & herunterladen").performClick()
        compose.runOnIdle { assertEquals(1, searches) }
        compose.onNodeWithText("Noch nichts abgespielt", substring = true).assertExists()
        compose.onNodeWithText("Noch keine Playlist angelegt").assertExists()
    }

    @Test fun createPlaylistFromHomeInvokesCallback() {
        var created: String? = null
        compose.setContent {
            PlaylistSyncTheme {
                HomeFeedScreen(
                    state = HomeUiState(),
                    onOpenPlaylist = {},
                    onOpenSearch = {},
                    onPlayLastPlayed = {},
                    onCreatePlaylist = { created = it }
                )
            }
        }
        compose.onNodeWithText("Neue Playlist").performTextInput("Mein Mix")
        compose.onNodeWithText("Erstellen").performClick()
        compose.runOnIdle { assertEquals("Mein Mix", created) }
    }
}
