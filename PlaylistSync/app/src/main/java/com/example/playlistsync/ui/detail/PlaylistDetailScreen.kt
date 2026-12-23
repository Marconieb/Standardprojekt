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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.storage.StorageManager
import com.example.playlistsync.ui.home.PlaylistDetailState
import com.example.playlistsync.ui.theme.AppleButton
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.CoverThumb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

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
    onBack: () -> Unit,
    onRetryTrack: (String) -> Unit,
    onSyncMissing: () -> Unit
) {
    val localIds = detail.tracks.map { it.spotifyTrackId }.toSet()
    val remote = detail.remoteIds
    val missing = if (remote != null) remote.filter { it !in localIds } else emptyList()
    val stale = if (remote != null) detail.tracks.filter { it.spotifyTrackId !in remote } else emptyList()

    // In-App-Wiedergabe (Media3). Ein Player pro Detail-Ansicht, beim Verlassen freigegeben.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ExoPlayer.Builder(context).build() }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var resolvingTrackId by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    fun togglePlay(track: IndexedTrack) {
        if (playingTrackId == track.spotifyTrackId) {
            player.stop()
            playingTrackId = null
            return
        }
        resolvingTrackId = track.spotifyTrackId
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                StorageManager.getRootDocumentFile(context)
                    ?.findFile(detail.folderName)
                    ?.findFile(track.filename)
                    ?.uri
            }
            resolvingTrackId = null
            if (uri != null) {
                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                player.play()
                playingTrackId = track.spotifyTrackId
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                }
                Text(
                    detail.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                // Symmetrie: gleiche Breite wie der Back-Button.
                Spacer(Modifier.width(48.dp))
            }
            Text(
                "${selectedFormat.label} · Zuletzt aktualisiert: ${formatTimestamp(detail.lastSynced)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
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

        items(detail.tracks, key = { it.spotifyTrackId }) { track ->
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
                TextButton(onClick = { togglePlay(track) }) {
                    Text(
                        when (track.spotifyTrackId) {
                            playingTrackId -> "Stopp"
                            resolvingTrackId -> "…"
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

/** ISO-UTC-Zeitstempel ("2026-12-23T17:06:56Z") menschenlesbar als Lokalzeit. */
private fun formatTimestamp(iso: String): String {
    if (iso.isBlank()) return "unbekannt"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso) ?: return iso
        SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(date) + " Uhr"
    } catch (e: Exception) {
        iso
    }
}
