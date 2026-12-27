package com.example.playlistsync.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.playlistsync.MainActivity
import java.util.Locale

/** Ein gekoppeltes Bluetooth-Geraet fuer die Auswahl in den Einstellungen. */
data class BluetoothDeviceChoice(
    val name: String,
    val address: String
)

/**
 * Persistenz und Start-Helfer fuer den Bluetooth-Autostart.
 * Die Einstellungen liegen in denselben SharedPreferences wie die uebrigen
 * App-Einstellungen (`playlist_sync_settings`).
 */
object BluetoothAutoStart {

    const val PREFS_NAME = "playlist_sync_settings"
    const val KEY_ENABLED = "bluetooth_autostart_enabled"
    const val KEY_DEVICES = "bluetooth_autostart_devices"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Ab Android 12 wird fuer Geraetenamen/-adressen BLUETOOTH_CONNECT verlangt. */
    fun hasConnectPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED

    /** Liefert die gekoppelten Bluetooth-Geraete (leer ohne Berechtigung). */
    @SuppressLint("MissingPermission")
    fun bondedDevices(context: Context): List<BluetoothDeviceChoice> {
        if (!hasConnectPermission(context)) return emptyList()
        return runCatching {
            val manager = context.applicationContext.getSystemService(BluetoothManager::class.java)
                ?: return emptyList()
            val adapter = manager.adapter ?: return emptyList()
            adapter.bondedDevices.orEmpty()
                .mapNotNull { device ->
                    val address = BluetoothAutoStartPolicy.normalizeAddress(device.address)
                    if (address.isEmpty()) null
                    else BluetoothDeviceChoice(
                        name = device.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Unbekanntes Gerät",
                        address = address
                    )
                }
                .sortedBy { it.name.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
    }

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun selectedDevices(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DEVICES, emptySet())
            ?.map { BluetoothAutoStartPolicy.normalizeAddress(it) }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setSelectedDevices(context: Context, addresses: Set<String>) {
        val normalized = addresses
            .map { BluetoothAutoStartPolicy.normalizeAddress(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        prefs(context).edit().putStringSet(KEY_DEVICES, normalized).apply()
    }

    /** Oeffnet die App aus dem Hintergrund, wenn die Regel zutrifft. */
    fun launchIfConfigured(context: Context, connectedAddress: String?) {
        if (!BluetoothAutoStartPolicy.shouldLaunch(
                enabled = isEnabled(context),
                selectedAddresses = selectedDevices(context),
                connectedAddress = connectedAddress
            )
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(intent) }
    }
}
