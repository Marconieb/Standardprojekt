package com.example.playlistsync.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.LocalPlaylistSummary
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb
import com.example.playlistsync.ui.theme.formatTimestamp

/**
 * Bibliothek-Tab: alle heruntergeladenen Playlists mit Cover, Suche und
 * Aktionen (Oeffnen/Update/Loeschen).
 */
@Composable
fun LibraryScreen(
    state: HomeUiState,
    onFilterChanged: (String) -> Unit,
    onOpen: (String) -> Unit,
    onUpdate: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onUpdateAll: () -> Unit,
    onPickFolder: () -> Unit
) {
    val visible = state.localPlaylists.filter {
        state.playlistFilter.isBlank() || it.name.contains(state.playlistFilter, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            AppleSectionHeader(
                "Bibliothek",
                "${state.localPlaylists.size} Playlist(s) auf diesem Gerät"
            )
        }

        if (!state.hasStorageFolder) {
            item {
                OutlinedButton(onClick = onPickFolder, modifier = Modifier.fillMaxWidth()) {
                    Text("Speicherort wählen")
                }
            }
        }

        if (state.localPlaylists.size > 1) {
            item {
                OutlinedButton(
                    onClick = onUpdateAll,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.isBusy) "Aktualisiert …" else "Alle Playlists aktualisieren")
                }
            }
        }

        if (state.localPlaylists.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = state.playlistFilter,
                    onValueChange = onFilterChanged,
                    label = { Text("Filtern") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        when {
            state.localPlaylists.isEmpty() -> item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Noch keine Playlist gesichert.",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Füge im Start-Tab einen Spotify-Link ein.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            visible.isEmpty() -> item {
                Text(
                    "Keine Playlist passt zu \"${state.playlistFilter}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                )
            }
            else -> items(visible) { playlist: LocalPlaylistSummary ->
                LibraryRow(
                    playlist = playlist,
                    isBusy = state.isBusy,
                    onOpen = { onOpen(playlist.folderName) },
                    onUpdate = { onUpdate(playlist.spotifyPlaylistId, playlist.source) },
                    onDelete = { onDelete(playlist.folderName) },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LibraryRow(
    playlist: LocalPlaylistSummary,
    isBusy: Boolean,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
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
                    if (playlist.lastSynced.isNotBlank())
                        "${playlist.trackCount} Songs · ${formatTimestamp(playlist.lastSynced)}"
                    else "${playlist.trackCount} Songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onUpdate, enabled = !isBusy) {
                Icon(Icons.Filled.Refresh, contentDescription = "Update")
            }
            IconButton(onClick = onDelete, enabled = !isBusy) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Löschen",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
