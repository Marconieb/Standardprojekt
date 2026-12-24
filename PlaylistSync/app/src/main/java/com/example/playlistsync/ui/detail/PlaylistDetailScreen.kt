package com.example.playlistsync.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.ui.home.PlaylistDetailState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb
import com.example.playlistsync.ui.theme.formatTimestamp

/**
 * Screen 3: Detail einer heruntergeladenen Playlist.
 * Status je Song: ok (lokal vorhanden), fehlend (in Spotify, nicht lokal),
 * veraltet (lokal, aber nicht mehr in Spotify - wird beim nächsten Update gelöscht).
 */
@Composable
fun PlaylistDetailScreen(
    detail: PlaylistDetailState,
    isBusy: Boolean,
    selectedFormat: AudioFormat,
    progressCurrent: Int,
    progressTotal: Int,
    currentSong: String?,
    statusLines: List<String>,
    errorMessage: String? = null,
    playingTrackId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRetryTrack: (String) -> Unit,
    onSyncMissing: () -> Unit,
    onPlayTrack: (Int) -> Unit,
    onDeletePlaylist: () -> Unit = {}
) {
    val localIds = detail.tracks.map { it.spotifyTrackId }.toSet()
    val remote = detail.remoteIds
    val missing = if (remote != null) remote.filter { it !in localIds } else emptyList()
    val stale = if (remote != null) detail.tracks.filter { it.spotifyTrackId !in remote } else emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                }
                Spacer(Modifier.weight(1f))
                // Muelleimer erst hier in der Playlist-Detailansicht
                IconButton(onClick = onDeletePlaylist, enabled = !isBusy) {
                    Icon(Icons.Filled.Delete, contentDescription = "Playlist löschen", tint = MaterialTheme.colorScheme.error)
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CoverThumb(detail.coverUrl, size = 96.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    detail.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${selectedFormat.label} · Zuletzt aktualisiert: ${formatTimestamp(detail.lastSynced)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (detail.tracks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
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

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (detail.isLoadingRemote) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Vergleiche mit Spotify …", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (detail.remoteError != null) {
                        Text(
                            "Spotify-Vergleich nicht möglich: ${detail.remoteError}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    } else if (remote != null) {
                        Text(
                            "${detail.tracks.size} lokal · ${missing.size} fehlen · ${stale.size} veraltet",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }

                    if (isBusy) {
                        Spacer(Modifier.height(12.dp))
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
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (missing.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        AppleButton(
                            text = "${missing.size} fehlende Songs nachladen",
                            onClick = onSyncMissing,
                            enabled = !isBusy
                        )
                    }
                }
            }
        }

        if (missing.isNotEmpty()) {
            item { AppleSectionHeader("Fehlende Songs") }
            items(missing) { trackId ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        trackId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = { onRetryTrack(trackId) }, enabled = !isBusy) {
                        Text("Laden")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (stale.isNotEmpty()) {
            item {
                Text(
                    "${stale.size} Songs sind nicht mehr in Spotify und werden beim nächsten Update gelöscht.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item { AppleSectionHeader("Lokale Songs (${detail.tracks.size})") }

        itemsIndexed(
            items = detail.tracks,
            // Playlists koennen doppelte Track-IDs enthalten; Index haelt Keys eindeutig.
            key = { index, track -> "${index}_${track.spotifyTrackId}" }
        ) { index, track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverThumb(track.coverUrl)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.bodyLarge,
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
                TextButton(onClick = { onPlayTrack(index) }) {
                    Text(
                        when (track.spotifyTrackId) {
                            playingTrackId -> if (isPlaying) "Pause" else "Play"
                            else -> "Play"
                        }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (statusLines.isNotEmpty()) {
            item { AppleSectionHeader("Protokoll") }
            items(statusLines.takeLast(30)) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Box(Modifier.height(24.dp)) }
    }
}
