package com.example.playlistsync.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.LocalPlaylistSummary
import com.example.playlistsync.ui.detail.PlaylistDetailScreen
import kotlin.math.roundToInt
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleButtonStyle
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.formatTimestamp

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
        onDeletePlaylist = viewModel::deletePlaylist,
        onFilterChanged = viewModel::onFilterChanged,
        onCancelSync = viewModel::cancelSync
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
    onDeletePlaylist: (String) -> Unit,
    onFilterChanged: (String) -> Unit,
    onCancelSync: () -> Unit
) {
    var deleteCandidate by remember { mutableStateOf<LocalPlaylistSummary?>(null) }
    val listState = rememberLazyListState()

    // Scroll-Effekt: Der Hero-Titel schrumpft und blendet beim Scrollen aus
    // (wie Apples grosse Seitentitel, die zu einer Toolbar kollabieren).
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = 1f - collapse * 0.85f
                        translationY = -collapse * 28.dp.toPx()
                        val s = 1f - collapse * 0.05f
                        scaleX = s
                        scaleY = s
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Playlist Sync",
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Deine Spotify-Playlist als MP3, WAV oder FLAC – automatisch von YouTube gesichert.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // --- Sektion: Neue Playlist -------------------------------------
        item {
            AppleSectionHeader(
                "Neue Playlist",
                "Spotify-Link einfügen, Format und Speicherort wählen"
            )
        }

        item {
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
                    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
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
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }
        }

        item {
            state.errorMessage?.let { message ->
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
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
                    statusLines = state.statusLines,
                    onCancel = onCancelSync
                )
            }
        }

        // --- Sektion: Heruntergeladene Playlists ------------------------
        item { AppleSectionHeader("Heruntergeladene Playlists") }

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

        val visiblePlaylists = state.localPlaylists.filter {
            state.playlistFilter.isBlank() || it.name.contains(state.playlistFilter, ignoreCase = true)
        }

        if (state.localPlaylists.isEmpty()) {
            item { EmptyPlaylists() }
        } else if (visiblePlaylists.isEmpty()) {
            item {
                Text(
                    "Keine Playlist passt zu \"${state.playlistFilter}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            items(visiblePlaylists) { playlist: LocalPlaylistSummary ->
                PlaylistCard(
                    playlist = playlist,
                    isBusy = state.isBusy,
                    onOpen = { onOpenPlaylist(playlist.folderName) },
                    onUpdate = { onUpdateClicked(playlist.spotifyPlaylistId) },
                    onDelete = { deleteCandidate = playlist },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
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
private fun EmptyPlaylists() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.AutoMirrored.Filled.List,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Noch keine Playlist gesichert.\nFüge oben einen Spotify-Link ein, um zu starten.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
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
private fun PlaylistCard(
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
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (playlist.lastSynced.isNotBlank())
                        "${playlist.trackCount} Songs · zuletzt ${formatTimestamp(playlist.lastSynced)}"
                    else "${playlist.trackCount} Songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
