package com.example.playlistsync.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import com.example.playlistsync.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Aktionsnamen zwischen [PlaybackService] und dem UI-Controller.
 * Bewusst als eigenes Objekt ausserhalb der @UnstableApi-Serviceklasse,
 * damit der Controller diese Konstanten ohne Opt-in nutzen kann.
 */
object PlaybackActions {
    const val ACTION_NEXT = "playlistsync.NEXT"
    const val ACTION_NEXT_BROADCAST = "playlistsync.NEXT_BROADCAST"
    const val ACTION_PREVIOUS = "playlistsync.PREVIOUS"
    const val ACTION_PREVIOUS_BROADCAST = "playlistsync.PREVIOUS_BROADCAST"
    const val ACTION_SET_FADE = "playlistsync.SET_FADE"
    const val ACTION_SET_QUEUE = "playlistsync.SET_QUEUE"
    const val ACTION_JUMP_BROADCAST = "playlistsync.JUMP_BROADCAST"
    const val ACTION_PREPARE_NEXT = "playlistsync.PREPARE_NEXT"
    const val ACTION_CANCEL_CROSSFADE = "playlistsync.CANCEL_CROSSFADE"
    const val ACTION_CROSSFADED_BROADCAST = "playlistsync.CROSSFADED_BROADCAST"
    const val ACTION_CROSSFADE_STARTED = "playlistsync.CROSSFADE_STARTED"
    const val ACTION_CROSSFADE_ABORTED = "playlistsync.CROSSFADE_ABORTED"
}

