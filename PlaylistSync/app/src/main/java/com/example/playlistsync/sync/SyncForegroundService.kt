package com.example.playlistsync.sync

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.playlistsync.MainActivity
import com.example.playlistsync.R

/**
 * Haelt den Sync-Prozess am Leben, waehrend PlaylistSyncManager laeuft:
 * Android darf eine App im Hintergrund sonst jederzeit beenden - ein
 * 1000-Song-Sync wuerde beim Bildschirm-Off abbrechen.
 *
 * Wird vom HomeViewModel um den Sync herum gestartet/gestoppt.
 */
class SyncForegroundService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Synchronisiere Playlist..."
        ensureChannel(this)
        val notification = buildNotification(this, text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "playlist_sync"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_TEXT = "text"

        fun start(context: Context, text: String) {
            val intent = Intent(context, SyncForegroundService::class.java).putExtra(EXTRA_TEXT, text)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Aktualisiert die laufende Notification (no-op, wenn der Service nicht laeuft oder die Permission fehlt). */
        fun update(context: Context, text: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, buildNotification(context, text))
            } catch (e: SecurityException) {
                // Notification-Permission zwischenzeitlich entzogen - Sync laeuft trotzdem weiter.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SyncForegroundService::class.java))
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Playlist-Sync", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }

        private fun buildNotification(context: Context, text: String): Notification {
            val openApp = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Playlist Sync")
                .setContentText(text)
                .setContentIntent(openApp)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .build()
        }
    }
}
