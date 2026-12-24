package com.example.playlistsync.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream

object StorageManager {

    private const val PREFS_NAME = "playlist_sync_prefs"
    private const val KEY_ROOT_URI = "root_tree_uri"

    fun persistTreeUri(context: Context, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ROOT_URI, uri.toString()).apply()
    }

    fun getRootTreeUri(context: Context): Uri? {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ROOT_URI, null) ?: return null
        return Uri.parse(stored)
    }

    fun getRootDocumentFile(context: Context): DocumentFile? {
        val uri = getRootTreeUri(context) ?: return null
        return DocumentFile.fromTreeUri(context, uri)
    }

    fun sanitizeFolderName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "Playlist" }

    /**
     * Einziger Musikordner der App: alle Songs liegen direkt hier, keine
     * Unterordner pro Playlist. Die Playlist-Zuordnung erfolgt in der App
     * ueber AppPlaylistStore.
     *
     * Ohne explizit gewaehlten SAF-Ordner wird automatisch ein eigener
     * App-Musikordner angelegt - der Nutzer muss beim ersten Start nichts
     * einrichten. In den Einstellungen kann ein anderer Ordner gewaehlt werden.
     */
    fun getMusicFolder(context: Context): DocumentFile? {
        getRootDocumentFile(context)?.let { return it }
        val defaultDir = File(context.getExternalFilesDir(null), "PlaylistSync Musik")
        return if (defaultDir.exists() || defaultDir.mkdirs()) DocumentFile.fromFile(defaultDir) else null
    }

    /** Pfad des Standardspeicherorts (fuer die Anzeige in den Einstellungen). */
    fun defaultMusicFolderPath(context: Context): String =
        File(context.getExternalFilesDir(null), "PlaylistSync Musik").absolutePath

    /** Legacy: unveraendert fuer bestehende Index-Dateien. */
    fun getOrCreatePlaylistFolder(context: Context, playlistName: String): DocumentFile? {
        val root = getRootDocumentFile(context) ?: return null
        val safeName = sanitizeFolderName(playlistName)
        return root.findFile(safeName)?.takeIf { it.isDirectory }
            ?: root.createDirectory(safeName)
    }

    /** Prueft ob im Musikordner bereits eine Audiodatei mit diesem Dateinamen liegt. */
    fun songFileExists(context: Context, filename: String): Boolean =
        getMusicFolder(context)?.findFile(filename)?.exists() == true

    fun writeLocalFileInto(
        context: Context,
        folder: DocumentFile,
        filename: String,
        source: File,
        mimeType: String = "application/octet-stream"
    ) {
        folder.findFile(filename)?.delete()
        val target = folder.createFile(mimeType, filename) ?: error("Konnte Datei nicht anlegen: $filename")
        context.contentResolver.openOutputStream(target.uri)?.use { out: OutputStream ->
            source.inputStream().use { input: InputStream -> input.copyTo(out) }
        }
    }

    fun deleteFileIfExists(folder: DocumentFile, filename: String) {
        folder.findFile(filename)?.delete()
    }

    fun readTextFile(context: Context, folder: DocumentFile, filename: String): String? {
        val file = folder.findFile(filename) ?: return null
        return context.contentResolver.openInputStream(file.uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        }
    }

    fun writeTextFile(
        context: Context,
        folder: DocumentFile,
        filename: String,
        content: String,
        mimeType: String = "application/json"
    ) {
        folder.findFile(filename)?.delete()
        val target = folder.createFile(mimeType, filename) ?: error("Konnte Datei nicht anlegen: $filename")
        context.contentResolver.openOutputStream(target.uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        }
    }

    fun listPlaylistFolders(context: Context): List<DocumentFile> {
        val root = getRootDocumentFile(context) ?: return emptyList()
        return root.listFiles().filter { it.isDirectory }
    }
}
