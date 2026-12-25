package com.example.playlistsync.ui.theme

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** ISO-UTC-Zeitstempel ("2026-12-23T17:06:56Z") menschenlesbar als Lokalzeit. */
fun formatTimestamp(iso: String): String {
    if (iso.isBlank()) return "unbekannt"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso) ?: return iso
        SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(date) + " Uhr"
    } catch (e: Exception) {
        iso
    }
}

/** Epoch-Millisekunden als lokale Uhrzeit/Datum (z. B. Zeitpunkt des letzten Scans). */
fun formatEpoch(epochMs: Long): String {
    if (epochMs <= 0L) return "noch nicht"
    return SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(java.util.Date(epochMs)) + " Uhr"
}
