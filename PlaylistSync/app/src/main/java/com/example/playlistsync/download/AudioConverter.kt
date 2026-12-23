package com.example.playlistsync.download

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.playlistsync.model.AudioFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Konvertiert eine lokale Audiodatei (vom YouTube-Download, meist m4a/webm)
 * in MP3 (320 kbps CBR), WAV oder FLAC.
 *
 * Nutzt die klassische ffmpeg-kit-Java-API (com.arthenica.ffmpegkit.*), die
 * von den aktuellen Nachfolgebibliotheken laut deren Doku 1:1 beibehalten wird.
 */
object AudioConverter {

    suspend fun convert(inputPath: String, outputPath: String, format: AudioFormat): Boolean =
        withContext(Dispatchers.IO) {
            val codecArgs = when (format) {
                // Encoder explizit angeben, damit FFmpeg nicht vom Dateinamen
                // abhängige Defaults wählt (libmp3lame ist in ffmpeg-kit-audio enthalten).
                AudioFormat.MP3 -> "-vn -ar 44100 -ac 2 -c:a libmp3lame -b:a 320k"
                AudioFormat.WAV -> "-vn -ar 44100 -ac 2 -c:a pcm_s16le"
                AudioFormat.FLAC -> "-vn -c:a flac"
            }
            val command = "-y -i \"$inputPath\" $codecArgs \"$outputPath\""
            val session = FFmpegKit.execute(command)
            ReturnCode.isSuccess(session.returnCode)
        }
}
