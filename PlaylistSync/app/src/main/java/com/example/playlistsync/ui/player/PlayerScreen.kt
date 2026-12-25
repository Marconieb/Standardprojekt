package com.example.playlistsync.ui.player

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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.theme.CoverThumb

/**
 * Vollbild-Player: Cover, Titel/Interpret, Seekbar, Vor/Zurueck,
 * Play/Pause, Dauerschleife (Repeat), Shuffle sowie Zugriff auf die
 * Warteschlange und das Hinzufuegen lokaler Titel.
 */
@Composable
fun PlayerScreen(
    playback: PlaybackState,
    controller: PlaybackController,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onAddTrack: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                IconButton(onClick = onAddTrack) {
                    Icon(Icons.Filled.Add, contentDescription = "Titel zur Warteschlange hinzufügen")
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Warteschlange öffnen"
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            CoverThumb(playback.track?.coverUrl, size = 280.dp)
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

            Spacer(Modifier.height(24.dp))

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

            Spacer(Modifier.height(12.dp))
            Text(
                when (playback.repeatMode) {
                    PlaybackState.Repeat.OFF -> if (playback.shuffle) "Zufallswiedergabe an" else ""
                    PlaybackState.Repeat.ALL -> "Playlist wird wiederholt" + if (playback.shuffle) " · Zufall" else ""
                    else -> "Song in Dauerschleife" + if (playback.shuffle) " · Zufall" else ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
