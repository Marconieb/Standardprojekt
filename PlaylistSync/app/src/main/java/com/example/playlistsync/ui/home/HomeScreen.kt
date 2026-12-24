package com.example.playlistsync.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleButtonStyle
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb
import kotlin.math.roundToInt

/** Start-Tab: Spotify-Link einfuegen, Format/Speicherort waehlen, herunterladen. */
@Composable
fun StartTab(
    state: HomeUiState,
    onPickFolder: () -> Unit,
    onLinkChanged: (String) -> Unit,
    onFormatSelected: (AudioFormat) -> Unit,
    onDownloadClicked: () -> Unit,
    onCancelSync: () -> Unit,
    onSongQueryChanged: (String) -> Unit,
    onSearchSongsClicked: () -> Unit,
    onDownloadCandidate: (MatchScorer.Candidate) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onToggleStatus: () -> Unit = {}
) {
    var mode by remember { mutableStateOf(0) } // 0 = Playlist-Link, 1 = Song suchen
    var showPlaylistPicker by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Spotify-Playlist sichern.",
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Link einfügen – Songs werden automatisch von YouTube geladen und als MP3, WAV oder FLAC gespeichert.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text("Playlist-Link") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
            Spacer(Modifier.width(8.dp))
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text("Song suchen") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }

        // Abschnittsüberschrift mit Animation wechseln
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedVisibility(
                visible = mode == 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Text("Neue Playlist", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
            AnimatedVisibility(
                visible = mode == 1,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Text("Song suchen", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }

        // Playlist-Auswahl wie bei Spotify: vorhandene Playlist direkt oeffnen.
        if (state.localPlaylists.isNotEmpty()) {
            OutlinedButton(
                onClick = { showPlaylistPicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.List,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Playlist auswählen (${state.localPlaylists.size})")
            }
        }

        // Song-Suche mit Animation (erscheint/ verschwindet)
        if (mode == 1) {
            SongSearchCard(
                songQuery = state.songQuery,
                results = state.searchResults,
                isSearching = state.isSearching,
                onSongQueryChanged = onSongQueryChanged,
                onSearchSongsClicked = onSearchSongsClicked,
                onDownloadCandidate = onDownloadCandidate
            )
        } else {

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
                    label = { Text("Spotify-Playlist-Link") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    trailingIcon = {
                        if (state.linkInput.isNotEmpty()) {
                            IconButton(onClick = { onLinkChanged("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Eingabe löschen")
                            }
                        }
                    }
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                Text("Format", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                AppleButton(
                    text = if (state.hasStorageFolder) "Speicherort ändern" else "Speicherort wählen",
                    onClick = onPickFolder,
                    style = AppleButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                AppleButton(
                    text = "Herunterladen",
                    onClick = onDownloadClicked,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                )
            }
        }
        }

        state.errorMessage?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Status-/Log-Liste versteckt - erst beim Ausklappen sichtbar
        if (state.statusLines.isNotEmpty()) {
            TextButton(onClick = onToggleStatus, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.showStatusPanel) "Download-Protokoll ausblenden" else "Download-Protokoll anzeigen (${state.statusLines.size})")
            }
        }

        AnimatedVisibility(
            visible = (state.isBusy && state.showStatusPanel) || (state.showStatusPanel && state.statusLines.isNotEmpty()),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            SyncStatusPanel(
                isBusy = state.isBusy,
                progressCurrent = state.progressCurrent,
                progressTotal = state.progressTotal,
                currentSong = state.currentSong,
                statusLines = state.statusLines,
                onCancel = onCancelSync
            )
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("Playlist auswählen") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(state.localPlaylists) { playlist ->
                        ListItem(
                            headlineContent = { Text(playlist.name) },
                            supportingContent = { Text("${playlist.trackCount} Songs") },
                            leadingContent = { CoverThumb(playlist.coverUrl, size = 40.dp) },
                            modifier = Modifier.clickable {
                                showPlaylistPicker = false
                                onOpenPlaylist(playlist.folderName)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text("Schließen") }
            }
        )
    }
}

@Composable
private fun SongSearchCard(
    songQuery: String,
    results: List<MatchScorer.Candidate>,
    isSearching: Boolean,
    onSongQueryChanged: (String) -> Unit,
    onSearchSongsClicked: () -> Unit,
    onDownloadCandidate: (MatchScorer.Candidate) -> Unit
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
                value = songQuery,
                onValueChange = onSongQueryChanged,
                label = { Text("Titel und Interpret") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            AppleButton(
                text = if (isSearching) "Suche …" else "Suchen",
                onClick = onSearchSongsClicked,
                enabled = !isSearching && songQuery.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
            results.forEach { candidate ->
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            formatDuration(candidate.durationSec),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onDownloadCandidate(candidate) }) {
                        Text("Laden")
                    }
                }
            }
        }
    }
}

private fun formatDuration(sec: Int?): String {
    if (sec == null || sec <= 0) return ""
    return "%d:%02d".format(sec / 60, sec % 60)
}

@Composable
private fun SyncStatusPanel(
    isBusy: Boolean,
    progressCurrent: Int,
    progressTotal: Int,
    currentSong: String?,
    statusLines: List<String>,
    onCancel: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Läuft …", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancel) {
                        Text("Abbrechen", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (progressTotal > 0) {
                val fraction by animateFloatAsState(
                    targetValue = (progressCurrent.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f),
                    label = "syncProgress"
                )
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.outlineVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "$progressCurrent / $progressTotal Songs · ${(fraction * 100).roundToInt()} %",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            if (currentSong != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    currentSong,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            if (statusLines.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val logScroll = rememberScrollState()
                LaunchedEffect(statusLines.size) {
                    logScroll.animateScrollTo(logScroll.maxValue)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(logScroll)
                ) {
                    statusLines.forEach { line ->
                        val color = when {
                            line.contains("fehlgeschlagen", ignoreCase = true) ||
                                line.startsWith("Fehler") -> MaterialTheme.colorScheme.error
                            line.contains("fertig", ignoreCase = true) ||
                                line.contains("wiederholt", ignoreCase = true) -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(line, style = MaterialTheme.typography.bodySmall, color = color)
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}
