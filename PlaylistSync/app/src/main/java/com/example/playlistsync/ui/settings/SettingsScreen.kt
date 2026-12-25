package com.example.playlistsync.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.player.TenBandEqSpec
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.AppleSectionHeader
import com.example.playlistsync.ui.theme.formatEpoch
import kotlin.math.roundToInt

/**
 * Einstellungen: Speicherort, Download-Format, Ueberblendung und ein
 * Spotify-artiger 10-Band-Equalizer mit vertikalen Reglern.
 */
@Composable
fun SettingsScreen(
    viewModel: HomeViewModel,
    onPickStorageFolder: () -> Unit,
    onRescan: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val fx by AudioFx.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        AppleSectionHeader("Einstellungen")

        // --- Speicherort ---------------------------------------------------
        SettingsCard {
            Text("Musikordner", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                state.storageFolder.ifBlank { "/storage/emulated/0/Music/PlaylistSync" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (state.storageIsCustom) "Eigener Ordner (beibehalten)"
                else "Standardordner Music/PlaylistSync",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Alle Songs liegen in einem gemeinsamen Ordner; die Playlist-Zuordnung bleibt in der App. " +
                    "Ein Ordnerwechsel lässt deine Playlists erhalten und scannt sofort neu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onPickStorageFolder, modifier = Modifier.fillMaxWidth()) {
                Text("Musikordner ändern")
            }
            if (state.storageIsCustom) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = viewModel::onResetStorageFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Auf Standardordner zurücksetzen")
                }
            }
        }

        // --- Musikordner scannen -------------------------------------------
        SettingsCard {
            Text("Musikordner scannen", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                if (state.isScanning) "Musikordner wird gescannt …"
                else "${state.localTracks.size} Songs im Musikordner",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            state.scanMessage?.takeIf { !state.isScanning }?.let { message ->
                Spacer(Modifier.height(2.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Zuletzt geprüft: ${formatEpoch(state.scannedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Inklusive Unterordner und MP3, WAV, FLAC, M4A, AAC, OGG, Opus und WebM. " +
                    "Der Scan läuft beim App-Start automatisch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRescan,
                enabled = !state.isScanning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.isScanning) "Scan läuft …" else "Jetzt scannen")
            }
        }

        // --- Download-Format ----------------------------------------------
        SettingsCard {
            Text("Download-Format", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                "Standard für neue Playlists und Einzelsongs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioFormat.entries.forEach { format ->
                    FilterChip(
                        selected = state.selectedFormat == format,
                        onClick = { viewModel.onFormatSelected(format) },
                        label = { Text(format.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        // --- Ueberblendung -------------------------------------------------
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Überblendung", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (state.fadeEnabled)
                            "Songs blenden ${state.fadeSeconds} s ineinander."
                        else "Aus – Songs wechseln direkt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.fadeEnabled, onCheckedChange = viewModel::onFadeEnabled)
            }
            if (state.fadeEnabled) {
                Slider(
                    value = state.fadeSeconds.toFloat(),
                    onValueChange = { viewModel.onFadeChanged(it.roundToInt()) },
                    valueRange = 0f..10f,
                    steps = 9
                )
            }
        }

        // --- Equalizer (Spotify-Stil) --------------------------------------
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Equalizer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (fx.enabled)
                            "10 Bänder · 31 Hz bis 16 kHz · ±12 dB"
                        else
                            "Aus – zum Anpassen einschalten",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = fx.enabled, onCheckedChange = viewModel::onEqEnabled)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fx.presetNames.forEachIndexed { index, name ->
                    FilterChip(
                        selected = fx.presetIndex == index,
                        onClick = { viewModel.onEqPreset(index) },
                        enabled = fx.enabled,
                        label = { Text(name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (fx.enabled) 1f else 0.55f),
                verticalAlignment = Alignment.Bottom
            ) {
                TenBandEqSpec.LABELS.forEachIndexed { band, label ->
                    val level = fx.bandLevels.getOrElse(band) { 0 }.toInt()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            TenBandEqSpec.formatDb(level),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            ),
                            color = if (fx.enabled && level != 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.height(2.dp))
                        VerticalEqSlider(
                            levelMb = level,
                            enabled = fx.enabled,
                            contentDescription = "Equalizer $label Hz",
                            onLevelChange = { newLevel -> viewModel.onEqBandChanged(band, newLevel) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(184.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Bassverstärkung",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${fx.bassStrength / 10} %",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (fx.enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = fx.bassStrength.toFloat(),
                onValueChange = { raw ->
                    viewModel.onBassChanged(((raw / 10f).roundToInt() * 10).coerceIn(0, 1000))
                },
                valueRange = 0f..1000f,
                enabled = fx.enabled,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Der Software-Equalizer wirkt auf alle Songs – auch auf heruntergeladene Dateien.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            "Alle Einstellungen werden nur lokal auf diesem Gerät gespeichert.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            content()
        }
    }
}

/**
 * Vertikaler Equalizer-Regler im Spotify-Stil: duenne Spur, gruener Fill
 * zwischen 0-dB-Mitte und rundem Regler, Ziehen/Tippen setzt den Pegel in
 * 1-dB-Schritten (-12 dB bis +12 dB).
 */
@Composable
private fun VerticalEqSlider(
    levelMb: Int,
    enabled: Boolean,
    contentDescription: String,
    onLevelChange: (Short) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val padPx = with(density) { 11.dp.toPx() }
    val trackWidth = with(density) { 4.dp.toPx() }
    val tickWidth = with(density) { 1.dp.toPx() }
    val thumbRadius = with(density) { 7.5.dp.toPx() }
    var heightPx by remember { mutableIntStateOf(0) }

    val currentLevel = rememberUpdatedState(levelMb)
    val currentOnChange = rememberUpdatedState(onLevelChange)

    fun updateFromY(y: Float) {
        if (heightPx <= 0) return
        val usable = (heightPx - 2f * padPx).coerceAtLeast(1f)
        val clampedY = y.coerceIn(padPx, heightPx - padPx)
        val fraction = 1f - (clampedY - padPx) / usable
        val raw = TenBandEqSpec.MIN_LEVEL_MB +
            fraction * (TenBandEqSpec.MAX_LEVEL_MB - TenBandEqSpec.MIN_LEVEL_MB)
        val snapped = TenBandEqSpec.snapMillibel(raw.toDouble())
        if (snapped != currentLevel.value.toShort()) {
            currentOnChange.value(snapped)
        }
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = if (enabled) inactiveColor else inactiveColor.copy(alpha = 0.7f)

    Canvas(
        modifier = modifier
            .onSizeChanged { heightPx = it.height }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    updateFromY(down.position.y)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        updateFromY(change.position.y)
                        change.consume()
                    }
                }
            }
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = "${TenBandEqSpec.formatDb(levelMb)} dB"
            }
    ) {
        val centerX = size.width / 2f
        val top = padPx
        val bottom = size.height - padPx
        val fraction = ((levelMb - TenBandEqSpec.MIN_LEVEL_MB).toFloat() /
            (TenBandEqSpec.MAX_LEVEL_MB - TenBandEqSpec.MIN_LEVEL_MB).toFloat()).coerceIn(0f, 1f)
        val thumbY = bottom - fraction * (bottom - top)
        val zeroY = (top + bottom) / 2f

        drawLine(
            color = trackColor,
            start = Offset(centerX, top),
            end = Offset(centerX, bottom),
            strokeWidth = trackWidth,
            cap = StrokeCap.Round
        )
        // Dezente 0-dB-Markierung in der Mitte.
        drawLine(
            color = trackColor,
            start = Offset(centerX - trackWidth * 1.6f, zeroY),
            end = Offset(centerX + trackWidth * 1.6f, zeroY),
            strokeWidth = tickWidth,
            cap = StrokeCap.Round
        )
        if (enabled && levelMb != 0) {
            drawLine(
                color = activeColor,
                start = Offset(centerX, zeroY),
                end = Offset(centerX, thumbY),
                strokeWidth = trackWidth,
                cap = StrokeCap.Round
            )
        }
        drawCircle(
            color = if (enabled) activeColor else inactiveColor,
            radius = if (enabled) thumbRadius else thumbRadius * 0.8f,
            center = Offset(centerX, thumbY)
        )
    }
}
