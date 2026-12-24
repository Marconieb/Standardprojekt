package com.example.playlistsync.ui.search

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.RemotePlaylistSummary
import com.example.playlistsync.model.TrackMetadata
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Online-Suche (Spotify-Stil): Songs, Playlists und Bands finden.
 * Ein eingefuegter Spotify-/Deezer-Playlist-Link wird direkt erkannt,
 * heruntergeladen und anschliessend geoeffnet.
 */
@Composable
fun SearchScreen(
    state: HomeUiState,
    onQueryChanged: (String) -> Unit,
    onSearchClicked: () -> Unit,
    onFilterSelected: (Int) -> Unit,
    onHistoryClicked: (String) -> Unit,
    onDownloadCandidate: (MatchScorer.Candidate) -> Unit,
    onPlayOnline: (MatchScorer.Candidate) -> Unit,
    onOpenPlaylist: (String) -> Unit = {},
    onArtistClicked: (String) -> Unit = {},
    onPlaylistSummaryClicked: (RemotePlaylistSummary) -> Unit = {},
    onCancelSync: () -> Unit = {}
) {
    val filters = listOf("Alle", "Songs", "Playlists", "Bands")
    val playlistLink = PlaylistLinkParser.parse(state.songQuery)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Text("Suche", style = MaterialTheme.typography.displaySmall)
        }
        item {
            OutlinedTextField(
                value = state.songQuery,
                onValueChange = onQueryChanged,
                label = { Text("Songs, Bands, Playlists oder Link") },
                supportingText = {
                    Text(
                        if (playlistLink != null)
                            "Playlist-Link erkannt (${playlistLink.source.replaceFirstChar { it.uppercase() }}) – " +
                                "wird heruntergeladen und geöffnet."
                        else
                            "Spotify-/Deezer-Playlist-Link einfügen, um sie direkt zu laden."
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.songQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChanged("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Leeren")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            AppleButton(
                text = when {
                    state.isBusy -> "Lädt …"
                    state.isSearching -> "Suche …"
                    playlistLink != null -> "Playlist laden & öffnen"
                    else -> "Suchen"
                },
                onClick = onSearchClicked,
                enabled = !state.isBusy && !state.isSearching && state.songQuery.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Laufender Playlist-Download (aus Link oder Suchtreffer)
        if (state.isBusy) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Playlist wird geladen",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    state.currentSong
                                        ?: state.statusLines.lastOrNull()
                                        ?: "Songs werden gesucht und konvertiert …",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onCancelSync) { Text("Abbrechen") }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (state.progressTotal > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (state.progressCurrent.toFloat() / state.progressTotal.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Filterleiste: wonach gesucht wird
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEachIndexed { index, label ->
                    FilterChip(
                        selected = state.searchFilter == index,
                        onClick = { onFilterSelected(index) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        // Suchverlauf (nur wenn noch keine Treffer)
        if (state.searchResults.isEmpty() && state.searchPlaylists.isEmpty() &&
            state.searchArtists.isEmpty() && state.searchHistory.isNotEmpty()
        ) {
            item { AppleSectionHeader("Zuletzt gesucht") }
            items(state.searchHistory, key = { "hist_$it" }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHistoryClicked(entry) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(entry, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (state.isSearching) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            }
        }

        // Playlist-Suchtreffer
        if ((state.searchFilter == 0 || state.searchFilter == 2) && state.searchPlaylists.isNotEmpty()) {
            item { AppleSectionHeader("Playlists") }
            items(state.searchPlaylists, key = { "pl_${it.source}_${it.id}" }) { playlist ->
                val local = state.localPlaylists.any { it.folderName == playlist.id }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onPlaylistSummaryClicked(playlist) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverThumb(playlist.coverUrl, size = 48.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                playlist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = buildList {
                                playlist.creator?.takeIf { it.isNotBlank() }?.let { add(it) }
                                if (playlist.trackCount > 0) add("${playlist.trackCount} Songs")
                                add(playlist.source.replaceFirstChar { it.uppercase() })
                            }.joinToString(" · ")
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { onPlaylistSummaryClicked(playlist) },
                            enabled = !state.isBusy
                        ) { Text(if (local) "Öffnen" else "Laden") }
                    }
                }
            }
        }

        // Filter "Playlists": lokale Playlists als Karten
        if (state.searchFilter == 2 && state.localPlaylists.isNotEmpty()) {
            item { AppleSectionHeader("Deine Playlists") }
            items(state.localPlaylists, key = { "local_${it.folderName}" }) { playlist ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenPlaylist(playlist.folderName) }
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoverThumb(playlist.coverUrl, size = 48.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.trackCount} Songs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Filter "Bands": aus Treffern extrahierte Interpreten
        if ((state.searchFilter == 0 || state.searchFilter == 3) && state.searchArtists.isNotEmpty()) {
            item { AppleSectionHeader("Bands & Interpreten") }
            items(state.searchArtists, key = { "artist_$it" }) { artist ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onArtistClicked(artist) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(artist, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Song-Treffer (Online hoeren + Download)
        if ((state.searchFilter == 0 || state.searchFilter == 1) && state.searchResults.isNotEmpty()) {
            item { AppleSectionHeader("Songs") }
            items(state.searchResults, key = { "yt_${it.videoId}" }) { candidate ->
                val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverThumb(
                            url = "https://i.ytimg.com/vi/${candidate.videoId}/hqdefault.jpg",
                            size = 48.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                parsed.title.ifBlank { candidate.title },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                parsed.artist.takeIf { it.isNotBlank() }?.let { add(it) }
                                candidate.durationSec?.let { add("${it / 60}:${"%02d".format(it % 60)}") }
                            }.joinToString(" · ").ifBlank { "Online" }
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onPlayOnline(candidate) }) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Hören",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onDownloadCandidate(candidate) },
                            enabled = !state.isBusy
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = "Herunterladen")
                        }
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
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