/**
 * Hintergrund-Wiedergabe: MediaSessionService haelt den Player am Leben, wenn
 * die App im Hintergrund ist, und liefert die Media-Controls in der
 * Benachrichtigung, Sperrbildschirm-Steuerung und Bluetooth/Assistant-Support.
 *
 * Die UI verbindet sich ueber einen MediaController (siehe PlaybackController).
 *
 * Echte Ueberblendung wie bei Spotify: Der Service haelt einen zweiten
 * (Reserve-)Player. Der PlaybackController meldet den naechsten Titel
 * (PREPARE_NEXT); kurz vor dem Ende des aktuellen Titels startet der
 * Reserve-Player den naechsten Titel mit Lautstaerke 0, beide werden
 * ueber die Ueberblenddauer gegenlaeufig gefahren (alter Titel aus,
 * neuer Titel ein) und danach wird der Session-Player getauscht.
 * Der Controller erhaelt dann eine Broadcast und zieht seine Anzeige nach.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var currentPlayer: ExoPlayer
    private var sparePlayer: ExoPlayer? = null

    /** Warteschlange fuer die MediaSession-Timeline (Android Auto/Bluetooth). */
    private var queueItems: List<MediaItem> = emptyList()
    private var queueIndex: Int = 0
    private var sessionPlayer: QueueSessionPlayer? = null

    private var fadeMs: Long = 0L
    private var preparedNextUri: String? = null
    private var crossfading = false
    private var crossfadeStartMs = 0L

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @UnstableApi
    private fun buildPlayer(isMainPlayer: Boolean): ExoPlayer {
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                // Eigener Prozessor je Player (ein Prozessor kann nicht
                // gleichzeitig in zwei Audio-Sinks konfiguriert sein).
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(TenBandEqProcessor()))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }
        return ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .build()
            .apply { applyAudioSettings(this, isMainPlayer) }
    }

    /**
     * Nur der Haupt-Player fordert Audio-Fokus an. Der Reserve-Player
     * (Ueberblendung) darf das NICHT tun, sonst pausiert Android den
     * Haupt-Player beim Start des naechsten Titels. Beim Tausch der
     * Rollen (nach jeder Ueberblendung) wird das neu gesetzt.
     */
    private fun applyAudioSettings(player: ExoPlayer, isMainPlayer: Boolean) {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            isMainPlayer
        )
        player.setHandleAudioBecomingNoisy(isMainPlayer)
    }

    /** MediaSession-Ansicht des aktuellen Players inkl. vollstaendiger Warteschlange. */
    private fun buildSessionPlayer(base: ExoPlayer): QueueSessionPlayer =
        QueueSessionPlayer(
            base = base,
            items = queueItems,
            currentIndex = queueIndex,
            currentDurationMs = { base.duration },
            onNext = {
                sendBroadcast(
                    Intent(PlaybackActions.ACTION_NEXT_BROADCAST).setPackage(packageName)
                )
            },
            onPrevious = {
                sendBroadcast(
                    Intent(PlaybackActions.ACTION_PREVIOUS_BROADCAST).setPackage(packageName)
                )
            },
            onJump = { index, positionMs ->
                sendBroadcast(
                    Intent(PlaybackActions.ACTION_JUMP_BROADCAST)
                        .putExtra("index", index)
                        .putExtra("position_ms", positionMs)
                        .setPackage(packageName)
                )
            }
        )

    /** Session-Player nach Queue-/Index-Aenderung oder Player-Tausch neu setzen. */
    private fun refreshSessionPlayer() {
        val wrapper = buildSessionPlayer(currentPlayer)
        sessionPlayer = wrapper
        mediaSession?.setPlayer(wrapper)
    }

    /** Warteschlange vom Controller uebernehmen (Titel, Interpreten, Cover, Index). */
    private fun handleSetQueue(args: Bundle) {
        val titles = args.getStringArrayList("titles").orEmpty()
        val artists = args.getStringArrayList("artists").orEmpty()
        val artworks = args.getStringArrayList("artworks").orEmpty()
        val ids = args.getStringArrayList("ids").orEmpty()
        val durations = args.getLongArray("durations") ?: longArrayOf()
        queueItems = titles.indices.map { i ->
            val metadata = MediaMetadata.Builder()
                .setTitle(titles.getOrNull(i).orEmpty())
                .setArtist(artists.getOrNull(i).orEmpty())
                .setArtworkUri(
                    artworks.getOrNull(i)?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                )
                .setDurationMs(durations.getOrNull(i) ?: 0L)
                .build()
            MediaItem.Builder()
                .setMediaId(ids.getOrNull(i).orEmpty())
                .setMediaMetadata(metadata)
                .build()
        }
        queueIndex = args.getInt("index", 0).coerceIn(0, maxOf(0, queueItems.lastIndex))
        refreshSessionPlayer()
    }

    override fun onCreate() {
        super.onCreate()
        currentPlayer = buildPlayer(isMainPlayer = true)

        // Notification immer mit Vorheriger/Nächster-Buttons an den ersten
        // drei Stellen (Kompakt-Aktionen auf dem Sperrbildschirm). Die
        // Standard-Buttons wuerden auf die ExoPlayer-Timeline zeigen, die nur
        // ein einziges MediaItem haelt - sie waeren dort wirkungslos. Darum
        // ersetzen wir sie durch eigene Session-Befehle, die der
        // PlaybackController ueber Broadcasts in der echten Warteschlange
        // ausfuehrt.
        val previousCommand = SessionCommand(PlaybackActions.ACTION_PREVIOUS, Bundle.EMPTY)
        val nextCommand = SessionCommand(PlaybackActions.ACTION_NEXT, Bundle.EMPTY)
        setMediaNotificationProvider(
            object : DefaultMediaNotificationProvider(this) {
                @UnstableApi
                override fun getMediaButtons(
                    session: MediaSession,
                    playerCommands: Player.Commands,
                    customLayout: com.google.common.collect.ImmutableList<CommandButton>,
                    showPlayButton: Boolean
                ): com.google.common.collect.ImmutableList<CommandButton> {
                    val buttons = super.getMediaButtons(session, playerCommands, customLayout, showPlayButton).toMutableList()
                    buttons.removeAll { button ->
                        button.playerCommand == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
                            button.playerCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                            button.sessionCommand?.customAction == PlaybackActions.ACTION_PREVIOUS ||
                            button.sessionCommand?.customAction == PlaybackActions.ACTION_NEXT
                    }
                    val previousButton = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                        .setDisplayName("Vorheriger Song")
                        .setSessionCommand(previousCommand)
                        .build()
                    val nextButton = CommandButton.Builder(CommandButton.ICON_NEXT)
                        .setDisplayName("Nächster Song")
                        .setSessionCommand(nextCommand)
                        .build()
                    val playIndex = buttons.indexOfFirst {
                        it.playerCommand == Player.COMMAND_PLAY_PAUSE
                    }
                    if (playIndex >= 0) {
                        buttons.add(playIndex, previousButton)
                        buttons.add(playIndex + 2, nextButton)
                    } else {
                        buttons.add(0, previousButton)
                        buttons.add(1, nextButton)
                    }
                    return com.google.common.collect.ImmutableList.copyOf(buttons)
                }
            }
        )

        val initialSessionPlayer = buildSessionPlayer(currentPlayer).also { sessionPlayer = it }
        mediaSession = MediaSession.Builder(this, initialSessionPlayer)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    // Eigene Befehle muessen als verfuegbar angemeldet sein,
                    // sonst verwirft Media3 sendCustomCommand des Controllers.
                    val defaults = if (controller.isTrusted) {
                        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    } else {
                        MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_SESSION_COMMANDS
                    }
                    val sessionCommands = defaults.buildUpon()
                        .add(SessionCommand(PlaybackActions.ACTION_PREVIOUS, Bundle.EMPTY))
                        .add(SessionCommand(PlaybackActions.ACTION_NEXT, Bundle.EMPTY))
                        .add(SessionCommand(PlaybackActions.ACTION_SET_FADE, Bundle.EMPTY))
                        .add(SessionCommand(PlaybackActions.ACTION_SET_QUEUE, Bundle.EMPTY))
                        .add(SessionCommand(PlaybackActions.ACTION_PREPARE_NEXT, Bundle.EMPTY))
                        .add(SessionCommand(PlaybackActions.ACTION_CANCEL_CROSSFADE, Bundle.EMPTY))
                        .build()
                    val playerCommands = if (controller.isTrusted) {
                        MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    } else {
                        MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS
                    }
                    return MediaSession.ConnectionResult.accept(sessionCommands, playerCommands)
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
                    when (customCommand.customAction) {
                        PlaybackActions.ACTION_NEXT -> sendBroadcast(
                            Intent(PlaybackActions.ACTION_NEXT_BROADCAST).setPackage(packageName)
                        )
                        PlaybackActions.ACTION_PREVIOUS -> sendBroadcast(
                            Intent(PlaybackActions.ACTION_PREVIOUS_BROADCAST).setPackage(packageName)
                        )
                        PlaybackActions.ACTION_SET_FADE -> {
                            fadeMs = args.getLong("fade_ms", 0L).coerceIn(0L, 12_000L)
                            if (fadeMs <= 0L) cancelCrossfade()
                        }
                        PlaybackActions.ACTION_SET_QUEUE -> handleSetQueue(args)
                        PlaybackActions.ACTION_PREPARE_NEXT -> prepareNext(args)
                        PlaybackActions.ACTION_CANCEL_CROSSFADE -> cancelCrossfade()
                    }
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                    )
                }
            })
            .build()

        serviceScope.launch {
            while (isActive) {
                try {
                    tickCrossfade()
                } catch (e: Exception) {
                    // Schleife nie sterben lassen: Fehler nur loggen.
                    Log.e(TAG, "tickCrossfade Fehler", e)
                }
                delay(80)
            }
        }
    }

    /** Bereitet den naechsten Titel auf dem Reserve-Player vor (stumm). */
    private fun prepareNext(args: Bundle) {
        val uri = args.getString("uri")?.takeIf { it.isNotBlank() } ?: return
        // Frueherer Reserve-Titel wird ersetzt (z. B. nach Queue-Aenderung).
        cancelCrossfade()
        val spare = sparePlayer ?: buildPlayer(isMainPlayer = false).also { sparePlayer = it }
        val metadata = MediaMetadata.Builder()
            .setTitle(args.getString("title").orEmpty())
            .setArtist(args.getString("artist").orEmpty())
            .setArtworkUri(
                args.getString("artwork_uri")?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            )
            .build()
        spare.setMediaItem(
            MediaItem.Builder().setUri(uri).setMediaMetadata(metadata).build()
        )
        spare.repeatMode = Player.REPEAT_MODE_OFF
        // Der Reserve-Player darf vor dem eigentlichen Ueberblendungsstart
        // nicht im Hintergrund loslaufen (sonst startet der naechste Titel
        // spaeter mitten im Lied statt an seinem Anfang).
        spare.playWhenReady = false
        spare.volume = 0f
        spare.prepare()
        preparedNextUri = uri
        Log.d(TAG, "prepareNext uri=$uri fadeMs=$fadeMs")
    }

    private fun cancelCrossfade() {
        crossfading = false
        preparedNextUri = null
        sparePlayer?.run {
            pause()
            stop()
            clearMediaItems()
            volume = 1f
        }
        // Die Lautstaerke des Haupt-Players gehoert dem Controller (Fade-in/
        // Ducking). Hier nicht auf 1 setzen, sonst wird ein laufendes
        // Aus-/Einblenden ueberschrieben.
    }

    private fun sendActionBroadcast(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun tickCrossfade() {
        if (fadeMs <= 0L) return
        val spare = sparePlayer ?: return
        if (preparedNextUri == null || spare.mediaItemCount == 0) return
        val current = currentPlayer

        if (!crossfading) {
            if (!current.isPlaying) return
            val duration = current.duration
            if (duration <= 0L) return
            val remaining = duration - current.currentPosition
            // Etwas frueher starten, damit die Rampe vor dem echten Ende
            // fertig ist und der alte Player nie in STATE_ENDED laeuft.
            if (remaining > fadeMs + LEAD_MS) return
            crossfading = true
            crossfadeStartMs = SystemClock.uptimeMillis()
            spare.volume = 0f
            spare.play()
            // Controller informieren: Ab jetzt besitzt der Service die
            // Lautstaerke des Haupt-Players und darf nicht vom 100-ms-Fade
            // ueberschrieben werden.
            sendActionBroadcast(PlaybackActions.ACTION_CROSSFADE_STARTED)
            Log.d(TAG, "crossfade start remainingMs=$remaining fadeMs=$fadeMs")
        } else if (!current.playWhenReady) {
            // Pause kam von aussen (z. B. Sperrbildschirm): Ueberblendung abbrechen,
            // damit nicht der Reserve-Titel allein weiterlaeuft.
            cancelCrossfade()
            sendActionBroadcast(PlaybackActions.ACTION_CROSSFADE_ABORTED)
            return
        }

        val elapsed = SystemClock.uptimeMillis() - crossfadeStartMs
        if (elapsed < 0L) return
        val fraction = (elapsed.toFloat() / fadeMs).coerceIn(0f, 1f)
        current.volume = 1f - fraction
        spare.volume = fraction
        if (fraction >= 1f) completeCrossfade()
    }

    private fun completeCrossfade() {
        val next = sparePlayer ?: return
        Log.d(TAG, "crossfade complete, nextPosMs=${next.currentPosition}")
        val old = currentPlayer
        crossfading = false
        preparedNextUri = null
        // Session auf den Reserve-Player tauschen, alten Player als
        // neuen Reserve-Player behalten. Die Session sieht die neue
        // Wrapper-Ansicht mit der vollstaendigen Warteschlange.
        currentPlayer = next
        sparePlayer = old
        refreshSessionPlayer()
        // Rollen tauschen: Neuer Haupt-Player fordert Fokus an, alter
        // (jetzt Reserve) nicht mehr.
        applyAudioSettings(next, true)
        applyAudioSettings(old, false)
        old.pause()
        old.stop()
        old.clearMediaItems()
        old.volume = 1f
        next.volume = 1f
        sendActionBroadcast(PlaybackActions.ACTION_CROSSFADED_BROADCAST)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        sparePlayer?.release()
        sparePlayer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlaybackService"

        /** Puffer: Rampe endet LEAD_MS vor dem eigentlichen Titelende. */
        private const val LEAD_MS = 200L
    }
}
