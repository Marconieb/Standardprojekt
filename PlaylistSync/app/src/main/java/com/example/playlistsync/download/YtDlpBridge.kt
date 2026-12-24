package com.example.playlistsync.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Ruft die in ytdlp_bridge.py definierten Python-Funktionen ueber Chaquopy auf.
 * Python.start(...) muss vorher erfolgt sein (siehe PlaylistSyncApp.onCreate).
 */
object YtDlpBridge {

    private val gson = com.google.gson.Gson()

    private data class YtCandidateJson(
        @com.google.gson.annotations.SerializedName("video_id") val videoId: String = "",
        val title: String = "",
        @com.google.gson.annotations.SerializedName("duration_sec") val durationSec: Int? = null,
        val url: String = "",
        val channel: String? = null
    )

    data class DownloadedAudio(
        val path: String,
        val ext: String
    )

    /** Infos einer direkten Medien-URL (SoundCloud & Co.), gefuellt von probe_url. */
    data class ProbedMedia(
        val id: String,
        val title: String,
        val artist: String,
        val duration: Double?,
        val thumbnail: String
    )

    /** Wird aus Python per progress_listener.onProgress(...) aufgerufen - Name muss exakt passen. */
    interface ProgressListener {
        fun onProgress(status: String, downloadedBytes: Long, totalBytes: Long)
    }

    private fun module(): com.chaquo.python.PyObject =
        com.chaquo.python.Python.getInstance().getModule("ytdlp_bridge")

    /** Liest Metadaten einer direkten Medien-URL (z. B. SoundCloud-Link). */
    suspend fun probeUrl(url: String): ProbedMedia = withContext(Dispatchers.IO) {
        val json = module().callAttr("probe_url", url).toString()
        gson.fromJson(json, ProbedMedia::class.java)
    }

    suspend fun searchCandidates(query: String, limit: Int = 5): List<MatchScorer.Candidate> =
        withContext(Dispatchers.IO) {
            val json = module().callAttr("search_candidates", query, limit).toString()
            val type = object : com.google.gson.reflect.TypeToken<List<YtCandidateJson>>() {}.type
            val raw: List<YtCandidateJson> = gson.fromJson(json, type)
            raw.orEmpty().mapNotNull { candidate ->
                if (candidate.videoId.isBlank()) null
                else MatchScorer.Candidate(
                    videoId = candidate.videoId,
                    title = candidate.title,
                    durationSec = candidate.durationSec,
                    url = candidate.url.ifBlank { "https://www.youtube.com/watch?v=${candidate.videoId}" },
                    channel = candidate.channel?.takeIf { it.isNotBlank() }
                )
            }
        }

    /** Liefert den YouTube-Auto-Mix zu einem Seed-Video (Metadaten, kein Download). */
    suspend fun youtubeMix(videoId: String, limit: Int = 15): List<MatchScorer.Candidate> =
        withContext(Dispatchers.IO) {
            val json = module().callAttr("youtube_mix", videoId, limit).toString()
            val type = object : com.google.gson.reflect.TypeToken<List<YtCandidateJson>>() {}.type
            val raw: List<YtCandidateJson> = gson.fromJson(json, type)
            raw.orEmpty().mapNotNull { candidate ->
                if (candidate.videoId.isBlank()) null
                else MatchScorer.Candidate(
                    videoId = candidate.videoId,
                    title = candidate.title,
                    durationSec = candidate.durationSec,
                    url = candidate.url.ifBlank { "https://www.youtube.com/watch?v=${candidate.videoId}" },
                    channel = candidate.channel?.takeIf { it.isNotBlank() }
                )
            }
        }

    data class StreamInfo(
        val url: String = "",
        val title: String = "",
        val artist: String = "",
        val thumbnail: String = ""
    )

    /** Direkte Audio-Stream-URL fuer den Online-Webplayer (kein Download auf Platte). */
    suspend fun getStreamUrl(videoUrl: String): StreamInfo = withContext(Dispatchers.IO) {
        val json = module().callAttr("get_stream_url", videoUrl).toString()
        gson.fromJson(json, StreamInfo::class.java)
    }

    suspend fun downloadAudio(
        videoUrl: String,
        outputDir: String,
        outputBaseName: String,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): DownloadedAudio = withContext(Dispatchers.IO) {
        val listener = object : ProgressListener {
            override fun onProgress(status: String, downloadedBytes: Long, totalBytes: Long) {
                onProgress(downloadedBytes, totalBytes)
            }
        }
        val json = module()
            .callAttr("download_audio", videoUrl, outputDir, outputBaseName, listener)
            .toString()
        gson.fromJson(json, DownloadedAudio::class.java)
    }
}
