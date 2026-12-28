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
import androidx.media3.common.PlaybackParameters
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
    /** Groesse des urspruenglichen Wiedergabekontexts (Playlist-Laenge). */
    val contextSize: Int = 0,
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    /** 0 = aus, 1 = ganze Liste wiederholen, 2 = einen Song in Dauerschleife. */
    val repeatMode: Int = Repeat.OFF,
    val shuffle: Boolean = false,
    /** Wiedergabegeschwindigkeit (0.5 bis 2.0). */
    val playbackSpeed: Float = 1f,
    /** Verbleibende Zeit des Sleep-Timers in Millisekunden (0 = aus). */
    val sleepTimerRemainingMs: Long = 0L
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

    /** Service faehrt gerade die gegenlaeufige Ueberblendungs-Rampe. */
    private var serviceCrossfading = false

    /** Index, den der Service als naechsten Titel vorbereitet hat. */
    private var preparedNextIndex: Int? = null

    /** Wiedergabekontext (Playlist) fuer automatisches Nachfuellen. */
    private var contextTracks: List<Track> = emptyList()
    private var refillCursor: Int = 0

    /** Vorab gewaehlter naechster Index im Shuffle (fuer Ueberblendung stabil). */
    private var shuffleNextIndex: Int? = null

    /** Verlauf fuer "Vorheriger" im Shuffle-Modus. */
    private val shuffleHistory = ArrayDeque<Int>()

    private var loadGeneration = 0
    private var loadJob: Job? = null
    private var consecutiveMissing = 0

    /** Letzte beobachtete Player-Position (erkennt Wiederholungs-Loops). */
    private var lastPlaybackPositionMs = 0L

    /** Queue-Groesse beim ersten Fehler einer Missing-Serie (feste Abbruchgrenze). */
    private var missingLimit = 0
    private val shuffleVisited = mutableSetOf<Int>()

    /** Startposition fuer den naechsten Titel (Fortsetzen nach App-Neustart). */
    private var pendingStartPositionMs = 0L

    /** Speed-Einstellung (bleibt ueber Titelwechsel erhalten). */
    private var playbackSpeed = 1f

    /** Sleep-Timer: absoluter Ablaufzeitpunkt in uptimeMillis (0 = aus). */
    private var sleepTimerEndMs = 0L

    /** Zuletzt an den Service gemeldete Queue (fuer Android Auto/Bluetooth). */
    private var lastSentQueue: Any? = null

    /** Android Auto/Bluetooth: volle Warteschlange an die MediaSession melden. */
    private fun sendQueueToService(c: MediaController, s: PlaybackState) {
        val args = Bundle().apply {
            putStringArrayList("titles", ArrayList(s.queue.map { it.title }))
            putStringArrayList("artists", ArrayList(s.queue.map { it.artist }))
            putStringArrayList("artworks", ArrayList(s.queue.map { it.coverUrl.orEmpty() }))
            putStringArrayList("ids", ArrayList(s.queue.map { it.filename }))
            putLongArray("durations", s.queue.map { it.durationMs }.toLongArray())
            putInt("index", s.queueIndex.coerceAtLeast(0))
        }
        sendCustomTo(c, PlaybackActions.ACTION_SET_QUEUE, args)
        lastSentQueue = Triple(s.queue, s.queueIndex, s.contextId)
    }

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
        serviceCrossfading = false
        preparedNextIndex = null
        sendCustom(PlaybackActions.ACTION_CANCEL_CROSSFADE)
    }

    private fun sendPrepareNext(track: Track, uri: String, nextIndex: Int) {
        val args = Bundle().apply {
            putString("uri", uri)
            putString("title", track.title)
            putString("artist", track.artist)
            putString("artwork_uri", track.coverUrl.orEmpty())
        }
        preparedNextIndex = nextIndex
        sendCustom(PlaybackActions.ACTION_PREPARE_NEXT, args)
        crossfadeArmed = true
        crossfadeArmedSinceMs = 0L
    }

    /** Naechsten Titel im Service neu vorbereiten (Queue/Modus geaendert). */
    private fun refreshPreparedNext() {
        sendCancelCrossfade()
        preloadedUri = null
        shuffleNextIndex = null
        if (fadeSeconds <= 0 ||
            _state.value.repeatMode == PlaybackState.Repeat.ONE ||
            _state.value.queue.isEmpty()
        ) {
            return
        }
        preloadNext()
    }

    init {
        val nextReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    PlaybackActions.ACTION_NEXT_BROADCAST -> next()
                    PlaybackActions.ACTION_PREVIOUS_BROADCAST -> previous()
                    PlaybackActions.ACTION_CROSSFADED_BROADCAST -> handleCrossfaded()
                    PlaybackActions.ACTION_CROSSFADE_STARTED -> serviceCrossfading = true
                    PlaybackActions.ACTION_CROSSFADE_ABORTED -> handleCrossfadeAborted()
                    PlaybackActions.ACTION_JUMP_BROADCAST -> {
                        val idx = intent.getIntExtra("index", -1)
                        val pos = intent.getLongExtra("position_ms", 0L)
                        if (idx in _state.value.queue.indices) {
                            pendingStartPositionMs = pos.coerceAtLeast(0L)
                            if (idx == _state.value.queueIndex && _state.value.track != null) {
                                pendingStartPositionMs = 0L
                                seekTo(pos)
                            } else {
                                playQueueAt(idx)
                            }
                        }
                    }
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
                addAction(PlaybackActions.ACTION_CROSSFADE_STARTED)
                addAction(PlaybackActions.ACTION_CROSSFADE_ABORTED)
                addAction(PlaybackActions.ACTION_JUMP_BROADCAST)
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
                            val ctrl = controller ?: return
                            if (isPlaying) {
                                // Wenn Play von aussen kommt (Benachrichtigung,
                                // Sperrbildschirm, Bluetooth) und unser Ducking den
                                // Pegel beim Pausieren auf 0 gesetzt hat, sauber
                                // wieder einblenden statt stumm zu bleiben.
                                if (duckFactor < 1f && duckJob?.isActive != true) {
                                    val from = duckFactor.coerceIn(0f, 1f)
                                    if (from <= 0.001f) {
                                        duckFactor = 0f
                                        ctrl.volume = 0f
                                    }
                                    duckJob = scope.launch {
                                        animateDuck(ctrl, from, 1f, DUCK_MS)
                                    }
                                }
                            } else if (!ctrl.playWhenReady) {
                                // Echte externe Pause (z. B. Audio-Fokus verloren):
                                // beim naechsten Abspielen von 0 an einblenden.
                                if (duckJob?.isActive != true) {
                                    duckJob?.cancel()
                                    duckJob = null
                                    duckFactor = 0f
                                    ctrl.volume = 0f
                                }
                            }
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
                    c.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
                    lastSentQueue = null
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
                val snapshot = _state.value
                if (c != null && snapshot.queue.isNotEmpty()) {
                    val queueKey = Triple(snapshot.queue, snapshot.queueIndex, snapshot.contextId)
                    if (queueKey != lastSentQueue) sendQueueToService(c, snapshot)
                }
                if (sleepTimerEndMs > 0L) {
                    val remaining = (sleepTimerEndMs - SystemClock.uptimeMillis()).coerceAtLeast(0L)
                    if (remaining <= 0L) {
                        sleepTimerEndMs = 0L
                        _state.update { it.copy(sleepTimerRemainingMs = 0L) }
                        if (c != null && c.isPlaying) {
                            sendCancelCrossfade()
                            c.pause()
                            _state.update { it.copy(isPlaying = false) }
                        }
                    } else if (tick % 10 == 0) {
                        _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                    }
                }
                if (c != null && _state.value.track != null) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration
                    // Player-Schleife (z. B. Repeat One): Am Titelende springt die
                    // Position auf 0 zurueck. Dort sauber neu einblenden.
                    if (c.isPlaying && dur > 0L &&
                        lastPlaybackPositionMs > dur - 1_500L &&
                        pos + 1_000L < lastPlaybackPositionMs
                    ) {
                        fadingIn = fadeSeconds > 0
                    }
                    lastPlaybackPositionMs = pos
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
        pendingStartPositionMs = 0L
        startSetup(playlistId, tracks, setup)
    }

    /**
     * App-Start: baut die Warteschlange komplett neu aus der zuletzt gespielten
     * Playlist und startet den zuletzt gespielten Titel automatisch.
     */
    fun restoreAndPlay(
        playlistId: String,
        tracks: List<Track>,
        lastTrack: Track?,
        startPositionMs: Long = 0L
    ) {
        if (lastTrack == null) return
        if (tracks.isEmpty() && lastTrack.filename.isBlank()) return
        val setup = QueueLogic.initialQueue(tracks, lastTrack)
        if (setup.queue.isEmpty()) return
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        startSetup(playlistId, tracks, setup)
    }

    private fun startSetup(playlistId: String, tracks: List<Track>, setup: QueueSetup) {
        if (setup.queue.isEmpty()) return
        loadJob?.cancel()
        loadGeneration++
        consecutiveMissing = 0
        shuffleVisited.clear()
        shuffleHistory.clear()
        shuffleNextIndex = null
        contextTracks = tracks
        refillCursor = setup.cursor
        val index = setup.currentIndex.coerceIn(setup.queue.indices)
        _state.update {
            it.copy(
                contextId = playlistId,
                contextSize = tracks.size,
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
        sendCancelCrossfade()
        shuffleVisited.clear()
        shuffleHistory.clear()
        shuffleNextIndex = null
        consecutiveMissing = 0
        _state.update { it.copy(queueIndex = index) }
        loadCurrent()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (_state.value.track == null) return
        duckJob?.cancel()
        duckJob = null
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
            if (!serviceCrossfading) c.volume = fadeFactor(c) * duckFactor
            delay(stepMs)
        }
        duckFactor = to
        if (!serviceCrossfading) c.volume = fadeFactor(c) * duckFactor
    }

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val duration = c.duration
        val target = if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0)
        // Laufende Ueberblendung beim Spulen abbrechen, sonst wuerde der
        // bereits gestartete naechste Titel nach der Rampe uebernehmen.
        val crossfadingNow = serviceCrossfading
        if (crossfadingNow) sendCancelCrossfade()
        if (target == 0L) fadingIn = true
        c.seekTo(target)
        _state.update { it.copy(positionMs = target.coerceAtLeast(0)) }
        if (crossfadingNow) preloadNext()
    }

    fun seekBy(deltaMs: Long) {
        seekTo((controller?.currentPosition ?: 0) + deltaMs)
    }

    fun next() {
        maybeRefill()
        val s = _state.value
        if (s.queue.isEmpty()) return
        sendCancelCrossfade()
        val idx = nextIndex(s)
        if (idx == null) {
            controller?.pause()
            _state.update { it.copy(isPlaying = false) }
            return
        }
        advanceToIndex(idx)
    }

    /**
     * Springt direkt zum vorherigen Titel (kein Umweg ueber den Songanfang).
     * Shuffle nutzt den Wiedergabeverlauf; kurze Playlists und Repeat schlaufen.
     */
    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        sendCancelCrossfade()
        val idx: Int? = if (s.shuffle && s.queue.size > 1) {
            var fromHistory: Int? = null
            while (shuffleHistory.isNotEmpty()) {
                val candidate = shuffleHistory.removeLast()
                if (candidate in s.queue.indices && candidate != s.queueIndex) {
                    fromHistory = candidate
                    break
                }
            }
            fromHistory ?: run {
                val candidates = s.queue.indices.filter { it != s.queueIndex }
                if (candidates.isEmpty()) null else candidates.random()
            }
        } else {
            val looping = isLooping(s)
            QueueLogic.previousSequentialIndex(s.queue.size, s.queueIndex, repeatAll = looping)
        }
        if (idx == null || idx !in s.queue.indices) return
        if (idx == s.queueIndex) {
            // Einziger Titel (oder Anfang ohne Loop): aktuellen Titel neu starten.
            seekTo(0)
            _state.update { it.copy(queueIndex = idx) }
            if (!s.isPlaying) controller?.play()
            // sendCancelCrossfade oben hat die Vorbereitung verworfen; neu
            // vorbereiten, damit die Ueberblendung auch nach dem Neustart wirkt.
            if (fadeSeconds > 0) preloadNext()
            return
        }
        shuffleNextIndex = null
        consecutiveMissing = 0
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    /** Wechselt zum Index [idx] inkl. Shuffle-Verlauf und bricht Vorbereitungen ab. */
    private fun advanceToIndex(idx: Int) {
        val s = _state.value
        if (idx !in s.queue.indices) return
        if (s.shuffle && s.queue.size > 1 && idx != s.queueIndex) {
            shuffleVisited.add(s.queueIndex)
            shuffleHistory.addLast(s.queueIndex)
            if (shuffleHistory.size > 200) shuffleHistory.removeFirst()
        }
        shuffleNextIndex = null
        consecutiveMissing = 0
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    /** Aendert die Wiedergabegeschwindigkeit (0.5 bis 2.0). */
    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2f)
        _state.update { it.copy(playbackSpeed = playbackSpeed) }
        controller?.setPlaybackParameters(PlaybackParameters(playbackSpeed, 1f))
    }

    /** Startet den Sleep-Timer: nach [minutes] Minuten wird die Wiedergabe pausiert (0 = aus). */
    fun setSleepTimer(minutes: Int) {
        sleepTimerEndMs = if (minutes <= 0) {
            0L
        } else {
            SystemClock.uptimeMillis() + minutes * 60_000L
        }
        _state.update {
            it.copy(sleepTimerRemainingMs = (sleepTimerEndMs - SystemClock.uptimeMillis()).coerceAtLeast(0L))
        }
    }

    fun cancelSleepTimer() {
        sleepTimerEndMs = 0L
        _state.update { it.copy(sleepTimerRemainingMs = 0L) }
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
        val newShuffle = !_state.value.shuffle
        shuffleVisited.clear()
        shuffleHistory.clear()
        _state.update { it.copy(shuffle = newShuffle) }
        if (newShuffle && _state.value.queue.size > 1 &&
            _state.value.queueIndex in _state.value.queue.indices
        ) {
            // Die upcoming-Einträge der Warteschlange mischen, damit sich die
            // Wiedergabereihenfolge tatsächlich ändert.
            val list = _state.value.queue.toMutableList()
            val start = _state.value.queueIndex.coerceIn(0, list.lastIndex)
            if (start < list.lastIndex) {
                java.util.Collections.shuffle(list.subList(start + 1, list.size))
            }
            _state.update { it.copy(queue = list) }
        }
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
        serviceCrossfading = false
        preparedNextIndex = null
        shuffleNextIndex = null
        duckFactor = 1f
        loadGeneration++
        consecutiveMissing = 0
        lastPlaybackPositionMs = 0L
        shuffleVisited.clear()
        shuffleHistory.clear()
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
        shuffleHistory.clear()
        _state.update { it.copy(queue = edit.queue, queueIndex = edit.currentIndex) }
        refreshPreparedNext()
    }

    /** Stellt einen zuvor entfernten Titel an seiner Position wieder her (Rueckgaengig). */
    fun restoreQueueItem(index: Int, track: Track) {
        val s = _state.value
        val insertAt = index.coerceIn(0, s.queue.size)
        val wasEmpty = s.queue.isEmpty()
        val newQueue = s.queue.toMutableList().apply { add(insertAt, track) }
        val newIndex = when {
            wasEmpty -> 0
            insertAt <= s.queueIndex -> (s.queueIndex + 1).coerceAtMost(newQueue.lastIndex)
            else -> s.queueIndex.coerceIn(0, newQueue.lastIndex)
        }
        shuffleVisited.clear()
        shuffleHistory.clear()
        shuffleNextIndex = null
        _state.update { it.copy(queue = newQueue, queueIndex = newIndex) }
        if (wasEmpty || _state.value.track == null) loadCurrent() else refreshPreparedNext()
    }

    fun removeQueueItem(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val edit = QueueLogic.remove(s.queue, s.queueIndex, index)
        shuffleVisited.clear()
        shuffleHistory.clear()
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
     * Bei kurzen Playlists sind doppelte Eintraege erlaubt (Loop); sonst wird
     * ein bereits vorhandener Titel nicht erneut eingefuegt.
     * @return true, wenn der Titel eingefuegt wurde.
     */
    fun insertQueueTrack(track: Track, index: Int): Boolean {
        val s = _state.value
        val wasEmpty = s.queue.isEmpty()
        val allowDuplicate = isShortQueue(s)
        val position = index.coerceIn(0, s.queue.size)
        val edit = QueueLogic.insert(
            queue = s.queue,
            currentIndex = s.queueIndex,
            track = track,
            index = position,
            allowDuplicate = allowDuplicate
        )
        if (edit.queue == s.queue && edit.currentIndex == s.queueIndex) return false
        shuffleVisited.clear()
        shuffleHistory.clear()
        shuffleNextIndex = null
        _state.update { it.copy(queue = edit.queue, queueIndex = edit.currentIndex) }
        if (wasEmpty && edit.queue.isNotEmpty()) loadCurrent() else refreshPreparedNext()
        return true
    }

    /** Wahre, wenn die laufende Playlist als "kurz" gilt (Loop + Duplikate erlaubt). */
    private fun isShortQueue(s: PlaybackState): Boolean =
        QueueLogic.isShortPlaylist(contextTracks.size) ||
            QueueLogic.isShortPlaylist(s.queue.size)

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

    private fun fadeFactor(c: MediaController, allowEndFade: Boolean = true): Float {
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
            allowEndFade && pos > dur - effectiveFadeMs ->
                (dur - pos).toFloat() / effectiveFadeMs
            else -> 1f
        }.coerceIn(0f, 1f)
        if (pos >= effectiveFadeMs) fadingIn = false
        return volume
    }

    private fun applyFade(c: MediaController) {
        // Waehrend der Service die Ueberblendungs-Rampe faehrt, gehoert ihm die
        // Lautstaerke des Haupt-Players (sonst wuerde dieser Tick sie alle 100 ms
        // ueberschreiben). Ist der naechste Titel fuer die Ueberblendung
        // vorbereitet, uebernimmt der Service auch das Ausblenden am Titelende.
        if (serviceCrossfading) return
        val endFadeByService = crossfadeArmed && fadeSeconds > 0
        c.volume = fadeFactor(c, allowEndFade = !endFadeByService) * duckFactor
    }

    private fun loadCurrent() {
        // Vorbereitete Ueberblendung verwerfen, bevor ein neuer Titel geladen
        // wird (sonst koennte der Service noch den alten naechsten starten).
        sendCancelCrossfade()
        lastPlaybackPositionMs = 0L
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
        shuffleNextIndex = null
        val generation = ++loadGeneration
        val startPosition = pendingStartPositionMs.coerceIn(
            0L,
            track.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        )
        pendingStartPositionMs = 0L
        _state.update {
            it.copy(
                track = track,
                positionMs = startPosition,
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
            startPlayback(c, mediaUri, track, startPosition)
            // Nach dem Start immer den naechsten Titel vorbereiten, damit
            // die Ueberblendung zum naechsten Titel moeglich ist.
            preloadNext()
        }
    }

    /** Loest die URI des naechsten Titels im Hintergrund auf (sequentiell). */
    private fun preloadNext() {
        preloadJob?.cancel()
        // Erst nachfuellen: Crossfade braucht auch am Queue-Ende einen Nachfolger.
        maybeRefill()
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.repeatMode == PlaybackState.Repeat.ONE) return
        val nextIdx = nextIndex(s) ?: return
        if (nextIdx == s.queueIndex) return
        val nextTrack = s.queue[nextIdx]
        val alreadyPrepared = preloadedUri?.first == nextTrack.filename &&
            (fadeSeconds <= 0 || preparedNextIndex == nextIdx)
        if (alreadyPrepared) return
        val generation = loadGeneration
        preloadJob = scope.launch {
            val uri = withContext(Dispatchers.IO) {
                StorageManager.resolveAudioUri(appContext, nextTrack.filename)
            } ?: return@launch
            if (generation != loadGeneration) return@launch
            preloadedUri = nextTrack.filename to uri
            // Echte Ueberblendung: naechsten Titel im Service vorbereiten,
            // wenn er immer noch der gewaehlte Nachfolger ist.
            val now = _state.value
            if (fadeSeconds <= 0 || now.repeatMode == PlaybackState.Repeat.ONE ||
                now.queue.isEmpty()
            ) {
                return@launch
            }
            val expectedIndex = nextIndex(now) ?: return@launch
            if (expectedIndex == now.queueIndex) return@launch
            if (now.queue.getOrNull(expectedIndex)?.filename == nextTrack.filename) {
                sendPrepareNext(nextTrack, uri, expectedIndex)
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

    private fun startPlayback(
        c: MediaController,
        uri: String,
        track: Track,
        startPositionMs: Long = 0L
    ) {
        // Vorbereiteter naechster Titel im Service verwerfen, bevor der
        // Session-Player ein neues MediaItem bekommt (Reihenfolge auf dem
        // Main-Looper des Services bleibt erhalten).
        sendCancelCrossfade()
        duckJob?.cancel()
        duckJob = null
        duckFactor = 1f
        serviceCrossfading = false
        preloadedUri = null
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
        lastPlaybackPositionMs = 0L
        c.volume = if (fadeSeconds > 0) 0f else 1f
        c.prepare()
        if (startPositionMs > 0L) {
            c.seekTo(startPositionMs)
            _state.update { it.copy(positionMs = startPositionMs) }
        }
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
        serviceCrossfading = false
        crossfadeArmed = false
        crossfadeArmedSinceMs = 0L
        lastCrossfadeAdvanceMs = SystemClock.uptimeMillis()
        // Erst nachfuellen, dann weiterschalten: Am Queue-Ende gibt es
        // dadurch immer einen Folgetitel statt eines Stopps.
        maybeRefill()
        val s = _state.value
        if (s.queue.isEmpty()) return
        val prepared = preparedNextIndex
        preparedNextIndex = null
        val idx = when {
            prepared != null && prepared in s.queue.indices -> prepared
            else -> nextIndex(s) ?: return
        }
        if (idx != s.queueIndex && s.shuffle && s.queue.size > 1) {
            shuffleVisited.add(s.queueIndex)
            shuffleHistory.addLast(s.queueIndex)
            if (shuffleHistory.size > 200) shuffleHistory.removeFirst()
        }
        shuffleNextIndex = null
        consecutiveMissing = 0
        lastPlaybackPositionMs = 0L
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
        applyPlayerRepeatMode()
        fadingIn = false
        if (idx != s.queueIndex) {
            onTrackPlaybackStarted?.invoke(track, s.contextId)
        }
        maybeRefill()
        preloadNext()
    }

    /**
     * Der Service hat eine begonnene Ueberblendung abgebrochen (z. B. weil
     * von aussen pausiert wurde). Naechsten Titel wieder vorbereiten, damit
     * nach dem Fortsetzen erneut ueberblendet werden kann.
     */
    private fun handleCrossfadeAborted() {
        serviceCrossfading = false
        crossfadeArmed = false
        preparedNextIndex = null
        preloadedUri = null
        if (fadeSeconds > 0 && _state.value.track != null) {
            preloadNext()
        }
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
        advanceToIndex(idx)
    }

    /** Kurze Playlists (und Repeat) laufen immer in einer Endlosschleife. */
    private fun isLooping(s: PlaybackState): Boolean =
        s.repeatMode != PlaybackState.Repeat.OFF ||
            QueueLogic.isShortPlaylist(contextTracks.size) ||
            QueueLogic.isShortPlaylist(s.queue.size)

    /** Naechster Index gemaess Shuffle/Repeat; null = Ende ohne Wiederholung. */
    private fun nextIndex(s: PlaybackState): Int? {
        if (s.queue.isEmpty()) return null
        if (s.shuffle && s.queue.size > 1) {
            val preset = shuffleNextIndex
            if (preset != null && preset in s.queue.indices && preset != s.queueIndex) {
                return preset
            }
            val unvisited = s.queue.indices.filter { it != s.queueIndex && it !in shuffleVisited }
            if (unvisited.isNotEmpty()) {
                shuffleVisited.add(s.queueIndex)
                val picked = unvisited.random()
                shuffleNextIndex = picked
                return picked
            }
            if (!isLooping(s)) return null
            shuffleVisited.clear()
            shuffleVisited.add(s.queueIndex)
            val candidates = s.queue.indices.filter { it != s.queueIndex }
            if (candidates.isEmpty()) return s.queueIndex
            val picked = candidates.random()
            shuffleNextIndex = picked
            return picked
        }
        val repeatAll = s.repeatMode != PlaybackState.Repeat.OFF || isLooping(s)
        return QueueLogic.nextSequentialIndex(s.queue.size, s.queueIndex, repeatAll)
    }

    private companion object {
        /** Dauer des weichen Aus-/Einblendens bei Pause/Play (max. 1 s). */
        const val DUCK_MS = 450L
    }
}
