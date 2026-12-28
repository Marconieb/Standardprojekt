package com.example.playlistsync.storage

import com.example.playlistsync.model.AppData
import com.example.playlistsync.model.LastPlayed
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import com.example.playlistsync.model.TrackMeta
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Reiner JSON-Codec fuer den app-internen Datenbestand. Bewusst ohne
 * Gson-Reflection: beschaedigte oder aeltere Dateien werden tolerant
 * normalisiert und koennen nie null-Werte in Pflichtfelder tragen.
 */
object AppStoreCodec {

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    fun encode(data: AppData): String {
        val root = JsonObject()
        val playlists = JsonArray()
        data.playlists.forEach { p ->
            val o = JsonObject()
            o.addProperty("id", p.id)
            o.addProperty("name", p.name)
            o.addProperty("source", p.source)
            p.sourcePlaylistId?.let { o.addProperty("sourcePlaylistId", it) }
            p.coverUrl?.let { o.addProperty("coverUrl", it) }
            p.lastSynced?.let { o.addProperty("lastSynced", it) }
            o.addProperty("createdAt", p.createdAt)
            val tracks = JsonArray()
            p.tracks.forEach { tracks.add(encodeTrack(it)) }
            o.add("tracks", tracks)
            playlists.add(o)
        }
        root.add("playlists", playlists)

        val meta = JsonObject()
        data.trackMeta.forEach { (key, m) ->
            val o = JsonObject()
            o.addProperty("title", m.title)
            o.addProperty("artist", m.artist)
            o.addProperty("durationMs", m.durationMs)
            m.coverUrl?.let { o.addProperty("coverUrl", it) }
            m.youtubeId?.let { o.addProperty("youtubeId", it) }
            o.addProperty("source", m.source)
            o.addProperty("album", m.album)
            o.addProperty("dateAddedMs", m.dateAddedMs)
            meta.add(key, o)
        }
        root.add("trackMeta", meta)

        data.lastPlayed?.let { lp ->
            val o = JsonObject()
            o.addProperty("contextId", lp.contextId)
            o.addProperty("trackId", lp.trackId)
            o.addProperty("title", lp.title)
            o.addProperty("artist", lp.artist)
            lp.coverUrl?.let { o.addProperty("coverUrl", it) }
            o.addProperty("updatedAt", lp.updatedAt)
            o.addProperty("positionMs", lp.positionMs)
            root.add("lastPlayed", o)
        }
        return gson.toJson(root)
    }

    fun decode(json: String): AppData {
        if (json.isBlank()) return AppData()
        return runCatching {
            val parsed = JsonParser.parseString(json)
            if (!parsed.isJsonObject) return AppData()
            val root = parsed.asJsonObject
            val playlists = root.objArray("playlists").mapNotNull { decodePlaylist(it) }
            val meta = mutableMapOf<String, TrackMeta>()
            root.obj("trackMeta")?.entrySet()?.forEach { (key, value) ->
                if (key.isNotBlank() && value.isJsonObject) {
                    meta[key] = decodeMeta(value.asJsonObject)
                }
            }
            val lastPlayed = root.obj("lastPlayed")?.let { decodeLastPlayed(it) }
                ?.takeIf { it.contextId.isNotBlank() && it.trackId.isNotBlank() }
            AppData(playlists = playlists, trackMeta = meta, lastPlayed = lastPlayed)
        }.getOrDefault(AppData())
    }

    private fun encodeTrack(t: Track): JsonObject = JsonObject().apply {
        addProperty("id", t.id)
        addProperty("title", t.title)
        addProperty("artist", t.artist)
        addProperty("durationMs", t.durationMs)
        addProperty("filename", t.filename)
        t.coverUrl?.let { addProperty("coverUrl", it) }
        t.youtubeId?.let { addProperty("youtubeId", it) }
        addProperty("source", t.source)
        t.remoteTrackId?.let { addProperty("remoteTrackId", it) }
        addProperty("album", t.album)
        addProperty("dateAddedMs", t.dateAddedMs)
    }

    private fun decodePlaylist(el: JsonElement): Playlist? {
        if (!el.isJsonObject) return null
        val o = el.asJsonObject
        val id = o.str("id")?.trim().orEmpty()
        if (id.isEmpty()) return null
        val name = o.str("name")?.trim().orEmpty().ifEmpty { "Playlist" }
        val tracks = o.objArray("tracks").mapNotNull { decodeTrack(it) }
        return Playlist(
            id = id,
            name = name,
            tracks = tracks,
            source = o.str("source")?.takeIf { it.isNotBlank() } ?: "local",
            sourcePlaylistId = o.str("sourcePlaylistId")?.takeIf { it.isNotBlank() },
            coverUrl = o.str("coverUrl")?.takeIf { it.isNotBlank() },
            lastSynced = o.str("lastSynced")?.takeIf { it.isNotBlank() },
            createdAt = (o.long("createdAt") ?: 0L).coerceAtLeast(0L)
        )
    }

