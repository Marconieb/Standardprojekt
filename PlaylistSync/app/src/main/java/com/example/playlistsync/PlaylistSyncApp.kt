package com.example.playlistsync

import android.app.Application
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.example.playlistsync.player.PlaybackController

class PlaylistSyncApp : Application() {

    /** Zentraler Player - ueberlebt Activity-/Screen-Wechsel. */
    val playback: PlaybackController by lazy { PlaybackController(this) }

    override fun onCreate() {
        super.onCreate()
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }
        // Controller sofort initialisieren: Sein Broadcast-Empfaenger fuehrt
        // die Vor/Zurueck-Befehle aus der Benachrichtigung (Sperrbildschirm)
        // aus - auch wenn nur der Service den Prozess neu gestartet hat.
        playback
    }
}
