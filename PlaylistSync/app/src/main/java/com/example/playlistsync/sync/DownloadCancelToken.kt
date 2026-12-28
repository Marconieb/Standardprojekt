package com.example.playlistsync.sync

import com.arthenica.ffmpegkit.FFmpegKit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Abbruchsignal fuer einen laufenden Import/Download. Bricht die blockierende
 * yt-dlp-Ausfuehrung (ueber den Fortschritts-Hook in Python) und laufende
 * FFmpegKit-Sessions ab.
 */
/** Wird geworfen, wenn ein Download ueber sein [DownloadCancelToken] abgebrochen wurde. */
class DownloadCancelledException : Exception("Abgebrochen")

class DownloadCancelToken {

    private val cancelled = AtomicBoolean(false)
    private val ffmpegSessions = ConcurrentHashMap.newKeySet<Long>()

    val isCancelled: Boolean
        get() = cancelled.get()

    fun cancel() {
        cancelled.set(true)
        ffmpegSessions.forEach { sessionId ->
            runCatching { FFmpegKit.cancel(sessionId) }
        }
        ffmpegSessions.clear()
    }

    fun registerFfmpeg(sessionId: Long) {
        if (cancelled.get()) {
            runCatching { FFmpegKit.cancel(sessionId) }
        } else {
            ffmpegSessions.add(sessionId)
        }
    }

    fun unregisterFfmpeg(sessionId: Long) {
        ffmpegSessions.remove(sessionId)
    }
}
