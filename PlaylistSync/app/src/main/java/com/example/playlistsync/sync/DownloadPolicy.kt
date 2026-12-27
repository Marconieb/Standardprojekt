package com.example.playlistsync.sync

/**
 * Reine Regeln fuer die Download-Netzwerkfreigabe (ohne Android-Laufzeit
 * testbar). Bei aktivem "Nur WLAN" sind Downloads nur mit echter
 * WLAN-Verbindung und Internet erlaubt.
 */
object DownloadPolicy {

    fun isBlockedByWlanRule(wlanOnly: Boolean, onWifi: Boolean): Boolean =
        wlanOnly && !onWifi

    fun canStartDownload(wlanOnly: Boolean, online: Boolean, onWifi: Boolean): Boolean =
        online && !isBlockedByWlanRule(wlanOnly, onWifi)

    fun blockReason(wlanOnly: Boolean, online: Boolean, onWifi: Boolean): String? = when {
        isBlockedByWlanRule(wlanOnly, onWifi) ->
            "Download nur über WLAN aktiviert – keine WLAN-Verbindung."
        !online -> "Kein Internet – Download nicht möglich."
        else -> null
    }
}
