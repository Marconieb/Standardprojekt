package com.example.playlistsync.model

/** Virtuelle Playlist mit allen lokalen Songs (nicht persistiert). */
const val ALL_SONGS_PLAYLIST_ID = "__all_songs__"

/** Zielformat fuer Downloads: nur MP3, WAV und FLAC. */
enum class AudioFormat(val extension: String, val label: String) {
    MP3("mp3", "MP3"),
    WAV("wav", "WAV"),
    FLAC("flac", "FLAC")
}

/**
 * Metadaten eines Titels aus einer Online-Quelle (Spotify/Deezer-Playlist).
 */
data class RemoteTrack(
    val spotifyTrackId: String,
    val title: String,
    val artist: String,
    val durationMs: Long
)

/**
 * Ein lokal vorhandener Titel (Datei im Musikordner) inklusive Metadaten.
 *
 * [id] und [filename] sind der relative Dateipfad im Musikordner (z. B.
 * "Artist - Titel.mp3" oder "Unterordner/Song.flac"). Derselbe Titel kann in
 * beliebig vielen Playlists und in der Warteschlange vorkommen, ohne die
 * Datei zu duplizieren.
 */
data class Track(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0L,
    val filename: String = "",
    val coverUrl: String? = null,
    val youtubeId: String? = null,
    /** Herkunft: local | spotify | deezer | youtube. */
    val source: String = "local",
    /**
     * ID des Titels in der Import-Quelle (Spotify-/Deezer-Track-ID), nur fuer
     * Eintraege aus einem Playlist-Import. Lokal hinzugefuegte Titel haben
     * null; der manuelle Playlist-Abgleich laesst sie unangetastet.
     */
    val remoteTrackId: String? = null,
    val album: String = "",
    val dateAddedMs: Long = 0L
)

/** Editierbare Playlist. Die Reihenfolge der [tracks] ist die Anzeigereihenfolge. */
data class Playlist(
    val id: String = "",
    val name: String = "",
    val tracks: List<Track> = emptyList(),
    /** local = manuell erstellt, spotify/deezer = per Link importiert. */
    val source: String = "local",
    /** Quell-Playlist-ID fuer den manuellen Abgleich. */
    val sourcePlaylistId: String? = null,
    val coverUrl: String? = null,
    val lastSynced: String? = null,
    val createdAt: Long = 0L
) {
    val isImported: Boolean
        get() = source == "spotify" || source == "deezer"

    /** Anzeige-Cover: eigenes Cover, sonst das Cover des ersten Songs. */
    val displayCoverUrl: String?
        get() = coverUrl ?: tracks.firstOrNull()?.coverUrl
}

/** Zusaetzliche Metadaten (Cover, Tags, Dauer) fuer heruntergeladene Dateien. */
data class TrackMeta(
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val youtubeId: String? = null,
    val source: String = "local",
    val album: String = "",
    val dateAddedMs: Long = 0L
)

/**
 * Zuletzt gehoerter Titel + Wiedergabe-Kontext (Playlist-ID oder "library").
 * Beim naechsten App-Start wird daraus die Warteschlange neu aufgebaut.
 */
data class LastPlayed(
    val contextId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val coverUrl: String? = null,
    val updatedAt: Long = 0L,
    val positionMs: Long = 0L
)

/** Gesamter app-interner Datenbestand (playlist_sync_v2.json). */
data class AppData(
    val playlists: List<Playlist> = emptyList(),
    val trackMeta: Map<String, TrackMeta> = emptyMap(),
    val lastPlayed: LastPlayed? = null
)

/**
 * Ein gescannter, lokal abspielbarer Titel. [uri] ist die zum Scan-Zeitpunkt
 * gueltige Content-/File-URI; beim Abspielen wird sie frisch aufgeloest.
 */
data class LibraryTrack(
    val id: String,
    val filename: String,
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val coverUrl: String? = null,
    val youtubeId: String? = null,
    val source: String = "local",
    val album: String = "",
    val dateAddedMs: Long = 0L
) {
    /** Dateiformat in Grossbuchstaben (z. B. MP3), aus der Endung abgeleitet. */
    val format: String
        get() = filename.substringAfterLast('.', "").uppercase()

    /** Snapshot fuer Warteschlange/Playlist; lokale Eintraege bleiben manuell. */
    fun toTrack(remoteTrackId: String? = null): Track = Track(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
        filename = filename,
        coverUrl = coverUrl,
        youtubeId = youtubeId,
        source = source,
        remoteTrackId = remoteTrackId,
        album = album,
        dateAddedMs = dateAddedMs
    )
}

/** Fortschrittsereignisse fuer Downloads/Importe (Log + UI). */
sealed interface SyncEvent {
    data class Status(val message: String) : SyncEvent

    data class SongStatus(
        val index: Int,
        val total: Int,
        val title: String,
        val phase: Phase,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L
    ) : SyncEvent {
        enum class Phase(val label: String) {
            SUCHEN("Suche..."),
            LADEN("Lädt..."),
            KONVERTIEREN("Konvertiert..."),
            FERTIG("Fertig"),
            FEHLGESCHLAGEN("Fehlgeschlagen")
        }
    }

    data object Finished : SyncEvent
}
