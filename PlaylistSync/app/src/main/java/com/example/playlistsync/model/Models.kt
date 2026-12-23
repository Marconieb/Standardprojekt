package com.example.playlistsync.model

enum class AudioFormat(val extension: String, val label: String) {
    MP3("mp3", "MP3 (320 kbps)"),
    WAV("wav", "WAV"),
    FLAC("flac", "FLAC"),
    // Beste Qualitaet: die Quelle wird unveraendert gespeichert (Opus/AAC),
    // nur Tags werden gesetzt - kein Lossy-nach-Lossy-Transcoding.
    ORIGINAL("", "Original (beste Qualitaet)")
}

data class RemoteTrack(
    val spotifyTrackId: String,
    val title: String,
    val artist: String,
    val durationMs: Long
)

data class RemotePlaylist(
    val spotifyPlaylistId: String,
    val name: String,
    val tracks: List<RemoteTrack>
)

data class IndexedTrack(
    val spotifyTrackId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val filename: String,
    // YouTube-Video-ID des gewaehlten Treffers (Spec-Datenmodell "youtube_id").
    // Nullable, weil aeltere playlist_index.json das Feld noch nicht enthaelt.
    val youtubeId: String? = null,
    // Cover-URL (YouTube-Thumbnail) fuer die Anzeige in der App;
    // aeltere Indexe haben das Feld nicht.
    val coverUrl: String? = null
)

data class PlaylistIndex(
    val spotifyPlaylistId: String,
    val name: String,
    var lastSynced: String,
    val tracks: MutableList<IndexedTrack>,
    // Cover der Playlist (Spotify-CDN); fehlt bei aelteren Indexen.
    val coverUrl: String? = null,
    // Musikquelle des Index (spotify/deezer/soundcloud). Nullable, weil Gson
    // fehlende Felder aelterer Dateien als null setzt (Kotlin-Default greift dort nicht).
    val source: String? = null
)

data class LocalPlaylistSummary(
    val folderName: String,
    val spotifyPlaylistId: String,
    val name: String,
    val trackCount: Int,
    // ISO-Zeitstempel des letzten Syncs (leer bei aelteren Indexen).
    val lastSynced: String = "",
    val coverUrl: String? = null,
    val source: String = "spotify"
)

sealed class SyncEvent {
    data class Status(val message: String) : SyncEvent()

    enum class Phase(val label: String) {
        SUCHEN("wird gesucht"),
        LADEN("wird geladen"),
        KONVERTIEREN("wird konvertiert"),
        FERTIG("fertig"),
        FEHLGESCHLAGEN("fehlgeschlagen")
    }

    data class SongStatus(
        val index: Int,
        val total: Int,
        val title: String,
        val phase: Phase
    ) : SyncEvent()

    data object Finished : SyncEvent()
}
