package com.example.playlistsync.ui.home

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.playlistsync.PlaylistSyncApp
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.deezer.DeezerRepository
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.LocalPlaylistSummary
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.player.AudioFx
import com.example.playlistsync.player.PlaybackController
import com.example.playlistsync.player.PlaybackState
import com.example.playlistsync.player.RadioRecommender
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.StorageManager
import com.example.playlistsync.sync.PlaylistSyncManager
import com.example.playlistsync.sync.SyncForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_STATUS_LINES = 300
private const val SETTINGS_PREFS = "playlist_sync_settings"
private const val KEY_DEFAULT_FORMAT = "default_format"
private const val KEY_LAST_LINK = "last_link"
private const val KEY_PROFILE_NAME = "profile_name"
private const val KEY_PROFILE_EMAIL = "profile_email"
private const val KEY_PROFILE_PICTURE = "profile_picture"
private const val KEY_ACCOUNT_EMAIL = "account_email"
private const val KEY_ACCOUNT_SALT = "account_salt"
private const val KEY_ACCOUNT_HASH = "account_hash"
private const val KEY_FADE_SECONDS = "fade_seconds"
private const val KEY_FADE_ENABLED = "fade_enabled"
private const val KEY_EQ_ENABLED = "eq_enabled"
private const val KEY_EQ_PRESET = "eq_preset"
private const val KEY_EQ_BASS = "eq_bass"
private const val KEY_EQ_BANDS = "eq_bands"
private const val KEY_WLAN_DOWNLOAD = "wlan_download"
private const val KEY_STORAGE_FOLDER = "storage_folder"
private const val KEY_LAST_DOWNLOADED = "last_downloaded"
private const val KEY_HAS_STORAGE_FOLDER = "has_storage_folder"
private const val KEY_STORED_FOLDER_NAME = "stored_folder_name"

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

/** Bottom-Navigation der App (Spotify-Stil). */
enum class AppTab(val label: String) {
    START("Home"),
    SEARCH("Suche"),
    LIBRARY("Bibliothek"),
    PROFILE("Profil")
}

