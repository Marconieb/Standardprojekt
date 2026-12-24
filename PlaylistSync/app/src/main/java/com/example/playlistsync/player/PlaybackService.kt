package com.example.playlistsync.player

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import com.example.playlistsync.R

/**
 * Hintergrund-Wiedergabe: MediaSessionService haelt den Player am Leben, wenn
 * die App im Hintergrund ist, und liefert die Media-Controls in der
 * Benachrichtigung, Sperrbildschirm-Steuerung und Bluetooth/Assistant-Support.
 *
 * Die UI verbindet sich ueber einen MediaController (siehe PlaybackController).
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    // Software-Equalizer (10 feste Baender) statt geraeteabhaengigem AudioFx.
    // DefaultAudioSink erhaelt den Processor fuer alle PCM-16-Bit-Streams.
    @UnstableApi
    override fun onCreate() {
        super.onCreate()
        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(AudioFx.processor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }
        val player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
            }

        // Notification immer mit "Nächster Song"-Button - auch bei Online-
        // Streams, bei denen der ExoPlayer nur ein einziges MediaItem hat.
        val nextCommand = SessionCommand(ACTION_NEXT, android.os.Bundle.EMPTY)
        setMediaNotificationProvider(
            object : DefaultMediaNotificationProvider(this) {
                @UnstableApi
                override fun getMediaButtons(
                    session: MediaSession,
                    playerCommands: androidx.media3.common.Player.Commands,
                    customLayout: com.google.common.collect.ImmutableList<CommandButton>,
                    showPlayButton: Boolean
                ): com.google.common.collect.ImmutableList<CommandButton> {
                    val buttons = super.getMediaButtons(session, playerCommands, customLayout, showPlayButton).toMutableList()
                    if (buttons.none { it.sessionCommand?.customAction == ACTION_NEXT }) {
                        buttons.add(
                            CommandButton.Builder(CommandButton.ICON_NEXT)
                                .setDisplayName("Nächster Song")
                                .setSessionCommand(nextCommand)
                                .build()
                        )
                    }
                    return com.google.common.collect.ImmutableList.copyOf(buttons)
                }
            }
        )

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: android.os.Bundle
                ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
                    if (customCommand.customAction == ACTION_NEXT) {
                        sendBroadcast(Intent(ACTION_NEXT_BROADCAST).setPackage(packageName))
                    }
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS)
                    )
                }
            })
            .build()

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
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_NEXT = "playlistsync.NEXT"
        const val ACTION_NEXT_BROADCAST = "playlistsync.NEXT_BROADCAST"
    }
}
