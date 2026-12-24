package com.example.playlistsync.storage

import android.content.Context
import com.example.playlistsync.model.IndexedTrack
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * Speichert Playlists app-intern (filesDir/playlists.json) statt als
 * Unterordner im Dateisystem. Alle Audiodateien liegen gemeinsam in einem
 * einzigen vom Nutzer waehlbaren Musik-Ordner; die Zuordnung zu Playlists
 * erfolgt ausschliesslich hier in der App.
 */
object AppPlaylistStore {

    private const val FILE_NAME = "app_playlists.json"
    private val gson = Gson()

    data class StoredPlaylist(
        val id: String,
        val name: String,
        val source: String = "spotify",
        val coverUrl: String? = null,
        val lastSynced: String = "",
        val tracks: MutableList<IndexedTrack> = mutableListOf()
    )

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun load(context: Context): MutableList<StoredPlaylist> {
        val f = file(context)
        if (!f.exists()) return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<StoredPlaylist>>() {}.type
            gson.fromJson<MutableList<StoredPlaylist>>(f.readText(Charsets.UTF_8), type)
                ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    fun save(context: Context, playlists: List<StoredPlaylist>) {
        file(context).writeText(gson.toJson(playlists), Charsets.UTF_8)
    }

    fun upsert(context: Context, playlist: StoredPlaylist) {
        val list = load(context)
        val idx = list.indexOfFirst { it.id == playlist.id }
        if (idx >= 0) list[idx] = playlist else list.add(playlist)
        save(context, list)
    }

    fun delete(context: Context, playlistId: String) {
        save(context, load(context).filterNot { it.id == playlistId })
    }

    fun find(context: Context, playlistId: String): StoredPlaylist? =
        load(context).firstOrNull { it.id == playlistId }

    /** Alle bekannten Downloads (ueber alle Playlists hinweg), nach Dateiname. */
    fun allDownloadedFiles(context: Context): Set<String> =
        load(context).flatMap { it.tracks }.map { it.filename }.toSet()

    /** Prueft ob ein Titel/Interpret bereits in irgendeiner Playlist gespeichert ist. */
    fun containsSong(context: Context, title: String, artist: String = ""): Boolean {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        return load(context).flatMap { it.tracks }.any { track ->
            val titleMatch = track.title.trim().lowercase() == t ||
                track.title.contains(t, ignoreCase = true) && t.length >= 6
            val artistMatch = a.isBlank() || track.artist.trim().lowercase() == a ||
                track.artist.contains(a, ignoreCase = true)
            titleMatch && artistMatch
        }
    }
}
