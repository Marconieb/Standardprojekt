package com.example.playlistsync.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.storage.LibraryLogic
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb
import com.example.playlistsync.ui.theme.formatTimestamp

/**
 * Bibliothek-Tab: alle lokalen Playlists (leer anlegbar, per Link importiert),
 * filtern, erstellen und zum Bearbeiten/Ablegen oeffnen.
 */
@Composable
fun LibraryScreen(
    state: HomeUiState,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenAllSongs: () -> Unit = {},
    onDeleteLocalTrack: (String) -> Unit = {},
    onPlayLocalTrack: (String) -> Unit = {}
) {
    var newName by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var showOrphans by remember { mutableStateOf(false) }
    val visible = state.playlists.filter {
        filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true)
    }
    val orphans = remember(state.localTracks, state.playlists) {
        LibraryLogic.orphanTracks(state.localTracks, state.playlists)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            AppleSectionHeader(
                "Playlists",
                if (state.playlists.isEmpty()) "Noch keine Playlist auf diesem Gerät"
                else "${state.playlists.size} Playlist(s) auf diesem Gerät"
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAllSongs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CoverThumb(state.localTracks.firstOrNull()?.coverUrl, size = 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Alle Songs",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${state.localTracks.size} Songs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Alle Songs öffnen",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (orphans.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Verwaiste Dateien",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "${orphans.size} Datei(en) in keiner Playlist",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showOrphans = !showOrphans }) {
                                Text(if (showOrphans) "Ausblenden" else "Anzeigen")
                            }
                        }
                        if (showOrphans) {
                            Spacer(Modifier.height(8.dp))
                            orphans.forEach { track ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable { onPlayLocalTrack(track.filename) }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CoverThumb(track.coverUrl, size = 38.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onDeleteLocalTrack(track.filename) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Verwaiste Datei löschen",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Neue Playlist") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                AppleButton(
                    text = "Erstellen",
                    onClick = {
                        val name = newName.trim()
                        if (name.isNotEmpty()) {
                            onCreatePlaylist(name)
                            newName = ""
                        }
                    },
                    enabled = newName.isNotBlank()
                )
            }
        }

        if (state.playlists.size > 1) {
            item {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Playlists filtern") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        state.errorMessage?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        when {
            state.playlists.isEmpty() -> item { Spacer(Modifier.height(4.dp)) }
            visible.isEmpty() -> item {
                Text(
                    "Keine Playlist passt zu \"${filter.trim()}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                )
            }
            else -> items(visible, key = { it.id }) { playlist ->
                LibraryRow(playlist = playlist, onOpen = { onOpenPlaylist(playlist.id) })
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LibraryRow(playlist: Playlist, onOpen: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverThumb(playlist.displayCoverUrl, size = 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sourceLabel = when (playlist.source) {
                    "spotify" -> "Spotify"
                    "deezer" -> "Deezer"
                    else -> "Eigene Playlist"
                }
                val detail = buildString {
                    append("${playlist.tracks.size} Songs")
                    append(" · ")
                    append(sourceLabel)
                    playlist.lastSynced?.takeIf { it.isNotBlank() }?.let {
                        append(" · ")
                        append(formatTimestamp(it))
                    }
                }
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Playlist öffnen",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
