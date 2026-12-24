package com.example.playlistsync.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.storage.StorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Zentrale Player-Steuerung fuer die UI. Verbindet sich als MediaController mit
 * [PlaybackService] (MediaSessionService) - dadurch laeuft die Wiedergabe auch
 * im Hintergrund weiter und erscheint in der Benachrichtigung/Sperrbildschirm.
 *
 * Lebt als Singleton in [com.example.playlistsync.PlaylistSyncApp].
 */
data class PlaybackState(
    val track: IndexedTrack? = null,
    val folderName: String? = null,
    val queue: List<IndexedTrack> = emptyList(),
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

class PlaybackController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Wird gerufen, wenn eine Online-Radio-Queue endet (neue Vorschlaege nachladen). */
    var onOnlineQueueEnd: (() -> Unit)? = null

    /** Wird gerufen, wenn ein Online-Stream nicht aufloesbar ist (naechster/Fallback). */
    var onOnlineStreamFailed: (() -> Unit)? = null

    /** Wird gerufen, sobald ein Online-Titel erfolgreich aufgeloest wurde. */
    var onOnlineTrackStarted: (() -> Unit)? = null

    /** Wird gerufen, wenn die lokale Audiodatei eines Titels fehlt. */
    var onLocalTrackMissing: ((IndexedTrack) -> Unit)? = null

    private var controller: MediaController? = null

    /** Ueberblendung zwischen Songs in Sekunden (0 = aus). */
    private var fadeSeconds: Int = 3
    private var fadingIn = false

    fun setFadeSeconds(seconds: Int) {
        fadeSeconds = seconds.coerceIn(0, 10)
    }

    init {
        val nextReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == PlaybackService.ACTION_NEXT_BROADCAST) next()
            }
        }
        // Android 14+ verlangt RECEIVER_NOT_EXPORTED fuer interne Broadcasts;
        // ohne Flag wirft registerReceiver eine SecurityException beim Start.
        ContextCompat.registerReceiver(
            appContext,
            nextReceiver,
            IntentFilter(PlaybackService.ACTION_NEXT_BROADCAST),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                controller = future.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _state.update { it.copy(isPlaying = isPlaying) }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED) {
                                // Song zu Ende: naechsten starten oder wiederholen.
                                advanceAutomatically()
                            }
                        }
                    })
                }
            } catch (e: Exception) {
                // Service nicht verfuegbar - UI zeigt dann keinen laufenden Player.
            }
        }, ContextCompat.getMainExecutor(appContext))

        // Position & Ueberblendung regelmaessig aktualisieren.
        scope.launch {
            var tick = 0
            while (isActive) {
                val c = controller
                if (c != null && _state.value.track != null) {
                    applyFade(c)
                    if (tick % 5 == 0) {
                        _state.update {
                            it.copy(
                                positionMs = c.currentPosition.coerceAtLeast(0),
                                durationMs = c.duration.takeIf { d -> d > 0 } ?: it.durationMs
                            )
                        }
                    }
                }
                tick++
                delay(100)
            }
        }
    }

    /** Spielt [tracks] ab [startIndex] (z. B. eine ganze Playlist aus dem Detail-Screen). */
    fun playQueue(tracks: List<IndexedTrack>, startIndex: Int, folderName: String) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        shufflePlayed.clear()
        _state.update {
            it.copy(queue = tracks, queueIndex = startIndex, folderName = folderName)
        }
        loadCurrent()
    }

    /** Spielt eine Online-Queue (Radio/Vorschlaege); Stream-URLs werden lazy aufgeloest. */
    fun playOnlineQueue(tracks: List<IndexedTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        val idx = startIndex.coerceIn(tracks.indices)
        shufflePlayed.clear()
        _state.update {
            it.copy(
                queue = tracks,
                queueIndex = idx,
                folderName = "online",
                track = tracks[idx],
                positionMs = 0,
                durationMs = tracks[idx].durationMs,
                isBuffering = true,
                isPlaying = false
            )
        }
        loadCurrent()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (_state.value.track == null) return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val duration = c.duration.coerceAtLeast(0)
        c.seekTo(ms.coerceIn(0, duration))
        _state.update { it.copy(positionMs = ms) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo((controller?.currentPosition ?: 0) + deltaMs)
    }

    fun next() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val idx = nextIndex(s)
        if (idx == null) {
            controller?.pause()
            if (s.folderName == "online") onOnlineQueueEnd?.invoke()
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
        var idx = s.queueIndex - 1
        if (idx < 0) idx = if (s.repeatMode != PlaybackState.Repeat.OFF) s.queue.size - 1 else 0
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
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
    }

    fun stop() {
        controller?.stop()
        _state.update { PlaybackState(repeatMode = it.repeatMode, shuffle = it.shuffle) }
    }

    // --- intern ---------------------------------------------------------------

    private fun applyPlayerRepeatMode() {
        // Nur ONE an den Player geben: er hat immer genau ein MediaItem, ein
        // REPEAT_MODE_ALL wuerde sonst ebenfalls denselben Song wiederholen.
        controller?.repeatMode =
            if (_state.value.repeatMode == PlaybackState.Repeat.ONE) Player.REPEAT_MODE_ONE
            else Player.REPEAT_MODE_OFF
    }

    private fun applyFade(c: MediaController) {
        val fadeMs = fadeSeconds * 1000L
        if (fadeMs <= 0) {
            c.volume = 1f
            return
        }
        val dur = c.duration
        val pos = c.currentPosition
        if (dur <= 0) return
        val volume = when {
            fadingIn && pos < fadeMs -> pos.toFloat() / fadeMs
            pos > dur - fadeMs -> (dur - pos).toFloat() / fadeMs
            else -> 1f
        }.coerceIn(0f, 1f)
        if (pos >= fadeMs) fadingIn = false
        c.volume = volume
    }

    /** Generationszaehler: veraltete Ladevorgaenge duerfen den aktuellen Track nicht ueberschreiben. */
    private var loadGeneration = 0
    private var loadJob: kotlinx.coroutines.Job? = null
    private val shufflePlayed = mutableSetOf<Int>()

    private fun loadCurrent() {
        val s = _state.value
        val track = s.queue.getOrNull(s.queueIndex) ?: return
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
        val folder = s.folderName ?: return
        loadJob = scope.launch {
            if (folder == "online") {
                // Online: YouTube-Video-ID ggf. per Suche ermitteln und Stream-URL holen.
                val resolved = withContext(Dispatchers.IO) {
                    runCatching { RadioRecommender.resolveStreamUrl(track) }.getOrNull()
                }
                if (generation != loadGeneration) return@launch
                val c = awaitController() ?: return@launch
                if (generation != loadGeneration) return@launch
                if (resolved == null) {
                    c.stop()
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    onOnlineStreamFailed?.invoke()
                    return@launch
                }
                val updatedTrack = track.copy(youtubeId = resolved.videoId)
                replaceQueueTrack(s.queueIndex, updatedTrack, generation)
                _state.update { it.copy(track = updatedTrack, isBuffering = false) }
                ListeningHistory.record(updatedTrack)
                onOnlineTrackStarted?.invoke()
                startPlayback(c, resolved.url)
            } else {
                val mediaUri: Uri? = withContext(Dispatchers.IO) {
                    val filename = track.filename
                    if (filename.isBlank()) return@withContext null
                    val root = StorageManager.getMusicFolder(appContext)
                    // Gemeinsamer Musikordner; Legacy-Unterordner als Fallback.
                    root?.findFile(filename)?.uri
                        ?: root?.findFile(folder)?.findFile(filename)?.uri
                }
                if (generation != loadGeneration) return@launch
                val c = awaitController() ?: return@launch
                if (generation != loadGeneration) return@launch
                if (mediaUri == null) {
                    // Alten Ton stoppen, damit kein vorheriger Song weiterklingt.
                    c.stop()
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                    onLocalTrackMissing?.invoke(track)
                    return@launch
                }
                _state.update { it.copy(isBuffering = false) }
                ListeningHistory.record(track)
                startPlayback(c, mediaUri.toString())
            }
        }
    }

    private fun replaceQueueTrack(index: Int, updated: IndexedTrack, generation: Int) {
        if (generation != loadGeneration) return
        _state.update { st ->
            if (index !in st.queue.indices) return@update st
            val queue = st.queue.toMutableList()
            queue[index] = updated
            st.copy(queue = queue, track = if (st.queueIndex == index) updated else st.track)
        }
    }

    private fun startPlayback(c: MediaController, uri: String) {
        c.setMediaItem(MediaItem.fromUri(uri))
        applyPlayerRepeatMode()
        fadingIn = true
        c.volume = if (fadeSeconds > 0) 0f else 1f
        c.prepare()
        c.play()
        _state.update { it.copy(isBuffering = false) }
    }

    /** Wartet kurz, bis die MediaController-Verbindung steht (Service startet asynchron). */
    private suspend fun awaitController(): MediaController? {
        repeat(50) {
            controller?.let { return it }
            delay(100)
        }
        return controller
    }

    private fun advanceAutomatically() {
        val s = _state.value
        if (s.repeatMode == PlaybackState.Repeat.ONE) {
            controller?.seekTo(0)
            controller?.play()
            return
        }
        val idx = nextIndex(s)
        if (idx == null) {
            if (s.folderName == "online") onOnlineQueueEnd?.invoke()
            return
        }
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    /** Naechster Index; null = Ende ohne Wiederholung. */
    private fun nextIndex(s: PlaybackState): Int? {
        if (s.queue.isEmpty()) return null
        if (s.shuffle && s.queue.size > 1) {
            shufflePlayed.add(s.queueIndex)
            if (s.repeatMode == PlaybackState.Repeat.OFF) {
                // Jeden Song genau einmal, dann Ende (kein endlos Shuffeln).
                val remaining = s.queue.indices.filter { it !in shufflePlayed }
                return remaining.randomOrNull()
            }
            val others = s.queue.indices.filter { it != s.queueIndex }
            return others.random()
        }
        val next = s.queueIndex + 1
        return when {
            next < s.queue.size -> next
            s.repeatMode != PlaybackState.Repeat.OFF -> 0
            else -> null
        }
    }
}
