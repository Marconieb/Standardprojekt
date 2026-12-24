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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Online-Suche (Spotify-Stil): Suchfeld, Verlauf, Filterleiste
 * (Alle / Songs / Playlists / Bands), Treffer mit direktem Download-Button.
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
    onArtistClicked: (String) -> Unit = {}
) {
    val filters = listOf("Alle", "Songs", "Playlists", "Bands")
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
                label = { Text("Songs, Bands oder Playlists") },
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
                text = if (state.isSearching) "Suche …" else "Suchen",
                onClick = onSearchClicked,
                enabled = !state.isSearching && state.songQuery.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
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
        if (state.searchResults.isEmpty() && state.searchHistory.isNotEmpty()) {
            item { AppleSectionHeader("Zuletzt gesucht") }
            items(state.searchHistory) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHistoryClicked(entry) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(entry, style = MaterialTheme.typography.bodyMedium)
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

        // Filter "Playlists": lokale Playlists als Karten
        if (state.searchFilter == 2 && state.localPlaylists.isNotEmpty()) {
            item { AppleSectionHeader("Deine Playlists") }
            items(state.localPlaylists) { playlist ->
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
        if (state.searchFilter == 3 && state.searchArtists.isNotEmpty()) {
            item { AppleSectionHeader("Bands & Interpreten") }
            items(state.searchArtists) { artist ->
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

        // Trefferliste (Songs mit Online-Abspielen + Download)
        if (state.searchFilter != 2 && state.searchResults.isNotEmpty()) {
            item { AppleSectionHeader(if (state.searchFilter == 3) "Songs der Bands" else "Songs") }
            items(state.searchResults) { candidate ->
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
                                candidate.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (candidate.durationSec != null)
                                    "${candidate.durationSec / 60}:${"%02d".format(candidate.durationSec % 60)}"
                                else "Online",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onPlayOnline(candidate) }) { Text("Hören") }
                        TextButton(onClick = { onDownloadCandidate(candidate) }) { Text("Download") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
