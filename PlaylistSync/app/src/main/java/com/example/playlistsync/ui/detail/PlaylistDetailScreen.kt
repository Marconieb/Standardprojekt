package com.example.playlistsync.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleButtonStyle
import com.example.playlistsync.ui.theme.CoverThumb
import com.example.playlistsync.ui.theme.ReorderHandle

private val ROW_HEIGHT = 68.dp

/**
 * Detailansicht einer Playlist: umbenennen, loeschen, Abspielen, Songs per
 * Drag & Drop sortieren, entfernen und lokale Songs (inkl. Downloads)
 * hinzufuegen. Importierte Playlists lassen sich manuell mit ihrer Quelle
 * abgleichen.
 */
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    localTracks: List<LibraryTrack>,
    isBusy: Boolean,
    progressCurrent: Int,
    progressTotal: Int,
    currentSong: String?,
    statusLines: List<String>,
    errorMessage: String? = null,
    playingFilename: String?,
    isPlaying: Boolean,
    isAllSongs: Boolean = false,
    onBack: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onAddLocalTrack: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onSyncPlaylist: () -> Unit
) {
    var showRename by remember(playlist.id) { mutableStateOf(false) }
    var showDelete by remember(playlist.id) { mutableStateOf(false) }
    var showAdd by remember(playlist.id) { mutableStateOf(false) }
    var showProtocol by remember(playlist.id) { mutableStateOf(false) }
    var pendingDeleteIndex by remember(playlist.id) { mutableStateOf(-1) }
    val localFilenames = remember(localTracks) { localTracks.map { it.filename }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                }
                Spacer(Modifier.weight(1f))
                if (!isAllSongs) {
                    IconButton(onClick = { showRename = true }, enabled = !isBusy) {
                        Icon(Icons.Filled.Edit, contentDescription = "Playlist umbenennen")
                    }
                    IconButton(onClick = { showDelete = true }, enabled = !isBusy) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Playlist löschen",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CoverThumb(playlist.displayCoverUrl, size = 96.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (playlist.tracks.isNotEmpty()) {
                        FilledIconButton(
                            onClick = { onPlayTrack(0) },
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Alle abspielen",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    if (!isAllSongs) {
                        AppleButton(
                            text = "Songs hinzufügen",
                            onClick = { showAdd = true },
                            style = AppleButtonStyle.Secondary,
                            leadingIcon = {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        )
                    }
                }
                if (playlist.isImported) {
                    Spacer(Modifier.height(8.dp))
                    AppleButton(
                        text = if (isBusy) "Gleiche ab …" else "Mit Quelle abgleichen",
                        onClick = onSyncPlaylist,
                        enabled = !isBusy,
                        style = AppleButtonStyle.Secondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        errorMessage?.let { message ->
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

        if (isBusy) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Playlist wird abgeglichen …", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        if (progressTotal > 0) {
                            val fraction by animateFloatAsState(
                                targetValue = (progressCurrent.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f),
                                label = "detailProgress"
                            )
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                                trackColor = MaterialTheme.colorScheme.outlineVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        currentSong?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (playlist.tracks.isEmpty()) {
            item {
                Text(
                    "Noch keine Songs",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
        } else {
            itemsIndexed(
                items = playlist.tracks,
                key = { index, track -> "${index}_${track.id}_${track.filename}" }
            ) { index, track ->
                val isCurrent = playingFilename != null &&
                    (track.filename == playingFilename || track.id == playingFilename)
                DetailTrackRow(
                    track = track,
                    index = index,
                    itemCount = playlist.tracks.size,
                    isPlaying = isCurrent && isPlaying,
                    isCurrent = isCurrent,
                    fileMissing = track.filename !in localFilenames,
                    removeContentDescription = if (isAllSongs) "Song endgültig löschen" else "Song entfernen",
                    onPlay = { onPlayTrack(index) },
                    onRemove = {
                        if (isAllSongs) pendingDeleteIndex = index else onRemoveTrack(index)
                    },
                    onMove = onMoveTrack
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (statusLines.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProtocol = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Protokoll", style = MaterialTheme.typography.titleSmall)
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Protokoll anzeigen"
                    )
                }
            }
        }

        item { Box(Modifier.height(24.dp)) }
    }

    if (showProtocol) {
        AlertDialog(
            onDismissRequest = { showProtocol = false },
            title = { Text("Protokoll") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    statusLines.takeLast(50).forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProtocol = false }) { Text("Schließen") }
            }
        )
    }

    if (showRename) {
        RenameDialog(
            initialName = playlist.name,
            onDismiss = { showRename = false },
            onConfirm = { name ->
                showRename = false
                onRename(name)
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Playlist löschen?") },
            text = {
                Text(
                    "„${playlist.name}“ wird aus der App entfernt. Die Audiodateien im " +
                        "Musikordner bleiben erhalten."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onDelete()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showAdd) {
        AddTracksDialog(
            localTracks = localTracks,
            onDismiss = { showAdd = false },
            onAdd = onAddLocalTrack
        )
    }

    if (pendingDeleteIndex >= 0) {
        val track = playlist.tracks.getOrNull(pendingDeleteIndex)
        AlertDialog(
            onDismissRequest = { pendingDeleteIndex = -1 },
            title = { Text("Endgültig löschen?") },
            text = {
                Text(
                    "„${track?.title ?: ""}“ wird aus dem Musikordner gelöscht " +
                        "und aus allen Playlists entfernt."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val index = pendingDeleteIndex
                        pendingDeleteIndex = -1
                        onRemoveTrack(index)
                    }
                ) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteIndex = -1 }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun DetailTrackRow(
    track: Track,
    index: Int,
    itemCount: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    fileMissing: Boolean,
    removeContentDescription: String = "Song entfernen",
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onMove: (Int, Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .clickable(onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReorderHandle(
            indexProvider = { index },
            itemCountProvider = { itemCount },
            rowHeight = ROW_HEIGHT,
            onMove = onMove,
            contentDescription = "Song verschieben"
        )
        CoverThumb(track.coverUrl, size = 44.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title.ifBlank { "Unbekannter Titel" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(track.artist.ifBlank { "Unbekannter Interpret" })
                if (isCurrent) append(if (isPlaying) " · Läuft gerade" else " · Pausiert")
                if (fileMissing) append(" · Datei fehlt")
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (fileMissing) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPlay) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Song abspielen",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, contentDescription = removeContentDescription)
        }
    }
}

@Composable
private fun RenameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playlist umbenennen") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed)
                },
                enabled = text.isNotBlank()
            ) { Text("Speichern") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
private fun AddTracksDialog(
    localTracks: List<LibraryTrack>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    var added by remember { mutableIntStateOf(0) }
    val visible = remember(localTracks, filter) {
        val q = filter.trim()
        if (q.isEmpty()) localTracks
        else localTracks.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Songs hinzufügen", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (added > 0) "$added hinzugefügt" else "${localTracks.size} lokale Songs gefunden",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Fertig") }
                }
                Spacer(Modifier.height(8.dp))
                if (localTracks.isNotEmpty()) {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        label = { Text("Songs filtern") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                }
                when {
                    localTracks.isEmpty() -> {
                        Text(
                            "Keine Audiodateien im Musikordner gefunden. Kopiere Songs in den " +
                                "Musikordner oder scanne ihn in den Einstellungen neu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    visible.isEmpty() -> {
                        Text(
                            "Keine Songs passen zu \"${filter.trim()}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                            items(visible, key = { it.filename }) { track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            added++
                                            onAdd(track.filename)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CoverThumb(track.coverUrl, size = 40.dp)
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
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = "Song hinzufügen",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
