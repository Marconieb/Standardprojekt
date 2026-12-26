package com.example.playlistsync.player

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.playlistsync.model.Track
import com.example.playlistsync.storage.StorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Zustand des Offline-Players (nur lokale Dateien aus dem Musikordner). */
data class PlaybackState(
    val track: Track? = null,
    /** ID der Playlist, aus der die aktuelle Warteschlange stammt. */
    val contextId: String = "",
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** 0 = aus, 1 = ganze Liste wiederholen, 2 = einen Song in Dauerschleife. */
    val repeatMode: Int = Repeat.OFF,
    val shuffle: Boolean = false
) {
    object Repeat {
        const val OFF = 0
        const val ALL = 1
        const val ONE = 2
    }
}

/**
 * Zentrale Offline-Player-Steuerung fuer die UI.
 *
 * Verbindet sich als MediaController mit [PlaybackService]; die Wiedergabe
 * laeuft dadurch auch im Hintergrund und erscheint in Benachrichtigung und
 * Sperrbildschirm. Es werden ausschliesslich lokale Dateien abgespielt -
 * es gibt keine Online-Streams, Radio-Queues oder Empfehlungen.
 */
class PlaybackController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Wird gerufen, sobald ein lokaler Titel erfolgreich zu spielen beginnt. */
    var onTrackPlaybackStarted: ((Track, String) -> Unit)? = null

    /** Wird gerufen, wenn die Audiodatei eines Titels fehlt (danach wird automatisch gesprungen). */
    var onTrackMissing: ((Track) -> Unit)? = null

    private var controller: MediaController? = null

    /** Ueberblendung zwischen Songs in Sekunden (0 = aus). */
    private var fadeSeconds: Int = 3
    private var fadingIn = false

    /** Lautstaerke-Faktor fuer weiches Pausieren/Fortsetzen (Ducking). */
    private var duckFactor = 1f
    private var duckJob: Job? = null

    /** Voraufgeloeste URI des naechsten Titels (kleinere Luecke beim Wechsel). */
    private var preloadJob: Job? = null
    private var preloadedUri: Pair<String, String>? = null

    /** Echte Ueberblendung laeuft/bereitet sich im Service vor. */
    private var crossfadeArmed = false
    private var crossfadeArmedSinceMs = 0L
    private var lastCrossfadeAdvanceMs = 0L

    /** Wiedergabekontext (Playlist) fuer automatisches Nachfuellen. */
    private var contextTracks: List<Track> = emptyList()
    private var refillCursor: Int = 0

    private var loadGeneration = 0
    private var loadJob: Job? = null
    private var consecutiveMissing = 0

    /** Queue-Groesse beim ersten Fehler einer Missing-Serie (feste Abbruchgrenze). */
    private var missingLimit = 0
    private val shuffleVisited = mutableSetOf<Int>()

    fun setFadeSeconds(seconds: Int) {
        fadeSeconds = seconds.coerceIn(0, 10)
        sendFadeToService()
        if (fadeSeconds <= 0) {
            crossfadeArmed = false
            crossfadeArmedSinceMs = 0L
        } else {
            refreshPreparedNext()
        }
    }

    private fun sendCustomTo(c: MediaController, action: String, args: Bundle = Bundle.EMPTY) {
        // Die Daten gehoeren in das extras-Bundle (zweiter Parameter) -
        // genau dieses Bundle bekommt der Service als "args" im Callback.
        runCatching { c.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args) }
    }

    private fun sendCustom(action: String, args: Bundle = Bundle.EMPTY) {
        controller?.let { sendCustomTo(it, action, args) }
    }

    private fun sendFadeToService() {
        sendCustom(
            PlaybackActions.ACTION_SET_FADE,
            Bundle().apply { putLong("fade_ms", fadeSeconds * 1000L) }
        )
    }

    private fun sendCancelCrossfade() {
        crossfadeArmed = false
        crossfadeArmedSinceMs = 0L
        sendCustom(PlaybackActions.ACTION_CANCEL_CROSSFADE)
    }

    private fun sendPrepareNext(track: Track, uri: String) {
        val args = Bundle().apply {
            putString("uri", uri)
            putString("title", track.title)
            putString("artist", track.artist)
            putString("artwork_uri", track.coverUrl.orEmpty())
        }
        sendCustom(PlaybackActions.ACTION_PREPARE_NEXT, args)
        crossfadeArmed = true
        crossfadeArmedSinceMs = 0L
    }

    /** Naechsten Titel im Service neu vorbereiten (Queue/Modus geaendert). */
    private fun refreshPreparedNext() {
        if (fadeSeconds <= 0 || _state.value.shuffle ||
            _state.value.repeatMode == PlaybackState.Repeat.ONE ||
            _state.value.queue.isEmpty()
        ) {
            sendCancelCrossfade()
            return
        }
        sendCancelCrossfade()
        preloadedUri = null
        preloadNext()
    }

    init {
        val nextReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    PlaybackActions.ACTION_NEXT_BROADCAST -> next()
                    PlaybackActions.ACTION_PREVIOUS_BROADCAST -> previous()
                    PlaybackActions.ACTION_CROSSFADED_BROADCAST -> handleCrossfaded()
                }
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            nextReceiver,
            IntentFilter().apply {
                addAction(PlaybackActions.ACTION_NEXT_BROADCAST)
                addAction(PlaybackActions.ACTION_PREVIOUS_BROADCAST)
                addAction(PlaybackActions.ACTION_CROSSFADED_BROADCAST)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Klassenname statt ::class: PlaybackService ist @UnstableApi-markiert,
        // ein Typbezug wuerde das Opt-in in diesen init-Block propagieren.
        val token = SessionToken(
            appContext,
            ComponentName(appContext, "com.example.playlistsync.player.PlaybackService")
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                controller = future.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _state.update { it.copy(isPlaying = isPlaying) }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            when (playbackState) {
                                Player.STATE_BUFFERING -> _state.update {
                                    if (it.track != null) it.copy(isBuffering = true) else it
                                }
                                Player.STATE_READY -> _state.update { it.copy(isBuffering = false) }
                                Player.STATE_ENDED -> advanceAutomatically()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            // Datei wahrend der Wiedergabe entfernt/unlesbar: melden und weiterspringen.
                            val track = _state.value.track ?: return
                            handleMissingTrack(track, loadGeneration)
                        }
                    })
                    sendCustomTo(
                        c,
                        PlaybackActions.ACTION_SET_FADE,
                        Bundle().apply { putLong("fade_ms", fadeSeconds * 1000L) }
                    )
                }
            } catch (e: Exception) {
                // Service nicht verfuegbar - UI zeigt dann keinen laufenden Player.
            }
        }, ContextCompat.getMainExecutor(appContext))

        // Position und Ueberblendung regelmaessig aktualisieren.
        scope.launch {
            var tick = 0
            while (isActive) {
                val c = controller
                if (c != null && _state.value.track != null) {
                    applyFade(c)
                    // Fallback: Service-Ueberblendung gemeldet, aber kein Broadcast
                    // gekommen (z. B. Player am Ende) -> normal weiterschalten.
                    if (crossfadeArmed && c.playbackState == Player.STATE_ENDED) {
                        if (crossfadeArmedSinceMs == 0L) {
                            crossfadeArmedSinceMs = SystemClock.uptimeMillis()
                        } else if (SystemClock.uptimeMillis() - crossfadeArmedSinceMs > 1_500L) {
                            crossfadeArmed = false
                            crossfadeArmedSinceMs = 0L
                            advanceAutomatically()
                        }
                    } else if (!crossfadeArmed) {
                        crossfadeArmedSinceMs = 0L
                    }
                    if (tick % 5 == 0) {
                        val duration = c.duration
                        _state.update {
                            it.copy(
                                positionMs = c.currentPosition.coerceAtLeast(0),
                                durationMs = if (duration > 0) duration else it.durationMs
                            )
                        }
                    }
                }
                tick++
                delay(100)
            }
        }
    }

    // --- Start / Kontext -------------------------------------------------------

    /**
     * Spielt einen Titel aus einer Playlist ab [startIndex]. Die Warteschlange
     * startet mit diesem Titel und den naechsten 10 Titeln der Playlist und
     * fuellt automatisch weiter nach.
     */
    fun playFromPlaylist(playlistId: String, tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        val setup = QueueLogic.queueFromIndex(tracks, startIndex)
        startSetup(playlistId, tracks, setup)
    }

    /**
     * App-Start: baut die Warteschlange komplett neu aus der zuletzt gespielten
     * Playlist und startet den zuletzt gespielten Titel automatisch.
     */
    fun restoreAndPlay(playlistId: String, tracks: List<Track>, lastTrack: Track?) {
        if (lastTrack == null) return
        if (tracks.isEmpty() && lastTrack.filename.isBlank()) return
        val setup = QueueLogic.initialQueue(tracks, lastTrack)
        if (setup.queue.isEmpty()) return
        startSetup(playlistId, tracks, setup)
    }

    private fun startSetup(playlistId: String, tracks: List<Track>, setup: QueueSetup) {
        if (setup.queue.isEmpty()) return
        loadJob?.cancel()
        loadGeneration++
        consecutiveMissing = 0
        shuffleVisited.clear()
        contextTracks = tracks
        refillCursor = setup.cursor
        val index = setup.currentIndex.coerceIn(setup.queue.indices)
        _state.update {
            it.copy(
                contextId = playlistId,
                queue = setup.queue,
                queueIndex = index
            )
        }
        loadCurrent()
    }

    // --- Wiedergabe-Steuerung --------------------------------------------------

    /** Springt direkt zu einem Eintrag der Warteschlange (Tippen in der Queue-Ansicht). */
    fun playQueueAt(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        if (index == s.queueIndex && s.track != null) {
            if (!s.isPlaying) controller?.play()
            return
        }
        shuffleVisited.clear()
        consecutiveMissing = 0
        _state.update { it.copy(queueIndex = index) }
        loadCurrent()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (_state.value.track == null) return
        duckJob?.cancel()
        if (c.isPlaying) {
            // Laufende Ueberblendung abbrechen, damit nicht der naechste
            // Titel allein weiterlaeuft, waehrend die UI pausiert.
            sendCancelCrossfade()
            // Schnell leiser werden (max. 1 s), dann pausieren.
            duckJob = scope.launch {
                animateDuck(c, duckFactor, 0f, DUCK_MS)
                if (isActive) {
                    c.pause()
                    _state.update { it.copy(isPlaying = false) }
                }
            }
        } else {
            duckFactor = 0f
            c.volume = 0f
            c.play()
            duckJob = scope.launch {
                animateDuck(c, 0f, 1f, DUCK_MS)
            }
        }
    }

    private suspend fun animateDuck(c: MediaController, from: Float, to: Float, durationMs: Long) {
        val steps = 9
        val stepMs = (durationMs / steps).coerceAtLeast(16L)
        for (step in 1..steps) {
            if (!currentCoroutineContext().isActive) return
            duckFactor = from + (to - from) * (step.toFloat() / steps)
            c.volume = fadeFactor(c) * duckFactor
            delay(stepMs)
        }
        duckFactor = to
        c.volume = fadeFactor(c) * duckFactor
    }

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val duration = c.duration
        val target = if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0)
        if (target == 0L) fadingIn = true
        c.seekTo(target)
        _state.update { it.copy(positionMs = target.coerceAtLeast(0)) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo((controller?.currentPosition ?: 0) + deltaMs)
    }

    fun next() {
        maybeRefill()
        val s = _state.value
        if (s.queue.isEmpty()) return
        val idx = nextIndex(s)
        if (idx == null) {
            controller?.pause()
            _state.update { it.copy(isPlaying = false) }
            return
        }
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    fun previous() {
        // Wie bei Spotify: erst an den Anfang des Songs, dann zum vorherigen.
        if ((controller?.currentPosition ?: 0) > 3_000) {
            seekTo(0)
            return
        }
        val s = _state.value
        if (s.queue.isEmpty()) return
        val idx = QueueLogic.previousSequentialIndex(
            s.queue.size,
            s.queueIndex,
            repeatAll = s.repeatMode != PlaybackState.Repeat.OFF
        )
        if (idx < 0 || idx == s.queueIndex) return
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    fun toggleRepeat() {
        val next = when (_state.value.repeatMode) {
            PlaybackState.Repeat.OFF -> PlaybackState.Repeat.ALL
            PlaybackState.Repeat.ALL -> PlaybackState.Repeat.ONE
            else -> PlaybackState.Repeat.OFF
        }
        _state.update { it.copy(repeatMode = next) }
        applyPlayerRepeatMode()
        maybeRefill()
        refreshPreparedNext()
    }

    fun toggleShuffle() {
        shuffleVisited.clear()
        _state.update { it.copy(shuffle = !it.shuffle) }
        refreshPreparedNext()
    }

    /** Stoppt die Wiedergabe und leert die Warteschlange. */
    fun stop() {
        clearPlayback(keepRepeatSettings = true)
    }

    private fun clearPlayback(keepRepeatSettings: Boolean) {
        sendCancelCrossfade()
        loadJob?.cancel()
        loadJob = null
        duckJob?.cancel()
        duckJob = null
        preloadJob?.cancel()
        preloadJob = null
        preloadedUri = null
        duckFactor = 1f
        loadGeneration++
        consecutiveMissing = 0
        shuffleVisited.clear()
        contextTracks = emptyList()
        refillCursor = 0
        controller?.stop()
        controller?.volume = 1f
        fadingIn = false
        _state.update { old ->
            if (keepRepeatSettings) PlaybackState(repeatMode = old.repeatMode, shuffle = old.shuffle)
            else PlaybackState()
        }
    }

    // --- Warteschlange bearbeiten (nur im Speicher, Playlists bleiben unberuehrt) ---

    fun moveQueueItem(from: Int, to: Int) {
        val s = _state.value
        if (from !in s.queue.indices) return
        val target = to.coerceIn(0, s.queue.lastIndex)
        val edit = QueueLogic.move(s.queue, s.queueIndex, from, target)
        if (edit.queue == s.queue && edit.currentIndex == s.queueIndex) return
        shuffleVisited.clear()
        _state.update { it.copy(queue = edit.queue, queueIndex = edit.currentIndex) }
        refreshPreparedNext()
    }

    fun removeQueueItem(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val edit = QueueLogic.remove(s.queue, s.queueIndex, index)
        shuffleVisited.clear()
        if (edit.queue.isEmpty()) {
            clearPlayback(keepRepeatSettings = true)
            return
        }
        val removedCurrent = index == s.queueIndex
        _state.update { it.copy(queue = edit.queue, queueIndex = edit.currentIndex) }
        if (removedCurrent) {
            loadCurrent()
        } else {
            refreshPreparedNext()
        }
    }

    /**
     * Fuegt einen lokalen Titel an der gewuenschten Warteschlangenposition ein.
     * Manuelle Einfuegungen werden beim naechsten App-Start verworfen.
     */
    fun insertQueueTrack(track: Track, index: Int) {
        val s = _state.value
        val wasEmpty = s.queue.isEmpty()
        val edit = QueueLogic.insert(s.queue, s.queueIndex, track, index)
        shuffleVisited.clear()
        _state.update { it.copy(queue = edit.queue, queueIndex = edit.currentIndex) }
        if (wasEmpty && edit.queue.isNotEmpty()) loadCurrent() else refreshPreparedNext()
    }

    // --- intern ---------------------------------------------------------------

    private fun maybeRefill() {
        val s = _state.value
        if (!QueueLogic.shouldRefill(s.queue.size, s.queueIndex, refillCursor, contextTracks.size)) return
        val (newQueue, newCursor) = QueueLogic.refill(s.queue, refillCursor, contextTracks)
        refillCursor = newCursor
        if (newQueue.size != s.queue.size) {
            _state.update { it.copy(queue = newQueue) }
        }
    }

    private fun applyPlayerRepeatMode() {
        controller?.repeatMode =
            if (_state.value.repeatMode == PlaybackState.Repeat.ONE) Player.REPEAT_MODE_ONE
            else Player.REPEAT_MODE_OFF
    }

    private fun fadeFactor(c: MediaController): Float {
        val fadeMs = fadeSeconds * 1000L
        if (fadeMs <= 0) {
            fadingIn = false
            return 1f
        }
        val dur = c.duration
        val pos = c.currentPosition
        if (dur <= 0 || dur > 24 * 60 * 60 * 1000L) {
            // Dauer noch unbekannt: Einblenden nicht abbrechen (sonst
            // springt die Lautstaerke sofort auf 1 und der Balken wirkt wirkungslos).
            return if (fadingIn) 0f else 1f
        }
        val effectiveFadeMs = minOf(fadeMs, (dur / 2).coerceAtLeast(1L))
        val volume = when {
            fadingIn && pos < effectiveFadeMs -> pos.toFloat() / effectiveFadeMs
            pos > dur - effectiveFadeMs -> (dur - pos).toFloat() / effectiveFadeMs
            else -> 1f
        }.coerceIn(0f, 1f)
        if (pos >= effectiveFadeMs) fadingIn = false
        return volume
    }

    private fun applyFade(c: MediaController) {
        c.volume = fadeFactor(c) * duckFactor
    }

    private fun loadCurrent() {
        // Warteschlange endlos nachfuellen, bevor geladen wird: So gibt es
        // auch nach einem Sprung ans Queue-Ende immer einen naechsten Titel.
        maybeRefill()
        val s = _state.value
        val track = s.queue.getOrNull(s.queueIndex)
        if (track == null) {
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
            return
        }
        loadJob?.cancel()
        val generation = ++loadGeneration
        _state.update {
            it.copy(
                track = track,
                positionMs = 0,
                durationMs = track.durationMs,
                isBuffering = true,
                isPlaying = false
            )
        }
        val playbackContextId = s.contextId
        loadJob = scope.launch {
            val cached = preloadedUri?.takeIf { it.first == track.filename }?.second
            val mediaUri = cached ?: withContext(Dispatchers.IO) {
                StorageManager.resolveAudioUri(appContext, track.filename)
            }
            if (generation != loadGeneration) return@launch
            val c = awaitController()
            if (generation != loadGeneration) return@launch
            if (mediaUri == null) {
                handleMissingTrack(track, generation)
                return@launch
            }
            if (c == null) {
                _state.update { it.copy(isBuffering = false, isPlaying = false) }
                return@launch
            }
            consecutiveMissing = 0
            _state.update { it.copy(isBuffering = false) }
            onTrackPlaybackStarted?.invoke(track, playbackContextId)
            startPlayback(c, mediaUri, track)
            preloadNext()
        }
    }

    /** Loest die URI des naechsten Titels im Hintergrund auf (sequentiell). */
    private fun preloadNext() {
        preloadJob?.cancel()
        // Erst nachfuellen: Crossfade braucht auch am Queue-Ende einen Nachfolger.
        maybeRefill()
        val s = _state.value
        if (s.shuffle || s.queue.isEmpty()) return
        val nextIndex = when {
            s.queueIndex + 1 in s.queue.indices -> s.queueIndex + 1
            s.repeatMode != PlaybackState.Repeat.OFF -> 0
            else -> return
        }
        val nextTrack = s.queue[nextIndex]
        if (preloadedUri?.first == nextTrack.filename) return
        val generation = loadGeneration
        preloadJob = scope.launch {
            val uri = withContext(Dispatchers.IO) {
                StorageManager.resolveAudioUri(appContext, nextTrack.filename)
            } ?: return@launch
            preloadedUri = nextTrack.filename to uri
            if (generation != loadGeneration) return@launch
            // Echte Ueberblendung: naechsten Titel im Service vorbereiten,
            // wenn er immer noch der sequentielle Nachfolger ist.
            val now = _state.value
            if (fadeSeconds > 0 && !now.shuffle &&
                now.repeatMode != PlaybackState.Repeat.ONE && now.queue.isNotEmpty()
            ) {
                val expectedIndex = when {
                    now.queueIndex + 1 in now.queue.indices -> now.queueIndex + 1
                    now.repeatMode != PlaybackState.Repeat.OFF -> 0
                    else -> -1
                }
                if (expectedIndex >= 0 && expectedIndex != now.queueIndex &&
                    now.queue[expectedIndex].filename == nextTrack.filename
                ) {
                    sendPrepareNext(nextTrack, uri)
                }
            }
        }
    }

    /**
     * Fehlende Datei: kurz melden und automatisch zum naechsten Titel springen.
     * Sind alle Titel der Warteschlange nicht abspielbar, wird gestoppt.
     */
    private fun handleMissingTrack(track: Track, generation: Int) {
        if (generation != loadGeneration) return
        onTrackMissing?.invoke(track)
        consecutiveMissing++
        val s = _state.value
        // Abbruchgrenze beim ersten Fehler festhalten: Die Queue waechst
        // durch endloses Nachfuellen, die Grenze darf nicht mitwachsen,
        // sonst wuerden fehlende Dateien endlos durchprobiert.
        if (consecutiveMissing == 1) {
            missingLimit = s.queue.size.coerceAtLeast(1)
        }
        if (consecutiveMissing >= missingLimit) {
            clearPlayback(keepRepeatSettings = true)
            return
        }
        maybeRefill()
        val idx = nextIndex(_state.value)
        if (idx == null) {
            clearPlayback(keepRepeatSettings = true)
            return
        }
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    private fun startPlayback(c: MediaController, uri: String, track: Track) {
        // Vorbereiteter naechster Titel im Service verwerfen, bevor der
        // Session-Player ein neues MediaItem bekommt (Reihenfolge auf dem
        // Main-Looper des Services bleibt erhalten).
        sendCancelCrossfade()
        duckJob?.cancel()
        duckJob = null
        duckFactor = 1f
        // Metadaten inkl. Cover setzen: Die Android-Benachrichtigung und der
        // Sperrbildschirm zeigen damit Titel, Interpret und Lied-Cover.
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(track.coverUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .build()
        c.setMediaItem(
            MediaItem.Builder()
                .setUri(uri)
                .setMediaMetadata(metadata)
                .build()
        )
        applyPlayerRepeatMode()
        fadingIn = true
        c.volume = if (fadeSeconds > 0) 0f else 1f
        c.prepare()
        c.play()
        _state.update { it.copy(isBuffering = false) }
    }

    private suspend fun awaitController(): MediaController? {
        repeat(50) {
            controller?.let { return it }
            delay(100)
        }
        return controller
    }

    /**
     * Service hat die Ueberblendung beendet und den Session-Player getauscht:
     * Anzeige auf den naechsten Titel ziehen, ohne ihn neu zu laden.
     */
    private fun handleCrossfaded() {
        crossfadeArmed = false
        crossfadeArmedSinceMs = 0L
        lastCrossfadeAdvanceMs = SystemClock.uptimeMillis()
        // Erst nachfuellen, dann weiterschalten: Am Queue-Ende gibt es
        // dadurch immer einen Folgetitel statt eines Stopps.
        maybeRefill()
        val s = _state.value
        if (s.queue.isEmpty()) return
        val idx = when {
            s.queueIndex + 1 in s.queue.indices -> s.queueIndex + 1
            s.repeatMode == PlaybackState.Repeat.ALL && s.queue.size > 1 -> 0
            else -> return
        }
        if (idx == s.queueIndex) return
        consecutiveMissing = 0
        val track = s.queue[idx]
        _state.update {
            it.copy(
                queueIndex = idx,
                track = track,
                positionMs = 0,
                durationMs = track.durationMs,
                isBuffering = false,
                isPlaying = true
            )
        }
        onTrackPlaybackStarted?.invoke(track, s.contextId)
        maybeRefill()
        preloadNext()
    }

    private fun advanceAutomatically() {
        // Kommt das Titelende von einer laufenden Ueberblendung, wartet der
        // Service-Broadcast gleich im Anschluss (sonst wuerde doppelt gesprungen).
        if (crossfadeArmed) return
        if (SystemClock.uptimeMillis() - lastCrossfadeAdvanceMs < 3_000L) return
        val s = _state.value
        if (s.repeatMode == PlaybackState.Repeat.ONE) {
            fadingIn = true
            controller?.volume = if (fadeSeconds > 0) 0f else 1f
            controller?.seekTo(0)
            controller?.play()
            return
        }
        maybeRefill()
        val updated = _state.value
        val idx = nextIndex(updated)
        if (idx == null) {
            controller?.pause()
            _state.update { it.copy(isPlaying = false) }
            return
        }
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    /** Naechster Index gemaess Shuffle/Repeat; null = Ende ohne Wiederholung. */
    private fun nextIndex(s: PlaybackState): Int? {
        if (s.queue.isEmpty()) return null
        val repeatAll = s.repeatMode != PlaybackState.Repeat.OFF
        if (s.shuffle && s.queue.size > 1) {
            shuffleVisited.add(s.queueIndex)
            val unvisited = s.queue.indices.filter { it != s.queueIndex && it !in shuffleVisited }
            if (unvisited.isNotEmpty()) return unvisited.random()
            if (!repeatAll) return null
            shuffleVisited.clear()
            shuffleVisited.add(s.queueIndex)
            return s.queue.indices.filter { it != s.queueIndex }.random()
        }
        return QueueLogic.nextSequentialIndex(s.queue.size, s.queueIndex, repeatAll)
    }

    private companion object {
        /** Dauer des weichen Aus-/Einblendens bei Pause/Play (max. 1 s). */
        const val DUCK_MS = 450L
    }
}
