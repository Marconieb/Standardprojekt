package com.example.playlistsync.sync

import android.content.Context
import com.example.playlistsync.download.AudioConverter
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.PlaylistRef
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.RemoteTrack
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.model.Track
import com.example.playlistsync.model.TrackMetadata
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.LocalLibrary
import com.example.playlistsync.storage.StorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Laedt einzelne Songs oder komplette Playlists (Spotify/Deezer-Link) herunter.
 * Die Audiodateien landen im aktiven Musikordner; die Playlist-Zuordnung wird
 * in [AppPlaylistStore] gespeichert. Es gibt keine Online-Wiedergabe und keinen
 * automatischen Abgleich beim App-Start.
 */
object PlaylistSyncManager {

    private data class TrackSearch(
        val track: RemoteTrack?,
        val best: MatchScorer.Candidate?,
        val error: String? = null
    )

    /** Laedt einen einzelnen Suchtreffer herunter und gibt den gespeicherten Titel zurueck. */
    suspend fun downloadCandidate(
        context: Context,
        candidate: MatchScorer.Candidate,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ): Track {
        val parsed = TrackMetadata.parse(candidate.title, candidate.channel)
        val title = parsed.title.ifBlank { candidate.title.trim() }.ifBlank { "Unbekannter Titel" }
        val artist = parsed.artist.trim().ifBlank { "Unbekannter Interpret" }
        val durationMs = (candidate.durationSec ?: 0).toLong() * 1000L
        val remote = RemoteTrack(candidate.videoId, title, artist, durationMs)
        val best = candidate.copy(
            url = candidate.url.ifBlank { "https://www.youtube.com/watch?v=${candidate.videoId}" }
        )
        val owned = existingFilenames(context)
        emit(SyncEvent.Status("Lade $title..."))
        val track = finishTrack(
            context = context,
            track = remote,
            best = best,
            format = format,
            album = "Einzelne Songs",
            sourceName = "local",
            ownedFilenames = owned,
            index = 1,
            total = 1,
            emit = emit,
            throwOnError = true
        ) ?: error("Download fehlgeschlagen: $title")
        AppPlaylistStore.putMeta(context, track)
        emit(SyncEvent.Finished)
        return track
    }

