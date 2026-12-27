package com.example.playlistsync.system

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Reagiert auf den Verbindungsaufbau eines Bluetooth-Geraets (z. B. Auto,
 * Kopfhoerer) und startet die App, sofern das Geraet in den Einstellungen
 * fuer den Autostart ausgewaehlt wurde.
 */
class BluetoothAutoStartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        if (!BluetoothAutoStart.isEnabled(context)) return
        if (!BluetoothAutoStart.hasConnectPermission(context)) return
        val device = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        }.getOrNull() ?: return
        val address = runCatching { device.address }.getOrNull()
        BluetoothAutoStart.launchIfConfigured(context, address)
    }
}
