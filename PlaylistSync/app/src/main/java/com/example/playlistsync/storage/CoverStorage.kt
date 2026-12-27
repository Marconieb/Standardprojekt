package com.example.playlistsync.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max

/**
 * Hilfsfunktionen rund um lokale Cover-Dateien.
 *
 * - Downloade-Cover (z. B. YouTube-Thumbnail) werden als JPEG in den
 *   App-Dateien abgelegt und als `file://`-URI gespeichert. So bleiben sie
 *   auch offline und nach einem App-Neustart verfuegbar.
 * - Beim Musikordner-Scan gelesene Cover (eingebettet/Sidecar) werden im
 *   App-Cache zwischengespeichert, damit der Scan sie nicht jedes Mal neu
 *   dekodieren muss.
 */
object CoverStorage {

    private const val COVER_DIR = "covers"
    private const val CACHE_DIR = "cover_cache"
    private const val MAX_COVER_SIZE = 800
    private const val JPEG_QUALITY = 88

    /** Konvertiert ein beliebiges Bild (z. B. WebP-Thumbnail) in eine JPEG-Datei. */
    fun convertToJpeg(source: File, target: File, maxSize: Int = MAX_COVER_SIZE): Boolean {
        if (!source.exists() || source.length() <= 0L) return false
        return runCatching {
            val bitmap = decodeScaled(source.readBytes(), maxSize) ?: return false
            try {
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                }
            } finally {
                bitmap.recycle()
            }
            target.exists() && target.length() > 0L
        }.getOrDefault(false)
    }

    /**
     * Speichert ein Cover dauerhaft in den App-Dateien und liefert die
     * `file://`-URI. Bestehende Dateien mit demselben Schluessel werden
     * ueberschrieben.
     */
    fun persistCover(context: Context, jpegFile: File, key: String): String? {
        if (!jpegFile.exists() || jpegFile.length() <= 0L) return null
        return runCatching {
            val dir = File(context.applicationContext.filesDir, COVER_DIR).apply { mkdirs() }
            // Hash-Suffix verhindert Kollisionen durch Kuerzung/Ersetzen.
            val hash = Integer.toHexString(key.hashCode())
            val safeKey = key.lowercase(Locale.ROOT)
                .replace(Regex("""[^a-z0-9._-]"""), "_")
                .take(64)
                .trim('_')
                .ifBlank { "cover" }
            val target = File(dir, "${safeKey}_$hash.jpg")
            jpegFile.inputStream().use { input ->
                FileOutputStream(target).use { out -> input.copyTo(out) }
            }
            Uri.fromFile(target).toString()
        }.getOrNull()
    }

    /** Speichert rohe Bildbytes (eingebettetes Cover) im Cache und liefert die URI. */
    fun cacheEmbeddedCover(context: Context, bytes: ByteArray, cacheKey: String): String? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR).apply { mkdirs() }
            val target = File(dir, "$cacheKey.img")
            if (!target.exists() || target.length() != bytes.size.toLong()) {
                target.writeBytes(bytes)
            }
            Uri.fromFile(target).toString()
        }.getOrNull()
    }

    fun cachedEmbeddedCover(context: Context, cacheKey: String): String? {
        val target = File(File(context.applicationContext.cacheDir, CACHE_DIR), "$cacheKey.img")
        return if (target.exists() && target.length() > 0L) Uri.fromFile(target).toString() else null
    }

    fun hasCacheMarker(context: Context, cacheKey: String): Boolean =
        File(File(context.applicationContext.cacheDir, CACHE_DIR), "$cacheKey.none").exists()

    fun markNoCover(context: Context, cacheKey: String) {
        runCatching {
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR).apply { mkdirs() }
            File(dir, "$cacheKey.none").writeText("")
        }
    }

    /** Dekodiert Bildbytes auf maximal [maxSize] Pixel Kantenlaenge (Speicher schonen). */
    fun decodeScaled(bytes: ByteArray, maxSize: Int = MAX_COVER_SIZE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxSize) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    fun decodeScaled(file: File, maxSize: Int = MAX_COVER_SIZE): Bitmap? =
        runCatching { decodeScaled(file.readBytes(), maxSize) }.getOrNull()
}
