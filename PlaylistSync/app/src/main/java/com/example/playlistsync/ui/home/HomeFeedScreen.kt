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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleButtonStyle
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Start-Tab: zuletzt gehoerter Titel, eigene Playlists und schnelle Wege zu
 * Suche bzw. Playlist-Link-Import. Es gibt keine Online-Vorschlaege.
 */
@Composable
fun HomeFeedScreen(
    state: HomeUiState,
    onOpenPlaylist: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onPlayLastPlayed: () -> Unit,
    onCreatePlaylist: (String) -> Unit
) {
    var newPlaylistName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }
        item {
            Text("Home", style = MaterialTheme.typography.displaySmall)
            Text(
                "Dein Offline-Player – alle Songs liegen auf diesem Gerät.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // --- Schnellzugriffe: Suche & Playlist-Link-Import --------------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleButton(
                    text = "Songs suchen & herunterladen",
                    onClick = onOpenSearch,
                    modifier = Modifier.fillMaxWidth()
                )
                AppleButton(
                    text = "Playlist-Link importieren",
                    onClick = onOpenSearch,
                    style = AppleButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        state.errorMessage?.let { message ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // --- Zuletzt gehört ---------------------------------------------------
        item {
            val last = state.lastPlayed
            val contextName = last?.let { lp ->
                state.playlists.firstOrNull { it.id == lp.contextId }?.name
            }?.takeIf { it.isNotBlank() } ?: "Musikordner"
            AppleSectionHeader("Zuletzt gehört", contextName)
        }
        item {
            val last = state.lastPlayed
            if (last == null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Noch nichts abgespielt. Öffne eine Playlist und starte einen Song.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onPlayLastPlayed)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverThumb(last.coverUrl, size = 64.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                last.title.ifBlank { "Unbekannter Titel" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                last.artist.ifBlank { "Unbekannter Interpret" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(8.dp))
                            AppleButton(
                                text = "Weiterhören",
                                onClick = onPlayLastPlayed,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // --- Eigene Playlists -------------------------------------------------
        item {
            AppleSectionHeader(
                "Deine Playlists",
                if (state.playlists.isEmpty()) "Noch keine Playlist angelegt"
                else "${state.playlists.size} Playlist(s) auf diesem Gerät"
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Neue Playlist") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                AppleButton(
                    text = "Erstellen",
                    onClick = {
                        val name = newPlaylistName.trim()
                        if (name.isNotEmpty()) {
                            onCreatePlaylist(name)
                            newPlaylistName = ""
                        }
                    },
                    enabled = newPlaylistName.isNotBlank()
                )
            }
        }
        if (state.playlists.isEmpty()) {
            item {
                Text(
                    "Erstelle oben eine leere Playlist, importiere einen Spotify-/Deezer-Link " +
                        "oder lade einzelne Songs über die Suche herunter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
            }
        } else {
            items(state.playlists, key = { it.id }) { playlist ->
                HomePlaylistCard(playlist = playlist, onOpen = { onOpenPlaylist(playlist.id) })
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HomePlaylistCard(playlist: Playlist, onOpen: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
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
                val sourceLabel = when (playlist.source) {
                    "spotify" -> "Spotify"
                    "deezer" -> "Deezer"
                    else -> "Eigene Playlist"
                }
                Text(
                    "${playlist.tracks.size} Songs · $sourceLabel",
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