    /**
     * Importiert eine oeffentliche Playlist als editierbare lokale Playlist und
     * laedt alle noch fehlenden Titel automatisch herunter.
     *
     * @return ID der lokalen Playlist.
     */
    suspend fun importPlaylist(
        context: Context,
        source: PlaylistSource,
        playlistId: String,
        sourceName: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ): String {
        emit(SyncEvent.Status("Lade Playlist-Infos..."))
        val ref = source.fetchPlaylistRef(playlistId)
        val existing = AppPlaylistStore.findPlaylistBySource(context, sourceName, playlistId)
        val localId = existing?.id ?: AppPlaylistStore.newPlaylistId()
        if (existing == null) {
            AppPlaylistStore.createPlaylist(
                context = context,
                name = ref.name,
                source = sourceName,
                sourcePlaylistId = playlistId,
                coverUrl = ref.coverUrl,
                id = localId
            )
        }
        val knownRemoteIds = existing?.tracks?.mapNotNull { it.remoteTrackId }?.toSet().orEmpty()
        val wantedIds = ref.trackIds.distinct().filterNot { it in knownRemoteIds }
        emit(
            SyncEvent.Status(
                "${ref.name}: ${ref.trackIds.size} Titel gefunden, ${wantedIds.size} neu."
            )
        )
        if (ref.limitedToEmbed) {
            emit(
                SyncEvent.Status(
                    "Hinweis: Nur die ersten ${ref.trackIds.size} Titel waren erreichbar."
                )
            )
        }

        val owned = existingFilenames(context)
        if (wantedIds.isNotEmpty()) {
            val failed = mutableListOf<String>()
            coroutineScope {
                var prefetched: kotlinx.coroutines.Deferred<TrackSearch>? = null
                for ((processed, remoteId) in wantedIds.withIndex()) {
                    val index = processed + 1
                    val search = prefetched
                        ?: async(Dispatchers.IO) { searchTrack(ref, remoteId, sourceName) }
                    prefetched = wantedIds.getOrNull(processed + 1)?.let { nextId ->
                        async(Dispatchers.IO) { searchTrack(ref, nextId, sourceName) }
                    }
                    val result = search.await()
                    val label = result.track?.let { "${it.artist} - ${it.title}" } ?: remoteId
                    if (result.track == null || result.best == null) {
                        emit(SyncEvent.SongStatus(index, wantedIds.size, label, SyncEvent.SongStatus.Phase.FEHLGESCHLAGEN))
                        emit(
                            SyncEvent.Status(
                                "Fehlgeschlagen: $label (${result.error ?: "kein passender Treffer"})"
                            )
                        )
                        failed.add(remoteId)
                        continue
                    }
                    val added = finishTrack(
                        context = context,
                        track = result.track,
                        best = result.best,
                        format = format,
                        album = ref.name,
                        sourceName = sourceName,
                        ownedFilenames = owned,
                        index = index,
                        total = wantedIds.size,
                        emit = emit
                    )
                    if (added != null) {
                        AppPlaylistStore.addTracks(context, localId, listOf(added))
                        owned.add(added.filename.lowercase(Locale.ROOT))
                    } else {
                        failed.add(remoteId)
                    }
                }
                // Einmalige automatische Wiederholung fuer sporadische Netzwerkfehler.
                if (failed.isNotEmpty()) {
                    val retryIds = failed.toList()
                    failed.clear()
                    emit(SyncEvent.Status("${retryIds.size} Titel werden wiederholt..."))
                    delay(2_000)
                    for ((offset, remoteId) in retryIds.withIndex()) {
                        val result = searchTrack(ref, remoteId, sourceName)
                        val label = result.track?.let { "${it.artist} - ${it.title}" } ?: remoteId
                        if (result.track == null || result.best == null) {
                            emit(
                                SyncEvent.SongStatus(
                                    offset + 1, retryIds.size, label, SyncEvent.SongStatus.Phase.FEHLGESCHLAGEN
                                )
                            )
                            emit(
                                SyncEvent.Status(
                                    "Fehlgeschlagen: $label (${result.error ?: "kein passender Treffer"})"
                                )
                            )
                            failed.add(remoteId)
                            continue
                        }
                        val added = finishTrack(
                            context = context,
                            track = result.track,
                            best = result.best,
                            format = format,
                            album = ref.name,
                            sourceName = sourceName,
                            ownedFilenames = owned,
                            index = offset + 1,
                            total = retryIds.size,
                            emit = emit
                        )
                        if (added != null) {
                            AppPlaylistStore.addTracks(context, localId, listOf(added))
                            owned.add(added.filename.lowercase(Locale.ROOT))
                        } else {
                            failed.add(remoteId)
                        }
                    }
                }
            }
        }

        AppPlaylistStore.updatePlaylist(context, localId) { playlist ->
            playlist.copy(
                lastSynced = nowTimestamp(),
                coverUrl = playlist.coverUrl ?: ref.coverUrl
            )
        }
        emit(SyncEvent.Finished)
        return localId
    }

