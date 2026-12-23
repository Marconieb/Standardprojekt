package com.example.playlistsync.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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
 * Zentraler Musik-Player (Media3/ExoPlayer) fuer die ganze App.
 * Lebt als Singleton in [com.example.playlistsync.PlaylistSyncApp], damit die
 * Wiedergabe Activity-/Screen-Wechsel ueberlebt.
 */
data class PlaybackState(
    val track: IndexedTrack? = null,
    val folderName: String? = null,
    val queue: List<IndexedTrack> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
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

    private val player: ExoPlayer = ExoPlayer.Builder(appContext).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    // ExoPlayer hat den Song zu Ende gespielt -> naechsten starten
                    // (oder den Song wiederholen, wenn Repeat ONE aktiv ist).
                    advanceAutomatically()
                }
            }
        })
    }

    init {
        // Position fuer Seekbar & Anzeige regelmaessig aktualisieren.
        scope.launch {
            while (isActive) {
                val s = _state.value
                if (s.track != null) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0),
                            durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs
                        )
                    }
                }
                delay(500)
            }
        }
    }

    /** Spielt [tracks] ab [startIndex] (z. B. eine ganze Playlist aus dem Detail-Screen). */
    fun playQueue(tracks: List<IndexedTrack>, startIndex: Int, folderName: String) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        _state.update {
            it.copy(queue = tracks, queueIndex = startIndex, folderName = folderName)
        }
        loadCurrent()
    }

    fun togglePlayPause() {
        if (_state.value.track == null) return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(ms: Long) {
        val duration = player.duration.coerceAtLeast(0)
        player.seekTo(ms.coerceIn(0, duration))
        _state.update { it.copy(positionMs = ms) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun next() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val idx = nextIndex(s, manual = true) ?: run {
            player.pause()
            return
        }
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    fun previous() {
        // Wie bei Spotify: erst an den Anfang des Songs, dann zum vorherigen.
        if (player.currentPosition > 3_000) {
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
        player.repeatMode =
            if (next == PlaybackState.Repeat.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
    }

    fun stop() {
        player.stop()
        _state.update { PlaybackState(repeatMode = it.repeatMode, shuffle = it.shuffle) }
    }

    fun release() {
        player.release()
    }

    // --- intern ---------------------------------------------------------------

    private fun loadCurrent() {
        val s = _state.value
        val track = s.queue.getOrNull(s.queueIndex) ?: return
        _state.update { it.copy(track = track, positionMs = 0, durationMs = track.durationMs) }
        val folder = s.folderName ?: return
        scope.launch {
            val uri: Uri? = withContext(Dispatchers.IO) {
                StorageManager.getRootDocumentFile(appContext)
                    ?.findFile(folder)
                    ?.findFile(track.filename)
                    ?.uri
            }
            if (uri == null) {
                _state.update { it.copy(isPlaying = false) }
                return@launch
            }
            player.setMediaItem(MediaItem.fromUri(uri))
            player.repeatMode =
                if (_state.value.repeatMode == PlaybackState.Repeat.ONE) Player.REPEAT_MODE_ONE
                else Player.REPEAT_MODE_OFF
            player.prepare()
            player.play()
        }
    }

    private fun advanceAutomatically() {
        val s = _state.value
        if (s.repeatMode == PlaybackState.Repeat.ONE) {
            player.seekTo(0)
            player.play()
            return
        }
        val idx = nextIndex(s, manual = false) ?: return
        _state.update { it.copy(queueIndex = idx) }
        loadCurrent()
    }

    /** Naechster Index; null = Ende ohne Wiederholung. */
    private fun nextIndex(s: PlaybackState, manual: Boolean): Int? {
        if (s.queue.isEmpty()) return null
        if (s.shuffle && s.queue.size > 1) {
            return (s.queue.indices - s.queueIndex).random()
        }
        val next = s.queueIndex + 1
        return when {
            next < s.queue.size -> next
            s.repeatMode != PlaybackState.Repeat.OFF -> 0
            else -> null
        }
    }
}
