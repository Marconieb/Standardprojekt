package com.example.playlistsync.download

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.sync.DownloadCancelToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch

/**
 * Konvertiert eine lokale Audiodatei (vom YouTube-Download, meist m4a/webm)
 * in MP3 (320 kbps CBR), WAV oder FLAC - inklusive Titel/Interpret-Tags und
 * eingebettetem Cover (MP3/FLAC).
 *
 * Nutzt die klassische ffmpeg-kit-Java-API (com.arthenica.ffmpegkit.*), die
 * von den aktuellen Nachfolgebibliotheken laut deren Doku 1:1 beibehalten wird.
 */
object AudioConverter {

    suspend fun convert(
        inputPath: String,
        outputPath: String,
        format: AudioFormat,
        title: String = "",
        artist: String = "",
        album: String = "",
        coverPath: String? = null,
        cancelToken: DownloadCancelToken? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val command = buildCommand(inputPath, outputPath, format, title, artist, album, coverPath)
        val latch = CountDownLatch(1)
        val session = FFmpegKit.executeAsync(command) { _ -> latch.countDown() }
        cancelToken?.registerFfmpeg(session.sessionId)
        if (cancelToken?.isCancelled == true) {
            runCatching { FFmpegKit.cancel(session.sessionId) }
        }
        latch.await()
        cancelToken?.unregisterFfmpeg(session.sessionId)
        ReturnCode.isSuccess(session.returnCode)
    }

    private fun buildCommand(
        inputPath: String,
        outputPath: String,
        format: AudioFormat,
        title: String,
        artist: String,
        album: String,
        coverPath: String?
    ): String {
        val meta = buildString {
            if (title.isNotBlank()) append(" -metadata title=\"${escape(title)}\"")
            if (artist.isNotBlank()) {
                append(" -metadata artist=\"${escape(artist)}\"")
                // Band auch als Album-Artist, damit Player sie als Albuminterpret zeigen.
                append(" -metadata album_artist=\"${escape(artist)}\"")
            }
            if (album.isNotBlank()) append(" -metadata album=\"${escape(album)}\"")
            // ID3v2.3 ist die am breitesten unterstuetzte Version (v2.4 liest nicht
            // jede Musik-App); FLAC ignoriert die Option.
            if (format == AudioFormat.MP3) append(" -id3v2_version 3")
        }
        val hasCover = coverPath != null && format != AudioFormat.WAV
        val inputs = if (hasCover) "-i \"$inputPath\" -i \"$coverPath\"" else "-i \"$inputPath\""

        val codecArgs = when (format) {
            // Encoder explizit angeben, damit FFmpeg nicht vom Dateinamen
            // abhängige Defaults wählt (libmp3lame ist in ffmpeg-kit-audio enthalten).
            AudioFormat.MP3 -> "-vn -ar 44100 -ac 2 -c:a libmp3lame -b:a 320k"
            AudioFormat.WAV -> "-vn -ar 44100 -ac 2 -c:a pcm_s16le"
            AudioFormat.FLAC -> "-vn -c:a flac"
        }

        val mapArgs = if (hasCover) {
            // Audio vom ersten Input, Cover als attached picture vom zweiten.
            // WICHTIG: -vn oben wuerde das Cover wieder entfernen, daher hier
            // explizite Maps statt -vn.
            "-map 0:a -map 1:v -c:v mjpeg -disposition:v attached_pic " +
                "-metadata:s:v title=\"Cover\" -metadata:s:v comment=\"Cover (front)\" " +
                (codecArgs.replace("-vn ", ""))
        } else {
            codecArgs
        }

        return "-y $inputs $mapArgs$meta \"$outputPath\""
    }

    /** Titel/Interpret fuer die FFmpeg-Kommandozeile entschaerfen. */
    private fun escape(value: String): String =
        value.replace("\"", "'").replace("\n", " ").replace("\r", " ")
}
