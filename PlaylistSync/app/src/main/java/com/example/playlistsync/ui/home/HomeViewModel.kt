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
import com.example.playlistsync.storage.AppDataOps
import com.example.playlistsync.model.ALL_SONGS_PLAYLIST_ID
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.LastPlayed
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.model.Track
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.LocalLibrary
import com.example.playlistsync.storage.StorageManager
import com.example.playlistsync.sync.DownloadPolicy
import com.example.playlistsync.sync.PlaylistSyncManager
import com.example.playlistsync.sync.SyncForegroundService
import com.example.playlistsync.system.BluetoothAutoStart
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

data class HomeUiState(
    /** Standardformat; null = "Keines" (bei jedem Download einmal fragen). */
    val selectedFormat: AudioFormat? = AudioFormat.MP3,
    val pendingImport: PendingImportRequest? = null,
    val pendingSingleDownload: PendingSingleDownload? = null,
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
            savedBandLevels = savedBands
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
            // gespielten Playlist aufgebaut; der letzte Titel startet automatisch.
            playback.restoreAndPlay(last.contextId, contextTracks, lastTrack)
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
            playback.restoreAndPlay(last.contextId, contextTracks, lastTrack)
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
                    scanMessage = scan.error ?: "${tracks.size} Songs im Musikordner gefunden",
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
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AppPlaylistStore.removeTrackAt(app, playlistId, index)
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

    fun onQueueRemove(index: Int) = playback.removeQueueItem(index)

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
                        format = format
                    ) { event -> appendEvent(event) }
                }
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
        if (_uiState.value.isBusy) {
            showTransient("Es läuft bereits ein Download. Bitte warten oder abbrechen.")
            return
        }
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
        startSingleDownload(candidate, targetPlaylistId, trimmedNewName, format)
    }

    private fun startSingleDownload(
        candidate: MatchScorer.Candidate,
        targetPlaylistId: String?,
        trimmedNewName: String?,
        format: AudioFormat
    ) {
        val blockReason = DownloadPolicy.blockReason(
            wlanOnly = _uiState.value.downloadWlanOnly,
            online = isOnline(app),
            onWifi = isOnWifi(app)
        )
        if (blockReason != null) {
            showTransient(blockReason)
            return
        }
        _uiState.update {
            it.copy(
                isBusy = true,
                progressCurrent = 0,
                progressTotal = 1,
                currentSong = null,
                statusLines = listOf("Song-Download gestartet..."),
                errorMessage = null,
                searchMessage = null
            )
        }
        syncCancelled = false
        SyncForegroundService.start(app, "Lade Song...")
        syncJob = viewModelScope.launch {
            var downloaded: Track? = null
            var createdNewPlaylist = false
            try {
                val track = withContext(Dispatchers.IO) {
                    PlaylistSyncManager.downloadCandidate(
                        context = app,
                        candidate = candidate,
                        format = format
                    ) { event -> appendEvent(event) }
                }
                downloaded = track
                withContext(Dispatchers.IO) {
                    when {
                        trimmedNewName != null -> {
                            val created = AppPlaylistStore.createPlaylist(app, trimmedNewName)
                            AppPlaylistStore.addTracks(app, created.id, listOf(track))
                            createdNewPlaylist = true
                        }
                        targetPlaylistId != null -> {
                            AppPlaylistStore.addTracks(app, targetPlaylistId, listOf(track))
                        }
                        else -> AppPlaylistStore.putMeta(app, track)
                    }
                }
                appendLine("Fertig.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Unbekannter Fehler"
                appendLine("Fehler: $message")
                _uiState.update { it.copy(errorMessage = "Download fehlgeschlagen: $message") }
            } finally {
                SyncForegroundService.stop(app)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                val cancelled = syncCancelled
                val resultTrack = downloaded
                val newPlaylist = createdNewPlaylist
                viewModelScope.launch {
                    reloadPlaylists()
                    scanLibrary()
                    if (!cancelled && resultTrack != null) {
                        val targetName = trimmedNewName
                            ?: targetPlaylistId?.let { id ->
                                _uiState.value.playlists.firstOrNull { it.id == id }?.name
                            }
                        showTransient(
                            when {
                                newPlaylist && targetName != null ->
                                    "Song heruntergeladen und Playlist „$targetName“ erstellt."
                                targetName != null ->
                                    "Song zu „$targetName“ hinzugefügt."
                                else -> "Song heruntergeladen – im Musikordner gespeichert."
                            }
                        )
                    } else if (cancelled) {
                        showTransient("Download abgebrochen.")
                    }
                }
            }
        }
    }

    /** Bricht den laufenden Import/Download ab; bereits geladene Songs bleiben erhalten. */
    fun cancelSync() {
        if (!_uiState.value.isBusy) return
        syncCancelled = true
        syncJob?.cancel()
        SyncForegroundService.stop(app)
        appendLine("Abgebrochen.")
        _uiState.update { it.copy(isBusy = false, currentSong = null) }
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
        _uiState.update { it.copy(pendingImport = null, pendingSingleDownload = null) }
        when {
            import != null -> startImport(
                sourceName = import.sourceName,
                playlistId = import.playlistId,
                source = import.source,
                rawLink = import.rawLink,
                addToHistory = import.addToHistory,
                format = format
            )
            single != null -> {
                if (!_uiState.value.isBusy) {
                    startSingleDownload(
                        single.candidate,
                        single.targetPlaylistId,
                        single.newPlaylistName,
                        format
                    )
                }
            }
        }
    }

    fun onDownloadFormatDismissed() {
        _uiState.update { it.copy(pendingImport = null, pendingSingleDownload = null) }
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
                appendLine("(${event.index}/${event.total}) ${event.title} - ${event.phase.label}")
                SyncForegroundService.update(
                    app,
                    "(${event.index}/${event.total}) ${event.title}"
                )
                _uiState.update {
                    it.copy(
                        progressCurrent = event.index,
                        progressTotal = event.total,
                        currentSong = "${event.title} - ${event.phase.label}"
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
