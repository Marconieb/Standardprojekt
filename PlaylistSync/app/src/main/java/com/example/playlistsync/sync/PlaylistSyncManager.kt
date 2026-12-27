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
import com.example.playlistsync.storage.CoverStorage
import com.example.playlistsync.storage.LocalLibrary
import com.example.playlistsync.storage.StorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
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

    /** Parallele Titel-Downloads: Suchanfragen, yt-dlp und FFmpeg ueberlappen. */
    private const val PARALLEL_TRACKS = 4

    /** Eindeutige Kennung pro Download-Arbeitsordner (auch bei parallelen Jobs). */
    private val workCounter = java.util.concurrent.atomic.AtomicLong(0L)

    private data class TrackSearch(
        val track: RemoteTrack?,
        val best: MatchScorer.Candidate?,
        val error: String? = null
    )

    private data class TrackOutcome(
        val remoteId: String,
        val track: Track?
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
            val emitLock = Mutex()

            suspend fun emitSerialized(event: SyncEvent) {
                emitLock.withLock { emit(event) }
            }

            // Verarbeitet eine Titelliste parallel (max. PARALLEL_TRACKS), legt
            // die Ergebnisse aber in der urspruenglichen Playlist-Reihenfolge an.
            suspend fun runBatch(remoteIds: List<String>): List<String> {
                if (remoteIds.isEmpty()) return emptyList()
                return coroutineScope {
                    val total = remoteIds.size
                    val gate = Semaphore(PARALLEL_TRACKS)
                    val jobs = remoteIds.mapIndexed { offset, remoteId ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val index = offset + 1
                                val result = searchTrack(ref, remoteId, sourceName)
                                val label = result.track?.let { "${it.artist} - ${it.title}" } ?: remoteId
                                if (result.track == null || result.best == null) {
                                    emitSerialized(
                                        SyncEvent.SongStatus(
                                            index, total, label,
                                            SyncEvent.SongStatus.Phase.FEHLGESCHLAGEN
                                        )
                                    )
                                    emitSerialized(
                                        SyncEvent.Status(
                                            "Fehlgeschlagen: $label (${result.error ?: "kein passender Treffer"})"
                                        )
                                    )
                                    TrackOutcome(remoteId, null)
                                } else {
                                    val added = finishTrack(
                                        context = context,
                                        track = result.track,
                                        best = result.best,
                                        format = format,
                                        album = ref.name,
                                        sourceName = sourceName,
                                        ownedFilenames = owned,
                                        index = index,
                                        total = total,
                                        emit = { event -> emitSerialized(event) }
                                    )
                                    TrackOutcome(remoteId, added)
                                }
                            }
                        }
                    }
                    val failedIds = mutableListOf<String>()
                    for (job in jobs) {
                        val outcome = job.await()
                        val added = outcome.track
                        if (added != null) {
                            AppPlaylistStore.addTracks(context, localId, listOf(added))
                        } else {
                            failedIds.add(outcome.remoteId)
                        }
                    }
                    failedIds
                }
            }

            val failed = runBatch(wantedIds)
            // Einmalige automatische Wiederholung fuer sporadische Netzwerkfehler.
            if (failed.isNotEmpty()) {
                emitSerialized(SyncEvent.Status("${failed.size} Titel werden wiederholt..."))
                delay(2_000)
                runBatch(failed)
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
        val jobId = workCounter.incrementAndGet()
        val workDir = File(context.cacheDir, "download_tmp_${jobId}_$index")
        try {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.LADEN))
            workDir.mkdirs()
            val rawBase = "raw_${index}_$jobId"
            val downloaded = YtDlpBridge.downloadAudio(best.url, workDir.absolutePath, rawBase) { _, _ -> }
            val rawFile = File(downloaded.path)
            if (!rawFile.exists() || rawFile.length() <= 0L) {
                error("Heruntergeladene Datei fehlt")
            }
            val outputExt = format.extension
            val convertedFile = File(workDir, "converted_$index.$outputExt")
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.SongStatus.Phase.KONVERTIEREN))
            // Cover (YouTube-Thumbnail) herunterladen und in die Audiodatei
            // einbetten, damit es offline aus dem Musikordner gelesen wird.
            val coverFile = downloadThumbnail(best.videoId, workDir)
            val converted = AudioConverter.convert(
                inputPath = rawFile.absolutePath,
                outputPath = convertedFile.absolutePath,
                format = format,
                title = track.title,
                artist = track.artist,
                album = album,
                coverPath = coverFile?.absolutePath
            )
            if (!converted || !convertedFile.exists() || convertedFile.length() <= 0L) {
                error("Konvertierung fehlgeschlagen")
            }
            val baseName = listOf(track.artist.trim(), track.title.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" - ")
                .ifBlank { "Song" }
            val suffixSource = track.spotifyTrackId.ifBlank { best.videoId }
            // Dateinamen unter Sperre waehlen und sofort reservieren, damit
            // parallele Downloads mit gleichem Titel nicht kollidieren.
            val filename = synchronized(ownedFilenames) {
                val chosen = LocalLibrary.uniqueFilename(baseName, outputExt, suffixSource, ownedFilenames)
                ownedFilenames.add(chosen.lowercase(Locale.ROOT))
                chosen
            }
            val mimeType = LocalLibrary.mimeType(format, outputExt)
            val written = StorageManager.writeAudioFile(context, filename, convertedFile, mimeType)
                .getOrThrow()
            // Cover zusaetzlich dauerhaft in den App-Dateien ablegen: so ist es
            // auch fuer Formate ohne eingebettetes Bild (WAV) und vor dem
            // naechsten Scan lokal verfuegbar.
            val remoteCoverUrl = "https://i.ytimg.com/vi/${best.videoId}/hqdefault.jpg"
            val localCoverUrl = coverFile?.let {
                CoverStorage.persistCover(context, it, "track_$written")
            }
            val result = Track(
                id = written,
                title = track.title.ifBlank { "Unbekannter Titel" },
                artist = track.artist.ifBlank { "Unbekannter Interpret" },
                durationMs = track.durationMs.coerceAtLeast(0L),
                filename = written,
                coverUrl = localCoverUrl ?: remoteCoverUrl,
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

    /** Laedt das YouTube-Vorschaubild als Cover in den Arbeitsordner. */
    private fun downloadThumbnail(videoId: String, workDir: File): File? {
        if (videoId.isBlank()) return null
        return runCatching {
            val target = File(workDir, "cover.jpg")
            val conn = URL("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            try {
                conn.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                conn.disconnect()
            }
            target.takeIf { it.exists() && it.length() > 0L }
        }.getOrNull()
    }

    /** Namen bereits vorhandener Dateien (Store + Musikordner), um Ueberschreiben zu vermeiden. */
    private suspend fun existingFilenames(context: Context): MutableSet<String> {
        val fromStore = AppPlaylistStore.load(context).playlists
            .flatMap { it.tracks }
            .map { it.filename.lowercase(Locale.ROOT) }
        // Nur Dateinamen auflisten (ohne Cover-Dekodierung) - dieser Check
        // laeuft vor jedem Download und darf nicht durch Cover-Suche bremsen.
        val fromDisk = runCatching {
            StorageManager.listAudioFilenames(context).map { it.lowercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
        return (fromStore + fromDisk).toMutableSet()
    }

    private fun nowTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
}
