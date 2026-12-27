package com.example.playlistsync.system

/**
 * Reine Entscheidungslogik fuer den Bluetooth-Autostart (ohne Android-Laufzeit
 * testbar): Die App startet nur, wenn der Autostart aktiviert ist und genau
 * das verbundene Geraet zuvor ausgewaehlt wurde.
 */
object BluetoothAutoStartPolicy {

    fun normalizeAddress(mac: String?): String =
        mac?.trim()?.uppercase().orEmpty()

    fun shouldLaunch(enabled: Boolean, selectedAddresses: Set<String>, connectedAddress: String?): Boolean {
        if (!enabled) return false
        val connected = normalizeAddress(connectedAddress)
        if (connected.isEmpty()) return false
        return selectedAddresses.any { normalizeAddress(it) == connected }
    }
}
