package com.example.playlistsync.storage

import com.example.playlistsync.model.AppData
import com.example.playlistsync.model.LastPlayed
import com.example.playlistsync.model.Track
import com.example.playlistsync.model.TrackMeta
import com.example.playlistsync.model.Playlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreCodecTest {

    private fun track(id: String, filename: String = "$id.mp3") = Track(
        id = id,
        title = "Titel $id",
        artist = "Interpret $id",
        durationMs = 180_000L,
        filename = filename,
        coverUrl = "https://example.test/$id.jpg",
        youtubeId = "yt$id",
        source = "spotify",
        remoteTrackId = "remote$id"
    )

    @Test
    fun roundTripPreservesPlaylistsTracksMetaAndLastPlayed() {
        val data = AppData(
            playlists = listOf(
                com.example.playlistsync.model.Playlist(
                    id = "pl_1",
                    name = "Mein Mix",
                    tracks = listOf(track("a"), track("b", "Unterordner/b.flac")),
                    source = "spotify",
                    sourcePlaylistId = "37i9dQZF1DXcBWIGoYBM5M",
                    coverUrl = "https://example.test/cover.jpg",
                    lastSynced = "2026-12-24T10:00:00Z",
                    createdAt = 1234L
                ),
                com.example.playlistsync.model.Playlist(id = "pl_2", name = "Leer")
            ),
            trackMeta = mapOf(
                "a.mp3" to com.example.playlistsync.model.TrackMeta(
                    title = "Titel a", artist = "Interpret a", durationMs = 180_000L,
                    coverUrl = "https://example.test/a.jpg", youtubeId = "yta", source = "spotify"
                )
            ),
            lastPlayed = LastPlayed(
                contextId = "pl_1",
                trackId = "a",
                title = "Titel a",
                artist = "Interpret a",
                coverUrl = "https://example.test/a.jpg",
                updatedAt = 5678L
            )
        )

        val decoded = AppStoreCodec.decode(AppStoreCodec.encode(data))
        assertEquals(data, decoded)
    }

    @Test
    fun decodeToleratesBrokenOrEmptyInput() {
        assertEquals(AppData(), AppStoreCodec.decode(""))
        assertEquals(AppData(), AppStoreCodec.decode("not json"))
        assertEquals(AppData(), AppStoreCodec.decode("[]"))
        assertEquals(AppData(), AppStoreCodec.decode("{}"))

        val partial = AppStoreCodec.decode(
            """{"playlists":[{"id":"p1","name":"  ","tracks":[{"filename":"x.ogg"},"bad",{"title":"ohne id"}]},
               {"name":"ohne id"}],
               "trackMeta":{"":{"title":"leer"}},
               "lastPlayed":{"contextId":"","trackId":"x"}}"""
        )
        assertEquals(1, partial.playlists.size)
        val playlist = partial.playlists.single()
        assertEquals("p1", playlist.id)
        assertEquals("Playlist", playlist.name)
        assertEquals("local", playlist.source)
        assertEquals(1, playlist.tracks.size)
        val trackInList = playlist.tracks.single()
        assertEquals("x.ogg", trackInList.id)
        assertEquals("x.ogg", trackInList.filename)
        assertEquals("x", trackInList.title)
        assertTrue(partial.trackMeta.isEmpty())
        assertNull(partial.lastPlayed)
    }

    @Test
    fun playlistOperationsAddRemoveMoveRenameDelete() {
        var data = AppDataOps.createPlaylist(AppData(), "pl_1", "  Mix  ", createdAt = 10L)
        assertEquals("Mix", data.playlists.single().name)

        data = AppDataOps.addTracks(data, "pl_1", listOf(track("a"), track("b"), track("c")))
        assertEquals(listOf("a", "b", "c"), data.playlists.single().tracks.map { it.id })

        // skipExistingIds verhindert doppelte Eintraege nur auf Wunsch.
        data = AppDataOps.addTracks(data, "pl_1", listOf(track("a"), track("d")), skipExistingIds = true)
        assertEquals(listOf("a", "b", "c", "d"), data.playlists.single().tracks.map { it.id })
        data = AppDataOps.addTracks(data, "pl_1", listOf(track("a")))
        assertEquals(5, data.playlists.single().tracks.size)

        data = AppDataOps.moveTrack(data, "pl_1", from = 0, to = 3)
        assertEquals(listOf("b", "c", "d", "a", "a"), data.playlists.single().tracks.map { it.id })
        // Ungueltige Indizes aendern nichts.
        val unchanged = AppDataOps.moveTrack(data, "pl_1", from = 99, to = 0)
        assertEquals(data, unchanged)

        data = AppDataOps.removeTrackAt(data, "pl_1", index = 1)
        assertEquals(listOf("b", "d", "a", "a"), data.playlists.single().tracks.map { it.id })

        data = AppDataOps.updatePlaylist(data, "pl_1") { it.copy(name = "Neu") }
        assertEquals("Neu", data.playlists.single().name)

        data = AppDataOps.deletePlaylist(data, "pl_1")
        assertTrue(data.playlists.isEmpty())
    }

    @Test
    fun putMetaStoresMetadataByFilenameAndOverwrites() {
        var data = AppData()
        val first = track("a", "Song.mp3")
        data = AppDataOps.putMeta(data, first)
        assertEquals("Titel a", data.trackMeta.getValue("Song.mp3").title)
        data = AppDataOps.putMeta(data, first.copy(title = "Neu", source = "deezer"))
        assertEquals("Neu", data.trackMeta.getValue("Song.mp3").title)
        assertEquals("deezer", data.trackMeta.getValue("Song.mp3").source)
    }

    @Test
    fun removeTrackByFilenameRemovesEverywhere() {
        var data = AppDataOps.createPlaylist(AppData(), "pl_1", "Mix", createdAt = 10L)
        data = AppDataOps.createPlaylist(data, "pl_2", "Zwei", createdAt = 11L)
        val gone = track("a", "Weg.mp3")
        val kept = track("b", "Bleibt.mp3")
        data = AppDataOps.addTracks(data, "pl_1", listOf(gone, kept))
        data = AppDataOps.addTracks(data, "pl_2", listOf(gone))
        data = AppDataOps.putMeta(data, gone)
        data = data.copy(
            lastPlayed = LastPlayed(contextId = "pl_1", trackId = "Weg.mp3", title = "Titel a")
        )

        data = AppDataOps.removeTrackByFilename(data, "Weg.mp3")

        assertEquals(listOf("b"), data.playlists[0].tracks.map { it.id })
        assertTrue(data.playlists[1].tracks.isEmpty())
        assertTrue("Weg.mp3" !in data.trackMeta)
        assertNull(data.lastPlayed)
    }

    @Test
    fun moveItemMovesElementToTargetIndex() {
        assertEquals(listOf("b", "a", "c"), AppDataOps.moveItem(listOf("a", "b", "c"), 0, 1))
        assertEquals(listOf("b", "c", "a"), AppDataOps.moveItem(listOf("a", "b", "c"), 0, 99))
        assertEquals(listOf("a", "b", "c"), AppDataOps.moveItem(listOf("a", "b", "c"), 5, 0))
    }
}
