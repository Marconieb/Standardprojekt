package com.example.playlistsync.model

/**
 * Erkannte Playlist-URL (Spotify oder Deezer).
 */
data class PlaylistLink(val source: String, val playlistId: String)

/**
 * Erkennt oeffentliche Playlist-Links. Playlists gelangen ausschliesslich
 * ueber einen eingefuegten Link in die App - nie ueber eine Online-Suche.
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
