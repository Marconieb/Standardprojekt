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
        // Alte Berechtigung freigeben, sonst erreichen wiederholte Ordnerwechsel
        // das Provider-Limit für persistierte URI-Permissions.
        getRootTreeUri(context)?.let { old ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    old,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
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
        getRootDocumentFile(context)?.let { return it.takeIf { it.exists() && it.canWrite() } }
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val defaultDir = File(base, "PlaylistSync Musik")
        return if (defaultDir.exists() || defaultDir.mkdirs()) DocumentFile.fromFile(defaultDir) else null
    }

    /** Pfad des Standardspeicherorts (fuer die Anzeige in den Einstellungen). */
    fun defaultMusicFolderPath(context: Context): String {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "PlaylistSync Musik").absolutePath
    }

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

    /**
     * Schreibt zuerst eine neue Datei und loescht die alte erst nach erfolgreichem
     * Schreiben - ein fehlgeschlagener SAF-Schreibzugriff zerstoert dann keine
     * bereits vorhandene Audiodatei.
     */
    fun writeLocalFileInto(
        context: Context,
        folder: DocumentFile,
        filename: String,
        source: File,
        mimeType: String = "application/octet-stream"
    ) {
        val old = folder.findFile(filename)
        val tempName = "${filename}.writing"
        folder.findFile(tempName)?.delete()
        val target = folder.createFile(mimeType, tempName)
            ?: error("Konnte Datei nicht anlegen: $filename")
        val stream = context.contentResolver.openOutputStream(target.uri)
            ?: run {
                target.delete()
                error("Konnte Ausgabestrom nicht oeffnen: $filename")
            }
        stream.use { out: OutputStream ->
            source.inputStream().use { input: InputStream -> input.copyTo(out) }
        }
        old?.delete()
        if (!target.renameTo(filename)) {
            // Rename nicht unterstuetzt: onderen Namen uebernehmen und Temp entfernen
            folder.findFile(filename)?.delete()
            target.delete()
            val fallback = folder.createFile(mimeType, filename)
                ?: error("Konnte Datei nicht umbenennen: $filename")
            val fallbackStream = context.contentResolver.openOutputStream(fallback.uri)
                ?: error("Konnte Ausgabestrom nicht oeffnen: $filename")
            fallbackStream.use { out -> source.inputStream().use { it.copyTo(out) } }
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
