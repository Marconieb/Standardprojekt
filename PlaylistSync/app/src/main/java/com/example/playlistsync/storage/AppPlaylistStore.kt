package com.example.playlistsync.storage

import android.content.Context
import com.example.playlistsync.model.IndexedTrack
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * Speichert Playlists app-intern (filesDir/app_playlists.json) statt als
 * Unterordner im Dateisystem. Alle Audiodateien liegen gemeinsam in einem
 * einzigen vom Nutzer waehlbaren Musik-Ordner; die Zuordnung zu Playlists
 * erfolgt ausschliesslich hier in der App.
 */
object AppPlaylistStore {

    private const val FILE_NAME = "app_playlists.json"
    private const val TEMP_NAME = "app_playlists.json.tmp"
    private val gson = Gson()

    // Nullable Felder: Gson umgeht Kotlin-Defaults bei fehlenden/alten Feldern.
    data class StoredPlaylist(
        val id: String? = null,
        val name: String? = null,
        val source: String? = null,
        val coverUrl: String? = null,
        val lastSynced: String? = null,
        val tracks: MutableList<IndexedTrack>? = null
    ) {
        val safeId: String get() = id.orEmpty()
        val safeName: String get() = name ?: safeId
        val safeSource: String get() = source ?: "spotify"
        val safeTracks: MutableList<IndexedTrack> get() = tracks ?: mutableListOf()
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
    private fun tempFile(context: Context) = File(context.filesDir, TEMP_NAME)

    fun load(context: Context): MutableList<StoredPlaylist> {
        val f = file(context)
        if (!f.exists()) return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<StoredPlaylist>>() {}.type
            gson.fromJson<MutableList<StoredPlaylist>>(f.readText(Charsets.UTF_8), type)
                ?.filter { !it.safeId.isBlank() }?.toMutableList() ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    /** Atomares Schreiben ueber Temp-Datei + Rename, damit ein Abbruch den Index nicht zerstoert. */
    fun save(context: Context, playlists: List<StoredPlaylist>) {
        val tmp = tempFile(context)
        val target = file(context)
        runCatching {
            tmp.writeText(gson.toJson(playlists), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                // Auf manchen Dateisystemen ersetzt renameTo eine bestehende Datei nicht.
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun upsert(context: Context, playlist: StoredPlaylist) {
        val list = load(context)
        val idx = list.indexOfFirst { it.safeId == playlist.safeId }
        if (idx >= 0) list[idx] = playlist else list.add(playlist)
        save(context, list)
    }

    fun delete(context: Context, playlistId: String) {
        save(context, load(context).filterNot { it.safeId == playlistId })
    }

    fun find(context: Context, playlistId: String): StoredPlaylist? =
        load(context).firstOrNull { it.safeId == playlistId }

    /** Alle bekannten Downloads (ueber alle Playlists hinweg), nach Dateiname. */
    fun allDownloadedFiles(context: Context): Set<String> =
        load(context).flatMap { it.safeTracks }.map { it.filename }.toSet()

    /** Prueft ob ein Titel/Interpret bereits in irgendeiner Playlist gespeichert ist. */
    fun containsSong(context: Context, title: String, artist: String = ""): Boolean {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        return load(context).flatMap { it.safeTracks }.any { track ->
            val titleMatch = track.title.trim().lowercase() == t ||
                (t.length >= 6 && track.title.contains(t, ignoreCase = true))
            val artistMatch = a.isBlank() ||
                a == "youtube" || a == "online-vorschlag" ||
                track.artist.trim().lowercase() == a ||
                track.artist.contains(a, ignoreCase = true)
            titleMatch && artistMatch
        }
    }
}
