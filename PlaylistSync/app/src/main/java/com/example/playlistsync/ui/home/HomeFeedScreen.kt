package com.example.playlistsync.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Spotify-artiger Home-Screen:
 * - Online-Songvorschlaege (wechselnd, mit Hoeren + Download)
 * - Offene Playlists als Karten (Klick -> Detail)
 * - Ausklappbarer Import-Bereich (Link + Format + Download)
 * - Ausklappbares Download-Protokoll
 */
@Composable
fun HomeFeedScreen(
    state: HomeUiState,
    onLinkChanged: (String) -> Unit,
    onFormatSelected: (AudioFormat) -> Unit,
    onDownloadClicked: () -> Unit,
    onCancelSync: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onRefreshSuggestions: () -> Unit,
    onPlayOnline: (MatchScorer.Candidate) -> Unit,
    onDownloadCandidate: (MatchScorer.Candidate) -> Unit,
    onToggleStatus: () -> Unit
) {
    var showImport by remember { mutableStateOf(false) }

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

        // --- Online-Vorschlaege ( horizontal scroll, wie Spotify ) ---
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vorschläge für dich", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onRefreshSuggestions) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Neue Vorschläge")
                }
            }
        }
        item {
            if (state.isLoadingSuggestions) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.homeSuggestions) { candidate ->
                        SuggestionCard(
                            candidate = candidate,
                            onPlay = { onPlayOnline(candidate) },
                            onDownload = { onDownloadCandidate(candidate) }
                        )
                    }
                }
            }
        }

        // --- Eigene Playlists als Kartenliste ---
        item { AppleSectionHeader("Deine Playlists") }
        if (state.localPlaylists.isEmpty()) {
            item {
                Text(
                    "Noch keine Playlists gespeichert. Unten „Playlist hinzufügen“ öffnen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                )
            }
        } else {
            items(state.localPlaylists) { playlist ->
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
                            Text(playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.trackCount} Songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // --- Ausklappbarer Import-Bereich ---
        item {
            TextButton(onClick = { showImport = !showImport }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (showImport) "Import ausblenden" else "Playlist hinzufügen")
            }
        }
        item {
            AnimatedVisibility(
                visible = showImport,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        OutlinedTextField(
                            value = state.linkInput,
                            onValueChange = onLinkChanged,
                            label = { Text("Spotify- / Deezer-Link oder SoundCloud-URL") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Format", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            AudioFormat.entries.forEachIndexed { i, format ->
                                if (i > 0) Spacer(Modifier.width(8.dp))
                                FilterChip(
                                    selected = state.selectedFormat == format,
                                    onClick = { onFormatSelected(format) },
                                    label = { Text(format.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        AppleButton(
                            text = if (state.isBusy) "Läuft …" else "Herunterladen",
                            onClick = onDownloadClicked,
                            enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                        if (state.isBusy) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onCancelSync) { Text("Abbrechen") }
                        }
                    }
                }
            }
        }

        state.errorMessage?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }

        // --- Ausklappbares Protokoll ---
        if (state.statusLines.isNotEmpty()) {
            item {
                TextButton(onClick = onToggleStatus, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.showStatusPanel) "Protokoll ausblenden" else "Protokoll anzeigen (${state.statusLines.size})")
                }
            }
            item {
                AnimatedVisibility(
                    visible = state.showStatusPanel,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()).padding(12.dp)
                        ) {
                            state.statusLines.takeLast(40).forEach { line ->
                                Text(line, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SuggestionCard(
    candidate: MatchScorer.Candidate,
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
                url = "https://i.ytimg.com/vi/${candidate.videoId}/hqdefault.jpg",
                size = 140.dp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(candidate.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Hören", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Download, contentDescription = "Herunterladen")
                }
            }
        }
    }
}
