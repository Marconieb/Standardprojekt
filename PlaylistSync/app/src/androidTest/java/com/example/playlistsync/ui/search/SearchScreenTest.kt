package com.example.playlistsync.ui.search

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.DownloadQueueItem
import com.example.playlistsync.model.DownloadState
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.PlaylistSyncTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun candidate(id: String, title: String) = MatchScorer.Candidate(
        videoId = id,
        title = title,
        durationSec = 200,
        url = "https://www.youtube.com/watch?v=$id",
        channel = "Kanal"
    )

    @Test fun smokeShowsSearchFieldAndOfflineHint() {
        compose.setContent {
            PlaylistSyncTheme {
                SearchScreen(
                    state = HomeUiState(isOffline = true, songQuery = ""),
                    onQueryChanged = {},
                    onSearchClicked = {},
                    onHistoryClicked = {},
                    onDownloadCandidate = { _, _, _ -> },
                    onCancelSync = {},
                    onDismissError = {}
                )
            }
        }
        compose.onNodeWithText("Suche").assertExists()
        compose.onNodeWithText("Song oder Playlist-Link").assertExists()
        compose.onNodeWithText("Heruntergeladen").assertExists()
        compose.onNodeWithText("Noch keine Songs heruntergeladen").assertExists()
    }

    @Test fun multiSelectionOpensTargetDialogAndDownloadsSelected() {
        var downloadedTarget: String? = "unset"
        var downloadedNew: String? = "unset"
        val state = HomeUiState(
            isOffline = false,
            songQuery = "titel",
            searchResults = listOf(candidate("v1", "Band - Titel"), candidate("v2", "Andere - Song")),
            selectedSearchIds = setOf("v1")
        )
        compose.setContent {
            PlaylistSyncTheme {
                SearchScreen(
                    state = state,
                    onQueryChanged = {},
                    onSearchClicked = {},
                    onHistoryClicked = {},
                    onDownloadCandidate = { _, _, _ -> },
                    onCancelSync = {},
                    onDismissError = {},
                    onDownloadSelected = { target, newName ->
                        downloadedTarget = target
                        downloadedNew = newName
                    }
                )
            }
        }
        compose.onNodeWithText("1 ausgewählt von 2").assertExists()
        compose.onNodeWithText("Ausgewählte herunterladen (1)").performClick()
        compose.onNodeWithText("1 Song herunterladen").assertExists()
        compose.onNodeWithText("Herunterladen").performClick()
        compose.runOnIdle {
            assertEquals(null, downloadedTarget)
            assertEquals(null, downloadedNew)
        }
    }

    @Test fun failedQueueOffersRetryAndRemove() {
        var retried = false
        var removedId: String? = null
        var cleared = false
        val state = HomeUiState(
            isOffline = false,
            downloadQueue = listOf(
                DownloadQueueItem(
                    id = "dq1",
                    videoId = "v1",
                    title = "Kaputter Song",
                    format = AudioFormat.FLAC,
                    state = DownloadState.FAILED,
                    error = "Netzwerkfehler"
                ),
                DownloadQueueItem(
                    id = "dq2",
                    videoId = "v2",
                    title = "Wartender Song",
                    state = DownloadState.QUEUED,
                    progress = 0.4f
                )
            )
        )
        compose.setContent {
            PlaylistSyncTheme {
                SearchScreen(
                    state = state,
                    onQueryChanged = {},
                    onSearchClicked = {},
                    onHistoryClicked = {},
                    onDownloadCandidate = { _, _, _ -> },
                    onCancelSync = {},
                    onDismissError = {},
                    onRetryFailedDownloads = { retried = true },
                    onRemoveDownloadItem = { removedId = it },
                    onClearDownloadQueue = { cleared = true }
                )
            }
        }
        compose.onNodeWithText("Download-Warteschlange").assertExists()
        compose.onNodeWithText("Fehlgeschlagene erneut versuchen (1)").performClick()
        compose.onNodeWithText("Fehlgeschlagen: Netzwerkfehler").assertExists()
        compose.onAllNodesWithContentDescription("Download entfernen")[0].performClick()
        compose.onNodeWithText("Leeren").performClick()
        compose.runOnIdle {
            assertTrue(retried)
            assertEquals("dq1", removedId)
            assertTrue(cleared)
        }
    }
}
