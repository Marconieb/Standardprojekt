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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.model.DownloadState
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.TrackMetadata
import com.example.playlistsync.ui.home.HomeUiState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Suche nach einzelnen Songs (Download in den Musikordner) sowie Import
 * oeffentlicher Playlists per eingefuegtem Spotify-/Deezer-Link.
 * Keine Playlist-/Band-Suche, keine Online-Wiedergabe, keine Vorschlaege.
 */
@Composable
fun SearchScreen(
    state: HomeUiState,
    onQueryChanged: (String) -> Unit,
    onSearchClicked: () -> Unit,
    onHistoryClicked: (String) -> Unit,
    onDownloadCandidate: (MatchScorer.Candidate, String?, String?) -> Unit,
    onCancelSync: () -> Unit,
    onDismissError: () -> Unit,
    onPlayLocalTrack: (String) -> Unit = {},
    onAddLocalTrackToPlaylist: (String, String?, String?) -> Unit = { _, _, _ -> },
    onToggleSearchSelection: (String) -> Unit = {},
    onClearSearchSelection: () -> Unit = {},
    onDownloadSelected: (String?, String?) -> Unit = { _, _ -> },
    onRetryFailedDownloads: () -> Unit = {},
    onRemoveDownloadItem: (String) -> Unit = {},
    onClearDownloadQueue: () -> Unit = {},
    onResumeDownloadQueue: () -> Unit = {}
) {
    val playlistLink = PlaylistLinkParser.parse(state.songQuery)
    var pendingCandidate by remember { mutableStateOf<MatchScorer.Candidate?>(null) }
    var pendingMulti by remember { mutableStateOf(false) }
    var pendingLocal by remember { mutableStateOf<LibraryTrack?>(null) }
    val offlineTracks = remember(state.localTracks, state.songQuery) {
        val query = state.songQuery.trim().lowercase()
        if (query.isEmpty()) state.localTracks
        else state.localTracks.filter {
            it.title.lowercase().contains(query) ||
                it.artist.lowercase().contains(query) ||
                it.filename.lowercase().contains(query)
        }
    }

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
                label = { Text("Song oder Playlist-Link") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.songQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChanged("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Eingabe leeren")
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
                    state.isOffline -> "Suchen"
                    playlistLink != null -> "Playlist laden & öffnen"
                    else -> "Suchen"
                },
                onClick = onSearchClicked,
                enabled = !state.isBusy && !state.isSearching && state.songQuery.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Laufender Playlist-Import oder Song-Download
        if (state.isBusy) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Download läuft",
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
                        if (state.progressTotal > 1) {
                            LinearProgressIndicator(
                                progress = {
                                    (state.progressCurrent.toFloat() / state.progressTotal.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (state.progressTotal == 1) {
                            LinearProgressIndicator(
                                progress = { state.currentItemProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // Persistente Download-Warteschlange (ueberlebt App-Neustart)
        if (state.downloadQueue.isNotEmpty()) {
            val failedCount = state.downloadQueue.count { it.state == DownloadState.FAILED }
            val queuedCount = state.downloadQueue.count { it.state == DownloadState.QUEUED }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppleSectionHeader(
                        "Download-Warteschlange",
                        "${state.downloadQueue.size} Auftrag/Aufträge"
                    )
                    if (failedCount > 0) {
                        TextButton(
                            onClick = onRetryFailedDownloads,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Fehlgeschlagene erneut versuchen ($failedCount)")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (queuedCount > 0 && !state.isBusy) {
                            TextButton(onClick = onResumeDownloadQueue) {
                                Text("Fortsetzen")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onClearDownloadQueue) {
                            Text("Leeren")
                        }
                    }
                }
            }
            items(state.downloadQueue, key = { "dq_${it.id}" }) { item ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.state == DownloadState.FAILED)
                            MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val status = when (item.state) {
                                    DownloadState.QUEUED -> "Wartet · ${item.format.label}"
                                    DownloadState.RUNNING ->
                                        "Lädt · ${(item.progress * 100).toInt()} %"
                                    DownloadState.FAILED -> "Fehlgeschlagen: ${item.error ?: "Unbekannter Fehler"}"
                                }
                                Text(
                                    status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.state == DownloadState.FAILED)
                                        MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onRemoveDownloadItem(item.id) },
                                enabled = item.state != DownloadState.RUNNING
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Download entfernen")
                            }
                        }
                        if (item.state == DownloadState.RUNNING) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { item.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        state.errorMessage?.let { message ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Hinweis schließen",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        state.searchMessage?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                )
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

        if (state.isOffline) {
            item {
                AppleSectionHeader(
                    "Heruntergeladen",
                    if (offlineTracks.isEmpty()) null else "${offlineTracks.size} Songs"
                )
            }
            if (offlineTracks.isEmpty()) {
                item {
                    Text(
                        if (state.songQuery.isBlank()) "Noch keine Songs heruntergeladen"
                        else "Keine Songs gefunden",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                }
            }
            items(offlineTracks, key = { "local_${it.filename}" }) { track ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onPlayLocalTrack(track.filename) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverThumb(url = track.coverUrl, size = 48.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                track.title.ifBlank { "Unbekannter Titel" },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                if (track.artist.isNotBlank()) add(track.artist)
                                if (track.durationMs > 0) {
                                    val sec = track.durationMs / 1000
                                    add("${sec / 60}:${"%02d".format(sec % 60)}")
                                }
                            }.joinToString(" · ").ifBlank { "Song" }
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { pendingLocal = track }) {
                            Icon(Icons.Filled.Add, contentDescription = "Zur Playlist hinzufügen")
                        }
                    }
                }
            }
        }

        if (!state.isOffline && !state.isBusy && state.searchResults.isEmpty() &&
            state.searchHistory.isNotEmpty() && !state.isSearching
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
                    Text(
                        entry,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!state.isOffline && state.searchResults.isNotEmpty()) {
            val selectedCount = state.searchResults.count { it.videoId in state.selectedSearchIds }
            item {
                AppleSectionHeader(
                    "Songs",
                    if (selectedCount > 0) "$selectedCount ausgewählt von ${state.searchResults.size}"
                    else "${state.searchResults.size} Treffer – zum Speichern herunterladen"
                )
            }
            if (selectedCount > 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppleButton(
                            text = "Ausgewählte herunterladen ($selectedCount)",
                            onClick = { pendingMulti = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearSearchSelection) {
                            Text("Auswahl aufheben")
                        }
                    }
                }
            }
            items(state.searchResults, key = { "yt_${it.videoId}" }) { candidate ->
                val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
                val selected = candidate.videoId in state.selectedSearchIds
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        onToggleSearchSelection(candidate.videoId)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onToggleSearchSelection(candidate.videoId) }
                        )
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
                            }.joinToString(" · ").ifBlank { "Song" }
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { pendingCandidate = candidate },
                            enabled = !state.isBusy
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = "Song herunterladen")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (pendingMulti) {
        MultiDownloadTargetDialog(
            count = state.searchResults.count { it.videoId in state.selectedSearchIds },
            playlists = state.playlists,
            onDismiss = { pendingMulti = false },
            onConfirm = { targetPlaylistId, newPlaylistName ->
                pendingMulti = false
                onDownloadSelected(targetPlaylistId, newPlaylistName)
            }
        )
    }

    pendingCandidate?.let { candidate ->
        DownloadTargetDialog(
            candidate = candidate,
            playlists = state.playlists,
            onDismiss = { pendingCandidate = null },
            onConfirm = { targetPlaylistId, newPlaylistName ->
                pendingCandidate = null
                onDownloadCandidate(candidate, targetPlaylistId, newPlaylistName)
            }
        )
    }

    pendingLocal?.let { track ->
        LocalTrackTargetDialog(
            track = track,
            playlists = state.playlists,
            onDismiss = { pendingLocal = null },
            onConfirm = { targetPlaylistId, newPlaylistName ->
                pendingLocal = null
                onAddLocalTrackToPlaylist(track.filename, targetPlaylistId, newPlaylistName)
            }
        )
    }
}

/** Zielauswahl fuer mehrere ausgewaehlte Suchergebnisse. */
@Composable
private fun MultiDownloadTargetDialog(
    count: Int,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onConfirm: (targetPlaylistId: String?, newPlaylistName: String?) -> Unit
) {
    var selected by remember { mutableStateOf("none") }
    var newName by remember { mutableStateOf("") }
    val confirmEnabled = selected != "new" || newName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "1 Song herunterladen" else "$count Songs herunterladen") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(
                    "Wohin sollen die ausgewählten Songs?",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(8.dp))
                TargetOption(
                    label = "Keine Playlist (nur Musikordner)",
                    selected = selected == "none",
                    onSelect = { selected = "none" }
                )
                playlists.forEach { playlist ->
                    TargetOption(
                        label = "Playlist: ${playlist.name}",
                        selected = selected == playlist.id,
                        onSelect = { selected = playlist.id }
                    )
                }
                TargetOption(
                    label = "Neue Playlist",
                    selected = selected == "new",
                    onSelect = { selected = "new" }
                )
                if (selected == "new") {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name der neuen Playlist") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (selected) {
                        "none" -> onConfirm(null, null)
                        "new" -> onConfirm(null, newName.trim())
                        else -> onConfirm(selected, null)
                    }
                },
                enabled = confirmEnabled
            ) { Text("Herunterladen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/** Zielauswahl fuer einen bereits heruntergeladenen Song (Offline-Suche). */
@Composable
private fun LocalTrackTargetDialog(
    track: LibraryTrack,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onConfirm: (targetPlaylistId: String?, newPlaylistName: String?) -> Unit
) {
    var selected by remember(track.filename) { mutableStateOf("none") }
    var newName by remember(track.filename) { mutableStateOf("") }
    val confirmEnabled = selected != "new" || newName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zur Playlist") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(
                    listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" – "),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                TargetOption(
                    label = "Keine Playlist",
                    selected = selected == "none",
                    onSelect = { selected = "none" }
                )
                playlists.forEach { playlist ->
                    TargetOption(
                        label = "Playlist: ${playlist.name}",
                        selected = selected == playlist.id,
                        onSelect = { selected = playlist.id }
                    )
                }
                TargetOption(
                    label = "Neue Playlist",
                    selected = selected == "new",
                    onSelect = { selected = "new" }
                )
                if (selected == "new") {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name der neuen Playlist") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (selected) {
                        "none" -> onConfirm(null, null)
                        "new" -> onConfirm(null, newName.trim())
                        else -> onConfirm(selected, null)
                    }
                },
                enabled = confirmEnabled
            ) { Text("Hinzufügen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

/**
 * Zielauswahl fuer einen einzelnen Song: bestehende Playlist, neue Playlist
 * oder keine Playlist (nur im Musikordner speichern).
 */
@Composable
private fun DownloadTargetDialog(
    candidate: MatchScorer.Candidate,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onConfirm: (targetPlaylistId: String?, newPlaylistName: String?) -> Unit
) {
    var selected by remember(candidate.videoId) { mutableStateOf("none") }
    var newName by remember(candidate.videoId) { mutableStateOf("") }
    val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
    val confirmEnabled = selected != "new" || newName.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download-Ziel") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(
                    listOf(parsed.title.ifBlank { candidate.title }, parsed.artist)
                        .filter { it.isNotBlank() }
                        .joinToString(" – "),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                TargetOption(
                    label = "Keine Playlist (nur Musikordner)",
                    selected = selected == "none",
                    onSelect = { selected = "none" }
                )
                playlists.forEach { playlist ->
                    TargetOption(
                        label = "Playlist: ${playlist.name}",
                        selected = selected == playlist.id,
                        onSelect = { selected = playlist.id }
                    )
                }
                TargetOption(
                    label = "Neue Playlist",
                    selected = selected == "new",
                    onSelect = { selected = "new" }
                )
                if (selected == "new") {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name der neuen Playlist") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (selected) {
                        "none" -> onConfirm(null, null)
                        "new" -> onConfirm(null, newName.trim())
                        else -> onConfirm(selected, null)
                    }
                },
                enabled = confirmEnabled
            ) { Text("Herunterladen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
private fun TargetOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
