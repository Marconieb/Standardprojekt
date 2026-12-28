package com.example.playlistsync.storage

import android.content.Context
import com.example.playlistsync.model.AppData
import com.example.playlistsync.model.LastPlayed
import com.example.playlistsync.model.Playlist
import com.example.playlistsync.model.Track
import java.io.File
import java.util.UUID

/**
 * Persistenz des App-Datenbestands (Playlists, Metadaten-Cache, zuletzt
 * gespielter Titel) in `filesDir/playlist_sync_v2.json`.
 *
 * Alle Audio-Dateien liegen im Musikordner; die Playlist-Zuordnung und
 * Reihenfolge lebt ausschliesslich hier. Schreibvorgaenge sind atomar
 * (Temp-Datei + Umbenennen) und threadsicher, damit UI-Aktionen und ein
 * laufender Download sich nicht gegenseitig ueberschreiben.
 */
object AppPlaylistStore {

    private const val FILE_NAME = "playlist_sync_v2.json"
    private const val TEMP_NAME = "playlist_sync_v2.json.tmp"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
    private fun tempFile(context: Context) = File(context.filesDir, TEMP_NAME)

    fun newPlaylistId(): String =
        "pl_" + UUID.randomUUID().toString().replace("-", "").take(12)

    @Synchronized
    fun load(context: Context): AppData {
        val f = file(context)
        if (!f.exists()) return AppData()
        return AppStoreCodec.decode(runCatching { f.readText(Charsets.UTF_8) }.getOrDefault(""))
    }

    @Synchronized
    fun save(context: Context, data: AppData) {
        val tmp = tempFile(context)
        val target = file(context)
        val json = AppStoreCodec.encode(data)
        runCatching {
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    /** Atomarer Read-Modify-Write unter einem Monitor. */
    @Synchronized
    fun update(context: Context, transform: (AppData) -> AppData): AppData {
        val current = load(context)
        val next = transform(current)
        if (next != current) save(context, next)
        return next
    }

    fun createPlaylist(
        context: Context,
        name: String,
        source: String = "local",
        sourcePlaylistId: String? = null,
        coverUrl: String? = null,
        tracks: List<Track> = emptyList(),
        id: String = newPlaylistId()
    ): Playlist {
        val createdAt = System.currentTimeMillis()
        val updated = update(context) { data ->
            AppDataOps.createPlaylist(
                data = data,
                id = id,
                name = name,
                source = source,
                sourcePlaylistId = sourcePlaylistId,
                coverUrl = coverUrl,
                tracks = tracks,
                createdAt = createdAt
            )
        }
        return updated.playlists.first { it.id == id }
    }

    fun upsertPlaylist(context: Context, playlist: Playlist): AppData = update(context) { data ->
        if (data.playlists.any { it.id == playlist.id }) {
            data.copy(playlists = data.playlists.map { if (it.id == playlist.id) playlist else it })
        } else {
            data.copy(playlists = data.playlists + playlist)
        }
    }

    fun findPlaylistBySource(context: Context, source: String, sourcePlaylistId: String): Playlist? =
        load(context).playlists.firstOrNull {
            it.source == source && it.sourcePlaylistId == sourcePlaylistId
        }

    fun renamePlaylist(context: Context, playlistId: String, newName: String): AppData =
        update(context) { data ->
            AppDataOps.updatePlaylist(data, playlistId) { it.copy(name = newName.trim()) }
        }

    fun deletePlaylist(context: Context, playlistId: String): AppData =
        update(context) { data -> AppDataOps.deletePlaylist(data, playlistId) }

    fun addTracks(
        context: Context,
        playlistId: String,
        tracks: List<Track>,
        skipExistingIds: Boolean = false
    ): AppData = update(context) { data ->
        AppDataOps.addTracks(data, playlistId, tracks, skipExistingIds)
            .let { withMeta(it, tracks) }
    }

    fun removeTrackAt(context: Context, playlistId: String, index: Int): AppData =
        update(context) { data -> AppDataOps.removeTrackAt(data, playlistId, index) }

    fun moveTrack(context: Context, playlistId: String, from: Int, to: Int): AppData =
        update(context) { data -> AppDataOps.moveTrack(data, playlistId, from, to) }

    fun insertTrackAt(context: Context, playlistId: String, index: Int, track: Track): AppData =
        update(context) { data -> AppDataOps.insertTrackAt(data, playlistId, index, track) }

    fun removeTracksAt(context: Context, playlistId: String, indices: Set<Int>): AppData =
        update(context) { data -> AppDataOps.removeTracksAt(data, playlistId, indices) }

    fun setPlaylistTracks(context: Context, playlistId: String, tracks: List<Track>): AppData =
        update(context) { data -> AppDataOps.setPlaylistTracks(data, playlistId, tracks) }

    fun restoreTracks(
        context: Context,
        playlistId: String,
        removed: List<Pair<Int, Track>>
    ): AppData = update(context) { data -> AppDataOps.restoreTracks(data, playlistId, removed) }

    fun updatePlaylist(context: Context, playlistId: String, transform: (Playlist) -> Playlist): AppData =
        update(context) { data -> AppDataOps.updatePlaylist(data, playlistId, transform) }

    fun removeTracksByRemoteIds(
        context: Context,
        playlistId: String,
        remoteIdsToRemove: Set<String>
    ): AppData = update(context) { data ->
        if (remoteIdsToRemove.isEmpty()) data
        else AppDataOps.updatePlaylist(data, playlistId) { playlist ->
            playlist.copy(tracks = playlist.tracks.filterNot { t ->
                val remote = t.remoteTrackId
                remote != null && remote in remoteIdsToRemove
            })
        }
    }

    fun removeTrackByFilename(context: Context, filename: String): AppData =
        update(context) { data -> AppDataOps.removeTrackByFilename(data, filename) }

    fun putMeta(context: Context, track: Track): AppData =
        update(context) { data -> AppDataOps.putMeta(data, track) }

    fun putMetaForTracks(context: Context, tracks: List<Track>): AppData =
        update(context) { data -> withMeta(data, tracks) }

    fun setLastPlayed(context: Context, lastPlayed: LastPlayed): AppData =
        update(context) { data -> data.copy(lastPlayed = lastPlayed) }

    private fun withMeta(data: AppData, tracks: List<Track>): AppData =
        tracks.fold(data) { acc, track -> AppDataOps.putMeta(acc, track) }
}
