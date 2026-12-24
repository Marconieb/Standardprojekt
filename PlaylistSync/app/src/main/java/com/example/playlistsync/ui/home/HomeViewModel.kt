package com.example.playlistsync.ui.home

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.deezer.DeezerRepository
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.model.LocalPlaylistSummary
import com.example.playlistsync.model.PlaylistLink
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.RecommendationFilter
import com.example.playlistsync.model.RecommendedTrack
import com.example.playlistsync.model.RemotePlaylistSummary
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.model.TrackMetadata
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.player.ListeningHistory
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.player.RadioRecommender
import com.example.playlistsync.player.toIndexedTrack
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.StorageManager
import com.example.playlistsync.sync.PlaylistSyncManager
import com.example.playlistsync.sync.SyncForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
private const val KEY_STORAGE_FOLDER = "storage_folder"

// Entfernte Konto-/Login-Schluessel: werden beim Start einmalig bereinigt.
private const val LEGACY_PROFILE_EMAIL = "profile_email"
private const val LEGACY_PROFILE_PICTURE = "profile_picture"
private const val LEGACY_ACCOUNT_EMAIL = "account_email"
private const val LEGACY_ACCOUNT_SALT = "account_salt"
private const val LEGACY_ACCOUNT_HASH = "account_hash"
private const val LEGACY_LAST_LINK = "last_link"

/** Detail-Ansicht einer bereits heruntergeladenen Playlist (Screen 3). */
data class PlaylistDetailState(
    val folderName: String,
    val name: String,
    val spotifyPlaylistId: String,
    val lastSynced: String,
    val tracks: List<IndexedTrack>,
    /** IDs der aktuellen Spotify-Playlist; null = noch nicht geladen oder Fehler. */
    val remoteIds: Set<String>? = null,
    val isLoadingRemote: Boolean = false,
    val remoteError: String? = null,
    val source: String = "spotify",
    val coverUrl: String? = null
)

/** Bottom-Navigation und Menue-Seiten der App (Spotify-Stil). */
enum class AppTab(val label: String) {
    START("Home"),
    SEARCH("Suche"),
    LIBRARY("Bibliothek"),
    PROFILE("Profil"),
    SETTINGS("Einstellungen")
}

