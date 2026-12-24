package com.example.playlistsync.storage

import android.content.Context
import com.example.playlistsync.model.IndexedTrack
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import java.io.File
import java.lang.reflect.Type

/**
 * Speichert Playlists app-intern (filesDir/app_playlists.json) statt als
 * Unterordner im Dateisystem. Alle Audiodateien liegen gemeinsam in einem
 * einzigen vom Nutzer waehlbaren Musik-Ordner; die Zuordnung zu Playlists
 * erfolgt ausschliesslich hier in der App.
 */
object AppPlaylistStore {

    private const val FILE_NAME = "app_playlists.json"
    private const val TEMP_NAME = "app_playlists.json.tmp"

    /**
     * Gson umgeht Kotlin-Defaults und kann in alten/defekten JSON-Dateien
     * null-Werte in nicht-null Felder schreiben. Der Adapter normalisiert
     * jeden Track beim Lesen, damit UI und Player nie an null-Feldern abstuerzen.
     */
    private class IndexedTrackAdapter : JsonDeserializer<IndexedTrack> {
        override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): IndexedTrack {
            val obj = if (json.isJsonObject) json.asJsonObject else JsonObject()
            val id = obj.stringOrNull("spotifyTrackId").orEmpty()
            val title = obj.stringOrNull("title")?.trim()?.takeIf { it.isNotEmpty() } ?: "Unbekannter Titel"
            val artist = obj.stringOrNull("artist")?.trim().orEmpty()
            val duration = (obj.longOrNull("durationMs") ?: 0L).coerceAtLeast(0L)
            val filename = obj.stringOrNull("filename")?.trim().orEmpty()
            val youtubeId = obj.stringOrNull("youtubeId")?.takeIf { it.isNotBlank() }
            val coverUrl = obj.stringOrNull("coverUrl")?.takeIf { it.isNotBlank() }
            return IndexedTrack(
                spotifyTrackId = id,
                title = title,
                artist = artist,
                durationMs = duration,
                filename = filename,
                youtubeId = youtubeId,
                coverUrl = coverUrl
            )
        }

        private fun JsonObject.stringOrNull(key: String): String? {
            val value = get(key) ?: return null
            if (value.isJsonNull || !value.isJsonPrimitive) return null
            return runCatching { value.asString }.getOrNull()
        }

        private fun JsonObject.longOrNull(key: String): Long? {
            val value = get(key) ?: return null
            if (value.isJsonNull || !value.isJsonPrimitive) return null
            return runCatching { value.asLong }.getOrNull()
        }
    }

    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(IndexedTrack::class.java, IndexedTrackAdapter())
        .create()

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
        val safeTracks: MutableList<IndexedTrack>
            get() = tracks?.filterNotNull()?.toMutableList() ?: mutableListOf()
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
    private fun tempFile(context: Context) = File(context.filesDir, TEMP_NAME)

    /** Parst den JSON-Inhalt; oeffentlich fuer Unit-Tests der Alt-Datei-Kompatibilitaet. */
    fun parseStored(json: String): List<StoredPlaylist> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<MutableList<StoredPlaylist>>() {}.type
            val list: List<StoredPlaylist>? = gson.fromJson(json, type)
            list.orEmpty().filterNotNull().filter { it.safeId.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun load(context: Context): MutableList<StoredPlaylist> {
        val f = file(context)
        if (!f.exists()) return mutableListOf()
        return parseStored(runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("")).toMutableList()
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
        load(context).flatMap { it.safeTracks }.map { it.filename }.filter { it.isNotBlank() }.toSet()

    /** Prueft ob ein Titel/Interpret bereits in irgendeiner Playlist gespeichert ist. */
    fun containsSong(context: Context, title: String, artist: String = ""): Boolean =
        load(context).flatMap { it.safeTracks }.any { track ->
            PlaylistTrackMatcher.matches(track, title, artist)
        }
}