data class HomeUiState(
    val linkInput: String = "",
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
    // Lokal gespeichertes Profil (Google-Anmeldung schreibt dieselben Felder).
    val profileName: String? = null,
    val profileEmail: String? = null,
    val profilePicture: String? = null,
    val profileError: String? = null,
    /** Ueberblendung zwischen Songs in Sekunden. */
    val fadeSeconds: Int = 3,
    val fadeEnabled: Boolean = true,
    // Einzelsong-Suche (ohne Playlist-Link)
    val songQuery: String = "",
    val searchResults: List<MatchScorer.Candidate> = emptyList(),
    val isSearching: Boolean = false,
    /** Suchverlauf (online Suche). */
    val searchHistory: List<String> = emptyList(),
    /** Filter fuer die Online-Suche: 0=Alle, 1=Songs, 2=Playlists, 3=Bands. */
    val searchFilter: Int = 0,
    /** Aus Suchtreffern extrahierte Interpreten/Bands. */
    val searchArtists: List<String> = emptyList(),
    /** Ausklappbare Status-/Log-Liste (standardmaessig versteckt). */
    val showStatusPanel: Boolean = false,
    /** Webplayer aktiv (Online-Wiedergabe) oder Offline-Modus. */
    val onlineMode: Boolean = true,
    /** Online-Songvorschlaege fuer die Startseite. */
    val homeSuggestions: List<MatchScorer.Candidate> = emptyList(),
    val isLoadingSuggestions: Boolean = false
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            selectedFormat = loadDefaultFormat(),
            linkInput = loadLastLink(),
            profileName = prefs().getString(KEY_PROFILE_NAME, null),
            profileEmail = prefs().getString(KEY_PROFILE_EMAIL, null),
            profilePicture = prefs().getString(KEY_PROFILE_PICTURE, null)
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** Laufender Sync (Download oder Einzel-Retry) - Grundlage fuer Abbrechen. */
    private var syncJob: Job? = null

    /** Zentraler Player aus der Application - ueberlebt Screen-Wechsel. */
    val playback: PlaybackController = (application as PlaylistSyncApp).playback
    val playbackState: StateFlow<PlaybackState> = playback.state

    init {
        // Gespeicherte Audio-Einstellungen anwenden.
        val fadeEnabled = prefs().getBoolean(KEY_FADE_ENABLED, true)
        val fade = prefs().getInt(KEY_FADE_SECONDS, 3)
        playback.setFadeSeconds(if (fadeEnabled) fade else 0)
        AudioFx.setEnabled(prefs().getBoolean(KEY_EQ_ENABLED, false))
        AudioFx.setPreset(prefs().getInt(KEY_EQ_PRESET, -1))
        AudioFx.setBass(prefs().getInt(KEY_EQ_BASS, 0))
        prefs().getString(KEY_EQ_BANDS, null)?.let { raw ->
            val levels = raw.split(',').mapNotNull { it.toShortOrNull() }
            AudioFx.setSavedBandLevels(levels)
        }
        // Automatischer App-Musikordner; in Einstellungen aenderbar.
        val storedFolder = prefs().getString(KEY_STORAGE_FOLDER, null)
            ?: StorageManager.defaultMusicFolderPath(getApplication())
        _uiState.update { it.copy(
            fadeSeconds = fade,
            fadeEnabled = fadeEnabled,
            hasStorageFolder = true,
            storageFolder = storedFolder
        ) }
        playback.onOnlineQueueEnd = { loadNextRadioWave() }
        playback.onOnlineStreamFailed = { fallbackToOffline() }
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

    /** Online-Ende: naechste Welle aehnlicher, noch nicht gehoerter Songs laden. */
    private fun loadNextRadioWave() {
        val last = playback.state.value.track ?: return
        if (!hasInternet()) {
            fallbackToOffline()
            return
        }
        viewModelScope.launch {
            val suggestions = RadioRecommender.suggestionsFor(last.title, last.artist, count = 8)
            if (suggestions.isEmpty()) {
                fallbackToOffline()
                return@launch
            }
            RadioRecommender.markAllHeard(suggestions.map { it.videoId })
            val tracks = suggestions.map { c ->
                IndexedTrack(
                    spotifyTrackId = c.videoId, title = c.title,
                    artist = "Online-Vorschlag",
                    durationMs = (c.durationSec ?: 0) * 1000L,
                    filename = "", youtubeId = c.videoId,
                    coverUrl = "https://i.ytimg.com/vi/${c.videoId}/hqdefault.jpg"
                )
            }
            val stream = withContext(Dispatchers.IO) {
                runCatching {
                    YtDlpBridge.getStreamUrl("https://www.youtube.com/watch?v=${suggestions.first().videoId}").url
                }.getOrDefault("")
            }
            if (stream.isBlank()) {
                fallbackToOffline()
                return@launch
            }
            playback.playOnlineStream(stream, tracks.first(), tracks, 0)
        }
    }

    /** Kein Netz oder Stream fehlgeschlagen: automatisch auf lokale Songs wechseln. */
    private fun fallbackToOffline() {
        val local = _uiState.value.localPlaylists.firstOrNull { it.trackCount > 0 } ?: return
        viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) {
                AppPlaylistStore.find(getApplication(), local.folderName)
            } ?: return@launch
            val tracks = detail.safeTracks.toList()
            if (tracks.isEmpty()) return@launch
            playback.playQueue(tracks, 0, detail.safeId)
            _uiState.update { it.copy(onlineMode = false, showPlayer = true) }
            appendLine("Keine Online-Verbindung – spiele lokale Playlist '${detail.safeName}'.")
        }
    }

    /** Laedt wechselnde Online-Vorschlaege fuer die Startseite (nicht immer dieselben). */
    fun loadHomeSuggestions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSuggestions = true) }
            val queries = listOf(
                "popular music new releases",
                "charts hits audio",
                "indie alternative discover"
            ).shuffled()
            val pool = linkedMapOf<String, MatchScorer.Candidate>()
            for (q in queries.take(2)) {
                runCatching { YtDlpBridge.searchCandidates(q, limit = 8) }
                    .getOrDefault(emptyList())
                    .forEach { pool.putIfAbsent(it.videoId, it) }
            }
            val picked = pool.values.filterNot { RadioRecommender.isHeard(it.videoId) }
                .shuffled().take(8)
            _uiState.update {
                it.copy(homeSuggestions = picked.ifEmpty { pool.values.take(8) }, isLoadingSuggestions = false)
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

    fun onEqBandChanged(band: Int, level: Short) {
        AudioFx.setBandLevel(band, level)
        val saved = AudioFx.state.value.bandLevels.joinToString(",")
        prefs().edit().putString(KEY_EQ_BANDS, saved).apply()
    }

    fun onEqEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
        AudioFx.setEnabled(enabled)
    }

    fun onEqPreset(index: Int) {
        prefs().edit().putInt(KEY_EQ_PRESET, index).apply()
        AudioFx.setPreset(index)
    }

    fun onBassChanged(strength: Int) {
        prefs().edit().putInt(KEY_EQ_BASS, strength).apply()
        AudioFx.setBass(strength)
    }

    fun onTabSelected(tab: AppTab) {
        _uiState.update { it.copy(tab = tab) }
    }

    fun onShowPlayer(show: Boolean) {
        _uiState.update { it.copy(showPlayer = show) }
    }

    /** Spielt einen Song der geoeffneten Detail-Playlist (Queue = ganze Playlist). */
    fun onPlayTrack(track: IndexedTrack) {
        val current = playback.state.value
        if (current.track?.spotifyTrackId == track.spotifyTrackId) {
            playback.togglePlayPause()
            _uiState.update { it.copy(showPlayer = true) }
            return
        }
        val detail = _uiState.value.detailPlaylist ?: return
        val index = detail.tracks.indexOfFirst { it.spotifyTrackId == track.spotifyTrackId }
        playback.playQueue(detail.tracks, index.coerceAtLeast(0), detail.folderName)
        _uiState.update { it.copy(showPlayer = true) }
    }

    /** Bricht den laufenden Sync ab; bereits geladene Songs bleiben im Index erhalten. */
    fun cancelSync() {
        syncCancelled = true
        pendingSyncs.clear()
        syncJob?.cancel()
        SyncForegroundService.stop(getApplication())
        appendLine("Sync abgebrochen.")
    }

    /** Gesetzt bei explizitem Abbruch, damit finally die Warteschlange nicht fortsetzt. */
    private var syncCancelled = false

    fun onLinkChanged(value: String) {
        // Persistieren: ueberlebt Prozess-Tod / abgebrochene Syncs, damit der
        // Link nach einer Unterbrechung nicht neu eingefuegt werden muss.
        prefs().edit().putString(KEY_LAST_LINK, value).apply()
        _uiState.update { it.copy(linkInput = value, errorMessage = null) }
    }

    fun onFormatSelected(format: AudioFormat) {
        prefs().edit().putString(KEY_DEFAULT_FORMAT, format.name).apply()
        _uiState.update { it.copy(selectedFormat = format) }
    }

    fun onFilterChanged(value: String) {
        _uiState.update { it.copy(playlistFilter = value) }
    }

    // --- Profil ---------------------------------------------------------------

    fun saveLocalProfile(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onProfileError("Bitte einen Namen eingeben.")
            return
        }
        prefs().edit()
            .putString(KEY_PROFILE_NAME, trimmed)
            .remove(KEY_PROFILE_EMAIL)
            .remove(KEY_PROFILE_PICTURE)
            .apply()
        _uiState.update {
            it.copy(profileName = trimmed, profileEmail = null, profilePicture = null, profileError = null)
        }
    }

    fun saveGoogleProfile(name: String, email: String, picture: String?) {
        prefs().edit()
            .putString(KEY_PROFILE_NAME, name)
            .putString(KEY_PROFILE_EMAIL, email)
            .putString(KEY_PROFILE_PICTURE, picture)
            .apply()
        _uiState.update {
            it.copy(profileName = name, profileEmail = email, profilePicture = picture, profileError = null)
        }
    }

    fun signOut() {
        prefs().edit()
            .remove(KEY_PROFILE_NAME)
            .remove(KEY_PROFILE_EMAIL)
            .remove(KEY_PROFILE_PICTURE)
            .remove(KEY_ACCOUNT_EMAIL)
            .remove(KEY_ACCOUNT_SALT)
            .remove(KEY_ACCOUNT_HASH)
            .apply()
        _uiState.update {
            it.copy(profileName = null, profileEmail = null, profilePicture = null, profileError = null)
        }
    }

    fun onProfileError(message: String) {
        _uiState.update { it.copy(profileError = message) }
    }

    // --- Konto mit E-Mail + Passwort (lokal, kein Server) ----------------------

    /** Einfache E-Mail-Kontrolle: lokaler Teil, @, Domain mit Punkt. */
    private fun isValidEmail(email: String): Boolean =
        Regex("""^[^@\s]+@[^@\s]+\.[^@\s]{2,}$""").matches(email.trim())

    private fun hashPassword(password: String, salt: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(android.util.Base64.decode(salt, android.util.Base64.NO_WRAP))
        val hash = digest.digest(password.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
    }

    /** Legt ein lokales Konto an (E-Mail validiert, Passwort nur als Hash gespeichert). */
    fun registerAccount(email: String, password: String, name: String) {
        val mail = email.trim()
        when {
            !isValidEmail(mail) -> onProfileError("Bitte eine gueltige E-Mail-Adresse eingeben (z. B. name@beispiel.de).")
            password.length < 6 -> onProfileError("Das Passwort braucht mindestens 6 Zeichen.")
            prefs().getString(KEY_ACCOUNT_EMAIL, null) != null -> onProfileError("Es existiert bereits ein Konto - bitte anmelden.")
            else -> {
                val saltBytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
                val salt = android.util.Base64.encodeToString(saltBytes, android.util.Base64.NO_WRAP)
                prefs().edit()
                    .putString(KEY_ACCOUNT_EMAIL, mail.lowercase())
                    .putString(KEY_ACCOUNT_SALT, salt)
                    .putString(KEY_ACCOUNT_HASH, hashPassword(password, salt))
                    .putString(KEY_PROFILE_NAME, name.trim().ifEmpty { mail.substringBefore("@") })
                    .putString(KEY_PROFILE_EMAIL, mail)
                    .apply()
                _uiState.update {
                    it.copy(
                        profileName = name.trim().ifEmpty { mail.substringBefore("@") },
                        profileEmail = mail,
                        profileError = null
                    )
                }
            }
        }
    }

    /** Meldet gegen das gespeicherte lokale Konto an. */
    fun loginAccount(email: String, password: String) {
        val mail = email.trim().lowercase()
        val savedMail = prefs().getString(KEY_ACCOUNT_EMAIL, null)
        val salt = prefs().getString(KEY_ACCOUNT_SALT, null)
        val hash = prefs().getString(KEY_ACCOUNT_HASH, null)
        when {
            !isValidEmail(mail) -> onProfileError("Bitte eine gueltige E-Mail-Adresse eingeben.")
            savedMail == null || salt == null || hash == null -> onProfileError("Kein Konto vorhanden - bitte erstellen.")
            mail != savedMail || hashPassword(password, salt) != hash -> onProfileError("E-Mail oder Passwort ist falsch.")
            else -> {
                val displayName = prefs().getString(KEY_PROFILE_NAME, null) ?: mail.substringBefore("@")
                prefs().edit()
                    .putString(KEY_PROFILE_NAME, displayName)
                    .putString(KEY_PROFILE_EMAIL, mail)
                    .apply()
                _uiState.update {
                    it.copy(profileName = displayName, profileEmail = mail, profileError = null)
                }
            }
        }
    }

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
        // Liest pro Playlist-Ordner eine JSON-Datei über SAF – im Hintergrund.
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
                                "Nur die ersten ${ref.trackIds.size} Tracks von Spotify erreichbar - kein vollstaendiger Vergleich."
                            else null,
                            isLoadingRemote = false
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        detailPlaylist = it.detailPlaylist?.copy(
                            remoteError = e.message ?: "Spotify nicht erreichbar.",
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

    fun onDownloadClicked() {
        val link = _uiState.value.linkInput.trim()
        val spotifyId = SpotifyRepository.extractPlaylistId(link)
        val deezerId = DeezerRepository.extractPlaylistId(link)
        if (isSoundcloudLink(link)) {
            onSoundcloudDownload(link)
            return
        }
        if (spotifyId == null && deezerId == null) {
            _uiState.update {
                it.copy(errorMessage = "Kein gueltiger Spotify- oder Deezer-Playlist-Link.")
            }
            return
        }
        if (!_uiState.value.hasStorageFolder) {
            _uiState.update { it.copy(errorMessage = "Bitte zuerst einen Speicherort auswaehlen.") }
            return
        }
        if (deezerId != null) startSync(DeezerRepository, deezerId, "deezer")
        else startSync(SpotifyRepository, spotifyId!!, "spotify")
    }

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
        if (_uiState.value.isBusy) return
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

    fun onSongQueryChanged(value: String) {
        _uiState.update { it.copy(songQuery = value) }
    }

    fun onSearchFilterSelected(index: Int) {
        _uiState.update { it.copy(searchFilter = index) }
    }

    fun onToggleStatusPanel() {
        _uiState.update { it.copy(showStatusPanel = !it.showStatusPanel) }
    }

    /** Spielt einen gefundenen Online-Treffer direkt ab (Webplayer + Radio-Vorschlaege). */
    fun onPlayOnlineCandidate(candidate: MatchScorer.Candidate) {
        if (!hasInternet()) {
            fallbackToOffline()
            return
        }
        RadioRecommender.markHeard(candidate.videoId)
        viewModelScope.launch {
            val suggestions = RadioRecommender.suggestionsFor(candidate.title, "Online", count = 8)
            val queue = listOf(candidate) + suggestions.filterNot { it.videoId == candidate.videoId }
            RadioRecommender.markAllHeard(queue.map { it.videoId })
            val tracks = queue.map { c ->
                IndexedTrack(
                    spotifyTrackId = c.videoId,
                    title = c.title,
                    artist = "Online-Vorschlag",
                    durationMs = (c.durationSec ?: 0) * 1000L,
                    filename = "",
                    youtubeId = c.videoId,
                    coverUrl = "https://i.ytimg.com/vi/${c.videoId}/hqdefault.jpg"
                )
            }
            val stream = withContext(Dispatchers.IO) {
                runCatching {
                    YtDlpBridge.getStreamUrl("https://www.youtube.com/watch?v=${candidate.videoId}").url
                }.getOrDefault("")
            }
            playback.playOnlineStream(stream, tracks.first(), tracks, 0)
            _uiState.update { it.copy(showPlayer = true, onlineMode = true) }
        }
    }

    /** Laedt den aktuell im Player laufenden Song herunter (Duplikat-Check inklusive). */
    fun onDownloadCurrentTrack() {
        val track = playback.state.value.track ?: return
        val videoId = (track.youtubeId ?: "").ifBlank { track.spotifyTrackId }
        viewModelScope.launch {
            val exists = withContext(Dispatchers.IO) {
                AppPlaylistStore.containsSong(getApplication(), track.title, track.artist)
            }
            if (exists) {
                appendLine("Bereits vorhanden: ${track.title}")
                return@launch
            }
            onDownloadCandidate(
                MatchScorer.Candidate(
                    videoId = videoId,
                    title = track.title,
                    durationSec = (track.durationMs / 1000).toInt(),
                    url = "https://www.youtube.com/watch?v=$videoId"
                )
            )
        }
    }

    /** Sucht Einzelsongs auf YouTube (ohne Playlist-Link). */
    fun onSearchSongsClicked() {
        val query = _uiState.value.songQuery.trim()
        if (query.isEmpty() || _uiState.value.isSearching) return
        // Suche starten und Query leeren
        val history = (_uiState.value.searchHistory.filterNot { it.equals(query, ignoreCase = true) } + query).takeLast(10)
        _uiState.update {
            it.copy(isSearching = true, songQuery = "", searchResults = emptyList(),
                searchArtists = emptyList(), searchHistory = history, errorMessage = null)
        }
        val scopedQuery = when (_uiState.value.searchFilter) {
            1 -> "$query song audio"
            3 -> "$query band artist"
            else -> query
        }
        viewModelScope.launch {
            try {
                val results = YtDlpBridge.searchCandidates(scopedQuery, limit = 12)
                val artists = results.mapNotNull { c ->
                    c.title.substringBefore(" - ").takeIf { it.isNotBlank() && it.length < 60 && it != c.title }
                }.distinctBy { it.lowercase() }.take(8)
                _uiState.update { it.copy(searchResults = results, searchArtists = artists, isSearching = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSearching = false, errorMessage = "Suche fehlgeschlagen: ${e.message}")
                }
            }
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

    private fun startSync(source: PlaylistSource, playlistId: String, sourceName: String) {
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
                _uiState.value.detailPlaylist?.let { loadDetail(it.folderName) }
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
                appendLine("(${event.index}/${event.total}) ${event.title} – ${event.phase.label}")
                SyncForegroundService.update(getApplication(), "(${event.index}/${event.total}) ${event.title}")
                _uiState.update {
                    it.copy(
                        progressCurrent = event.index,
                        progressTotal = event.total,
                        currentSong = "${event.title} – ${event.phase.label}"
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

    private fun loadLastLink(): String = prefs().getString(KEY_LAST_LINK, "") ?: ""
}