    private fun decodeTrack(el: JsonElement): Track? {
        if (!el.isJsonObject) return null
        val o = el.asJsonObject
        val filename = o.str("filename")?.trim().orEmpty()
        val id = o.str("id")?.trim().orEmpty().ifEmpty { filename }
        val file = filename.ifEmpty { id }
        if (id.isEmpty() || file.isEmpty()) return null
        val fallbackTitle = file.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Unbekannter Titel" }
        return Track(
            id = id,
            title = o.str("title")?.trim().orEmpty().ifEmpty { fallbackTitle },
            artist = o.str("artist")?.trim().orEmpty(),
            durationMs = (o.long("durationMs") ?: 0L).coerceAtLeast(0L),
            filename = file,
            coverUrl = o.str("coverUrl")?.takeIf { it.isNotBlank() },
            youtubeId = o.str("youtubeId")?.takeIf { it.isNotBlank() },
            source = o.str("source")?.takeIf { it.isNotBlank() } ?: "local",
            remoteTrackId = o.str("remoteTrackId")?.takeIf { it.isNotBlank() },
            album = o.str("album")?.trim().orEmpty(),
            dateAddedMs = (o.long("dateAddedMs") ?: 0L).coerceAtLeast(0L)
        )
    }

    private fun decodeMeta(o: JsonObject): TrackMeta = TrackMeta(
        title = o.str("title")?.trim().orEmpty(),
        artist = o.str("artist")?.trim().orEmpty(),
        durationMs = (o.long("durationMs") ?: 0L).coerceAtLeast(0L),
        coverUrl = o.str("coverUrl")?.takeIf { it.isNotBlank() },
        youtubeId = o.str("youtubeId")?.takeIf { it.isNotBlank() },
        source = o.str("source")?.takeIf { it.isNotBlank() } ?: "local",
        album = o.str("album")?.trim().orEmpty(),
        dateAddedMs = (o.long("dateAddedMs") ?: 0L).coerceAtLeast(0L)
    )

    private fun decodeLastPlayed(o: JsonObject): LastPlayed = LastPlayed(
        contextId = o.str("contextId").orEmpty(),
        trackId = o.str("trackId").orEmpty(),
        title = o.str("title").orEmpty(),
        artist = o.str("artist").orEmpty(),
        coverUrl = o.str("coverUrl")?.takeIf { it.isNotBlank() },
        updatedAt = (o.long("updatedAt") ?: 0L).coerceAtLeast(0L),
        positionMs = (o.long("positionMs") ?: 0L).coerceAtLeast(0L)
    )

    private fun JsonObject.obj(key: String): JsonObject? {
        val value = get(key) ?: return null
        return if (value.isJsonObject) value.asJsonObject else null
    }

    private fun JsonObject.objArray(key: String): List<JsonElement> {
        val value = get(key) ?: return emptyList()
        if (!value.isJsonArray) return emptyList()
        return value.asJsonArray.toList()
    }

    private fun JsonObject.str(key: String): String? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asString }.getOrNull()
    }

    private fun JsonObject.long(key: String): Long? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asLong }.getOrNull()
    }
}

/** Reine, testbare Datenoperationen auf [AppData]. */
object AppDataOps {

    fun createPlaylist(
        data: AppData,
        id: String,
        name: String,
        source: String = "local",
        sourcePlaylistId: String? = null,
        coverUrl: String? = null,
        tracks: List<Track> = emptyList(),
        createdAt: Long = System.currentTimeMillis()
    ): AppData = data.copy(
        playlists = data.playlists + Playlist(
            id = id,
            name = name.trim().ifEmpty { "Playlist" },
            tracks = tracks,
            source = source,
            sourcePlaylistId = sourcePlaylistId,
            coverUrl = coverUrl,
            lastSynced = null,
            createdAt = createdAt
        )
    )

    fun updatePlaylist(data: AppData, playlistId: String, transform: (Playlist) -> Playlist): AppData =
        data.copy(playlists = data.playlists.map { if (it.id == playlistId) transform(it) else it })

    fun deletePlaylist(data: AppData, playlistId: String): AppData =
        data.copy(playlists = data.playlists.filterNot { it.id == playlistId })

