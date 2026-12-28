package com.example.playlistsync.model

/** Zustand eines Eintrags in der persistenten Download-Warteschlange. */
enum class DownloadState(val label: String) {
    QUEUED("Wartet"),
    RUNNING("Lädt"),
    FAILED("Fehlgeschlagen")
}

/**
 * Ein Download-Auftrag aus der Suche (einzeln oder Mehrfachauswahl).
 * Die Warteschlange liegt in `filesDir/download_queue.json` und ueberlebt
 * damit App-Neustarts.
 */
data class DownloadQueueItem(
    val id: String,
    val videoId: String,
    /** Roher YouTube-Titel (fuer MatchScorer). */
    val title: String,
    val artist: String = "",
    val durationMs: Long = 0L,
    val url: String = "",
    val channel: String? = null,
    val format: AudioFormat = AudioFormat.MP3,
    val targetPlaylistId: String? = null,
    val newPlaylistName: String? = null,
    val state: DownloadState = DownloadState.QUEUED,
    val error: String? = null,
    val progress: Float = 0f
)
