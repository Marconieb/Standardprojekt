package com.example.playlistsync.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistCoverTest {

    @Test fun selfCreatedPlaylistUsesFirstTrackCover() {
        val playlist = Playlist(
            name = "Mein Mix",
            tracks = listOf(
                Track(title = "Eins", coverUrl = "https://example.org/first.jpg"),
                Track(title = "Zwei", coverUrl = "https://example.org/second.jpg")
            )
        )
        assertEquals("https://example.org/first.jpg", playlist.displayCoverUrl)
    }

    @Test fun ownCoverWinsOverFirstTrack() {
        val playlist = Playlist(
            name = "Mix",
            coverUrl = "https://example.org/own.jpg",
            tracks = listOf(Track(title = "Eins", coverUrl = "https://example.org/first.jpg"))
        )
        assertEquals("https://example.org/own.jpg", playlist.displayCoverUrl)
    }

    @Test fun emptyPlaylistHasNoCover() {
        assertNull(Playlist(name = "Leer").displayCoverUrl)
        assertNull(Playlist(name = "Ohne Cover", tracks = listOf(Track(title = "Eins"))).displayCoverUrl)
    }
}
