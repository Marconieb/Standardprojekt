package com.example.playlistsync.ui.player

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Track
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.ui.theme.CoverThumb
import com.example.playlistsync.ui.theme.ReorderHandle

private val QUEUE_ROW_HEIGHT = 68.dp

/**
 * Spotify-artige Warteschlange: aktueller Titel + naechste Titel.
 * Drag & Drop sortiert, X entfernt, "+" fuegt lokale Titel an gewaehlter
 * Position ein. Alle Aenderungen gelten nur fuer die laufende Sitzung und
 * veraendern keine Playlist.
 */
@Composable
fun QueueScreen(
    playback: PlaybackState,
    onBack: () -> Unit,
    onAddTrack: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onPlayAt: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück zum Player")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Warteschlange", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${playback.queue.size} Titel · Änderungen gelten nur für diese Sitzung",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onAddTrack) {
                Icon(Icons.Filled.Add, contentDescription = "Titel hinzufügen")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (playback.queue.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Die Warteschlange ist leer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = playback.queue,
                    key = { index, _ -> "queue_$index" }
                ) { index, track ->
                    val isCurrent = index == playback.queueIndex
                    QueueRow(
                        track = track,
                        index = index,
                        itemCount = playback.queue.size,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playback.isPlaying,
                        onPlay = { onPlayAt(index) },
                        onRemove = { onRemove(index) },
                        onMove = onMove
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun QueueRow(
    track: Track,
    index: Int,
    itemCount: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val background = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(QUEUE_ROW_HEIGHT)
            .background(background)
            .clickable(onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReorderHandle(
            indexProvider = { index },
            itemCountProvider = { itemCount },
            rowHeight = QUEUE_ROW_HEIGHT,
            onMove = onMove,
            contentDescription = "Titel verschieben"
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
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent) {
            Icon(
                Icons.Filled.GraphicEq,
                contentDescription = "Aktueller Titel",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, contentDescription = "Aus Warteschlange entfernen")
        }
    }
}

/**
 * Titelauswahl fuer die Warteschlange: lokale Songs/Downloads filtern und an
 * einer waehlbaren Position (1 = Anfang, queueSize + 1 = Ende) einfuegen.
 */
@Composable
fun AddToQueueDialog(
    localTracks: List<LibraryTrack>,
    queueSize: Int,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onAdd: (Track, Int) -> Unit
) {
    val nextPosition = if (queueSize <= 0) 1 else (currentIndex + 2).coerceIn(1, queueSize + 1)
    var position by remember { mutableIntStateOf(nextPosition.coerceIn(1, queueSize + 1)) }
    var filter by remember { mutableStateOf("") }
    val maxPosition = queueSize + 1
    val safePosition = position.coerceIn(1, maxPosition)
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
                        Text("Titel hinzufügen", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Aus lokalen Songs und Downloads",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Schließen") }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { position = (safePosition - 1).coerceAtLeast(1) },
                        enabled = safePosition > 1
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Position verringern")
                    }
                    Text(
                        "Platz $safePosition von $maxPosition",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { position = (safePosition + 1).coerceAtMost(maxPosition) },
                        enabled = safePosition < maxPosition
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Position erhöhen")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = safePosition == nextPosition,
                        onClick = { position = nextPosition },
                        label = { Text("Als Nächstes") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                    FilterChip(
                        selected = safePosition == maxPosition,
                        onClick = { position = maxPosition },
                        label = { Text("Am Ende") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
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
                            "Keine lokalen Songs gefunden. Lade zuerst Songs herunter oder " +
                                "scanne deinen Musikordner in den Einstellungen.",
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
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                            items(visible, key = { it.filename }) { track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onAdd(
                                                track.toTrack(),
                                                (safePosition - 1).coerceIn(0, queueSize)
                                            )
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
                                        contentDescription = "In Warteschlange einfügen",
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
