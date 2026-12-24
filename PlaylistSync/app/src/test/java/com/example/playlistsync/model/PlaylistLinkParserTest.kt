package com.example.playlistsync.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistLinkParserTest {

    @Test fun parsesSpotifyLinks() {
        assertEquals(
            PlaylistLink("spotify", "37i9dQZF1DXcBWIGoYBM5M"),
            PlaylistLinkParser.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc")
        )
        assertEquals(
            PlaylistLink("spotify", "37i9dQZF1DXcBWIGoYBM5M"),
            PlaylistLinkParser.parse("https://open.spotify.com/intl-de/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            PlaylistLink("spotify", "37i9dQZF1DXcBWIGoYBM5M"),
            PlaylistLinkParser.parse("https://open.spotify.com/embed/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            PlaylistLink("spotify", "37i9dQZF1DXcBWIGoYBM5M"),
            PlaylistLinkParser.parse("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        )
    }

    @Test fun parsesDeezerLinks() {
        assertEquals(
            PlaylistLink("deezer", "123456789"),
            PlaylistLinkParser.parse("https://www.deezer.com/de/playlist/123456789")
        )
        assertEquals(
            PlaylistLink("deezer", "987654321"),
            PlaylistLinkParser.parse("https://deezer.com/playlist/987654321?utm_source=x")
        )
        assertEquals(
            PlaylistLink("deezer", "555"),
            PlaylistLinkParser.parse("deezer:playlist:555")
        )
    }

    @Test fun rejectsOtherLinksAndPartialIds() {
        assertNull(PlaylistLinkParser.parse("https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(PlaylistLinkParser.parse("https://open.spotify.com/playlist/zuKurz"))
        assertNull(PlaylistLinkParser.parse("https://example.com/playlist/123456"))
        assertNull(PlaylistLinkParser.parse("nur ein suchbegriff"))
        assertNull(PlaylistLinkParser.parse(""))
        // ID darf nicht in eine laengere Zeichenkette hineinpassen.
        assertNull(PlaylistLinkParser.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5Mextra"))
    }

    @Test fun isPlaylistLinkMatchesParse() {
        assertTrue(PlaylistLinkParser.isPlaylistLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertFalse(PlaylistLinkParser.isPlaylistLink("https://open.spotify.com/album/37i9dQZF1DXcBWIGoYBM5M"))
    }
}
