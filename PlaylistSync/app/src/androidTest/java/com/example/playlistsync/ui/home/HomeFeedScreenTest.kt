package com.example.playlistsync.ui.home

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeFeedScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun emptyLibraryOpensSearch() {
        var searches = 0
        compose.setContent {
            PlaylistSyncTheme {
                HomeFeedScreen(HomeUiState(), { }, { searches++ }, { }, { }, { })
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Zur Suche"))
        compose.onNodeWithText("Noch keine Playlist gespeichert.").assertExists()
        compose.onNodeWithText("Zur Suche").performClick()
        compose.runOnIdle { assertEquals(1, searches) }
    }

    @Test fun loadingPreventsDuplicateRefresh() {
        var refreshes = 0
        compose.setContent {
            PlaylistSyncTheme {
                HomeFeedScreen(HomeUiState(isLoadingSuggestions = true), { }, { }, { refreshes++ }, { }, { })
            }
        }
        compose.onNodeWithContentDescription("Neue Vorschläge laden").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, refreshes) }
    }

    @Test fun refreshInvokesCallback() {
        var refreshes = 0
        compose.setContent {
            PlaylistSyncTheme {
                HomeFeedScreen(HomeUiState(), { }, { }, { refreshes++ }, { }, { })
            }
        }
        compose.onNodeWithContentDescription("Neue Vorschläge laden").performClick()
        compose.runOnIdle { assertEquals(1, refreshes) }
    }
}
