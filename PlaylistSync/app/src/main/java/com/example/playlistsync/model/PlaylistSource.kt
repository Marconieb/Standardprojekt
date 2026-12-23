package com.example.playlistsync.model

/**
 * Eine Playlist aus einer Musikquelle (Spotify, Deezer, ...).
 * [trackIds]/[knownTracks] enthalten IDs der jeweiligen Quelle - beim Spotify-
 * Reader sind es Spotify-Track-IDs, bei Deezer Deezer-Track-IDs. Der Audio-
 * Download erfolgt immer ueber YouTube-Matching bzw. direkte yt-dlp-URLs.
 */
data class PlaylistRef(
    val playlistId: String,
    val name: String,
    /** Alle Track-IDs in Playlist-Reihenfolge. */
    val trackIds: List<String>,
    /** Metadaten der direkt lesbaren Tracks (Cache). */
    val knownTracks: Map<String, RemoteTrack>,
    /** true, wenn nur ein Teil der Playlist erreichbar war (Loeschen dann ueberspringen!). */
    val limitedToEmbed: Boolean,
    /** Cover der Playlist, null wenn nicht vorhanden. */
    val coverUrl: String? = null,
    /** Quelle: spotify | deezer | soundcloud | youtube. */
    val source: String = "spotify"
)

/** Kann Playlist-Metadaten einer Musikquelle lesen. */
interface PlaylistSource {
    suspend fun fetchPlaylistRef(playlistId: String): PlaylistRef
}
