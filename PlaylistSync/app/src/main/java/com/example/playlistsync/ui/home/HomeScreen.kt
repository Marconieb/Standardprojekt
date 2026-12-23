package com.example.playlistsync.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.LocalPlaylistSummary
import com.example.playlistsync.ui.detail.PlaylistDetailScreen

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.uiState.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) viewModel.onStorageFolderPicked(uri)
    }

    val detail = state.detailPlaylist
    if (detail != null) {
        BackHandler { viewModel.closeDetail() }
        PlaylistDetailScreen(
            detail = detail,
            isBusy = state.isBusy,
            selectedFormat = state.selectedFormat,
            progressCurrent = state.progressCurrent,
            progressTotal = state.progressTotal,
            currentSong = state.currentSong,
            statusLines = state.statusLines,
            onBack = viewModel::closeDetail,
            onRetryTrack = viewModel::onRetryTrack,
            onSyncMissing = { viewModel.onUpdateClicked(detail.spotifyPlaylistId) }
        )
        return
    }

    HomeContent(
        state = state,
        onPickFolder = { folderPicker.launch(null) },
        onLinkChanged = viewModel::onLinkChanged,
        onFormatSelected = viewModel::onFormatSelected,
        onDownloadClicked = viewModel::onDownloadClicked,
        onUpdateClicked = viewModel::onUpdateClicked,
        onOpenPlaylist = viewModel::openPlaylist,
        onDeletePlaylist = viewModel::deletePlaylist
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onPickFolder: () -> Unit,
    onLinkChanged: (String) -> Unit,
    onFormatSelected: (AudioFormat) -> Unit,
    onDownloadClicked: () -> Unit,
    onUpdateClicked: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    var deleteCandidate by remember { mutableStateOf<LocalPlaylistSummary?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Playlist Sync", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Spotify-Playlist als MP3, WAV oder FLAC sichern",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // --- Sektion: Neue Playlist -------------------------------------
        SectionHeader("Neue Playlist")
        OutlinedTextField(
            value = state.linkInput,
            onValueChange = onLinkChanged,
            label = { Text("Spotify-Playlist-Link") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )

        Column {
            Text("Format", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioFormat.entries.forEach { format ->
                    FilterChip(
                        selected = state.selectedFormat == format,
                        onClick = { onFormatSelected(format) },
                        label = { Text(format.label) }
                    )
                }
            }
        }

        OutlinedButton(onClick = onPickFolder, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.hasStorageFolder) "Speicherort ändern" else "Speicherort wählen")
        }

        Button(
            onClick = onDownloadClicked,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Herunterladen")
        }

        state.errorMessage?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        AnimatedVisibility(
            visible = state.isBusy || state.statusLines.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            SyncStatusPanel(
                isBusy = state.isBusy,
                progressCurrent = state.progressCurrent,
                progressTotal = state.progressTotal,
                currentSong = state.currentSong,
                statusLines = state.statusLines
            )
        }

        // --- Sektion: Heruntergeladene Playlists ------------------------
        SectionHeader("Heruntergeladene Playlists")
        if (state.localPlaylists.isEmpty()) {
            EmptyPlaylists()
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.localPlaylists) { playlist: LocalPlaylistSummary ->
                    PlaylistRow(
                        playlist = playlist,
                        isBusy = state.isBusy,
                        onOpen = { onOpenPlaylist(playlist.folderName) },
                        onUpdate = { onUpdateClicked(playlist.spotifyPlaylistId) },
                        onDelete = { deleteCandidate = playlist },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Playlist löschen?") },
            text = {
                Text(
                    "\"${candidate.name}\" wird mit ${candidate.trackCount} heruntergeladenen Songs " +
                        "endgültig vom Speicherort gelöscht."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(candidate.folderName)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EmptyPlaylists() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Filled.List,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Noch keine Playlist gesichert. Füge oben einen Spotify-Link ein, um zu starten.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SyncStatusPanel(
    isBusy: Boolean,
    progressCurrent: Int,
    progressTotal: Int,
    currentSong: String?,
    statusLines: List<String>
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (isBusy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Läuft …", style = MaterialTheme.typography.titleSmall)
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
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text("$progressCurrent / $progressTotal Songs", style = MaterialTheme.typography.bodySmall)
            }
            if (currentSong != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    currentSong,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (statusLines.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val logScroll = rememberScrollState()
                // Neue Log-Zeilen sollen sichtbar werden, ohne manuelles Scrollen.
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

@Composable
private fun PlaylistRow(
    playlist: LocalPlaylistSummary,
    isBusy: Boolean,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpen) { Text("Öffnen") }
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
}