    private suspend fun searchTrack(
        ref: PlaylistRef,
        trackId: String,
        sourceName: String
    ): TrackSearch {
        val known = ref.knownTracks[trackId]
            ?: if (sourceName == "spotify") {
                runCatching { SpotifyRepository.fetchTrack(trackId) }.getOrNull()
            } else {
                null
            }
        if (known == null) {
            return TrackSearch(null, null, "Metadaten nicht verfuegbar")
        }
        return try {
            val query = listOf(known.artist.trim(), known.title.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" ")
            val candidates = YtDlpBridge.searchCandidates("$query audio", limit = 5)
            val best = MatchScorer.pickBest(candidates, known.title, known.artist, known.durationMs)
            TrackSearch(known, best, if (best == null) "kein passender YouTube-Treffer" else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TrackSearch(known, null, e.message ?: "Unbekannter Fehler bei der Suche")
        }
    }

    /**
     * Laedt einen Titel herunter, konvertiert ihn ins Zielformat und legt ihn im
     * aktiven Musikordner ab. Gibt bei Fehlern null zurueck (bzw. wirft, wenn
     * [throwOnError] gesetzt ist).
     */
    private suspend fun finishTrack(
        context: Context,
        track: RemoteTrack,
        best: MatchScorer.Candidate,
        format: AudioFormat,
        album: String,
        sourceName: String,
        ownedFilenames: MutableSet<String>,
        index: Int,
        total: Int,
        emit: suspend (SyncEvent) -> Unit,
        throwOnError: Boolean = false
    ): Track? {
        val label = listOf(track.artist.trim(), track.title.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" - ")
            .ifBlank { track.spotifyTrackId }
        val workDir = File(context.cacheDir, "download_tmp_${System.nanoTime()}_$index")
        try {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.LADEN))
            workDir.mkdirs()
            val rawBase = "raw_${index}_${System.nanoTime()}"
            val downloaded = YtDlpBridge.downloadAudio(best.url, workDir.absolutePath, rawBase) { _, _ -> }
            val rawFile = File(downloaded.path)
            if (!rawFile.exists() || rawFile.length() <= 0L) {
                error("Heruntergeladene Datei fehlt")
            }
            val outputExt = if (format == AudioFormat.ORIGINAL) {
                downloaded.ext.ifBlank { "webm" }.lowercase(Locale.ROOT)
            } else {
                format.extension
            }
            val convertedFile = File(workDir, "converted_$index.$outputExt")
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.KONVERTIEREN))
            val converted = AudioConverter.convert(
                inputPath = rawFile.absolutePath,
                outputPath = convertedFile.absolutePath,
                format = format,
                title = track.title,
                artist = track.artist,
                album = album,
                coverPath = null
            )
            if (!converted || !convertedFile.exists() || convertedFile.length() <= 0L) {
                error("Konvertierung fehlgeschlagen")
            }
            val baseName = listOf(track.artist.trim(), track.title.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" - ")
                .ifBlank { "Song" }
            val suffixSource = track.spotifyTrackId.ifBlank { best.videoId }
            val filename = LocalLibrary.uniqueFilename(baseName, outputExt, suffixSource, ownedFilenames)
            val mimeType = LocalLibrary.mimeType(format, outputExt)
            val written = StorageManager.writeAudioFile(context, filename, convertedFile, mimeType)
                .getOrThrow()
            ownedFilenames.add(written.lowercase(Locale.ROOT))
            val result = Track(
                id = written,
                title = track.title.ifBlank { "Unbekannter Titel" },
                artist = track.artist.ifBlank { "Unbekannter Interpret" },
                durationMs = track.durationMs.coerceAtLeast(0L),
                filename = written,
                coverUrl = "https://i.ytimg.com/vi/${best.videoId}/hqdefault.jpg",
                youtubeId = best.videoId,
                source = sourceName,
                remoteTrackId = track.spotifyTrackId.takeIf { sourceName != "local" && it.isNotBlank() }
            )
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.FERTIG))
            return result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message ?: "Unbekannter Fehler"
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.FEHLGESCHLAGEN))
            emit(SyncEvent.Status("Fehlgeschlagen: $label ($message)"))
            if (throwOnError) throw IllegalStateException(message, e)
            return null
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Namen bereits vorhandener Dateien (Store + Musikordner), um Ueberschreiben zu vermeiden. */
    private suspend fun existingFilenames(context: Context): MutableSet<String> {
        val fromStore = AppPlaylistStore.load(context).playlists
            .flatMap { it.tracks }
            .map { it.filename.lowercase(Locale.ROOT) }
        val fromDisk = runCatching {
            StorageManager.scanAudioFiles(context).files.map { it.filename.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
        return (fromStore + fromDisk).toMutableSet()
    }

    private fun nowTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
}
