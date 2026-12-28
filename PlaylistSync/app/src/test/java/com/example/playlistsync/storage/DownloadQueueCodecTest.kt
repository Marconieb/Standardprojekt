package com.example.playlistsync.storage

import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.DownloadQueueItem
import com.example.playlistsync.model.DownloadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueCodecTest {

    @Test
    fun encodeDecodeRoundTripsAllFields() {
        val item = DownloadQueueItem(
            id = "dq_1",
            videoId = "vid1",
            title = "Titel",
            artist = "Interpret",
            durationMs = 123_000L,
            url = "https://www.youtube.com/watch?v=vid1",
            channel = "Kanal",
            format = AudioFormat.FLAC,
            targetPlaylistId = "p1",
            newPlaylistName = null,
            state = DownloadState.FAILED,
            error = "Netzwerkfehler",
            progress = 0.5f
        )
        val decoded = DownloadQueueCodec.decode(DownloadQueueCodec.encode(listOf(item)))
        assertEquals(listOf(item), decoded)
    }

    @Test
    fun decodeRestartsRunningEntriesAsQueued() {
        val running = DownloadQueueItem(
            id = "dq_1", videoId = "v", title = "T",
            format = AudioFormat.WAV, newPlaylistName = "Neu",
            state = DownloadState.RUNNING, progress = 0.4f
        )
        val decoded = DownloadQueueCodec.decode(DownloadQueueCodec.encode(listOf(running)))
        assertEquals(1, decoded.size)
        assertEquals(DownloadState.QUEUED, decoded[0].state)
        assertEquals(AudioFormat.WAV, decoded[0].format)
        assertEquals("Neu", decoded[0].newPlaylistName)
        assertEquals(0.4f, decoded[0].progress, 0.0001f)
    }

    @Test
    fun decodeSkipsInvalidEntriesAndFallsBackToDefaults() {
        val json = """
            [
              {"id":"ok","videoId":"vid","title":"Gut"},
              {"id":"","videoId":"vid","title":"Ohne ID"},
              {"id":"x","videoId":"","title":"Ohne Video"},
              {"id":"y","videoId":"vid","title":"   "},
              "kein Objekt",
              {"id":"z","videoId":"vid2","title":"Defaults","format":"UNBEKANNT","state":"UNBEKANNT","progress":5.0}
            ]
        """.trimIndent()
        val decoded = DownloadQueueCodec.decode(json)
        assertEquals(listOf("ok", "z"), decoded.map { it.id })
        assertEquals(AudioFormat.MP3, decoded[0].format)
        assertEquals(DownloadState.QUEUED, decoded[0].state)
        assertEquals("https://www.youtube.com/watch?v=vid", decoded[0].url)
        assertEquals(AudioFormat.MP3, decoded[1].format)
        assertEquals(DownloadState.QUEUED, decoded[1].state)
        assertEquals(1f, decoded[1].progress, 0.0001f)
    }

    @Test
    fun decodeHandlesEmptyAndBrokenJson() {
        assertTrue(DownloadQueueCodec.decode("").isEmpty())
        assertTrue(DownloadQueueCodec.decode("kein json").isEmpty())
        assertTrue(DownloadQueueCodec.decode("{}").isEmpty())
        assertEquals("[]", DownloadQueueCodec.encode(emptyList()))
    }
}
