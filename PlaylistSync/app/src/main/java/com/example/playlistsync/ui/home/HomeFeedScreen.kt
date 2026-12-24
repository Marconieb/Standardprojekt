package com.example.playlistsync.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.RecommendedTrack
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Spotify-artiger Home-Screen:
 * - "Vorschlaege fuer dich": geschmacksnahe Online-Titel (Hoeren + Download)
 * - Eigene Playlists als Karten (Klick -> Detail)
 *
 * Playlist-Links werden bewusst nur noch ueber die Suche importiert.
 */
@Composable
fun HomeFeedScreen(
    state: HomeUiState,
    onOpenPlaylist: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onRefreshSuggestions: () -> Unit,
    onPlayRecommendation: (RecommendedTrack) -> Unit,
    onDownloadRecommendation: (RecommendedTrack) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            Text("Entdecken", style = MaterialTheme.typography.displaySmall)
            Text(
                "Online hören oder für unterwegs speichern",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // --- Geschmacksnahe Vorschlaege --------------------------------------
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vorschläge für dich", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Abgestimmt auf deinen Hörverlauf und deine Playlists",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshSuggestions, enabled = !state.isLoadingSuggestions) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Neue Vorschläge laden")
                }
            }
        }
        item {
            when {
                state.isLoadingSuggestions && state.homeSuggestions.isEmpty() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
                state.homeSuggestions.isEmpty() -> {
                    Text(
                        "Gerade keine Vorschläge verfügbar. Tippe auf Neuladen oder höre zuerst einen Song.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.homeSuggestions, key = { rec ->
                            "${rec.videoId ?: rec.deezerId ?: rec.title}_${rec.artist}"
                        }) { recommendation ->
                            SuggestionCard(
                                recommendation = recommendation,
                                onPlay = { onPlayRecommendation(recommendation) },
                                onDownload = { onDownloadRecommendation(recommendation) }
                            )
                        }
                    }
                }
            }
        }

        // --- Eigene Playlists -------------------------------------------------
        item { AppleSectionHeader("Deine Playlists") }
        if (state.localPlaylists.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Noch keine Playlist gespeichert.",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Füge in der Suche einen Spotify-/Deezer-Link oder eine Playlist aus den Treffern hinzu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        AppleButton(
                            text = "Zur Suche",
                            onClick = onOpenSearch,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(state.localPlaylists, key = { it.folderName }) { playlist ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenPlaylist(playlist.folderName) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverThumb(playlist.coverUrl, size = 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${playlist.trackCount} Songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        state.errorMessage?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SuggestionCard(
    recommendation: RecommendedTrack,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.width(160.dp).clickable(onClick = onPlay)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            CoverThumb(
                url = recommendation.coverUrl
                    ?: recommendation.videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
                size = 140.dp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                recommendation.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                recommendation.artist.ifBlank { "Unbekannter Interpret" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Hören",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Download, contentDescription = "Herunterladen")
                }
            }
        }
    }
}