data class HomeUiState(
    val selectedFormat: AudioFormat = AudioFormat.MP3,
    val hasStorageFolder: Boolean = false,
    val storageFolder: String? = null,
    val localPlaylists: List<LocalPlaylistSummary> = emptyList(),
    val playlistFilter: String = "",
    val tab: AppTab = AppTab.START,
    val showPlayer: Boolean = false,
    val isBusy: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val currentSong: String? = null,
    val statusLines: List<String> = emptyList(),
    val errorMessage: String? = null,
    val detailPlaylist: PlaylistDetailState? = null,
    // Lokales Profil: nur ein Anzeigename, kein Konto/Login.
    val profileName: String? = null,
    val profileError: String? = null,
    /** Ueberblendung zwischen Songs in Sekunden. */
    val fadeSeconds: Int = 3,
    val fadeEnabled: Boolean = true,
    // Online-Suche (Songs, Playlists, Bands) und Playlist-Link-Import
    val songQuery: String = "",
    val searchResults: List<MatchScorer.Candidate> = emptyList(),
    val searchPlaylists: List<RemotePlaylistSummary> = emptyList(),
    val isSearching: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    /** Filter fuer die Online-Suche: 0=Alle, 1=Songs, 2=Playlists, 3=Bands. */
    val searchFilter: Int = 0,
    /** Aus Suchtreffern/Deezer extrahierte Interpreten/Bands. */
    val searchArtists: List<String> = emptyList(),
    /** Ausklappbare Status-/Log-Liste (standardmaessig versteckt). */
    val showStatusPanel: Boolean = false,
    /** Online-Wiedergabe aktiv (Radio/Vorschlaege) oder Offline-Modus. */
    val onlineMode: Boolean = true,
    /** Geschmacksnahe Online-Vorschlaege fuer die Startseite. */
    val homeSuggestions: List<RecommendedTrack> = emptyList(),
    val isLoadingSuggestions: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            selectedFormat = loadDefaultFormat(),
            profileName = prefs().getString(KEY_PROFILE_NAME, null)
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** Laufender Sync (Download oder Einzel-Retry) - Grundlage fuer Abbrechen. */
    private var syncJob: Job? = null

    /** Zentraler Player aus der Application - ueberlebt Screen-Wechsel. */
    val playback: PlaybackController = (application as PlaylistSyncApp).playback
    val playbackState: StateFlow<PlaybackState> = playback.state

    /** Schuetzt vor parallelen Radio-Wellen-Ladevorgaengen. */
    private var isLoadingNextWave = false

    /** Aufeinanderfolgende fehlgeschlagene Online-Streams (fuer Fallback). */
    private var onlineFailureStreak = 0

    /** Generation fuer Online-Startwuensche: schnelle Mehrfachklicks brechen aeltere ab. */
    private var playRequestGeneration = 0

    init {
        // Gespeicherte Audio-Einstellungen anwenden.
        val fadeEnabled = prefs().getBoolean(KEY_FADE_ENABLED, true)
        val fade = prefs().getInt(KEY_FADE_SECONDS, 3).coerceIn(0, 10)
        playback.setFadeSeconds(if (fadeEnabled) fade else 0)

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

        // Automatischer App-Musikordner; in Einstellungen aenderbar.
        val storedFolder = prefs().getString(KEY_STORAGE_FOLDER, null)
            ?: StorageManager.defaultMusicFolderPath(application)
        _uiState.update {
            it.copy(
                fadeSeconds = fade,
                fadeEnabled = fadeEnabled,
                hasStorageFolder = true,
                storageFolder = storedFolder
            )
        }

        playback.onOnlineQueueEnd = { loadNextRadioWave() }
        playback.onOnlineStreamFailed = { handleOnlineStreamFailed() }
        playback.onOnlineTrackStarted = { onlineFailureStreak = 0 }
        playback.onLocalTrackMissing = { track -> onLocalTrackMissing(track) }

        refreshLocalPlaylists()
        loadHomeSuggestions()
    }

    /** Prueft, ob eine Internetverbindung verfuegbar ist. */
    private fun hasInternet(): Boolean {
        val cm = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // --- Online-Radio / Vorschlaege -------------------------------------------

    /**
     * Ende der Online-Queue: naechste Welle passend zum zuletzt gehoerten Titel
     * und zur Hoer-Historie laden (statt immer derselben Charts).
     */
    private fun loadNextRadioWave() {
        if (isLoadingNextWave) return
        if (!hasInternet()) {
            fallbackToOffline("Keine Internetverbindung")
            return
        }
        val stateNow = playback.state.value
        val last = stateNow.queue.getOrNull(stateNow.queueIndex) ?: stateNow.track ?: return
        val generation = playRequestGeneration
        val seedId = last.spotifyTrackId
        isLoadingNextWave = true
        viewModelScope.launch {
            try {
                val recommendations = runCatching {
                    RadioRecommender.recommendationsForSeed(
                        title = last.title,
                        artist = last.artist,
                        videoId = last.youtubeId,
                        count = 8
                    )
                }.getOrDefault(emptyList())
                if (generation != playRequestGeneration) return@launch
                val current = playback.state.value
                // Abbrechen, wenn der Nutzer inzwischen etwas anderes gestartet/gestoppt hat.
                if (current.folderName != "online" || current.track?.spotifyTrackId != seedId) {
                    return@launch
                }
                if (recommendations.isEmpty()) {
                    fallbackToOffline("Keine passenden neuen Titel gefunden")
                    return@launch
                }
                val tracks = recommendations.mapIndexed { index, rec -> rec.toIndexedTrack(index) }
                onlineFailureStreak = 0
                playback.playOnlineQueue(tracks, 0)
                _uiState.update { it.copy(showPlayer = true, onlineMode = true) }
            } finally {
                isLoadingNextWave = false
            }
        }
    }

    /** Ein Online-Stream war nicht aufloesbar: naechsten Titel versuchen, sonst offline. */
    private fun handleOnlineStreamFailed() {
        val s = playback.state.value
        if (onlineFailureStreak < 2 && s.queueIndex + 1 < s.queue.size) {
            onlineFailureStreak++
            appendLine("Online-Titel nicht verfuegbar - naechster Titel wird versucht.")
            playback.next()
        } else {
            onlineFailureStreak = 0
            fallbackToOffline("Online-Wiedergabe nicht moeglich")
        }
    }

    /** Kein Netz oder Stream fehlgeschlagen: automatisch auf lokale Songs wechseln. */
    private fun fallbackToOffline(reason: String) {
        val local = _uiState.value.localPlaylists.firstOrNull { it.trackCount > 0 }
        if (local == null) {
            playback.stop()
            _uiState.update {
                it.copy(
                    showPlayer = false,
                    onlineMode = false,
                    errorMessage = "$reason. Keine lokalen Songs vorhanden - " +
                        "lade zuerst in der Suche eine Playlist."
                )
            }
            return
        }
        viewModelScope.launch {
            val context = getApplication<Application>()
            val detail = withContext(Dispatchers.IO) { AppPlaylistStore.find(context, local.folderName) }
            if (detail == null) {
                playback.stop()
                _uiState.update {
                    it.copy(showPlayer = false, errorMessage = "$reason. Lokale Playlist nicht lesbar.")
                }
                return@launch
            }
            val tracks = detail.safeTracks.toList()
            if (tracks.isEmpty()) {
                playback.stop()
                _uiState.update {
                    it.copy(showPlayer = false, errorMessage = "$reason. Keine lokalen Songs vorhanden.")
                }
                return@launch
            }
            playback.playQueue(tracks, 0, detail.safeId)
            _uiState.update { it.copy(onlineMode = false, showPlayer = true, errorMessage = null) }
            appendLine("$reason - spiele lokale Playlist '${detail.safeName}'.")
        }
    }

    /** Geschmacks-Seeds: zuletzt gehoerte Interpreten + haeufigste Interpreten der Bibliothek. */
    private suspend fun buildTasteSeeds(): List<String> {
        val context = getApplication<Application>()
        val recent = withContext(Dispatchers.IO) { ListeningHistory.recentArtists(4) }
        val libraryArtists = withContext(Dispatchers.IO) {
            AppPlaylistStore.load(context)
                .flatMap { it.safeTracks }
                .mapNotNull { track ->
                    track.artist.trim().takeIf { !RecommendationFilter.isPlaceholderArtist(it) }
                }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
        }
        return (recent + libraryArtists)
            .distinctBy { RecommendationFilter.normalize(it) }
            .take(6)
    }

    /** Laedt geschmacksnahe Online-Vorschlaege fuer die Startseite (nicht immer dieselben). */
    fun loadHomeSuggestions() {
        if (_uiState.value.isLoadingSuggestions) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSuggestions = true) }
            try {
                val seeds = buildTasteSeeds()
                val recommendations = runCatching {
                    RadioRecommender.homeRecommendations(seeds, count = 10)
                }.getOrDefault(emptyList())
                _uiState.update { it.copy(homeSuggestions = recommendations) }
            } finally {
                _uiState.update { it.copy(isLoadingSuggestions = false) }
            }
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

    // --- Equalizer -------------------------------------------------------------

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

    fun onTabSelected(tab: AppTab) {
        _uiState.update { it.copy(tab = tab) }
        if (tab == AppTab.START) loadHomeSuggestions()
    }

    fun onShowPlayer(show: Boolean) {
        _uiState.update { it.copy(showPlayer = show) }
    }

    /** Spielt einen Song der geoeffneten Detail-Playlist (Queue = ganze Playlist). */
    fun onPlayTrack(index: Int) {
        val detail = _uiState.value.detailPlaylist ?: return
        val track = detail.tracks.getOrNull(index) ?: return
        val current = playback.state.value
        if (current.folderName == detail.folderName &&
            current.track?.spotifyTrackId == track.spotifyTrackId &&
            current.queueIndex == index
        ) {
            playback.togglePlayPause()
            _uiState.update { it.copy(showPlayer = true) }
            return
        }
        onlineFailureStreak = 0
        playRequestGeneration++
        _uiState.update { it.copy(errorMessage = null, showPlayer = true, onlineMode = false) }
        playback.playQueue(detail.tracks, index, detail.folderName)
    }

    /** Lokale Audiodatei fehlt: verstaendliche Meldung statt stillem Abbruch/Absturz. */
    private fun onLocalTrackMissing(track: IndexedTrack) {
        playback.stop()
        val name = track.title.ifBlank { "Song" }
        val message = "Datei fehlt: $name. Bitte die Playlist aktualisieren, um den Song erneut zu laden."
        appendLine(message)
        _uiState.update { it.copy(showPlayer = false, errorMessage = message) }
    }

    /** Bricht den laufenden Sync ab; bereits geladene Songs bleiben im Index erhalten. */
    fun cancelSync() {
        syncCancelled = true
        pendingSyncs.clear()
        syncJob?.cancel()
        SyncForegroundService.stop(getApplication())
        _uiState.update { it.copy(isBusy = false, currentSong = null) }
        appendLine("Sync abgebrochen.")
    }

    /** Gesetzt bei explizitem Abbruch, damit finally die Warteschlange nicht fortsetzt. */
    private var syncCancelled = false

    fun onFormatSelected(format: AudioFormat) {
        prefs().edit().putString(KEY_DEFAULT_FORMAT, format.name).apply()
        _uiState.update { it.copy(selectedFormat = format) }
    }

    fun onFilterChanged(value: String) {
        _uiState.update { it.copy(playlistFilter = value) }
    }

    // --- Profil (nur lokaler Anzeigename, kein Konto) --------------------------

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

    // --- Speicherort -----------------------------------------------------------

    fun onStorageFolderPicked(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { StorageManager.persistTreeUri(getApplication(), uri) }.isSuccess
            }
            if (ok) {
                prefs().edit().putString(KEY_STORAGE_FOLDER, uri.toString()).apply()
                _uiState.update { it.copy(hasStorageFolder = true, storageFolder = uri.toString(), errorMessage = null) }
                refreshLocalPlaylists()
            } else {
                _uiState.update { it.copy(errorMessage = "Speicherort konnte nicht gemerkt werden (Berechtigung).") }
            }
        }
    }

    fun refreshLocalPlaylists() {
        viewModelScope.launch {
            val summaries = withContext(Dispatchers.IO) {
                val context = getApplication<Application>()
                AppPlaylistStore.load(context).map { stored ->
                    LocalPlaylistSummary(
                        folderName = stored.safeId,
                        spotifyPlaylistId = stored.safeId,
                        name = stored.safeName,
                        trackCount = stored.safeTracks.size,
                        lastSynced = stored.lastSynced.orEmpty(),
                        coverUrl = stored.coverUrl ?: stored.safeTracks.firstOrNull()?.coverUrl,
                        source = stored.safeSource
                    )
                }
            }
            _uiState.update { it.copy(localPlaylists = summaries) }
        }
    }

    // --- Detail-Ansicht -------------------------------------------------------

    fun openPlaylist(folderName: String) {
        loadDetail(folderName)
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailPlaylist = null) }
    }

    private fun loadDetail(folderName: String) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val stored = withContext(Dispatchers.IO) {
                AppPlaylistStore.find(context, folderName)
            }
            if (stored == null) {
                _uiState.update {
                    it.copy(
                        detailPlaylist = PlaylistDetailState(
                            folderName = folderName, name = folderName, spotifyPlaylistId = "",
                            lastSynced = "", tracks = emptyList(), remoteError = "Playlist nicht lesbar."
                        )
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    detailPlaylist = PlaylistDetailState(
                        folderName = stored.safeId,
                        name = stored.safeName,
                        spotifyPlaylistId = stored.safeId,
                        lastSynced = stored.lastSynced.orEmpty(),
                        tracks = stored.safeTracks.toList(),
                        source = stored.safeSource,
                        coverUrl = stored.coverUrl ?: stored.safeTracks.firstOrNull()?.coverUrl
                    )
                )
            }
            loadRemoteIds(stored.safeId, stored.safeSource)
        }
    }

    /** Vergleicht den lokalen Index mit der aktuellen Spotify/Deezer-Playlist. */
    private fun loadRemoteIds(playlistId: String, source: String = "spotify") {
        // Lokale Sammlungen (SoundCloud/Einzelne Songs) haben keine Remote-Quelle.
        if (playlistId.isBlank() || source == "soundcloud" || source == "youtube") return
        viewModelScope.launch {
            _uiState.update {
                it.copy(detailPlaylist = it.detailPlaylist?.copy(isLoadingRemote = true, remoteError = null))
            }
            try {
                val ref = sourceFor(source).fetchPlaylistRef(playlistId)
                _uiState.update {
                    it.copy(
                        detailPlaylist = it.detailPlaylist?.copy(
                            // Bei unvollstaendiger Liste keinen Vergleich anzeigen -
                            // sonst wirken lokal vorhandene Songs faelschlich "veraltet".
                            remoteIds = if (ref.limitedToEmbed) null else ref.trackIds.toSet(),
                            remoteError = if (ref.limitedToEmbed)
                                "Nur die ersten ${ref.trackIds.size} Tracks erreichbar - kein vollstaendiger Vergleich."
                            else null,
                            isLoadingRemote = false
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        detailPlaylist = it.detailPlaylist?.copy(
                            remoteError = e.message ?: "Playlist nicht erreichbar.",
                            isLoadingRemote = false
                        )
                    )
                }
            }
        }
    }

    fun deletePlaylist(folderName: String) {
        if (_uiState.value.isBusy) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            // Nur die Playlist-Zuordnung loeschen; Audiodateien bleiben im
            // gemeinsamen Musikordner (koennen von anderen Playlists genutzt werden).
            withContext(Dispatchers.IO) { AppPlaylistStore.delete(context, folderName) }
            if (_uiState.value.detailPlaylist?.folderName == folderName) {
                _uiState.update { it.copy(detailPlaylist = null) }
            }
            refreshLocalPlaylists()
        }
    }

    fun onRetryTrack(trackId: String) {
        val detail = _uiState.value.detailPlaylist ?: return
        if (_uiState.value.isBusy) return
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(isBusy = true, errorMessage = null, statusLines = emptyList(), currentSong = null)
        }
        syncCancelled = false
        SyncForegroundService.start(context, "Lade fehlenden Song nach...")
        syncJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PlaylistSyncManager.syncSingleTrack(
                        context, sourceFor(detail.source), detail.spotifyPlaylistId, trackId, _uiState.value.selectedFormat
                    ) { appendEvent(it) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Fehler: ${e.message}") }
                appendLine("Fehler: ${e.message}")
            } finally {
                SyncForegroundService.stop(context)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                refreshLocalPlaylists()
                _uiState.value.detailPlaylist?.let { loadDetail(it.folderName) }
                if (!syncCancelled && pendingSyncs.isNotEmpty()) {
                    val next = pendingSyncs.removeFirst()
                    onUpdateClicked(next.substringAfter("|"), next.substringBefore("|"))
                }
            }
        }
    }

    // --- Download / Update ----------------------------------------------------

    fun onUpdateClicked(playlistId: String, source: String = "spotify") {
        if (source == "soundcloud" || source == "youtube") {
            appendLine("Lokale Sammlung '$playlistId' hat keine Online-Quelle zum Abgleichen.")
            return
        }
        startSync(sourceFor(source), playlistId, source)
    }

    private fun sourceFor(source: String): PlaylistSource =
        if (source == "deezer") DeezerRepository else SpotifyRepository

    /** Wartende Playlists fuer "Alle aktualisieren". */
    private val pendingSyncs = ArrayDeque<String>()

    /** Aktualisiert alle Playlists nacheinander (eine Warteschlange). */
    fun onUpdateAllClicked() {
        if (_uiState.value.isBusy) return
        pendingSyncs.clear()
        pendingSyncs.addAll(_uiState.value.localPlaylists.map { it.source + "|" + it.spotifyPlaylistId })
        if (pendingSyncs.isNotEmpty()) {
            val next = pendingSyncs.removeFirst()
            onUpdateClicked(next.substringAfter("|"), next.substringBefore("|"))
        }
    }

    /** Erkennt SoundCloud-Links und laedt sie direkt (ohne YouTube-Matching). */
    private fun isSoundcloudLink(input: String): Boolean =
        Regex("""soundcloud\.com|snd\.sc""").containsMatchIn(input)

    fun onSoundcloudDownload(url: String) {
        if (_uiState.value.isBusy) {
            _uiState.update { it.copy(errorMessage = "Es laeuft bereits ein Download.") }
            return
        }
        if (!_uiState.value.hasStorageFolder) {
            _uiState.update { it.copy(errorMessage = "Bitte zuerst einen Speicherort auswaehlen.") }
            return
        }
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(isBusy = true, currentSong = null, statusLines = listOf("SoundCloud-Download gestartet..."), errorMessage = null)
        }
        syncCancelled = false
        SyncForegroundService.start(context, "Lade SoundCloud-Song...")
        syncJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PlaylistSyncManager.downloadDirect(context, url, _uiState.value.selectedFormat) { appendEvent(it) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Fehler: ${e.message}") }
                appendLine("Fehler: ${e.message}")
            } finally {
                SyncForegroundService.stop(context)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                refreshLocalPlaylists()
            }
        }
    }

    // --- Suche -----------------------------------------------------------------

    fun onSongQueryChanged(value: String) {
        _uiState.update { it.copy(songQuery = value, errorMessage = null) }
    }

    fun onSearchFilterSelected(index: Int) {
        _uiState.update { it.copy(searchFilter = index) }
    }

    fun onToggleStatusPanel() {
        _uiState.update { it.copy(showStatusPanel = !it.showStatusPanel) }
    }

    /** Aus geteiltem Text (ACTION_SEND) uebernommen: Suchfeld fuellen und starten. */
    fun onSharedLink(link: String) {
        val text = link.trim()
        if (text.isEmpty()) return
        _uiState.update { it.copy(tab = AppTab.SEARCH, songQuery = text, errorMessage = null) }
        if (PlaylistLinkParser.isPlaylistLink(text) || isSoundcloudLink(text)) {
            onSearchSongsClicked()
        }
    }

    /** Sucht Songs, Playlists und Bands - oder importiert einen eingefuegten Playlist-Link. */
    fun onSearchSongsClicked() {
        val query = _uiState.value.songQuery.trim()
        if (query.isEmpty() || _uiState.value.isSearching) return

        // Eingefuegter Spotify-/Deezer-Playlist-Link: direkt laden und oeffnen.
        val link = PlaylistLinkParser.parse(query)
        if (link != null) {
            importPlaylistLink(link, query)
            return
        }
        if (isSoundcloudLink(query)) {
            _uiState.update { it.copy(songQuery = "", errorMessage = null) }
            onSoundcloudDownload(query)
            return
        }

        val history = (_uiState.value.searchHistory.filterNot { it.equals(query, ignoreCase = true) } + query)
            .takeLast(10)
        _uiState.update {
            it.copy(
                isSearching = true,
                songQuery = "",
                searchResults = emptyList(),
                searchPlaylists = emptyList(),
                searchArtists = emptyList(),
                searchHistory = history,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                coroutineScope {
                    val songsDeferred = async { runCatching { YtDlpBridge.searchCandidates(query, limit = 15) } }
                    val playlistsDeferred = async { runCatching { DeezerRepository.searchPlaylists(query, limit = 8) } }
                    val artistsDeferred = async { runCatching { DeezerRepository.searchArtists(query, limit = 8) } }
                    Triple(songsDeferred.await(), playlistsDeferred.await(), artistsDeferred.await())
                }
            }
            val songs = outcome.first.getOrDefault(emptyList())
            val playlists = outcome.second.getOrDefault(emptyList())
            val deezerArtists = outcome.third.getOrDefault(emptyList())
            // Rauschtreffer (Tutorials, Covers, Remixe, Edits) ausblenden, solange
            // der Nutzer nicht ausdruecklich danach sucht. Bleibt nichts uebrig,
            // werden die Originaltreffer gezeigt statt einer leeren Liste.
            val cleanSongs = songs.filterNot { candidate ->
                RecommendationFilter.isNoisySearchResult(candidate.title, candidate.channel, query)
            }
            val visibleSongs = cleanSongs.ifEmpty { songs }
            val extractedArtists = visibleSongs.mapNotNull { candidate ->
                TrackMetadata.parse(candidate.title, candidate.channel).artist
                    .trim()
                    .takeIf { it.isNotEmpty() && !RecommendationFilter.isPlaceholderArtist(it) }
            }
            val artists = (deezerArtists.map { it.name } + extractedArtists)
                .distinctBy { it.lowercase() }
                .take(10)
            val error = outcome.first.exceptionOrNull()
                ?: outcome.second.exceptionOrNull()
                ?: outcome.third.exceptionOrNull()
            _uiState.update {
                it.copy(
                    searchResults = visibleSongs,
                    searchPlaylists = playlists,
                    searchArtists = artists,
                    isSearching = false,
                    errorMessage = if (visibleSongs.isEmpty() && playlists.isEmpty() && artists.isEmpty() && error != null)
                        "Suche fehlgeschlagen: ${error.message ?: "Netzwerkfehler"}" else null
                )
            }
        }
    }

    /** Laedt einen erkannten Playlist-Link herunter (oder oeffnet eine bereits lokale Playlist). */
    private fun importPlaylistLink(link: PlaylistLink, rawQuery: String) {
        if (_uiState.value.isBusy) {
            _uiState.update {
                it.copy(errorMessage = "Es laeuft bereits ein Download. Bitte warten oder abbrechen.")
            }
            return
        }
        val history = (_uiState.value.searchHistory.filterNot { it.equals(rawQuery, ignoreCase = true) } + rawQuery)
            .takeLast(10)
        _uiState.update {
            it.copy(
                songQuery = "",
                errorMessage = null,
                searchResults = emptyList(),
                searchPlaylists = emptyList(),
                searchArtists = emptyList(),
                searchHistory = history
            )
        }
        val context = getApplication<Application>()
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                AppPlaylistStore.find(context, link.playlistId) != null
            }
            if (exists) {
                loadDetail(link.playlistId)
            } else {
                startSync(sourceFor(link.source), link.playlistId, link.source, openDetailOnFinish = true)
            }
        }
    }

    /** Klick auf einen Online-Playlist-Treffer: vorhandene oeffnen, sonst herunterladen. */
    fun onPlaylistSummaryClicked(playlist: RemotePlaylistSummary) {
        if (_uiState.value.isBusy) {
            _uiState.update { it.copy(errorMessage = "Es laeuft bereits ein Download. Bitte warten oder abbrechen.") }
            return
        }
        val context = getApplication<Application>()
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                AppPlaylistStore.find(context, playlist.id) != null
            }
            if (exists) {
                loadDetail(playlist.id)
            } else {
                startSync(sourceFor(playlist.source), playlist.id, playlist.source, openDetailOnFinish = true)
            }
        }
    }

    // --- Online-Wiedergabe -----------------------------------------------------

    /** Spielt einen Suchtreffer direkt ab und baut eine passende Radio-Queue dazu. */
    fun onPlayOnlineCandidate(candidate: MatchScorer.Candidate) {
        if (!hasInternet()) {
            fallbackToOffline("Keine Internetverbindung")
            return
        }
        val generation = ++playRequestGeneration
        onlineFailureStreak = 0
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, onlineMode = true) }
            val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
            val seedTitle = parsed.title.ifBlank { candidate.title.trim() }
            val seedArtist = parsed.artist.trim()
            val seed = RecommendedTrack(
                title = seedTitle,
                artist = seedArtist,
                durationMs = (candidate.durationSec ?: 0).toLong() * 1000L,
                coverUrl = "https://i.ytimg.com/vi/${candidate.videoId}/hqdefault.jpg",
                videoId = candidate.videoId
            )
            val recommendations = runCatching {
                RadioRecommender.recommendationsForSeed(
                    title = seedTitle,
                    artist = seedArtist,
                    videoId = candidate.videoId,
                    count = 8
                )
            }.getOrDefault(emptyList())
            if (generation != playRequestGeneration) return@launch
            val tracks = buildList {
                add(seed.toIndexedTrack(0))
                recommendations.forEachIndexed { index, rec -> add(rec.toIndexedTrack(index + 1)) }
            }
            playback.playOnlineQueue(tracks, 0)
            _uiState.update { it.copy(showPlayer = true, onlineMode = true) }
        }
    }

    /** Spielt einen Vorschlag ("Vorschlaege fuer dich") mit passender Radio-Queue. */
    fun onPlayRecommendation(recommendation: RecommendedTrack) {
        if (!hasInternet()) {
            fallbackToOffline("Keine Internetverbindung")
            return
        }
        val generation = ++playRequestGeneration
        onlineFailureStreak = 0
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, onlineMode = true) }
            val recommendations = runCatching {
                RadioRecommender.recommendationsForSeed(
                    title = recommendation.title,
                    artist = recommendation.artist,
                    videoId = recommendation.videoId,
                    count = 8
                )
            }.getOrDefault(emptyList())
            if (generation != playRequestGeneration) return@launch
            val tracks = buildList {
                add(recommendation.toIndexedTrack(0))
                recommendations.forEachIndexed { index, rec -> add(rec.toIndexedTrack(index + 1)) }
            }
            playback.playOnlineQueue(tracks, 0)
            _uiState.update { it.copy(showPlayer = true, onlineMode = true) }
        }
    }

    /** Laedt einen Vorschlag als Einzelsong herunter (loest bei Bedarf die Video-ID auf). */
    fun onDownloadRecommendation(recommendation: RecommendedTrack) {
        if (_uiState.value.isBusy) return
        if (!_uiState.value.hasStorageFolder) {
            _uiState.update { it.copy(errorMessage = "Bitte zuerst einen Speicherort auswaehlen.") }
            return
        }
        viewModelScope.launch {
            val videoId = recommendation.videoId?.takeIf { it.isNotBlank() }
            val artist = recommendation.artist.trim()
                .takeIf { !RecommendationFilter.isPlaceholderArtist(it) }
            val candidate: MatchScorer.Candidate? = if (videoId != null) {
                MatchScorer.Candidate(
                    videoId = videoId,
                    title = if (artist != null) "$artist - ${recommendation.title}" else recommendation.title,
                    durationSec = (recommendation.durationMs / 1000L).toInt().takeIf { it > 0 },
                    url = "https://www.youtube.com/watch?v=$videoId",
                    channel = artist
                )
            } else {
                runCatching {
                    RadioRecommender.resolveCandidate(recommendation.title, artist.orEmpty(), recommendation.durationMs)
                }.getOrNull()
            }
            if (candidate == null) {
                _uiState.update { it.copy(errorMessage = "Kein passender Song zum Herunterladen gefunden.") }
                return@launch
            }
            onDownloadCandidate(candidate)
        }
    }

    /** Laedt den aktuell im Player laufenden Song herunter (Duplikat-Check inklusive). */
    fun onDownloadCurrentTrack() {
        val track = playback.state.value.track ?: return
        if (_uiState.value.isBusy) return
        val context = getApplication<Application>()
        val artist = track.artist.trim().takeIf { !RecommendationFilter.isPlaceholderArtist(it) }
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                AppPlaylistStore.containsSong(context, track.title, artist.orEmpty())
            }
            if (exists) {
                _uiState.update { it.copy(errorMessage = "Bereits vorhanden: ${track.title}") }
                appendLine("Bereits vorhanden: ${track.title}")
                return@launch
            }
            val knownVideoId = track.youtubeId?.takeIf { it.isNotBlank() }
            val candidate = if (knownVideoId != null) {
                MatchScorer.Candidate(
                    videoId = knownVideoId,
                    title = if (artist != null) "$artist - ${track.title}" else track.title,
                    durationSec = (track.durationMs / 1000L).toInt().takeIf { it > 0 },
                    url = "https://www.youtube.com/watch?v=$knownVideoId",
                    channel = artist
                )
            } else {
                runCatching {
                    RadioRecommender.resolveCandidate(track.title, artist.orEmpty(), track.durationMs)
                }.getOrNull()
            }
            if (candidate == null) {
                _uiState.update { it.copy(errorMessage = "Kein passender Song zum Herunterladen gefunden.") }
                return@launch
            }
            onDownloadCandidate(candidate)
        }
    }

    /** Laedt einen gefundenen Einzelsong-Treffer herunter. */
    fun onDownloadCandidate(candidate: MatchScorer.Candidate) {
        if (_uiState.value.isBusy) return
        if (!_uiState.value.hasStorageFolder) {
            _uiState.update { it.copy(errorMessage = "Bitte zuerst einen Speicherort auswaehlen.") }
            return
        }
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(isBusy = true, currentSong = null, statusLines = listOf("Lade ${candidate.title}..."), errorMessage = null)
        }
        syncCancelled = false
        SyncForegroundService.start(context, "Lade Song...")
        syncJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PlaylistSyncManager.downloadCandidate(context, candidate, _uiState.value.selectedFormat) { appendEvent(it) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Fehler: ${e.message}") }
                appendLine("Fehler: ${e.message}")
            } finally {
                SyncForegroundService.stop(context)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                refreshLocalPlaylists()
            }
        }
    }

    private fun startSync(
        source: PlaylistSource,
        playlistId: String,
        sourceName: String,
        openDetailOnFinish: Boolean = false
    ) {
        if (_uiState.value.isBusy) return
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                isBusy = true,
                progressCurrent = 0,
                progressTotal = 0,
                currentSong = null,
                statusLines = listOf("Sync gestartet..."),
                errorMessage = null
            )
        }
        // Foreground-Service: Android darf den Prozess sonst mitten im Sync beenden.
        syncCancelled = false
        SyncForegroundService.start(context, "Synchronisiere Playlist...")
        syncJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PlaylistSyncManager.sync(context, source, playlistId, _uiState.value.selectedFormat) { event ->
                        appendEvent(event)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Fehler: ${e.message}") }
                appendLine("Fehler: ${e.message}")
            } finally {
                SyncForegroundService.stop(context)
                _uiState.update { it.copy(isBusy = false, currentSong = null) }
                refreshLocalPlaylists()
                // Fehlgeschlagene Songs sichtbar machen: ohne Fehlermeldung wirkt
                // ein komplett gescheiterter Import wie ein stiller Abbruch.
                if (!syncCancelled && _uiState.value.errorMessage == null) {
                    val failure = _uiState.value.statusLines.lastOrNull { it.startsWith("Fehlgeschlagen") }
                    if (failure != null) {
                        _uiState.update { it.copy(errorMessage = failure) }
                    }
                }
                if (openDetailOnFinish) {
                    if (!syncCancelled) {
                        viewModelScope.launch {
                            val exists = withContext(Dispatchers.IO) {
                                AppPlaylistStore.find(context, playlistId) != null
                            }
                            if (exists) loadDetail(playlistId)
                        }
                    }
                } else {
                    _uiState.value.detailPlaylist?.let { loadDetail(it.folderName) }
                }
                if (!syncCancelled && pendingSyncs.isNotEmpty()) {
                    val next = pendingSyncs.removeFirst()
                    onUpdateClicked(next.substringAfter("|"), next.substringBefore("|"))
                }
            }
        }
    }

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
                SyncForegroundService.update(getApplication(), event.message)
            }
            is SyncEvent.SongStatus -> {
                appendLine("(${event.index}/${event.total}) ${event.title} - ${event.phase.label}")
                SyncForegroundService.update(getApplication(), "(${event.index}/${event.total}) ${event.title}")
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

    private fun prefs() = getApplication<Application>()
        .getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)

    private fun loadDefaultFormat(): AudioFormat {
        val stored = prefs().getString(KEY_DEFAULT_FORMAT, null)
        return AudioFormat.entries.firstOrNull { it.name == stored } ?: AudioFormat.MP3
    }
}
