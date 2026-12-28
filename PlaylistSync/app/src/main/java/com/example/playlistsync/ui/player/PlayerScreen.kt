package com.example.playlistsync.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.theme.CoverThumb
import kotlin.math.roundToInt

/**
 * Vollbild-Player: Cover, Titel/Interpret, Seekbar, Vor/Zurueck,
 * Play/Pause, Dauerschleife (Repeat), Shuffle sowie Zugriff auf die
 * Warteschlange. Das "+" oeffnet "Hinzufügen zu Playlist" mit den vom
 * Nutzer erstellten Playlists als Auswahl fuer den aktuellen Titel.
 * Wischen auf dem Cover nach links oeffnet die Playlist-Bearbeitung.
 */
@Composable
fun PlayerScreen(
    playback: PlaybackState,
    controller: PlaybackController,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenPlaylist: () -> Unit = {},
    playlists: List<Playlist> = emptyList(),
    onAddToPlaylist: (String) -> Unit = {}
) {
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var swipeTotal by remember(playback.track?.filename, playback.queueIndex) {
        mutableFloatStateOf(0f)
    }
    var swipeTriggered by remember(playback.track?.filename, playback.queueIndex) {
        mutableStateOf(false)
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Player schließen",
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    "Jetzt läuft",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showAddToPlaylist = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Hinzufügen zu Playlist")
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Warteschlange öffnen"
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            Box(
                modifier = Modifier.pointerInput(playback.track?.filename, playback.queueIndex) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            swipeTotal = 0f
                            swipeTriggered = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            swipeTotal += dragAmount
                            if (swipeTotal > 160f && !swipeTriggered) {
                                // Cover nach rechts wischen: naechster Titel.
                                swipeTriggered = true
                                controller.next()
                            } else if (swipeTotal < -160f && !swipeTriggered) {
                                // Cover nach links wischen: Playlist-Bearbeitung oeffnen.
                                swipeTriggered = true
                                onOpenPlaylist()
                            }
                        }
                    )
                }
            ) {
                CoverThumb(playback.track?.coverUrl, size = 280.dp)
            }
            Spacer(Modifier.height(24.dp))

            Text(
                playback.track?.title ?: "",
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                playback.track?.artist ?: "",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { showSpeedDialog = true }) {
                    Text("Tempo ${formatSpeed(playback.playbackSpeed)}×")
                }
                TextButton(onClick = { showSleepDialog = true }) {
                    val remaining = playback.sleepTimerRemainingMs
                    Text(
                        if (remaining > 0) "Timer ${formatMs(remaining)}"
                        else "Sleep-Timer",
                        color = if (remaining > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            val duration = playback.durationMs.coerceAtLeast(0)
            val fraction =
                if (duration > 0) (playback.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
            var drag by remember { mutableStateOf<Float?>(null) }
            Slider(
                value = drag ?: fraction,
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    drag?.let { controller.seekTo((it * duration).toLong()) }
                    drag = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primaryContainer,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shownPosition = drag?.let { (it * duration).toLong() } ?: playback.positionMs
                Text(formatMs(shownPosition), style = MaterialTheme.typography.bodySmall)
                Text(formatMs(duration), style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = controller::toggleShuffle) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Zufallswiedergabe",
                        tint = if (playback.shuffle) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = controller::previous) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Vorheriger Song",
                        modifier = Modifier.size(36.dp)
                    )
                }
                FilledIconButton(
                    onClick = controller::togglePlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Abspielen",
                        modifier = Modifier.size(32.dp)
                    )
                }
                IconButton(onClick = controller::next) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Nächster Song",
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = controller::toggleRepeat) {
                    Icon(
                        if (playback.repeatMode == PlaybackState.Repeat.ONE) Icons.Filled.RepeatOne
                        else Icons.Filled.Repeat,
                        contentDescription = when (playback.repeatMode) {
                            PlaybackState.Repeat.OFF -> "Wiederholung aus"
                            PlaybackState.Repeat.ALL -> "Playlist wiederholen"
                            else -> "Song in Dauerschleife"
                        },
                        tint = if (playback.repeatMode != PlaybackState.Repeat.OFF) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

        }
    }

    if (showSpeedDialog) {
        var speed by remember(playback.playbackSpeed) {
            mutableFloatStateOf(playback.playbackSpeed.coerceIn(0.5f, 2f))
        }
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Wiedergabegeschwindigkeit") },
            text = {
                Column {
                    Text(
                        "${formatSpeed(speed)}×",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = speed,
                        onValueChange = { speed = it },
                        valueRange = 0.5f..2f,
                        steps = 5
                    )
                    Text(
                        "0,5× bis 2× (Schritte zu 0,25×)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.setPlaybackSpeed(speed)
                        showSpeedDialog = false
                    }
                ) { Text("Übernehmen") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            controller.setPlaybackSpeed(1f)
                            showSpeedDialog = false
                        }
                    ) { Text("Normal (1×)") }
                    TextButton(onClick = { showSpeedDialog = false }) { Text("Abbrechen") }
                }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep-Timer") },
            text = {
                Column {
                    Text(
                        "Die Wiedergabe pausiert automatisch nach Ablauf.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    listOf(15, 30, 45, 60, 90).forEach { minutes ->
                        TextButton(
                            onClick = {
                                controller.setSleepTimer(minutes)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$minutes Minuten")
                        }
                    }
                    if (playback.sleepTimerRemainingMs > 0) {
                        TextButton(
                            onClick = {
                                controller.cancelSleepTimer()
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Timer ausschalten", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Abbrechen") }
            }
        )
    }

    if (showAddToPlaylist) {
        AlertDialog(
            onDismissRequest = { showAddToPlaylist = false },
            title = { Text("Hinzufügen zu Playlist") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    val trackLabel = listOfNotNull(
                        playback.track?.title?.takeIf { it.isNotBlank() },
                        playback.track?.artist?.takeIf { it.isNotBlank() }
                    ).joinToString(" – ")
                    if (trackLabel.isNotBlank()) {
                        Text(
                            trackLabel,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (playlists.isEmpty()) {
                        Text(
                            "Noch keine Playlists erstellt. Erstelle zuerst eine Playlist unter „Playlists“.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        playlists.forEach { playlist ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showAddToPlaylist = false
                                        onAddToPlaylist(playlist.id)
                                    }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(
                                    playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${playlist.tracks.size} Titel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddToPlaylist = false }) { Text("Abbrechen") }
            }
        )
    }
}

private fun formatMs(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

private fun formatSpeed(speed: Float): String {
    val hundredths = (speed * 100).roundToInt()
    val whole = hundredths / 100
    val frac = hundredths % 100
    return when {
        frac == 0 -> "$whole.0"
        frac % 10 == 0 -> "$whole.${frac / 10}"
        else -> "$whole.${"%02d".format(frac)}"
    }
}
