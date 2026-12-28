package com.example.playlistsync.ui.home

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.deezer.DeezerRepository
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.ALL_SONGS_PLAYLIST_ID
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.DownloadQueueItem
import com.example.playlistsync.model.DownloadState
import com.example.playlistsync.model.LastPlayed
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.model.Track
import com.example.playlistsync.model.TrackMetadata
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.player.EqPresetCodec
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.player.TenBandEqSpec
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppDataOps
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.AppStoreCodec
import com.example.playlistsync.storage.DownloadQueueStore
import com.example.playlistsync.storage.LocalLibrary
import com.example.playlistsync.storage.PlaylistEditLogic
import com.example.playlistsync.storage.StorageManager
import com.example.playlistsync.sync.DownloadCancelToken
import com.example.playlistsync.sync.DownloadCancelledException
import com.example.playlistsync.sync.DownloadPolicy
import com.example.playlistsync.sync.PlaylistSyncManager
import com.example.playlistsync.sync.SyncForegroundService
import com.example.playlistsync.system.BluetoothAutoStart
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_STATUS_LINES = 300
private const val SETTINGS_PREFS = "playlist_sync_settings"
private const val KEY_DEFAULT_FORMAT = "default_format"
private const val KEY_PROFILE_NAME = "profile_name"
private const val KEY_FADE_SECONDS = "fade_seconds"
private const val KEY_FADE_ENABLED = "fade_enabled"
private const val KEY_EQ_ENABLED = "eq_enabled"
private const val KEY_EQ_PRESET = "eq_preset"
private const val KEY_EQ_BASS = "eq_bass"
private const val KEY_EQ_BANDS = "eq_bands"
private const val KEY_EQ_CUSTOM_PRESETS = "eq_custom_presets"
private const val KEY_LOUDNESS = "loudness_normalization"
private const val KEY_WLAN_ONLY = "download_wlan_only"

