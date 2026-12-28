package com.example.playlistsync.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.playlistsync.system.BluetoothAutoStart
import com.example.playlistsync.system.BluetoothDeviceChoice
import com.example.playlistsync.ui.home.HomeViewModel
import com.example.playlistsync.ui.theme.AppleSectionHeader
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
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) viewModel.exportAppData(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importAppData(uri) }
    var showSavePreset by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var presetError by remember { mutableStateOf<String?>(null) }
    var bluetoothDevices by remember { mutableStateOf<List<BluetoothDeviceChoice>>(emptyList()) }
    var bluetoothPermissionGranted by remember {
        mutableStateOf(BluetoothAutoStart.hasConnectPermission(context))
    }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        bluetoothPermissionGranted = granted
        if (granted) {
            bluetoothDevices = BluetoothAutoStart.bondedDevices(context)
            if (!viewModel.uiState.value.bluetoothAutoStart) {
                viewModel.onBluetoothAutoStartChanged(true)
            }
        }
    }
    LaunchedEffect(state.bluetoothAutoStart, bluetoothPermissionGranted) {
        if (state.bluetoothAutoStart && bluetoothPermissionGranted) {
            bluetoothDevices = BluetoothAutoStart.bondedDevices(context)
        }
    }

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
            Text("Standardformat", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedFormat == null,
                    onClick = { viewModel.onFormatSelected(null) },
                    label = { Text("Keines") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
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

        // --- Sicherung (JSON per SAF) ---------------------------------------
        SettingsCard {
            Text("Sicherung", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Playlists, Metadaten und Cover-Zuordnung als lokale JSON-Datei exportieren oder importieren.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { exportLauncher.launch("onspot-sicherung.json") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Daten exportieren")
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Daten importieren")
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
                Switch(
                    checked = state.fadeEnabled,
                    onCheckedChange = viewModel::onFadeEnabled,
                    modifier = Modifier.semantics { contentDescription = "Überblendung" }
                )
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

        // --- Download via WLAN -----------------------------------------------
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Download nur über WLAN", style = MaterialTheme.typography.labelLarge)
                }
                Switch(
                    checked = state.downloadWlanOnly,
                    onCheckedChange = viewModel::onDownloadWlanOnlyChanged,
                    modifier = Modifier.semantics { contentDescription = "Download nur über WLAN" }
                )
            }
            if (state.downloadWlanOnly) {
                Text(
                    "Downloads starten nur, wenn eine WLAN-Verbindung erkannt wird.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                }
                Switch(
                    checked = fx.enabled,
                    onCheckedChange = viewModel::onEqEnabled,
                    modifier = Modifier.semantics { contentDescription = "Equalizer" }
                )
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
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = {
                        presetName = ""
                        presetError = null
                        showSavePreset = true
                    },
                    enabled = fx.enabled,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Preset speichern")
                }
                if (fx.presetIndex >= TenBandEqSpec.PRESETS.size) {
                    TextButton(
                        onClick = { viewModel.onDeleteEqPreset(fx.presetIndex) },
                        enabled = fx.enabled,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Preset löschen", color = MaterialTheme.colorScheme.error)
                    }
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
                    color = if (fx.bassStrength > 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = fx.bassStrength.toFloat(),
                onValueChange = { raw ->
                    viewModel.onBassChanged(((raw / 10f).roundToInt() * 10).coerceIn(0, 1000))
                },
                valueRange = 0f..1000f,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lautstärke normalisieren", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (fx.loudnessNormalization) "Leise Titel werden angehoben, laute abgesenkt."
                        else "Aus – Titel behalten ihre ursprüngliche Lautstärke.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = fx.loudnessNormalization,
                    onCheckedChange = viewModel::onLoudnessNormalizationChanged,
                    modifier = Modifier.semantics { contentDescription = "Lautstärke normalisieren" }
                )
            }
        }

        if (showSavePreset) {
            AlertDialog(
                onDismissRequest = { showSavePreset = false },
                title = { Text("Preset speichern") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = presetName,
                            onValueChange = {
                                presetName = it
                                presetError = null
                            },
                            label = { Text("Name des Presets") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        presetError?.let { message ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (viewModel.onSaveEqPreset(presetName)) {
                                showSavePreset = false
                            } else {
                                presetError = "Bitte einen Namen eingeben."
                            }
                        },
                        enabled = presetName.isNotBlank()
                    ) { Text("Speichern") }
                },
                dismissButton = {
                    TextButton(onClick = { showSavePreset = false }) { Text("Abbrechen") }
                }
            )
        }

        // --- Automatischer Start bei Bluetooth ---------------------------------
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bluetooth-Autostart", style = MaterialTheme.typography.labelLarge)
                }
                Switch(
                    checked = state.bluetoothAutoStart,
                    onCheckedChange = { enabled ->
                        if (enabled && !bluetoothPermissionGranted &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ) {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            viewModel.onBluetoothAutoStartChanged(enabled)
                        }
                    },
                    modifier = Modifier.semantics { contentDescription = "Bluetooth-Autostart" }
                )
            }
            if (state.bluetoothAutoStart) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Startet die App automatisch, wenn eines der ausgewählten Bluetooth-Geräte verbunden wird.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !bluetoothPermissionGranted) {
                    Text(
                        "Ohne Bluetooth-Berechtigung können gekoppelte Geräte nicht ausgewählt werden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Bluetooth-Berechtigung erteilen")
                    }
                } else if (bluetoothDevices.isEmpty()) {
                    Text(
                        "Keine gekoppelten Bluetooth-Geräte gefunden. Koppele dein Gerät zuerst in den Android-Einstellungen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Geräte auswählen",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    bluetoothDevices.forEach { device ->
                        val selected = device.address in state.selectedBluetoothAddresses
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    viewModel.onBluetoothDeviceToggled(device.address, !selected)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Headset,
                                    contentDescription = device.name,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Checkbox(checked = selected, onCheckedChange = null)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        device.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        device.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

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
