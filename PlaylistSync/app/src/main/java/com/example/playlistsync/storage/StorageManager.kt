package com.example.playlistsync.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Zugriff auf den Musikordner.
 *
 * Standard ist der feste oeffentliche Ordner `/storage/emulated/0/Music/PlaylistSync`
 * (Schreiben ueber MediaStore, damit auf Android 10+ keine Speichervollmacht
 * fuer den gesamten Speicher noetig ist). Ein bereits konfigurierter alter
 * SAF-Ordner (`root_tree_uri` in `playlist_sync_prefs`) bleibt aktiv; in den
 * Einstellungen kann jederzeit ein anderer SAF-Ordner gewaehlt oder auf den
 * Standardordner zurueckgesetzt werden.
 */
object StorageManager {

    private const val PREFS_NAME = "playlist_sync_prefs"
    private const val KEY_ROOT_URI = "root_tree_uri"
    private const val DEFAULT_DIR_NAME = "PlaylistSync"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun mediaRelativePrefix(): String =
        "${Environment.DIRECTORY_MUSIC}/$DEFAULT_DIR_NAME/"

    /** Standardordner `.../Music/PlaylistSync` (auf Geraeten mit Standard-Speicherpfad `/storage/emulated/0/...`). */
    fun defaultMusicDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), DEFAULT_DIR_NAME)

    fun defaultFolderPath(): String = defaultMusicDir().absolutePath

    fun getCustomTreeUri(context: Context): Uri? =
        prefs(context).getString(KEY_ROOT_URI, null)
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun hasCustomFolder(context: Context): Boolean = getCustomTreeUri(context) != null

    fun currentFolderDisplayPath(context: Context): String {
        val uri = getCustomTreeUri(context) ?: return defaultFolderPath()
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val parts = docId.split(':', limit = 2)
            val volume = parts[0]
            val rel = parts.getOrNull(1).orEmpty().trim('/')
            if (volume.equals("primary", ignoreCase = true)) {
                if (rel.isEmpty()) "/storage/emulated/0" else "/storage/emulated/0/$rel"
            } else {
                if (rel.isEmpty()) "/$volume" else "/$volume/$rel"
            }
        }.getOrElse { uri.toString() }
    }

    /** Merkt einen per Ordner-Picker gewaehlten Ordner dauerhaft (persistente SAF-Berechtigung). */
    fun setCustomFolder(context: Context, uri: Uri): Result<Unit> = runCatching {
        val resolver = context.applicationContext.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val old = getCustomTreeUri(context)
        if (old != null && old != uri) {
            runCatching { resolver.releasePersistableUriPermission(old, flags) }
        }
        resolver.takePersistableUriPermission(uri, flags)
        prefs(context).edit().putString(KEY_ROOT_URI, uri.toString()).apply()
    }

    /** Setzt den Musikordner wieder auf den Standardordner zurueck. */
    fun clearCustomFolder(context: Context) {
        getCustomTreeUri(context)?.let { old ->
            runCatching {
                context.applicationContext.contentResolver.releasePersistableUriPermission(
                    old,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs(context).edit().remove(KEY_ROOT_URI).apply()
    }

    // --- Scannen ---------------------------------------------------------------

    data class ScanOutcome(val files: List<ScannedAudio>, val error: String? = null)

    /** Scannt den aktiven Musikordner rekursiv (inkl. Unterordner, alle unterstuetzten Formate). */
    suspend fun scanAudioFiles(context: Context): ScanOutcome = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val custom = getCustomTreeUri(app)
        if (custom != null) scanTree(app, custom, loadCovers = true)
        else scanDefault(app, loadCovers = true)
    }

    /**
     * Leichtgewichtige Variante nur fuer Dateinamen (z. B. Duplikatpruefung
     * vor dem Download). Liest keine Cover aus, weil das pro Datei teuer ist.
     */
    suspend fun listAudioFilenames(context: Context): List<String> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val custom = getCustomTreeUri(app)
        val outcome = if (custom != null) scanTree(app, custom, loadCovers = false)
        else scanDefault(app, loadCovers = false)
        outcome.files.map { it.filename }
    }

    private fun scanTree(context: Context, treeUri: Uri, loadCovers: Boolean): ScanOutcome {
        val tree = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?: return ScanOutcome(emptyList(), "Gewählter Ordner ist nicht erreichbar.")
        if (!tree.exists() || !tree.isDirectory) {
            return ScanOutcome(emptyList(), "Gewählter Ordner wurde nicht gefunden (Berechtigung?).")
        }
        val out = mutableListOf<ScannedAudio>()
        fun walk(dir: DocumentFile, prefix: String) {
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            val images = children.filter { child ->
                val name = child.name ?: return@filter false
                child.isFile && isImageFile(name)
            }
            for (child in children) {
                val name = child.name ?: continue
                if (name.startsWith(".")) continue
                val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                if (child.isDirectory) {
                    walk(child, rel)
                } else if (child.isFile && LocalLibrary.isSupportedAudio(name)) {
                    val tags = if (loadCovers) readAudioTags(context, null, child.uri) else null
                    val cover = if (loadCovers) {
                        val sidecar = findSidecarDocument(images, name)?.uri?.toString()
                        resolveScanCover(
                            context = context,
                            filename = rel,
                            file = null,
                            contentUri = child.uri,
                            stamp = runCatching { child.lastModified() / 1000L }.getOrDefault(0L),
                            sidecarUrl = sidecar
                        )
                    } else null
                    out.add(
                        ScannedAudio(
                            filename = rel,
                            uri = child.uri.toString(),
                            mimeType = child.type,
                            title = tags?.title,
                            artist = tags?.artist,
                            durationMs = tags?.durationMs ?: 0L,
                            coverUrl = cover,
                            album = tags?.album,
                            dateAddedMs = runCatching { child.lastModified() }.getOrDefault(0L)
                        )
                    )
                }
            }
        }
        walk(tree, "")
        return ScanOutcome(out.sortedBy { it.filename.lowercase() })
    }

    private fun scanDefault(context: Context, loadCovers: Boolean): ScanOutcome {
        val result = linkedMapOf<String, ScannedAudio>()
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val prefix = mediaRelativePrefix()
        val root = defaultMusicDir()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATE_ADDED
        )
        // Verzeichnis-Inhalte einmal cachen (fuer Sidecar-Cover wie cover.jpg).
        val dirCache = mutableMapOf<String, List<File>>()
        fun siblingsOf(dir: File?): List<File> {
            if (dir == null) return emptyList()
            return dirCache.getOrPut(dir.absolutePath) {
                runCatching { dir.listFiles()?.toList() }.getOrNull().orEmpty()
            }
        }
        fun sidecarFor(file: File): String? {
            val sidecar = findSidecarFile(siblingsOf(file.parentFile), file.name) ?: return null
            return Uri.fromFile(sidecar).toString()
        }
        // 1) MediaStore: von der App geschriebene (und indexierte) Dateien; funktioniert ohne Extra-Berechtigung.
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("$prefix%"),
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val albumNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val addedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val display = cursor.getString(nameCol) ?: continue
                    val relPath = cursor.getString(relCol) ?: continue
                    if (!relPath.startsWith(prefix)) continue
                    if (!LocalLibrary.isSupportedAudio(display)) continue
                    val sub = relPath.removePrefix(prefix).trim('/')
                    val relative = if (sub.isEmpty()) display else "$sub/$display"
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol)).toString()
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    val artist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
                    }
                    val album = if (albumNameCol >= 0) cursor.getString(albumNameCol)?.takeIf { it.isNotBlank() } else null
                    val file = File(root, relative)
                    val stamp = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val addedSec = if (addedCol >= 0) cursor.getLong(addedCol) else 0L
                    val albumId = if (albumCol >= 0) cursor.getLong(albumCol) else -1L
                    val cover = if (loadCovers) {
                        resolveScanCover(
                            context = context,
                            filename = relative,
                            file = file,
                            contentUri = Uri.parse(uri),
                            stamp = stamp,
                            sidecarUrl = if (file.exists()) sidecarFor(file) else null,
                            albumId = albumId
                        )
                    } else null
                    // MediaStore-Tags sind bei vom PC kopierten Dateien teils leer
                    // oder veraltet: dann direkt aus den Datei-Tags lesen.
                    val tags = if (loadCovers && (title == null || artist == null || album == null)) {
                        readAudioTags(context, file, Uri.parse(uri))
                    } else null
                    result[relative] = ScannedAudio(
                        filename = relative,
                        uri = uri,
                        mimeType = cursor.getString(mimeCol),
                        title = title ?: tags?.title,
                        artist = artist ?: tags?.artist,
                        durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                            .takeIf { it > 0L } ?: (tags?.durationMs ?: 0L),
                        coverUrl = cover,
                        album = album ?: tags?.album,
                        dateAddedMs = (addedSec.takeIf { it > 0L }?.times(1000L)) ?: (stamp * 1000L)
                    )
                }
            }
        }
        // 2) Dateisystem zusaetzlich (z. B. Unterordner oder Formate, die MediaStore nicht listet).
        fun walk(dir: File, prefixPath: String) {
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (child in children) {
                if (child.name.startsWith(".")) continue
                val rel = if (prefixPath.isEmpty()) child.name else "$prefixPath/${child.name}"
                if (child.isDirectory) {
                    walk(child, rel)
                } else if (child.isFile && LocalLibrary.isSupportedAudio(child.name)) {
                    if (!result.containsKey(rel)) {
                        val fileUri = Uri.fromFile(child)
                        val tags = if (loadCovers) readAudioTags(context, child, null) else null
                        val cover = if (loadCovers) {
                            resolveScanCover(
                                context = context,
                                filename = rel,
                                file = child,
                                contentUri = fileUri,
                                stamp = child.lastModified() / 1000L,
                                sidecarUrl = sidecarFor(child)
                            )
                        } else null
                        result[rel] = ScannedAudio(
                            filename = rel,
                            uri = fileUri.toString(),
                            mimeType = LocalLibrary.mimeTypeForExtension(child.name),
                            title = tags?.title,
                            artist = tags?.artist,
                            durationMs = tags?.durationMs ?: 0L,
                            coverUrl = cover,
                            album = tags?.album,
                            dateAddedMs = child.lastModified().coerceAtLeast(0L)
                        )
                    }
                }
            }
        }
        runCatching { if (root.exists() && root.isDirectory) walk(root, "") }
        return ScanOutcome(result.values.sortedBy { it.filename.lowercase() })
    }

    // --- Cover aus dem Musikordner ----------------------------------------------

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp")
    private val SIDECAR_NAMES = listOf("cover", "folder", "front", "album")

    private fun isImageFile(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in IMAGE_EXTENSIONS

    /** Sucht ein Begleitbild (z. B. cover.jpg oder <Songname>.jpg) im selben Ordner. */
    private fun findSidecarFile(siblings: List<File>, audioName: String): File? {
        val images = siblings.filter { it.isFile && isImageFile(it.name) }
        if (images.isEmpty()) return null
        val audioBase = audioName.substringBeforeLast('.').lowercase(Locale.ROOT)
        images.firstOrNull {
            it.name.substringBeforeLast('.').lowercase(Locale.ROOT) == audioBase
        }?.let { return it }
        for (preferred in SIDECAR_NAMES) {
            images.firstOrNull {
                it.name.substringBeforeLast('.').lowercase(Locale.ROOT) == preferred
            }?.let { return it }
        }
        return null
    }

    private fun findSidecarDocument(images: List<DocumentFile>, audioName: String): DocumentFile? {
        if (images.isEmpty()) return null
        val audioBase = audioName.substringBeforeLast('.').lowercase(Locale.ROOT)
        images.firstOrNull {
            it.name.orEmpty().substringBeforeLast('.').lowercase(Locale.ROOT) == audioBase
        }?.let { return it }
        for (preferred in SIDECAR_NAMES) {
            images.firstOrNull {
                it.name.orEmpty().substringBeforeLast('.').lowercase(Locale.ROOT) == preferred
            }?.let { return it }
        }
        return null
    }

    /**
     * Ermittelt das Cover eines gescannten Titels: Sidecar-Bild im Ordner,
     * eingebettetes Cover (ID3/FLAC/Vorbis) oder MediaStore-Album-Cover.
     * Eingebettete Cover werden im App-Cache abgelegt und nur bei geaenderter
     * Datei neu gelesen.
     */
    private fun resolveScanCover(
        context: Context,
        filename: String,
        file: File?,
        contentUri: Uri?,
        stamp: Long,
        sidecarUrl: String? = null,
        albumId: Long = -1L
    ): String? {
        if (!sidecarUrl.isNullOrBlank()) return sidecarUrl
        val cacheKey = "${Integer.toHexString(filename.hashCode())}_${stamp.coerceAtLeast(0L)}"
        CoverStorage.cachedEmbeddedCover(context, cacheKey)?.let { return it }
        if (!CoverStorage.hasCacheMarker(context, cacheKey)) {
            val bytes = readEmbeddedCover(context, file, contentUri)
            if (bytes != null && bytes.isNotEmpty()) {
                val cached = CoverStorage.cacheEmbeddedCover(context, bytes, cacheKey)
                if (cached != null) return cached
            } else {
                CoverStorage.markNoCover(context, cacheKey)
            }
        }
        if (albumId > 0L) {
            return ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            ).toString()
        }
        return null
    }

    /** Aus Datei-Tags gelesene Metadaten (fuer Duplikatpruefung und Bibliothek). */
    private data class AudioTags(
        val title: String?,
        val artist: String?,
        val album: String?,
        val durationMs: Long
    )

    /** Liest Titel, Interpret, Album und Dauer direkt aus den Datei-Tags. */
    private fun readAudioTags(context: Context, file: File?, contentUri: Uri?): AudioTags? {
        val retriever = MediaMetadataRetriever()
        return try {
            var dataSet = false
            if (file != null && file.exists() && file.canRead()) {
                dataSet = runCatching { retriever.setDataSource(file.absolutePath) }.isSuccess
            }
            if (!dataSet && contentUri != null) {
                dataSet = runCatching {
                    retriever.setDataSource(context.applicationContext, contentUri)
                }.isSuccess
            }
            if (!dataSet) return null
            fun meta(key: Int): String? =
                retriever.extractMetadata(key)?.trim()?.takeIf {
                    it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
                }
            AudioTags(
                title = meta(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: meta(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                album = meta(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            )
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Liest ein in der Audiodatei eingebettetes Cover (Bytes) aus. */
    private fun readEmbeddedCover(context: Context, file: File?, contentUri: Uri?): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            var dataSet = false
            if (file != null && file.exists() && file.canRead()) {
                dataSet = runCatching { retriever.setDataSource(file.absolutePath) }.isSuccess
            }
            if (!dataSet && contentUri != null) {
                dataSet = runCatching {
                    retriever.setDataSource(context.applicationContext, contentUri)
                }.isSuccess
            }
            if (!dataSet) return null
            retriever.embeddedPicture
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    // --- Aufloesen / Schreiben / Loeschen ---------------------------------------

    /** Liefert eine aktuell gueltige URI fuer eine relative Datei im aktiven Musikordner. */
    suspend fun resolveAudioUri(context: Context, filename: String): String? = withContext(Dispatchers.IO) {
        if (filename.isBlank()) return@withContext null
        val app = context.applicationContext
        val custom = getCustomTreeUri(app)
        if (custom != null) resolveInTree(app, custom, filename) else resolveInDefault(app, filename)
    }

    private fun resolveInTree(context: Context, treeUri: Uri, filename: String): String? {
        val tree = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return null
        var current: DocumentFile? = tree
        for (part in filename.split('/')) {
            if (part.isEmpty()) continue
            current = current?.findFile(part) ?: return null
        }
        val file = current ?: return null
        return if (file.isFile && file.exists()) file.uri.toString() else null
    }

    private fun resolveInDefault(context: Context, filename: String): String? {
        val displayName = filename.substringAfterLast('/')
        val subDir = filename.substringBeforeLast('/', "")
        val relativePath = mediaRelativePrefix() + if (subDir.isEmpty()) "" else "$subDir/"
        runCatching {
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(displayName, relativePath),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return ContentUris.withAppendedId(collection, cursor.getLong(0)).toString()
                }
            }
        }
        val file = File(defaultMusicDir(), filename)
        return if (file.exists() && file.isFile) Uri.fromFile(file).toString() else null
    }

    /**
     * Schreibt eine fertige Audiodatei in den aktiven Musikordner.
     * @return der tatsaechliche relative Dateiname im Musikordner.
     */
    suspend fun writeAudioFile(
        context: Context,
        filename: String,
        sourceFile: File,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext
            val custom = getCustomTreeUri(app)
            if (custom != null) writeToTree(app, custom, filename, sourceFile, mimeType)
            else writeToDefault(app, filename, sourceFile, mimeType)
        }
    }

    private fun writeToTree(
        context: Context,
        treeUri: Uri,
        filename: String,
        sourceFile: File,
        mimeType: String
    ): String {
        val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?: error("Gewählter Ordner ist nicht erreichbar.")
        if (!root.exists() || !root.isDirectory) error("Gewählter Ordner wurde nicht gefunden.")
        if (!root.canWrite()) error("Gewählter Ordner ist nicht beschreibbar.")
        val simpleName = filename.substringAfterLast('/')
        root.findFile(simpleName)?.takeIf { it.isFile }?.delete()
        val target = root.createFile(mimeType, simpleName)
            ?: error("Konnte Datei nicht anlegen: $simpleName")
        if (target.name != simpleName) {
            val actual = target.name
            runCatching { target.delete() }
            error("Dateiname konnte nicht übernommen werden ($actual).")
        }
        try {
            val out = context.contentResolver.openOutputStream(target.uri)
                ?: error("Konnte Ausgabestrom nicht öffnen: $simpleName")
            out.use { o -> sourceFile.inputStream().use { input -> input.copyTo(o) } }
        } catch (e: Exception) {
            runCatching { target.delete() }
            throw e
        }
        return simpleName
    }

    private fun writeToDefault(
        context: Context,
        filename: String,
        sourceFile: File,
        mimeType: String
    ): String {
        val displayName = filename.substringAfterLast('/')
        val subDir = filename.substringBeforeLast('/', "")
        val relativePath = mediaRelativePrefix() + if (subDir.isEmpty()) "" else "$subDir/"
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val resolver = context.applicationContext.contentResolver

        // Gleichnamige Datei im Zielordner entfernen, damit MediaStore nicht umbenennt.
        deleteByName(resolver, collection, relativePath, displayName)

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: error("Konnte Datei nicht anlegen: $displayName")
        try {
            val out = resolver.openOutputStream(uri)
                ?: error("Konnte Ausgabestrom nicht öffnen: $displayName")
            out.use { o -> sourceFile.inputStream().use { input -> input.copyTo(o) } }
            val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            runCatching { resolver.update(uri, done, null, null) }
            val actual = queryDisplayName(resolver, uri) ?: displayName
            if (actual != displayName) {
                runCatching { resolver.delete(uri, null, null) }
                error("Dateiname konnte nicht übernommen werden ($actual).")
            }
            return displayName
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun deleteByName(
        resolver: android.content.ContentResolver,
        collection: Uri,
        relativePath: String,
        displayName: String
    ) {
        runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(displayName, relativePath),
                null
            )?.use { cursor ->
                val ids = mutableListOf<Long>()
                while (cursor.moveToNext()) ids.add(cursor.getLong(0))
                for (id in ids) {
                    runCatching { resolver.delete(ContentUris.withAppendedId(collection, id), null, null) }
                }
            }
        }
    }

    private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? =
        runCatching {
            resolver.query(uri, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()

    /**
     * MediaStore-URI einer Datei im Standardordner (fuer
     * `MediaStore.createDeleteRequest`, wenn die Datei nicht der App gehoert
     * und direktes Loeschen scheitert). Null bei SAF-Ordner oder unbekannter Datei.
     */
    fun mediaItemUri(context: Context, filename: String): Uri? {
        val app = context.applicationContext
        if (getCustomTreeUri(app) != null) return null
        val displayName = filename.substringAfterLast('/')
        val subDir = filename.substringBeforeLast('/', "")
        val relativePath = mediaRelativePrefix() + if (subDir.isEmpty()) "" else "$subDir/"
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        fun queryBy(selection: String, args: Array<String>): Uri? =
            runCatching {
                app.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.RELATIVE_PATH),
                    selection,
                    args,
                    null
                )?.use { c ->
                    var found: Uri? = null
                    val relIdx = c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                    while (c.moveToNext()) {
                        val rel = if (relIdx >= 0) c.getString(relIdx).orEmpty() else relativePath
                        if (rel == relativePath || rel.startsWith(relativePath)) {
                            found = ContentUris.withAppendedId(collection, c.getLong(0))
                            break
                        }
                    }
                    found
                }
            }.onFailure { e ->
                android.util.Log.d(
                    "DeleteFlow",
                    "mediaItemUri query fehler (${e.javaClass.simpleName}: ${e.message})"
                )
            }.getOrNull()
        // Erst exakt ueber Name+Pfad, dann nur ueber den Namen und Pfad pruefen
        // (der gespeicherte RELATIVE_PATH variiert je nach Android-Version).
        return queryBy(
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
            arrayOf(displayName, relativePath)
        ) ?: queryBy(MediaStore.Audio.Media.DISPLAY_NAME + " = ?", arrayOf(displayName))
    }

    /** Loescht eine Datei aus dem aktiven Musikordner (nur genutzt fuer Aufraeumen; Playlists bleiben). */
    suspend fun deleteAudioFile(context: Context, filename: String): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val custom = getCustomTreeUri(app)
        if (custom != null) {
            val tree = runCatching { DocumentFile.fromTreeUri(app, custom) }.getOrNull() ?: return@withContext false
            var cur: DocumentFile? = tree
            for (part in filename.split('/')) {
                if (part.isEmpty()) continue
                cur = cur?.findFile(part) ?: return@withContext false
            }
            return@withContext runCatching { cur?.delete() == true }.getOrDefault(false)
        }
        val displayName = filename.substringAfterLast('/')
        val subDir = filename.substringBeforeLast('/', "")
        val relativePath = mediaRelativePrefix() + if (subDir.isEmpty()) "" else "$subDir/"
        // Direkter Weg ueber die MediaStore-URI (fuer app-eigene Dateien).
        mediaItemUri(app, filename)?.let { uri ->
            val rows = runCatching { app.contentResolver.delete(uri, null, null) }.getOrDefault(0)
            if (rows > 0) return@withContext true
        }
        runCatching {
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val resolver = app.contentResolver
            val ids = mutableListOf<Long>()
            resolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                arrayOf(displayName, relativePath),
                null
            )?.use { c -> while (c.moveToNext()) ids.add(c.getLong(0)) }
            var deleted = false
            for (id in ids) {
                val rows = resolver.delete(ContentUris.withAppendedId(collection, id), null, null)
                if (rows > 0) deleted = true
            }
            if (!deleted) {
                val file = File(defaultMusicDir(), filename)
                if (file.exists()) deleted = file.delete()
            }
            deleted
        }.getOrDefault(false)
    }

    // --- Kompatibilitaets-Helfer (werden von neuen Aufrufern nicht mehr benoetigt) ---

    /** Bereinigt einen Dateinamen (historischer Name, weiterhin von Aufrufern verwendet). */
    fun sanitizeFolderName(name: String): String = LocalLibrary.sanitizeBaseName(name)
}
