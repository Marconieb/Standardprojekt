package com.example.playlistsync.model

/**
 * Erkannte Playlist-URL (Spotify oder Deezer), z. B. aus dem Suchfeld.
 */
data class PlaylistLink(val source: String, val playlistId: String)

/**
 * Erkennt oeffentliche Playlist-Links. Die Extraktion ist absichtlich von der
 * Netzwerk-Quelle getrennt, damit die Suche Links vor dem Suchstart erkennen
 * und direkt die Playlist oeffnen kann.
 */
object PlaylistLinkParser {

    // Spotify-IDs sind exakt 22 Base62-Zeichen; Lookahead verhindert Treffer
    // in aneinandergeklebten Links.
    private val spotifyRegex = Regex(
        """(?:open\.spotify\.com/(?:intl-[A-Za-z]{2}(?:-[A-Za-z]{2})?/)?(?:embed/)?playlist/|spotify:playlist:)([A-Za-z0-9]{22})(?![A-Za-z0-9])"""
    )
    private val deezerRegex = Regex(
        """(?:deezer\.com/(?:[a-z]{2}(?:-[A-Za-z]{2})?/)?playlist/|deezer:playlist:)(\d+)"""
    )

    fun parse(input: String): PlaylistLink? {
        val text = input.trim()
        if (text.isEmpty()) return null
        spotifyRegex.find(text)?.let { return PlaylistLink("spotify", it.groupValues[1]) }
        deezerRegex.find(text)?.let { return PlaylistLink("deezer", it.groupValues[1]) }
        return null
    }

    fun isPlaylistLink(input: String): Boolean = parse(input) != null
}

/** Anzeigbare Metadaten eines Online-Suchergebnisses. */
data class RemotePlaylistSummary(
    val id: String,
    val name: String,
    val source: String,
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val creator: String? = null
)

data class ArtistResult(
    val id: String,
    val name: String,
    val pictureUrl: String? = null
)

/** Empfohlener Titel aus einer oeffentlichen Metadatenquelle (z. B. Deezer). */
data class RecommendedTrack(
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val deezerId: String? = null,
    /** YouTube-Video-ID, falls die Empfehlung direkt daraus stammt. */
    val videoId: String? = null
)