/** Internet vorhanden? (aktives Netz mit INTERNET-Faehigkeit) */
private fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** Aktives Netz ist WLAN (mit Internet)? Fuer die Regel "Download nur ueber WLAN". */
private fun isOnWifi(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

// Legacy-Schluessel frueherer Versionen (Konto/Login) werden beim Start entfernt.
private const val LEGACY_PROFILE_EMAIL = "profile_email"
private const val LEGACY_PROFILE_PICTURE = "profile_picture"
private const val LEGACY_ACCOUNT_EMAIL = "account_email"
private const val LEGACY_ACCOUNT_SALT = "account_salt"
private const val LEGACY_ACCOUNT_HASH = "account_hash"
private const val LEGACY_LAST_LINK = "last_link"

/** Bottom-Navigation und Menue-Seiten der App. */
enum class AppTab(val label: String) {
    START("Home"),
    SEARCH("Suche"),
    LIBRARY("Playlists"),
    PROFILE("Profil"),
    SETTINGS("Einstellungen")
}

/** Wartende System-Loeschbestaetigung (Android-Dialog) fuer eine Datei. */
data class PendingSystemDelete(
    val filename: String,
    val uris: List<Uri>
)

/** Wartende Playlist-Import-Anfrage, bis ein Downloadformat gewählt wurde. */
data class PendingImportRequest(
    val sourceName: String,
    val playlistId: String,
    val source: PlaylistSource,
    val rawLink: String,
    val addToHistory: Boolean
)

/** Wartender Einzelsong-Download, bis ein Downloadformat gewählt wurde. */
data class PendingSingleDownload(
    val candidate: MatchScorer.Candidate,
    val targetPlaylistId: String?,
    val newPlaylistName: String?
)

/** Wartender Mehrfach-Download aus der Suchergebnis-Auswahl. */
data class PendingMultiDownload(
    val candidates: List<MatchScorer.Candidate>,
    val targetPlaylistId: String?,
    val newPlaylistName: String?
)

data class HomeUiState(
    /** Standardformat; null = "Keines" (bei jedem Download einmal fragen). */
    val selectedFormat: AudioFormat? = AudioFormat.MP3,
    val pendingImport: PendingImportRequest? = null,
    val pendingSingleDownload: PendingSingleDownload? = null,
    val pendingMultiDownload: PendingMultiDownload? = null,
    /** Fuer den Download markierte Suchergebnisse (YouTube-Video-IDs). */
    val selectedSearchIds: Set<String> = emptySet(),
    /** Persistente Download-Warteschlange (ueberlebt App-Neustart). */
    val downloadQueue: List<DownloadQueueItem> = emptyList(),
    /** Fortschritt des aktuell laufenden Downloads (0..1). */
    val currentItemProgress: Float = 0f,
    /** Hinweis mit "Rueckgaengig"-Aktion (Entfernen aus Playlist/Warteschlange). */
    val undoPrompt: String? = null,
    /** Virtuelle Bibliotheks-Playlist mit allen lokalen Songs. */
    val showAllSongs: Boolean = false,
    /** Kein Internet: Suche zeigt nur heruntergeladene Songs. */
    val isOffline: Boolean = false,
    /** Ob die App beim Anschluss eines Bluetooth-Geräts automatisch starten soll. */
    val bluetoothAutoStart: Boolean = false,

    /** Ob Downloads nur via WLAN erlaubt sind. */
    val downloadWlanOnly: Boolean = false,

    /** Fuer den Bluetooth-Autostart ausgewaehlte Geraete (MAC-Adressen). */
    val selectedBluetoothAddresses: Set<String> = emptySet(),

    /** Datei loeschen wird gerade per Android-Systemdialog bestaetigt. */
    val pendingSystemDelete: PendingSystemDelete? = null,
    val storageFolder: String = "",
    val storageIsCustom: Boolean = false,
    val hasStorageFolder: Boolean = true,
    val playlists: List<Playlist> = emptyList(),
    val localTracks: List<LibraryTrack> = emptyList(),
    val lastPlayed: LastPlayed? = null,
    val isScanning: Boolean = false,
    val scanMessage: String? = null,
    val scannedAt: Long = 0L,
    val tab: AppTab = AppTab.START,
    val showPlayer: Boolean = false,
    val showQueue: Boolean = false,
    val detailPlaylistId: String? = null,
    val isBusy: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val currentSong: String? = null,
    val statusLines: List<String> = emptyList(),
    val errorMessage: String? = null,
    val transientMessage: String? = null,
    val profileName: String? = null,
    val profileError: String? = null,
    val fadeSeconds: Int = 3,
    val fadeEnabled: Boolean = true,
    val songQuery: String = "",
    val searchResults: List<MatchScorer.Candidate> = emptyList(),
    val isSearching: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    val searchMessage: String? = null
) {
    /** Aktuell geöffnete Playlist (Detail-Overlay), abgeleitet aus [detailPlaylistId]. */
    val detailPlaylist: Playlist?
        get() = detailPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }

    /** Alle lokalen Songs als virtuelle Playlist (Bibliothek). */
    val allSongsPlaylist: Playlist
        get() = Playlist(
            id = ALL_SONGS_PLAYLIST_ID,
            name = "Alle Songs",
            tracks = localTracks.map { it.toTrack() }
        )
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val app: Application get() = getApplication()

    private val _uiState = MutableStateFlow(
        HomeUiState(
            selectedFormat = loadDefaultFormat(),
            isOffline = !isOnline(application),
            profileName = prefs().getString(KEY_PROFILE_NAME, null),
            bluetoothAutoStart = BluetoothAutoStart.isEnabled(application),
            downloadWlanOnly = prefs().getBoolean(KEY_WLAN_ONLY, false),
            selectedBluetoothAddresses = BluetoothAutoStart.selectedDevices(application),
            storageFolder = StorageManager.currentFolderDisplayPath(application),
            storageIsCustom = StorageManager.hasCustomFolder(application)
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** Zentraler Player aus der Application - ueberlebt Screen-Wechsel. */
    val playback: PlaybackController = (application as PlaylistSyncApp).playback
    val playbackState: StateFlow<PlaybackState> = playback.state

    private var syncJob: Job? = null
    private var scanJob: Job? = null
    private var transientJob: Job? = null
    private var syncCancelled = false
    private var queueJob: Job? = null
    private var cancelToken: DownloadCancelToken? = null
    private var queueStopRequested = false
    private val queueIoLock = Any()
    private var pendingUndo: (() -> Unit)? = null
    private var lastPositionSaveMs = 0L

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateOffline()
        override fun onLost(network: Network) = updateOffline()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
            updateOffline()
    }

    private fun updateOffline() {
        val offline = !isOnline(app)
        Log.d("OfflineFlow", "updateOffline offline=$offline")
        _uiState.update { state ->
            if (state.isOffline == offline) state else state.copy(isOffline = offline)
        }
    }

    override fun onCleared() {
        runCatching {
            app.getSystemService(ConnectivityManager::class.java)
                ?.unregisterNetworkCallback(networkCallback)
        }
        super.onCleared()
    }

    init {
        // Gespeicherte Audio-Einstellungen anwenden.
        val fadeEnabled = prefs().getBoolean(KEY_FADE_ENABLED, true)
        val fade = prefs().getInt(KEY_FADE_SECONDS, 3).coerceIn(0, 10)
        playback.setFadeSeconds(if (fadeEnabled) fade else 0)
        _uiState.update { it.copy(fadeSeconds = fade, fadeEnabled = fadeEnabled) }

        // Konto-/Login-Reste aus frueheren Versionen entfernen (private App).
        prefs().edit()
            .remove(LEGACY_PROFILE_EMAIL)
            .remove(LEGACY_PROFILE_PICTURE)
            .remove(LEGACY_ACCOUNT_EMAIL)
            .remove(LEGACY_ACCOUNT_SALT)
            .remove(LEGACY_ACCOUNT_HASH)
            .remove(LEGACY_LAST_LINK)
            .apply()

        // 10-Band-EQ + Bass wiederherstellen (immer genau 10 Baender).
        val savedBands = prefs().getString(KEY_EQ_BANDS, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toShortOrNull() }
        AudioFx.restore(
            enabled = prefs().getBoolean(KEY_EQ_ENABLED, false),
            presetIndex = prefs().getInt(KEY_EQ_PRESET, 0),
            bassStrength = prefs().getInt(KEY_EQ_BASS, 0),
            savedBandLevels = savedBands,
            customPresets = EqPresetCodec.decode(prefs().getString(KEY_EQ_CUSTOM_PRESETS, null)),
            loudnessNormalization = prefs().getBoolean(KEY_LOUDNESS, false)
        )

        playback.onTrackPlaybackStarted = { track, contextId ->
            persistLastPlayed(track, contextId)
        }
        playback.onTrackMissing = { track ->
            val name = track.title.ifBlank { track.filename.substringAfterLast('/') }
                .ifBlank { "Unbekannter Titel" }
            showTransient("Datei fehlt: $name – nächster Titel wird gespielt.")
        }

        runCatching {
            app.getSystemService(ConnectivityManager::class.java)
                ?.registerDefaultNetworkCallback(networkCallback)
        }
        updateOffline()

        restorePlaylistsAndLastPlayed()
        scanLibrary()
        restoreDownloadQueue()
        persistPlaybackPositionLoop()
    }

    /** Laedt die gespeicherte Download-Warteschlange und setzt wartende Auftraege fort. */
    private fun restoreDownloadQueue() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { DownloadQueueStore.load(app) }
            if (saved.isEmpty()) return@launch
            _uiState.update { it.copy(downloadQueue = saved) }
            if (saved.any { it.state == DownloadState.QUEUED }) {
                processDownloadQueue()
            }
        }
    }

    /** Speichert die Wiedergabeposition regelmaessig fuer die Fortsetzung nach Neustart. */
    private fun persistPlaybackPositionLoop() {
        viewModelScope.launch {
            playback.state.collect { s ->
                val track = s.track ?: return@collect
                if (s.positionMs <= 0L) return@collect
                val now = System.currentTimeMillis()
                if (now - lastPositionSaveMs < 5_000L) return@collect
                lastPositionSaveMs = now
                val current = _uiState.value.lastPlayed ?: return@collect
                if (current.trackId != track.id && current.trackId != track.filename) return@collect
                val updated = current.copy(positionMs = s.positionMs, updatedAt = now)
                _uiState.update { it.copy(lastPlayed = updated) }
                withContext(Dispatchers.IO) {
                    AppPlaylistStore.setLastPlayed(app, updated)
                }
            }
        }
    }

    // --- Persistenz / App-Start -------------------------------------------------

    private fun restorePlaylistsAndLastPlayed() {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { AppPlaylistStore.load(app) }
            _uiState.update { it.copy(playlists = data.playlists, lastPlayed = data.lastPlayed) }
            val last = data.lastPlayed ?: return@launch
            if (last.trackId.isBlank()) return@launch
            val contextPlaylist = data.playlists.firstOrNull { it.id == last.contextId }
            val contextTracks = if (last.contextId == ALL_SONGS_PLAYLIST_ID) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        StorageManager.scanAudioFiles(app).files
                            .map { LocalLibrary.buildTrack(it, data.trackMeta) }
                            .map { it.toTrack() }
                    }.getOrDefault(emptyList())
                }
            } else {
                contextPlaylist?.tracks.orEmpty()
            }
            val lastTrack = contextTracks.firstOrNull { it.id == last.trackId || it.filename == last.trackId }
                ?: data.playlists.asSequence()
                    .flatMap { it.tracks.asSequence() }
                    .firstOrNull { it.id == last.trackId || it.filename == last.trackId }
                ?: Track(
                    id = last.trackId,
                    title = last.title,
                    artist = last.artist,
                    filename = last.trackId,
                    coverUrl = last.coverUrl
                )
            // Warteschlange wird beim Start komplett neu aus der zuletzt
            // gespielten Playlist aufgebaut; der letzte Titel startet automatisch
            // und setzt an der zuletzt gemerkten Position fort.
            playback.restoreAndPlay(last.contextId, contextTracks, lastTrack, last.positionMs)
        }
    }

    /** Startet den zuletzt gehörten Titel erneut (z. B. über die Home-Karte). */
    fun playLastPlayed() {
        val last = _uiState.value.lastPlayed ?: return
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { AppPlaylistStore.load(app) }
            val contextPlaylist = data.playlists.firstOrNull { it.id == last.contextId }
            val contextTracks = if (last.contextId == ALL_SONGS_PLAYLIST_ID) {
                _uiState.value.localTracks.map { it.toTrack() }
            } else {
                contextPlaylist?.tracks.orEmpty()
            }
            val lastTrack = contextTracks.firstOrNull { it.id == last.trackId || it.filename == last.trackId }
                ?: data.playlists.asSequence()
                    .flatMap { it.tracks.asSequence() }
                    .firstOrNull { it.id == last.trackId || it.filename == last.trackId }
                ?: Track(
                    id = last.trackId,
                    title = last.title,
                    artist = last.artist,
                    filename = last.trackId,
                    coverUrl = last.coverUrl
                )
            playback.restoreAndPlay(last.contextId, contextTracks, lastTrack, last.positionMs)
            _uiState.update { it.copy(showPlayer = true, showQueue = false, errorMessage = null) }
        }
    }

    private fun persistLastPlayed(track: Track, contextId: String) {
        val trackId = track.id.ifBlank { track.filename }
        if (trackId.isBlank()) return
        val resolvedContext = contextId.ifBlank { _uiState.value.lastPlayed?.contextId.orEmpty() }
        val last = LastPlayed(
            contextId = resolvedContext,
            trackId = trackId,
            title = track.title,
            artist = track.artist,
            coverUrl = track.coverUrl,
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update { it.copy(lastPlayed = last) }
        viewModelScope.launch(Dispatchers.IO) {
            AppPlaylistStore.setLastPlayed(app, last)
        }
    }

    private suspend fun reloadPlaylists() {
        val data = withContext(Dispatchers.IO) { AppPlaylistStore.load(app) }
        _uiState.update {
            it.copy(
                playlists = data.playlists,
                lastPlayed = data.lastPlayed ?: it.lastPlayed
            )
        }
    }

    private fun scanLibrary() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanMessage = "Musikordner wird gescannt...",
                    storageFolder = StorageManager.currentFolderDisplayPath(app),
                    storageIsCustom = StorageManager.hasCustomFolder(app)
                )
            }
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val scan = StorageManager.scanAudioFiles(app)
                    val meta = AppPlaylistStore.load(app).trackMeta
                    val tracks = scan.files.map { LocalLibrary.buildTrack(it, meta) }
                    scan to tracks
                }.getOrElse { error ->
                    StorageManager.ScanOutcome(emptyList(), error.message ?: "Scan fehlgeschlagen.") to
                        emptyList<LibraryTrack>()
                }
            }
            val (scan, tracks) = outcome
            _uiState.update {
                it.copy(
                    localTracks = tracks,
                    isScanning = false,
                    scannedAt = System.currentTimeMillis(),
                    scanMessage = scan.error,
                    storageFolder = StorageManager.currentFolderDisplayPath(app),
                    storageIsCustom = StorageManager.hasCustomFolder(app)
                )
            }
        }
    }

    // --- Musikordner ------------------------------------------------------------

    fun onStorageFolderPicked(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { StorageManager.setCustomFolder(app, uri) }
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        storageFolder = StorageManager.currentFolderDisplayPath(app),
                        storageIsCustom = true,
                        errorMessage = null
                    )
                }
                // Playlists bleiben erhalten; der neue Ordner wird sofort gescannt.
                showTransient("Musikordner geändert – Playlists bleiben erhalten.")
                scanLibrary()
            } else {
                _uiState.update {
                    it.copy(
                        errorMessage = "Ordner konnte nicht übernommen werden: " +
                            (result.exceptionOrNull()?.message ?: "Berechtigung fehlt.")
                    )
                }
            }
        }
    }

    fun onResetStorageFolder() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { StorageManager.clearCustomFolder(app) }
            _uiState.update {
                it.copy(
                    storageFolder = StorageManager.currentFolderDisplayPath(app),
                    storageIsCustom = false,
                    errorMessage = null
                )
            }
            showTransient("Standardordner Music/PlaylistSync aktiv.")
            scanLibrary()
        }
    }

    fun onRescanClicked() {
        scanLibrary()
    }

    /** Wird gerufen, wenn der Audiodatei-Zugriff fuer den Standardordner verweigert wurde. */
    fun onAudioPermissionDenied() {
        _uiState.update {
            it.copy(
                isScanning = false,
                scanMessage = "Audiodatei-Zugriff verweigert – Standardordner kann nicht gelesen werden.",
                scannedAt = System.currentTimeMillis()
            )
        }
        showTransient("Ohne Audiodatei-Zugriff können Songs im Musikordner nicht gefunden werden.")
    }

    /** Nach erteiltem Audiodatei-Zugriff (Compose-Permission-Dialog) neu scannen. */
    fun onAudioPermissionGranted() {
        _uiState.update { it.copy(scanMessage = null) }
        scanLibrary()
    }

    fun onBluetoothAutoStartChanged(enabled: Boolean) {
        BluetoothAutoStart.setEnabled(app, enabled)
        _uiState.update { it.copy(bluetoothAutoStart = enabled) }
        showTransient("Bluetooth-Autostart ${if (enabled) "aktiviert" else "deaktiviert"}.")
    }

    fun onBluetoothDeviceToggled(address: String, enabled: Boolean) {
        val normalized = address.trim().uppercase()
        if (normalized.isEmpty()) return
        val updated = _uiState.value.selectedBluetoothAddresses.toMutableSet().apply {
            if (enabled) add(normalized) else remove(normalized)
        }
        BluetoothAutoStart.setSelectedDevices(app, updated)
        _uiState.update { it.copy(selectedBluetoothAddresses = updated) }
    }

    fun onDownloadWlanOnlyChanged(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_WLAN_ONLY, enabled).apply()
        _uiState.update { it.copy(downloadWlanOnly = enabled) }
        showTransient("Download nur via WLAN ${if (enabled) "aktiviert" else "deaktiviert"}.")
    }

    /** Hinweis, falls die WLAN-Regel einen Download gerade blockiert. */
    private fun wlanRuleBlockReason(): String? {
        if (!DownloadPolicy.isBlockedByWlanRule(_uiState.value.downloadWlanOnly, isOnWifi(app))) {
            return null
        }
        return DownloadPolicy.blockReason(wlanOnly = true, online = true, onWifi = false)
    }

    fun onDismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onDismissSearchMessage() {
        _uiState.update { it.copy(searchMessage = null) }
    }

    // --- Playlist-Verwaltung ----------------------------------------------------

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            showTransient("Bitte einen Playlist-Namen eingeben.")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppPlaylistStore.createPlaylist(app, trimmed) }
            reloadPlaylists()
            showTransient("Playlist „$trimmed“ erstellt.")
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            showTransient("Bitte einen Playlist-Namen eingeben.")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppPlaylistStore.renamePlaylist(app, playlistId, trimmed) }
            reloadPlaylists()
            showTransient("Playlist umbenannt.")
        }
    }

    fun deletePlaylist(playlistId: String) {
        if (_uiState.value.isBusy) {
            showTransient("Bitte warten – ein Download läuft noch.")
            return
        }
        val name = _uiState.value.playlists.firstOrNull { it.id == playlistId }?.name
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppPlaylistStore.deletePlaylist(app, playlistId) }
            _uiState.update {
                it.copy(detailPlaylistId = if (it.detailPlaylistId == playlistId) null else it.detailPlaylistId)
            }
            reloadPlaylists()
            showTransient(if (name != null) "Playlist „$name“ gelöscht." else "Playlist gelöscht.")
        }
    }

    fun openPlaylist(playlistId: String) {
        if (playlistId == ALL_SONGS_PLAYLIST_ID) {
            openAllSongs()
            return
        }
        if (_uiState.value.playlists.none { it.id == playlistId }) return
        _uiState.update {
            it.copy(
                detailPlaylistId = playlistId,
                tab = AppTab.LIBRARY,
                showQueue = false,
                showPlayer = false,
                showAllSongs = false
            )
        }
    }

    fun openAllSongs() {
        _uiState.update {
            it.copy(
                showAllSongs = true,
                detailPlaylistId = null,
                tab = AppTab.LIBRARY,
                showQueue = false,
                showPlayer = false
            )
        }
    }

    fun closeAllSongs() {
        _uiState.update { it.copy(showAllSongs = false) }
    }

    /**
     * Loescht einen Song endgueltig: Datei aus dem Musikordner weg und aus
     * allen Playlists/Metadaten entfernen. Laufender Song wird uebersprungen.
     */
    fun deleteLocalTrack(filename: String) {
        if (_uiState.value.isBusy) {
            showTransient("Bitte warten – ein Download läuft noch.")
            return
        }
        viewModelScope.launch {
            val wasCurrent = playback.state.value.track?.filename == filename
            if (wasCurrent) playback.next()
            val deleted = withContext(Dispatchers.IO) {
                StorageManager.deleteAudioFile(app, filename)
            }
            if (deleted) {
                finishLocalDelete(filename)
                return@launch
            }
            // Datei gehoert nicht der App (z. B. vom PC kopiert): Android
            // verlangt dafuer eine Nutzerbestaetigung (createDeleteRequest).
            val uri = withContext(Dispatchers.IO) {
                StorageManager.mediaItemUri(app, filename)
            }
            Log.d("DeleteFlow", "direct delete failed, system uri=${uri != null} file=$filename")
            if (uri != null) {
                _uiState.update {
                    it.copy(pendingSystemDelete = PendingSystemDelete(filename, listOf(uri)))
                }
            } else {
                showTransient("Song konnte nicht gelöscht werden.")
            }
        }
    }

    /** Ergebnis des Android-Loeschdialogs (createDeleteRequest). */
    fun onSystemDeleteResult(granted: Boolean) {
        Log.d("DeleteFlow", "onSystemDeleteResult granted=$granted")
        val pending = _uiState.value.pendingSystemDelete ?: return
        _uiState.update { it.copy(pendingSystemDelete = null) }
        if (!granted) {
            showTransient("Löschen abgebrochen.")
            return
        }
        viewModelScope.launch {
            val gone = withContext(Dispatchers.IO) {
                // Nach Bestaetigung loescht das System die Datei selbst;
                // eigener Delete kann dann leer ausgehen (schon weg).
                StorageManager.deleteAudioFile(app, pending.filename) ||
                    StorageManager.mediaItemUri(app, pending.filename) == null
            }
            if (gone) {
                finishLocalDelete(pending.filename)
            } else {
                showTransient("Song konnte nicht gelöscht werden.")
            }
        }
    }

    private suspend fun finishLocalDelete(filename: String) {
        withContext(Dispatchers.IO) {
            AppPlaylistStore.removeTrackByFilename(app, filename)
        }
        reloadPlaylists()
        scanLibrary()
        showTransient("Song gelöscht.")
    }

    /** Spielt einen lokalen/heruntergeladenen Song (Kontext: Alle Songs). */
    fun playLocalTrack(filename: String) {
        val tracks = _uiState.value.localTracks.map { it.toTrack() }
        val index = tracks.indexOfFirst { it.filename == filename }
        if (index < 0) return
        playback.playFromPlaylist(ALL_SONGS_PLAYLIST_ID, tracks, index)
        _uiState.update { it.copy(showPlayer = true, showQueue = false, errorMessage = null) }
    }

    /** Offline-Suche: vorhandenen Song in gewaehlte/neue Playlist legen. */
    fun addDownloadedTrackToPlaylist(
        filename: String,
        targetPlaylistId: String?,
        newPlaylistName: String?
    ) {
        val libraryTrack = _uiState.value.localTracks.firstOrNull { it.filename == filename }
            ?: return
        val trimmed = newPlaylistName?.trim()
        if (trimmed != null && trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Bitte einen Namen für die neue Playlist eingeben.") }
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                when {
                    trimmed != null -> {
                        val created = AppPlaylistStore.createPlaylist(app, trimmed)
                        AppPlaylistStore.addTracks(app, created.id, listOf(libraryTrack.toTrack()))
                    }
                    targetPlaylistId != null ->
                        AppPlaylistStore.addTracks(app, targetPlaylistId, listOf(libraryTrack.toTrack()))
                    else -> Unit
                }
            }
            reloadPlaylists()
            showTransient(
                when {
                    trimmed != null -> "Song zu „$trimmed“ hinzugefügt."
                    targetPlaylistId != null -> "Song zur Playlist hinzugefügt."
                    else -> "Song ist bereits heruntergeladen."
                }
            )
        }
    }

    /** Wisch im Player: Bearbeitung der Playlist öffnen, aus der gespielt wird. */
    fun onOpenPlaylistFromPlayer() {
        val playlistId = playback.state.value.contextId
        if (playlistId.isBlank()) return
        openPlaylist(playlistId)
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailPlaylistId = null, showAllSongs = false) }
    }

    /** „+“ im Player: Aktuell spielenden Titel in eine eigene Playlist legen. */
    fun addCurrentTrackToPlaylist(playlistId: String) {
        val track = playback.state.value.track ?: return
        val playlist = _uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
        val alreadyInPlaylist = playlist.tracks.any { existing ->
            (track.filename.isNotBlank() && existing.filename == track.filename) ||
                (track.id.isNotBlank() && existing.id == track.id)
        }
        if (alreadyInPlaylist) {
            showTransient("„${track.title}“ ist bereits in „${playlist.name}“.")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.addTracks(app, playlistId, listOf(track))
            }
            reloadPlaylists()
            showTransient("„${track.title}“ zu „${playlist.name}“ hinzugefügt.")
        }
    }

    fun addLocalTrackToPlaylist(playlistId: String, filename: String) {
        val libraryTrack = _uiState.value.localTracks.firstOrNull { it.filename == filename }
            ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.addTracks(app, playlistId, listOf(libraryTrack.toTrack()))
            }
            reloadPlaylists()
            showTransient("„${libraryTrack.title}“ zur Playlist hinzugefügt.")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, index: Int) {
        if (playlistId == ALL_SONGS_PLAYLIST_ID) {
            val filename = _uiState.value.localTracks.getOrNull(index)?.filename ?: return
            deleteLocalTrack(filename)
            return
        }
        removeTracksFromPlaylist(playlistId, setOf(index))
    }

    /** Entfernt mehrere Titel aus einer Playlist mit Rueckgaengig-Hinweis. */
    fun removeTracksFromPlaylist(playlistId: String, indices: Set<Int>) {
        if (playlistId == ALL_SONGS_PLAYLIST_ID) {
            if (indices.size == 1) {
                val filename = _uiState.value.localTracks.getOrNull(indices.first())?.filename ?: return
                deleteLocalTrack(filename)
            }
            return
        }
        val playlist = _uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
        if (indices.isEmpty()) return
        val removed = indices.filter { it in playlist.tracks.indices }
            .sorted()
            .map { it to playlist.tracks[it] }
        if (removed.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.removeTracksAt(app, playlistId, indices)
            }
            reloadPlaylists()
            val message = if (removed.size == 1) {
                "„${removed[0].second.title}“ aus „${playlist.name}“ entfernt."
            } else {
                "${removed.size} Titel aus „${playlist.name}“ entfernt."
            }
            offerUndo(message) {
                viewModelScope.launch {
                    withContext(Dispatchers.IO) {
                        AppPlaylistStore.restoreTracks(app, playlistId, removed)
                    }
                    reloadPlaylists()
                }
            }
        }
    }

    /** Verschiebt die ausgewaehlten Titel einer Playlist um einen Platz nach oben/unten. */
    fun moveSelectedTracksInPlaylist(playlistId: String, selected: Set<Int>, direction: Int) {
        if (playlistId == ALL_SONGS_PLAYLIST_ID) return
        val playlist = _uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
        val originalOrder = playlist.tracks.indices.toList()
        val order = PlaylistEditLogic.shiftSelection(originalOrder, selected, direction)
        if (order == originalOrder) return
        val newTracks = order.map { playlist.tracks[it] }
        _uiState.update { state ->
            state.copy(
                playlists = state.playlists.map {
                    if (it.id == playlistId) it.copy(tracks = newTracks) else it
                }
            )
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.setPlaylistTracks(app, playlistId, newTracks)
            }
            reloadPlaylists()
        }
    }

    fun moveTrackInPlaylist(playlistId: String, from: Int, to: Int) {
        val playlist = _uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
        if (from !in playlist.tracks.indices) return
        val target = to.coerceIn(0, playlist.tracks.lastIndex)
        if (from == target) return
        // Optimistisch aktualisieren, damit Drag & Drop sofort reagiert.
        val moved = AppDataOps.moveItem(playlist.tracks, from, target)
        _uiState.update { state ->
            state.copy(
                playlists = state.playlists.map {
                    if (it.id == playlistId) it.copy(tracks = moved) else it
                }
            )
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.moveTrack(app, playlistId, from, target)
            }
            reloadPlaylists()
        }
    }

    fun playPlaylistTrack(playlistId: String, index: Int) {
        val tracks = if (playlistId == ALL_SONGS_PLAYLIST_ID) {
            _uiState.value.localTracks.map { it.toTrack() }
        } else {
            _uiState.value.playlists.firstOrNull { it.id == playlistId }?.tracks ?: return
        }
        if (tracks.isEmpty() || index !in tracks.indices) {
            showTransient("Diese Playlist enthält noch keine Songs.")
            return
        }
        playback.playFromPlaylist(playlistId, tracks, index)
        _uiState.update {
            it.copy(showPlayer = true, showQueue = false, errorMessage = null)
        }
    }

    // --- Player / Warteschlange -------------------------------------------------

    fun onShowPlayer(show: Boolean) {
        if (show && playback.state.value.track == null) return
        _uiState.update {
            it.copy(
                showPlayer = show,
                showQueue = if (show) false else it.showQueue
            )
        }
    }

    fun onOpenQueue() {
        if (playback.state.value.queue.isEmpty()) {
            showTransient("Die Warteschlange ist leer.")
            return
        }
        _uiState.update { it.copy(showQueue = true, showPlayer = false) }
    }

    fun onCloseQueue(returnToPlayer: Boolean = true) {
        _uiState.update {
            it.copy(
                showQueue = false,
                showPlayer = returnToPlayer && playback.state.value.track != null
            )
        }
    }

    fun onQueueMove(from: Int, to: Int) = playback.moveQueueItem(from, to)

    fun onQueueRemove(index: Int) {
        val removed = playback.state.value.queue.getOrNull(index) ?: return
        playback.removeQueueItem(index)
        offerUndo("„${removed.title}“ aus der Warteschlange entfernt.") {
            playback.restoreQueueItem(index, removed)
        }
    }

    fun onQueuePlay(index: Int) = playback.playQueueAt(index)

    fun onQueueInsert(track: Track, index: Int) {
        if (playback.insertQueueTrack(track, index)) {
            showTransient("„${track.title}“ zur Warteschlange hinzugefügt.")
        } else {
            showTransient("„${track.title}“ ist bereits in der Warteschlange.")
        }
    }

    // --- Suche (nur einzelne Songs) + Playlist-Link-Import ----------------------

    fun onSongQueryChanged(value: String) {
        _uiState.update { it.copy(songQuery = value, searchMessage = null) }
    }

    fun onSearchSongsClicked() {
        val query = _uiState.value.songQuery.trim()
        if (query.isEmpty() || _uiState.value.isSearching) return
        if (_uiState.value.isOffline) {
            // Offline zeigt die Suche nur Heruntergeladenes (Filter im UI).
            _uiState.update { it.copy(searchMessage = null, errorMessage = null) }
            return
        }

        // Eingefuegter Spotify-/Deezer-Playlist-Link wird direkt importiert.
        if (PlaylistLinkParser.parse(query) != null) {
            _uiState.update { it.copy(songQuery = "", searchMessage = null) }
            importPlaylistLink(query)
            return
        }

        val history = (_uiState.value.searchHistory.filterNot { it.equals(query, ignoreCase = true) } + query)
            .takeLast(10)
        _uiState.update {
            it.copy(
                isSearching = true,
                searchResults = emptyList(),
                selectedSearchIds = emptySet(),
                searchHistory = history,
                searchMessage = null,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { YtDlpBridge.searchCandidates(query, limit = 15) }
            }
            val songs = outcome.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchResults = songs,
                    searchMessage = when {
                        songs.isNotEmpty() -> null
                        outcome.exceptionOrNull() != null ->
                            "Suche fehlgeschlagen: ${outcome.exceptionOrNull()?.message ?: "Netzwerkfehler"}"
                        else -> "Keine Songs gefunden."
                    }
                )
            }
        }
    }

    fun onHistoryClicked(query: String) {
        _uiState.update { it.copy(songQuery = query) }
        onSearchSongsClicked()
    }

    /** Aus geteiltem Text (ACTION_SEND): Playlist-Link importieren oder Song suchen. */
    fun onSharedLink(link: String) {
        val text = link.trim()
        if (text.isEmpty()) return
        if (PlaylistLinkParser.parse(text) != null) {
            _uiState.update {
                it.copy(
                    tab = AppTab.SEARCH,
                    songQuery = "",
                    searchMessage = null,
                    detailPlaylistId = null,
                    showQueue = false,
                    showPlayer = false
                )
            }
            importPlaylistLink(text)
        } else {
            _uiState.update {
                it.copy(
                    tab = AppTab.SEARCH,
                    songQuery = text,
                    searchMessage = null,
                    errorMessage = null,
                    detailPlaylistId = null,
                    showQueue = false,
                    showPlayer = false
                )
            }
            onSearchSongsClicked()
        }
    }

    fun importPlaylistLink(rawLink: String) {
        if (_uiState.value.isBusy) {
            showTransient("Es läuft bereits ein Download. Bitte warten oder abbrechen.")
            return
        }
        val link = PlaylistLinkParser.parse(rawLink)
        if (link == null) {
            _uiState.update {
                it.copy(
                    errorMessage = "Kein gültiger Spotify- oder Deezer-Playlist-Link.",
                    tab = AppTab.SEARCH,
                    detailPlaylistId = null,
                    showQueue = false,
                    showPlayer = false
                )
            }
            return
        }
        if (_uiState.value.isOffline) {
            showTransient("Kein Internet – Import nicht möglich.")
            return
        }
        wlanRuleBlockReason()?.let { reason ->
            showTransient(reason)
            return
        }
        val source: PlaylistSource = if (link.source == "deezer") DeezerRepository else SpotifyRepository
        _uiState.update {
            it.copy(detailPlaylistId = null, showQueue = false, showPlayer = false)
        }
        val format = _uiState.value.selectedFormat
        if (format == null) {
            _uiState.update {
                it.copy(
                    pendingImport = PendingImportRequest(link.source, link.playlistId, source, rawLink, true)
                )
            }
            return
        }
        startImport(link.source, link.playlistId, source, rawLink, format = format)
    }

    /**
     * Manueller Abgleich einer importierten Playlist mit ihrer Quelle:
     * noch fehlende Titel werden ergänzt, lokale Änderungen bleiben erhalten.
     */
    fun syncImportedPlaylist(playlist: Playlist) {
        if (!playlist.isImported) throw IllegalArgumentException("Nur importierte Playlists koennen abgeglichen werden.")
        if (_uiState.value.isOffline) {
            showTransient("Kein Internet – Abgleich nicht möglich.")
            return
        }
        wlanRuleBlockReason()?.let { reason ->
            showTransient(reason)
            return
        }
        val sourceId = playlist.sourcePlaylistId?.takeIf { it.isNotBlank() } ?: return
        val source: PlaylistSource = if (playlist.source == "deezer") DeezerRepository else SpotifyRepository
        val format = _uiState.value.selectedFormat
        if (format == null) {
            _uiState.update {
                it.copy(
                    pendingImport = PendingImportRequest(playlist.source, sourceId, source, "", false)
                )
            }
            return
        }
        startImport(
            sourceName = playlist.source,
            playlistId = sourceId,
            source = source,
            rawLink = "",
            addToHistory = false,
            format = format
        )
    }

    fun onSyncPlaylist(playlist: Playlist) {
        if (_uiState.value.isBusy) {
            showTransient("Es läuft bereits ein Download. Bitte warten oder abbrechen.")
            return
        }
        if (!playlist.isImported || playlist.sourcePlaylistId.isNullOrBlank()) {
            showTransient("Diese Playlist stammt nicht aus Spotify oder Deezer.")
            return
        }
        syncImportedPlaylist(playlist)
    }

    private fun startImport(
        sourceName: String,
        playlistId: String,
        source: PlaylistSource,
        rawLink: String,
        addToHistory: Boolean = true,
        format: AudioFormat
    ) {
        DownloadPolicy.blockReason(
            wlanOnly = _uiState.value.downloadWlanOnly,
            online = isOnline(app),
            onWifi = isOnWifi(app)
        )?.let { reason ->
            showTransient(reason)
            return
        }
        val history = if (addToHistory) {
            (_uiState.value.searchHistory.filterNot { it.equals(rawLink, ignoreCase = true) } + rawLink)
                .takeLast(10)
        } else {
            _uiState.value.searchHistory
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                progressCurrent = 0,
                progressTotal = 0,
                currentSong = null,
                statusLines = listOf("Playlist-Import gestartet..."),
                errorMessage = null,
                searchResults = emptyList(),
                searchMessage = null,
                searchHistory = history,
                showQueue = false
            )
        }
        syncCancelled = false
        val token = DownloadCancelToken()
        cancelToken = token
        SyncForegroundService.start(app, "Importiere Playlist...")
        syncJob = viewModelScope.launch {
            var importedId: String? = null
            var failure: String? = null
            try {
                importedId = withContext(Dispatchers.IO) {
                    PlaylistSyncManager.importPlaylist(
                        context = app,
                        source = source,
                        playlistId = playlistId,
                        sourceName = sourceName,
                        format = format,
                        cancelToken = token
                    ) { event -> appendEvent(event) }
                }
            } catch (e: DownloadCancelledException) {
                syncCancelled = true
                importedId = AppPlaylistStore.findPlaylistBySource(app, sourceName, playlistId)?.id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "Unbekannter Fehler"
                appendLine("Fehler: $failure")
                _uiState.update { it.copy(errorMessage = "Import fehlgeschlagen: $failure") }
            } finally {
                SyncForegroundService.stop(app)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                val cancelled = syncCancelled
                val id = importedId
                val failureMessage = failure
                viewModelScope.launch {
                    reloadPlaylists()
                    scanLibrary()
                    if (!cancelled && id != null) {
                        _uiState.update {
                            it.copy(detailPlaylistId = id, tab = AppTab.LIBRARY, showQueue = false)
                        }
                        if (failureMessage == null) {
                            val failedCount = _uiState.value.statusLines.count {
                                it.startsWith("Fehlgeschlagen")
                            }
                            if (failedCount > 0) {
                                _uiState.update {
                                    it.copy(
                                        errorMessage = "$failedCount Titel konnten nicht geladen werden. " +
                                            "Du kannst die Playlist jederzeit ergänzen."
                                    )
                                }
                            } else {
                                showTransient("Playlist importiert.")
                            }
                        }
                    } else if (cancelled) {
                        showTransient("Import abgebrochen.")
                    }
                }
            }
        }
    }

    /** Laedt einen einzelnen Suchtreffer mit gewaehltem Playlist-Ziel herunter. */
    fun downloadCandidate(
        candidate: MatchScorer.Candidate,
        targetPlaylistId: String?,
        newPlaylistName: String?
    ) {
        val trimmedNewName = newPlaylistName?.trim()
        if (trimmedNewName != null && trimmedNewName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Bitte einen Namen für die neue Playlist eingeben.") }
            return
        }
        if (targetPlaylistId != null &&
            _uiState.value.playlists.none { it.id == targetPlaylistId }
        ) {
            _uiState.update { it.copy(errorMessage = "Ziel-Playlist wurde nicht gefunden.") }
            return
        }
        val format = _uiState.value.selectedFormat
        if (format == null) {
            _uiState.update {
                it.copy(
                    pendingSingleDownload = PendingSingleDownload(
                        candidate, targetPlaylistId, trimmedNewName
                    )
                )
            }
            return
        }
        val block = DownloadPolicy.blockReason(
            wlanOnly = _uiState.value.downloadWlanOnly,
            online = isOnline(app),
            onWifi = isOnWifi(app)
        )
        if (block != null) {
            showTransient(block)
            return
        }
        enqueueDownloads(listOf(candidate), targetPlaylistId, trimmedNewName, format)
    }

    /** Bricht den laufenden Import/Download ab; bereits geladene Songs bleiben erhalten. */
    fun cancelSync() {
        if (!_uiState.value.isBusy) return
        syncCancelled = true
        queueStopRequested = true
        cancelToken?.cancel()
        SyncForegroundService.stop(app)
        appendLine("Abgebrochen.")
        _uiState.update { it.copy(isBusy = false, currentSong = null) }
    }

    // --- Persistente Download-Warteschlange -------------------------------------

    /** Fuegt Suchergebnisse (einzeln oder Mehrfachauswahl) zur Warteschlange hinzu. */
    private fun enqueueDownloads(
        candidates: List<MatchScorer.Candidate>,
        targetPlaylistId: String?,
        newPlaylistName: String?,
        format: AudioFormat
    ) {
        if (candidates.isEmpty()) return
        val newItems = candidates.map { candidate ->
            val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
            DownloadQueueItem(
                id = "dq_" + UUID.randomUUID().toString().replace("-", "").take(12),
                videoId = candidate.videoId,
                title = parsed.title.ifBlank { candidate.title.trim() }.ifBlank { "Unbekannter Titel" },
                artist = parsed.artist.trim(),
                durationMs = (candidate.durationSec ?: 0).toLong() * 1000L,
                url = candidate.url.ifBlank { "https://www.youtube.com/watch?v=${candidate.videoId}" },
                channel = candidate.channel,
                format = format,
                targetPlaylistId = targetPlaylistId,
                newPlaylistName = newPlaylistName?.takeIf { it.isNotBlank() }
            )
        }
        _uiState.update { state ->
            val existing = state.downloadQueue
            state.copy(
                downloadQueue = existing + newItems,
                selectedSearchIds = emptySet(),
                searchMessage = null,
                errorMessage = null
            )
        }
        persistQueue()
        processDownloadQueue()
    }

    private fun persistQueue() {
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(queueIoLock) {
                DownloadQueueStore.save(app, _uiState.value.downloadQueue)
            }
        }
    }

    private fun updateQueueItem(
        id: String,
        persist: Boolean = false,
        transform: (DownloadQueueItem) -> DownloadQueueItem
    ) {
        _uiState.update { state ->
            state.copy(
                downloadQueue = state.downloadQueue.map { if (it.id == id) transform(it) else it }
            )
        }
        if (persist) persistQueue()
    }

    private fun processDownloadQueue() {
        if (queueJob?.isActive == true) return
        if (_uiState.value.downloadQueue.none { it.state == DownloadState.QUEUED }) return
        queueStopRequested = false
        queueJob = viewModelScope.launch {
            while (!queueStopRequested) {
                val next = _uiState.value.downloadQueue.firstOrNull { it.state == DownloadState.QUEUED }
                    ?: break
                val block = DownloadPolicy.blockReason(
                    wlanOnly = _uiState.value.downloadWlanOnly,
                    online = isOnline(app),
                    onWifi = isOnWifi(app)
                )
                if (block != null) {
                    showTransient(block)
                    break
                }
                runQueueItem(next)
            }
            _uiState.update { it.copy(isBusy = false, currentSong = null, currentItemProgress = 0f) }
            SyncForegroundService.stop(app)
        }
    }

    private suspend fun runQueueItem(item: DownloadQueueItem) {
        val candidate = MatchScorer.Candidate(
            videoId = item.videoId,
            title = item.title,
            durationSec = (item.durationMs / 1000L).toInt().takeIf { it > 0 },
            url = item.url,
            channel = item.channel
        )
        val token = DownloadCancelToken()
        cancelToken = token
        updateQueueItem(item.id, persist = true) {
            it.copy(state = DownloadState.RUNNING, progress = 0f, error = null)
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                progressCurrent = 0,
                progressTotal = 1,
                currentSong = null,
                currentItemProgress = 0f,
                errorMessage = null
            )
        }
        SyncForegroundService.start(app, "Lade ${item.title}...")
        try {
            val track = withContext(Dispatchers.IO) {
                PlaylistSyncManager.downloadCandidate(
                    context = app,
                    candidate = candidate,
                    format = item.format,
                    cancelToken = token
                ) { event -> handleQueueEvent(item.id, event) }
            }
            withContext(Dispatchers.IO) {
                val latest = _uiState.value.downloadQueue.firstOrNull { it.id == item.id }
                val targetId = latest?.targetPlaylistId ?: latest?.newPlaylistName?.let { name ->
                    val created = AppPlaylistStore.createPlaylist(app, name)
                    created.id
                }
                if (targetId != null) {
                    AppPlaylistStore.addTracks(app, targetId, listOf(track))
                } else {
                    AppPlaylistStore.putMeta(app, track)
                }
            }
            _uiState.update { state ->
                state.copy(downloadQueue = state.downloadQueue.filterNot { it.id == item.id })
            }
            persistQueue()
            appendLine("Fertig: ${track.title}")
            reloadPlaylists()
            scanLibrary()
            showTransient("„${track.title}“ heruntergeladen.")
        } catch (e: DownloadCancelledException) {
            updateQueueItem(item.id, persist = true) {
                it.copy(state = DownloadState.FAILED, error = "Abgebrochen", progress = 0f)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message ?: "Unbekannter Fehler"
            updateQueueItem(item.id, persist = true) {
                it.copy(state = DownloadState.FAILED, error = message, progress = 0f)
            }
            appendLine("Fehlgeschlagen: ${item.title} ($message)")
        }
    }

    private fun handleQueueEvent(itemId: String, event: SyncEvent) {
        when (event) {
            is SyncEvent.SongStatus -> {
                val progress = when {
                    event.phase == SyncEvent.SongStatus.Phase.FERTIG -> 1f
                    event.phase == SyncEvent.SongStatus.Phase.KONVERTIEREN -> 0.95f
                    event.totalBytes > 0L ->
                        (event.downloadedBytes.toFloat() / event.totalBytes.toFloat()).coerceIn(0f, 0.94f)
                    else -> 0f
                }
                if (progress > 0f) {
                    updateQueueItem(itemId, persist = false) { it.copy(progress = progress) }
                    _uiState.update { it.copy(currentItemProgress = progress) }
                }
                appendEvent(event)
            }
            else -> appendEvent(event)
        }
    }

    /** Alle fehlgeschlagenen Downloads erneut in die Warteschlange stellen und starten. */
    fun retryFailedDownloads() {
        if (_uiState.value.downloadQueue.none { it.state == DownloadState.FAILED }) return
        _uiState.update { state ->
            state.copy(downloadQueue = state.downloadQueue.map { item ->
                if (item.state == DownloadState.FAILED) {
                    item.copy(state = DownloadState.QUEUED, error = null, progress = 0f)
                } else item
            })
        }
        persistQueue()
        processDownloadQueue()
    }

    /** Wartende Auftraege fortsetzen (z. B. nach Abbruch oder Netzwerkwechsel). */
    fun resumeDownloadQueue() {
        if (_uiState.value.isBusy) return
        if (_uiState.value.downloadQueue.none { it.state == DownloadState.QUEUED }) return
        processDownloadQueue()
    }

    fun removeDownloadItem(id: String) {
        if (_uiState.value.downloadQueue.any { it.id == id && it.state == DownloadState.RUNNING }) return
        _uiState.update { state ->
            state.copy(downloadQueue = state.downloadQueue.filterNot { it.id == id })
        }
        persistQueue()
    }

    /** Entfernt alle nicht laufenden Eintraege aus der Download-Warteschlange. */
    fun clearDownloadQueue() {
        _uiState.update { state ->
            state.copy(downloadQueue = state.downloadQueue.filter { it.state == DownloadState.RUNNING })
        }
        persistQueue()
    }

    // --- Suchergebnis-Mehrfachauswahl -------------------------------------------

    fun onToggleSearchSelection(videoId: String) {
        _uiState.update { state ->
            val selected = state.selectedSearchIds
            state.copy(
                selectedSearchIds = if (videoId in selected) selected - videoId else selected + videoId
            )
        }
    }

    fun onClearSearchSelection() {
        _uiState.update { it.copy(selectedSearchIds = emptySet()) }
    }

    /** Startet den Download der ausgewaehlten Suchergebnisse (ggf. nach Formatwahl). */
    fun downloadSelectedCandidates(targetPlaylistId: String?, newPlaylistName: String?) {
        val state = _uiState.value
        val candidates = state.searchResults.filter { it.videoId in state.selectedSearchIds }
        if (candidates.isEmpty()) {
            showTransient("Keine Suchergebnisse ausgewählt.")
            return
        }
        val trimmedNewName = newPlaylistName?.trim()
        if (trimmedNewName != null && trimmedNewName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Bitte einen Namen für die neue Playlist eingeben.") }
            return
        }
        if (targetPlaylistId != null && state.playlists.none { it.id == targetPlaylistId }) {
            _uiState.update { it.copy(errorMessage = "Ziel-Playlist wurde nicht gefunden.") }
            return
        }
        val format = state.selectedFormat
        if (format == null) {
            _uiState.update {
                it.copy(
                    pendingMultiDownload = PendingMultiDownload(
                        candidates, targetPlaylistId, trimmedNewName
                    )
                )
            }
            return
        }
        val block = DownloadPolicy.blockReason(
            wlanOnly = state.downloadWlanOnly,
            online = isOnline(app),
            onWifi = isOnWifi(app)
        )
        if (block != null) {
            showTransient(block)
            return
        }
        enqueueDownloads(candidates, targetPlaylistId, trimmedNewName, format)
    }

    // --- Rueckgaengig -----------------------------------------------------------

    private fun offerUndo(message: String, undo: () -> Unit) {
        pendingUndo = undo
        _uiState.update { it.copy(undoPrompt = message) }
    }

    fun onUndo() {
        val action = pendingUndo
        pendingUndo = null
        _uiState.update { it.copy(undoPrompt = null) }
        if (action != null) {
            action()
            showTransient("Rückgängig gemacht.")
        }
    }

    fun onUndoPromptDismissed() {
        pendingUndo = null
        _uiState.update { it.copy(undoPrompt = null) }
    }

    // --- Export / Import (lokale JSON-Sicherung) --------------------------------

    /** Schreibt den kompletten App-Datenbestand als JSON in die gewaehlte Datei. */
    fun exportAppData(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val data = AppPlaylistStore.load(app)
                    val json = AppStoreCodec.encode(data)
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Datei kann nicht geschrieben werden.")
                    data.playlists.size
                }
            }
            result.onSuccess { count ->
                showTransient("$count Playlists exportiert.")
            }.onFailure { error ->
                _uiState.update {
                    it.copy(errorMessage = "Export fehlgeschlagen: ${error.message ?: "Unbekannter Fehler"}")
                }
            }
        }
    }

    /** Liest eine JSON-Sicherung und fuehrt Playlists/Metadaten lokal zusammen. */
    fun importAppData(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = app.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes().toString(Charsets.UTF_8)
                    } ?: error("Datei kann nicht gelesen werden.")
                    val imported = AppStoreCodec.decode(text)
                    if (imported.playlists.isEmpty() && imported.trackMeta.isEmpty()) {
                        error("Keine gültigen Playlist-Daten gefunden.")
                    }
                    AppPlaylistStore.update(app) { data -> AppDataOps.mergeImported(data, imported) }
                    imported.playlists.size
                }
            }
            result.onSuccess { count ->
                reloadPlaylists()
                scanLibrary()
                showTransient("$count Playlists importiert.")
            }.onFailure { error ->
                _uiState.update {
                    it.copy(errorMessage = "Import fehlgeschlagen: ${error.message ?: "Unbekannter Fehler"}")
                }
            }
        }
    }

    // --- Einstellungen ----------------------------------------------------------

    fun onFormatSelected(format: AudioFormat?) {
        prefs().edit()
            .putString(KEY_DEFAULT_FORMAT, format?.name ?: "NONE")
            .apply()
        _uiState.update { it.copy(selectedFormat = format) }
    }

    /**
     * Format im Dialog gewählt: wird neues Standardformat, danach wird
     * nicht mehr gefragt (bis in den Einstellungen wieder „Keines“ steht).
     */
    fun onDownloadFormatChosen(format: AudioFormat) {
        onFormatSelected(format)
        val import = _uiState.value.pendingImport
        val single = _uiState.value.pendingSingleDownload
        val multi = _uiState.value.pendingMultiDownload
        _uiState.update {
            it.copy(pendingImport = null, pendingSingleDownload = null, pendingMultiDownload = null)
        }
        when {
            import != null -> startImport(
                sourceName = import.sourceName,
                playlistId = import.playlistId,
                source = import.source,
                rawLink = import.rawLink,
                addToHistory = import.addToHistory,
                format = format
            )
            single != null -> downloadCandidate(
                single.candidate,
                single.targetPlaylistId,
                single.newPlaylistName
            )
            multi != null -> downloadSelectedCandidates(
                multi.targetPlaylistId,
                multi.newPlaylistName
            )
        }
    }

    fun onDownloadFormatDismissed() {
        _uiState.update {
            it.copy(pendingImport = null, pendingSingleDownload = null, pendingMultiDownload = null)
        }
    }

    fun onFadeEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_FADE_ENABLED, enabled).apply()
        playback.setFadeSeconds(if (enabled) _uiState.value.fadeSeconds else 0)
        _uiState.update { it.copy(fadeEnabled = enabled) }
    }

    fun onFadeChanged(seconds: Int) {
        val value = seconds.coerceIn(0, 10)
        prefs().edit().putInt(KEY_FADE_SECONDS, value).apply()
        playback.setFadeSeconds(if (_uiState.value.fadeEnabled) value else 0)
        _uiState.update { it.copy(fadeSeconds = value) }
    }

    private fun persistEqState() {
        val fx = AudioFx.state.value
        prefs().edit()
            .putBoolean(KEY_EQ_ENABLED, fx.enabled)
            .putInt(KEY_EQ_PRESET, fx.presetIndex)
            .putInt(KEY_EQ_BASS, fx.bassStrength)
            .putString(KEY_EQ_BANDS, fx.bandLevels.joinToString(","))
            .putString(KEY_EQ_CUSTOM_PRESETS, EqPresetCodec.encode(fx.customPresets))
            .putBoolean(KEY_LOUDNESS, fx.loudnessNormalization)
            .apply()
    }

    fun onEqBandChanged(band: Int, level: Short) {
        AudioFx.setBandLevel(band, level)
        persistEqState()
    }

    fun onEqEnabled(enabled: Boolean) {
        AudioFx.setEnabled(enabled)
        prefs().edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun onEqPreset(index: Int) {
        AudioFx.setPreset(index)
        persistEqState()
    }

    fun onBassChanged(strength: Int) {
        AudioFx.setBass(strength)
        persistEqState()
    }

    /** Speichert die aktuellen EQ-Baender als eigenes Preset; leerer Name = abgelehnt. */
    fun onSaveEqPreset(name: String): Boolean {
        val saved = AudioFx.saveCustomPreset(name)
        if (saved) persistEqState()
        return saved
    }

    /** Loescht ein eigenes Preset (Index in der kombinierten Preset-Liste). */
    fun onDeleteEqPreset(index: Int): Boolean {
        val customIndex = index - TenBandEqSpec.PRESETS.size
        if (customIndex < 0) return false
        val deleted = AudioFx.deleteCustomPreset(customIndex)
        if (deleted) persistEqState()
        return deleted
    }

    fun onLoudnessNormalizationChanged(enabled: Boolean) {
        AudioFx.setLoudnessNormalization(enabled)
        prefs().edit().putBoolean(KEY_LOUDNESS, enabled).apply()
    }

    // --- Profil (nur lokaler Anzeigename) ---------------------------------------

    fun onProfileNameEdited() {
        if (_uiState.value.profileError != null) {
            _uiState.update { it.copy(profileError = null) }
        }
    }

    fun saveLocalProfile(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(profileError = "Bitte einen Namen eingeben.") }
            return
        }
        prefs().edit().putString(KEY_PROFILE_NAME, trimmed).apply()
        _uiState.update { it.copy(profileName = trimmed, profileError = null) }
    }

    // --- Navigation -------------------------------------------------------------

    fun onTabSelected(tab: AppTab) {
        _uiState.update {
            it.copy(
                tab = tab,
                detailPlaylistId = if (tab == AppTab.START || tab == AppTab.SEARCH || tab == AppTab.SETTINGS)
                    null else it.detailPlaylistId,
                showQueue = false,
                showAllSongs = false
            )
        }
    }

    // --- intern -----------------------------------------------------------------

    private fun appendLine(line: String) {
        _uiState.update { state ->
            val lines = (state.statusLines + line).takeLast(MAX_STATUS_LINES)
            state.copy(statusLines = lines)
        }
    }

    private fun appendEvent(event: SyncEvent) {
        when (event) {
            is SyncEvent.Status -> {
                appendLine(event.message)
                SyncForegroundService.update(app, event.message)
            }
            is SyncEvent.SongStatus -> {
                val isProgressTick = event.phase == SyncEvent.SongStatus.Phase.LADEN &&
                    event.downloadedBytes > 0L
                if (!isProgressTick) {
                    appendLine("(${event.index}/${event.total}) ${event.title} - ${event.phase.label}")
                    SyncForegroundService.update(
                        app,
                        "(${event.index}/${event.total}) ${event.title}"
                    )
                }
                val fraction = if (event.totalBytes > 0L) {
                    (event.downloadedBytes.toFloat() / event.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else null
                _uiState.update {
                    it.copy(
                        progressCurrent = event.index,
                        progressTotal = event.total,
                        currentSong = buildString {
                            append("${event.title} - ${event.phase.label}")
                            if (fraction != null) {
                                append(" (").append((fraction * 100).toInt()).append(" %)")
                            }
                        },
                        currentItemProgress = when {
                            event.phase == SyncEvent.SongStatus.Phase.FERTIG -> 1f
                            fraction != null -> fraction
                            else -> it.currentItemProgress
                        }
                    )
                }
            }
            SyncEvent.Finished -> appendLine("Fertig.")
        }
    }

    private fun showTransient(message: String) {
        _uiState.update { it.copy(transientMessage = message) }
        transientJob?.cancel()
        transientJob = viewModelScope.launch {
            delay(3_500)
            _uiState.update { state ->
                if (state.transientMessage == message) state.copy(transientMessage = null) else state
            }
        }
    }

    private fun prefs() = app.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)

    private fun loadDefaultFormat(): AudioFormat? {
        val stored = prefs().getString(KEY_DEFAULT_FORMAT, null)
        if (stored == "NONE") return null
        // Kein Eintrag oder altes "ORIGINAL": Standard ist MP3.
        return AudioFormat.entries.firstOrNull { it.name == stored } ?: AudioFormat.MP3
    }
}
