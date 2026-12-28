package com.example.playlistsync.storage

import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.TrackMeta
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Ergebnis eines Musikordner-Scans (eine Audiodatei, noch ohne Meta-Cache). */
data class ScannedAudio(
    val filename: String,
    val uri: String,
    val mimeType: String?,
    val title: String? = null,
    val artist: String? = null,
    val durationMs: Long = 0L,
    /** Aus dem Musikordner gelesenes Album-Cover (eingebettet oder Sidecar-Datei). */
    val coverUrl: String? = null,
    val album: String? = null,
    val dateAddedMs: Long = 0L
)

/**
 * Reine Hilfslogik rund um den lokalen Musikordner: unterstuetzte Formate,
 * Dateinamen, Metadaten-Zusammenfuehrung. Ohne Android-Laufzeit testbar.
 */
object LocalLibrary {

    val AUDIO_EXTENSIONS = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "webm")

    fun extension(filename: String): String =
        filename.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun isSupportedAudio(filename: String): Boolean {
        if (filename.startsWith(".")) return false
        return extension(filename) in AUDIO_EXTENSIONS
    }

    /** Zerlegt einen Dateinamen (ohne Pfad) in Titel/Interpret. */
    fun parseFilename(filename: String): Pair<String, String> {
        val base = filename.substringAfterLast('/').substringBeforeLast('.', filename).trim()
        if (base.isEmpty()) return "Unbekannter Titel" to "Unbekannter Interpret"
        val sep = base.indexOf(" - ")
        return if (sep > 0 && sep + 3 < base.length) {
            val artist = base.substring(0, sep).trim().ifEmpty { "Unbekannter Interpret" }
            val title = base.substring(sep + 3).trim().ifEmpty { base }
            title to artist
        } else {
            base to "Unbekannter Interpret"
        }
    }

    /** Baut aus einem gescannten Eintrag + Meta-Cache einen anzeigbaren Titel. */
    fun buildTrack(scanned: ScannedAudio, meta: Map<String, TrackMeta>): LibraryTrack {
        val cached = meta[scanned.filename]
        val (parsedTitle, parsedArtist) = parseFilename(scanned.filename)
        val msTitle = scanned.title?.trim().orEmpty()
        val msArtist = scanned.artist?.trim().orEmpty()
        val useTags = msTitle.isNotBlank() && msArtist.isNotBlank()
        val title = cached?.title?.takeIf { it.isNotBlank() }
            ?: msTitle.takeIf { useTags }
            ?: parsedTitle
        val artist = cached?.artist?.takeIf { it.isNotBlank() }
            ?: msArtist.takeIf { useTags }
            ?: parsedArtist
        val duration = cached?.durationMs?.takeIf { it > 0L }
            ?: scanned.durationMs.coerceAtLeast(0L)
        // Cover aus dem Musikordner (eingebettet/Sidecar) hat Vorrang vor dem
        // gecachten (ggf. Online-)Cover: funktioniert damit auch offline.
        val cover = scanned.coverUrl?.takeIf { it.isNotBlank() }
            ?: cached?.coverUrl?.takeIf { it.isNotBlank() }
        val album = cached?.album?.takeIf { it.isNotBlank() }
            ?: scanned.album?.trim()?.takeIf { it.isNotBlank() }
            ?: ""
        val dateAdded = scanned.dateAddedMs.takeIf { it > 0L }
            ?: cached?.dateAddedMs?.takeIf { it > 0L }
            ?: 0L
        return LibraryTrack(
            id = scanned.filename,
            filename = scanned.filename,
            uri = scanned.uri,
            title = title,
            artist = artist,
            durationMs = duration,
            coverUrl = cover,
            youtubeId = cached?.youtubeId,
            source = cached?.source ?: "local",
            album = album,
            dateAddedMs = dateAdded
        )
    }

    /** Entschaerft einen Dateinamen (ohne Endung) fuer den Musikordner. */
    fun sanitizeBaseName(name: String): String {
        val cleaned = name
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .ifEmpty { "Song" }
        return truncateUtf8(cleaned, 150).trim().trim('.').ifEmpty { "Song" }
    }

    /** Schneidet eine Zeichenkette an einer UTF-8-Byte-Grenze ab (SAF-Limit ~255 Bytes). */
    fun truncateUtf8(text: String, maxBytes: Int): String {
        if (text.toByteArray(StandardCharsets.UTF_8).size <= maxBytes) return text
        val builder = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val chars = Character.charCount(cp)
            val piece = text.substring(i, i + chars)
            val size = piece.toByteArray(StandardCharsets.UTF_8).size
            if (bytes + size > maxBytes) break
            builder.append(piece)
            bytes += size
            i += chars
        }
        return builder.toString()
    }

    /**
     * Waehlt einen freien Dateinamen. Bei Kollision wird ein kurzer Suffix
     * (z. B. YouTube-ID) und notfalls ein Zaehler angehaengt.
     */
    fun uniqueFilename(base: String, extension: String, suffixSource: String, taken: Set<String>): String {
        val safeBase = sanitizeBaseName(base)
        val ext = extension.trimStart('.').lowercase(Locale.ROOT).ifEmpty { "audio" }
        val normalized = taken.map { it.lowercase(Locale.ROOT) }.toSet()
        var candidate = "$safeBase.$ext"
        if (candidate.lowercase(Locale.ROOT) !in normalized) return candidate
        val shortSuffix = sanitizeBaseName(suffixSource).replace(" ", "").take(8).ifEmpty { "1" }
        candidate = "$safeBase [$shortSuffix].$ext"
        var counter = 1
        while (candidate.lowercase(Locale.ROOT) in normalized) {
            candidate = "$safeBase [$shortSuffix $counter].$ext"
            counter++
        }
        return candidate
    }

    fun mimeType(format: AudioFormat, actualExt: String): String = when (format) {
        AudioFormat.MP3 -> "audio/mpeg"
        AudioFormat.WAV -> "audio/wav"
        AudioFormat.FLAC -> "audio/flac"
    }

    /** Ordnet eine Dateiendung dem passenden MIME-Typ zu (fuer MediaStore). */
    fun mimeTypeForExtension(filename: String): String = when (extension(filename)) {
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "m4a", "aac", "mp4" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "webm" -> "audio/webm"
        else -> "audio/*"
    }
}