    /** Fuegt Titel hinzu;optional ohne bereits enthaltene Track-IDs erneut anzulegen. */
    fun addTracks(
        data: AppData,
        playlistId: String,
        tracks: List<Track>,
        skipExistingIds: Boolean = false
    ): AppData = updatePlaylist(data, playlistId) { playlist ->
        val existing = if (skipExistingIds) playlist.tracks.map { it.id }.toSet() else emptySet()
        val seen = existing.toMutableSet()
        val additions = tracks.filter { !skipExistingIds || seen.add(it.id) }
        playlist.copy(tracks = playlist.tracks + additions)
    }

    fun removeTrackAt(data: AppData, playlistId: String, index: Int): AppData =
        updatePlaylist(data, playlistId) { playlist ->
            if (index !in playlist.tracks.indices) playlist
            else playlist.copy(tracks = playlist.tracks.filterIndexed { i, _ -> i != index })
        }

    fun moveTrack(data: AppData, playlistId: String, from: Int, to: Int): AppData =
        updatePlaylist(data, playlistId) { playlist ->
            val moved = moveItem(playlist.tracks, from, to)
            if (moved === playlist.tracks) playlist else playlist.copy(tracks = moved)
        }

    /** Fuegt einen Titel an einer Position wieder ein (fuer Rueckgaengig nach Entfernen). */
    fun insertTrackAt(data: AppData, playlistId: String, index: Int, track: Track): AppData =
        updatePlaylist(data, playlistId) { playlist ->
            val list = playlist.tracks.toMutableList()
            list.add(index.coerceIn(0, list.size), track)
            playlist.copy(tracks = list)
        }

    /** Entfernt alle Titel an den gegebenen Indizes. */
    fun removeTracksAt(data: AppData, playlistId: String, indices: Set<Int>): AppData =
        updatePlaylist(data, playlistId) { playlist ->
            playlist.copy(tracks = playlist.tracks.filterIndexed { index, _ -> index !in indices })
        }

    /** Setzt die Titel-Reihenfolge einer Playlist (fuer Mehrfach-Verschieben). */
    fun setPlaylistTracks(data: AppData, playlistId: String, tracks: List<Track>): AppData =
        updatePlaylist(data, playlistId) { playlist -> playlist.copy(tracks = tracks) }

    /** Stellt entfernte Titel an ihren alten Positionen wieder her. */
    fun restoreTracks(
        data: AppData,
        playlistId: String,
        removed: List<Pair<Int, Track>>
    ): AppData = updatePlaylist(data, playlistId) { playlist ->
        val list = playlist.tracks.toMutableList()
        removed.sortedBy { it.first }.forEach { (index, track) ->
            list.add(index.coerceIn(0, list.size), track)
        }
        playlist.copy(tracks = list)
    }

    /**
     * Fuehrt einen JSON-Import mit den lokalen Daten zusammen: vorhandene
     * Playlists mit gleicher ID werden durch die importierte Fassung ersetzt,
     * neue Playlists kommen hinzu; Metadaten werden ergaenzt.
     */
    fun mergeImported(current: AppData, imported: AppData): AppData {
        val importedById = imported.playlists.associateBy { it.id }
        val existingIds = current.playlists.map { it.id }.toSet()
        val playlists = current.playlists.map { importedById[it.id] ?: it } +
            imported.playlists.filter { it.id !in existingIds }
        return current.copy(
            playlists = playlists,
            trackMeta = current.trackMeta + imported.trackMeta
        )
    }

    /**
     * Entfernt einen Song ueberall: aus jeder Playlist, aus dem
     * Metadaten-Cache und aus "zuletzt gehoert" (fuer endgueltiges Loeschen).
     */
    fun removeTrackByFilename(data: AppData, filename: String): AppData = data.copy(
        playlists = data.playlists.map { playlist ->
            playlist.copy(
                tracks = playlist.tracks.filterNot { it.filename == filename || it.id == filename }
            )
        },
        trackMeta = data.trackMeta - filename,
        lastPlayed = data.lastPlayed?.takeUnless { it.trackId == filename }
    )

    fun putMeta(data: AppData, track: Track): AppData = data.copy(
        trackMeta = data.trackMeta + (track.filename to TrackMeta(
            title = track.title,
            artist = track.artist,
            durationMs = track.durationMs,
            coverUrl = track.coverUrl,
            youtubeId = track.youtubeId,
            source = track.source,
            album = track.album,
            dateAddedMs = track.dateAddedMs
        ))
    )

    /** Verschiebt ein Element; [to] ist der Zielindex in der resultierenden Liste. */
    fun <T> moveItem(items: List<T>, from: Int, to: Int): List<T> {
        if (from !in items.indices) return items
        val target = to.coerceIn(0, items.lastIndex)
        if (from == target) return items
        val mutable = items.toMutableList()
        val item = mutable.removeAt(from)
        mutable.add(target, item)
        return mutable
    }
}
