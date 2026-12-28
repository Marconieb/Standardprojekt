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

    /** Wird aus Python per progress_listener.onProgress(...) aufgerufen - Name muss exakt passen. */
    interface ProgressListener {
        fun onProgress(status: String, downloadedBytes: Long, totalBytes: Long)

        /** Wird aus Python vor jedem Fortschritt abgefragt; true bricht den Download ab. */
        fun isCancelled(): Boolean = false
    }

    private fun module(): com.chaquo.python.PyObject =
        com.chaquo.python.Python.getInstance().getModule("ytdlp_bridge")

    /** Reine Metadaten-Suche nach einzelnen Songs (kein Playlist-/Band-Modus). */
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

    /** Laedt die beste Audiodatei eines einzelnen Videos in einen temporaeren Ordner. */
    suspend fun downloadAudio(
        videoUrl: String,
        outputDir: String,
        outputBaseName: String,
        isCancelled: () -> Boolean = { false },
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): DownloadedAudio = withContext(Dispatchers.IO) {
        val listener = object : ProgressListener {
            override fun onProgress(status: String, downloadedBytes: Long, totalBytes: Long) {
                onProgress(downloadedBytes, totalBytes)
            }

            override fun isCancelled(): Boolean = isCancelled()
        }
        val json = module()
            .callAttr("download_audio", videoUrl, outputDir, outputBaseName, listener)
            .toString()
        gson.fromJson(json, DownloadedAudio::class.java)
    }
}
