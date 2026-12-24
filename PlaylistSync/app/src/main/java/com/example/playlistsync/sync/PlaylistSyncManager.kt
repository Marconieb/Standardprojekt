package com.example.playlistsync.sync

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.example.playlistsync.download.AudioConverter
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.model.PlaylistIndex
import com.example.playlistsync.model.PlaylistRef
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.RemoteTrack
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.AppPlaylistStore
import com.example.playlistsync.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PlaylistSyncManager {

    /** Ergebnis der (vorab) ausgefuehrten Suche fuer einen Track. */
    private data class TrackSearch(
        val track: RemoteTrack?,
        val best: MatchScorer.Candidate?,
        val error: String? = null
    )

    /**
     * Lädt eine Playlist erstmalig herunter oder gleicht eine bereits
     * heruntergeladene Playlist mit dem aktuellen Spotify-Stand ab:
     * entfernte Songs werden gelöscht, neue nachgeladen. Sendet laufend
     * Status-Events über [emit] (Fortschritt + Log je Song-Phase).
     *
     * Die Suche für den nächsten Song läuft parallel zum Download des
     * aktuellen – das verkuerzt die Laufzeit deutlich (Netzwerk-I/O).
     */
    suspend fun sync(
        context: Context,
        source: PlaylistSource,
        playlistId: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ) {
        emit(SyncEvent.Status("Lade Playlist-Infos..."))
        val ref = source.fetchPlaylistRef(playlistId)
        emit(SyncEvent.Status("${ref.name}: ${ref.trackIds.size} Tracks gefunden."))
        if (ref.limitedToEmbed) {
            emit(SyncEvent.Status("Hinweis: Nur die ersten ${ref.trackIds.size} Tracks erreichbar (erweiterte Liste ausgefallen)."))
        }

        // Alle Songs liegen in EINEM Ordner; Playlist-Zuordnung in der App.
        val folder = StorageManager.getMusicFolder(context)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return
        }

        val stored = AppPlaylistStore.find(context, ref.playlistId)
        val existingIndex = stored?.let {
            PlaylistIndex(it.safeId, it.safeName, it.lastSynced.orEmpty(), it.safeTracks, it.coverUrl, it.safeSource)
        }
        val existingTracks = existingIndex?.tracks ?: mutableListOf()
        val existingIds = existingTracks.map { it.spotifyTrackId }.toSet()
        val remoteIds = ref.trackIds.toSet()

        // Entfernte Songs werden NUR aus der Playlist-Zuordnung genommen,
        // die Audiodatei bleibt im gemeinsamen Musikordner (andere Playlists
        // koennen sie weiterhin nutzen).
        val remainingTracks = if (ref.limitedToEmbed) {
            existingTracks.toMutableList()
        } else {
            existingTracks.filter { it.spotifyTrackId in remoteIds }.toMutableList()
        }
        val removedCount = existingTracks.size - remainingTracks.size
        if (removedCount > 0) {
            emit(SyncEvent.Status("$removedCount Song(s) aus der Playlist-Zuordnung entfernt (Dateien bleiben erhalten)."))
        }

        // 2) Neue Songs suchen, laden, konvertieren, ablegen.
        // distinct(): dieselbe Track-ID kann in einer Playlist mehrfach vorkommen.
        val newIds = ref.trackIds.filter { it !in existingIds }.distinct()
        val cacheDir = prepareCacheDir(context)

        coroutineScope {
            val failed = mutableListOf<String>()
            // Alle Dateinamen im gemeinsamen Ordner, damit zwei Tracks sich nicht ueberschreiben.
            val ownedFilenames = AppPlaylistStore.allDownloadedFiles(context).toMutableSet()
            var prefetched: kotlinx.coroutines.Deferred<TrackSearch>? = null
            for ((processed, trackId) in newIds.withIndex()) {
                val index = processed + 1
                val search = prefetched ?: async(Dispatchers.IO) { searchTrack(ref, trackId) }
                // Naechste Suche schon starten, waehrend dieser Song geladen wird.
                prefetched = newIds.getOrNull(processed + 1)?.let { nextId ->
                    async(Dispatchers.IO) { searchTrack(ref, nextId) }
                }
                val result = search.await()
                val added = finishTrack(
                    context, folder, result, trackId, index, newIds.size,
                    format, ref.name, cacheDir, ownedFilenames, emit
                )
                if (added != null) {
                    remainingTracks.add(added)
                    ownedFilenames.add(added.filename)
                    // Inkrementell sichern: ein App-Abbruch darf bereits geladene
                    // Songs nicht aus dem Index verlieren (sonst erneuter Download).
                    persistIndex(context, folder, ref, remainingTracks)
                } else {
                    failed.add(trackId)
                }
            }

            // Automatische Wiederholung: einzelne Songs scheitern oft nur sporadisch
            // (Netzwerk/YouTube); bisher musste der Nutzer manuell nachdruecken.
            var round = 1
            while (failed.isNotEmpty() && round <= 2) {
                val retryIds = failed.toList()
                failed.clear()
                emit(SyncEvent.Status("${retryIds.size} Song(s) werden wiederholt (Versuch ${round + 1})..."))
                delay(3_000L * round)
                for ((i, trackId) in retryIds.withIndex()) {
                    val search = searchTrack(ref, trackId)
                    val added = finishTrack(
                        context, folder, search, trackId, i + 1, retryIds.size,
                        format, ref.name, cacheDir, ownedFilenames, emit
                    )
                    if (added != null) {
                        remainingTracks.add(added)
                        ownedFilenames.add(added.filename)
                        persistIndex(context, folder, ref, remainingTracks)
                    } else {
                        failed.add(trackId)
                    }
                }
                round++
            }
        }

        cleanupCacheDir(cacheDir)

        emit(SyncEvent.Finished)
    }

    private suspend fun persistIndex(
        context: Context,
        folder: DocumentFile,
        ref: PlaylistRef,
        tracks: List<IndexedTrack>
    ) {
        AppPlaylistStore.upsert(
            context,
            AppPlaylistStore.StoredPlaylist(
                id = ref.playlistId,
                name = ref.name,
                source = ref.source,
                coverUrl = ref.coverUrl,
                lastSynced = nowTimestamp(),
                tracks = tracks.toMutableList()
            )
        )
    }

    /**
     * Laedt genau einen Song erneut (Detail-Screen: einzelne fehlgeschlagene
     * Songs erneut versuchen). Aktualisiert den Playlist-Index direkt.
     * @return true, wenn der Song danach im Index liegt.
     */
    suspend fun syncSingleTrack(
        context: Context,
        source: PlaylistSource,
        playlistId: String,
        trackId: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ): Boolean {
        emit(SyncEvent.Status("Lade Playlist-Infos..."))
        val ref = source.fetchPlaylistRef(playlistId)
        val folder = StorageManager.getMusicFolder(context)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return false
        }
        val stored = AppPlaylistStore.find(context, playlistId)
        val tracks = stored?.safeTracks ?: mutableListOf()
        if (tracks.any { it.spotifyTrackId == trackId }) {
            emit(SyncEvent.Status("Song ist bereits vorhanden."))
            return true
        }

        val cacheDir = prepareCacheDir(context)
        try {
            val search = searchTrack(ref, trackId)
            val added = finishTrack(
                context, folder, search, trackId,
                index = 1, total = 1,
                format = format, album = ref.name, cacheDir = cacheDir,
                ownedFilenames = AppPlaylistStore.allDownloadedFiles(context),
                emit = emit
            ) ?: return false

            tracks.add(added)
            AppPlaylistStore.upsert(
                context,
                AppPlaylistStore.StoredPlaylist(
                    id = stored?.safeId ?: ref.playlistId,
                    name = stored?.safeName ?: ref.name,
                    source = stored?.safeSource ?: ref.source,
                    coverUrl = stored?.coverUrl ?: ref.coverUrl,
                    lastSynced = nowTimestamp(),
                    tracks = tracks
                )
            )
            emit(SyncEvent.Finished)
            return true
        } finally {
            cleanupCacheDir(cacheDir)
        }
    }

    /**
     * Laedt eine direkte Medien-URL (z. B. SoundCloud) ohne YouTube-Matching
     * in die Playlist "SoundCloud".
     */
    suspend fun downloadDirect(
        context: Context,
        url: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ) {
        emit(SyncEvent.Status("Lade Song-Infos..."))
        val info = YtDlpBridge.probeUrl(url)
        val folder = StorageManager.getMusicFolder(context)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return
        }
        val track = RemoteTrack(
            spotifyTrackId = info.id.ifBlank { "sc_" + url.hashCode() },
            title = info.title.ifBlank { "SoundCloud-Song" },
            artist = info.artist,
            durationMs = ((info.duration ?: 0.0) * 1000).toLong()
        )
        val best = MatchScorer.Candidate(info.id, info.title, info.duration?.toInt(), url)
        val existing = AppPlaylistStore.find(context, "soundcloud")
        val cacheDir = prepareCacheDir(context)
        try {
            val added = finishTrack(
                context, folder, TrackSearch(track, best, null), track.spotifyTrackId,
                index = 1, total = 1, format = format, album = "SoundCloud",
                cacheDir = cacheDir,
                ownedFilenames = AppPlaylistStore.allDownloadedFiles(context),
                emit = emit,
                coverOverride = info.thumbnail.ifBlank { null }
            )
            if (added != null) {
                val tracks = existing?.safeTracks ?: mutableListOf()
                if (tracks.none { it.spotifyTrackId == added.spotifyTrackId }) tracks.add(added)
                AppPlaylistStore.upsert(
                    context,
                    AppPlaylistStore.StoredPlaylist(
                        id = "soundcloud", name = "SoundCloud", source = "soundcloud",
                        coverUrl = existing?.coverUrl, lastSynced = nowTimestamp(), tracks = tracks
                    )
                )
                emit(SyncEvent.Finished)
            }
        } finally {
            cleanupCacheDir(cacheDir)
        }
    }

    /** Laedt einen gewaehlten YouTube-Treffer in die Playlist "Einzelne Songs". */
    suspend fun downloadCandidate(
        context: Context,
        candidate: MatchScorer.Candidate,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ) {
        val folder = StorageManager.getMusicFolder(context)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return
        }
        val track = RemoteTrack(
            spotifyTrackId = candidate.videoId,
            title = candidate.title,
            artist = "YouTube",
            durationMs = (candidate.durationSec ?: 0) * 1000L
        )
        val existing = AppPlaylistStore.find(context, "single-songs")
        val cacheDir = prepareCacheDir(context)
        try {
            val added = finishTrack(
                context, folder, TrackSearch(track, candidate, null), track.spotifyTrackId,
                index = 1, total = 1, format = format, album = "Einzelne Songs",
                cacheDir = cacheDir,
                ownedFilenames = AppPlaylistStore.allDownloadedFiles(context),
                emit = emit
            )
            if (added != null) {
                val tracks = existing?.safeTracks ?: mutableListOf()
                if (tracks.none { it.spotifyTrackId == added.spotifyTrackId }) tracks.add(added)
                AppPlaylistStore.upsert(
                    context,
                    AppPlaylistStore.StoredPlaylist(
                        id = "single-songs", name = "Einzelne Songs", source = "youtube",
                        coverUrl = existing?.coverUrl, lastSynced = nowTimestamp(), tracks = tracks
                    )
                )
                emit(SyncEvent.Finished)
            }
        } finally {
            cleanupCacheDir(cacheDir)
        }
    }

    /**
     * Metadaten + YouTube-Suche fuer einen Track. Fehler werden als Text
     * im Ergebnis transportiert statt geworfen - ein Song darf nie den
     * Gesamtprozess abbrechen.
     */
    private suspend fun searchTrack(
        ref: PlaylistRef,
        trackId: String
    ): TrackSearch {
        // Metadaten jenseits der ersten 100 werden hier lazy nachgeladen.
        val track = ref.knownTracks[trackId] ?: SpotifyRepository.fetchTrack(trackId)
            ?: return TrackSearch(null, null, "Metadaten nicht verfuegbar")
        return try {
            val candidates = YtDlpBridge.searchCandidates("${track.artist} ${track.title} audio", limit = 5)
            val best = MatchScorer.pickBest(candidates, track.title, track.artist, track.durationMs)
            TrackSearch(track, best, if (best == null) "kein passender YouTube-Treffer" else null)
        } catch (e: Exception) {
            TrackSearch(track, null, e.message ?: "Unbekannter Fehler bei der Suche")
        }
    }

    /**
     * Laedt den gefundenen Treffer herunter, konvertiert und legt ihn im
     * SAF-Ordner ab. Gibt null bei Fehlern zurueck (Fehler stehen im Log).
     */
    private suspend fun finishTrack(
        context: Context,
        folder: DocumentFile,
        search: TrackSearch,
        trackId: String,
        index: Int,
        total: Int,
        format: AudioFormat,
        album: String,
        cacheDir: File,
        ownedFilenames: Set<String>,
        emit: suspend (SyncEvent) -> Unit,
        coverOverride: String? = null
    ): IndexedTrack? {
        val track = search.track
        val label = if (track != null) "${track.artist} - ${track.title}" else trackId
        if (track == null || search.best == null) {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
            emit(SyncEvent.Status("Fehlgeschlagen: $label (${search.error ?: "kein passender YouTube-Treffer"})"))
            return null
        }

        // DOPPEL-PRUEFUNG: Song bereits in irgendeiner Playlist vorhanden ->
        // nicht erneut herunterladen. Die Track-ID der AKTUELLEN Playlist wird
        // beibehalten, damit andere Playlists nicht dauerhaft "fehlend" bleiben.
        val existingTrack = AppPlaylistStore.load(context).flatMap { it.safeTracks }
            .firstOrNull { it.title.equals(track.title, ignoreCase = true) &&
                (it.artist.equals(track.artist, ignoreCase = true) ||
                    track.artist == "YouTube" || track.artist == "Online-Vorschlag") }
        if (existingTrack != null) {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FERTIG))
            emit(SyncEvent.Status("Bereits vorhanden (uebersprungen): $label"))
            return existingTrack.copy(spotifyTrackId = track.spotifyTrackId)
        }

        var convertedFile: File? = null
        // Echtes Spotify-Album-Cover; Fallback: YouTube-Thumbnail des Treffers.
        val coverUrl = coverOverride ?: (SpotifyRepository.fetchTrackCover(track.spotifyTrackId)
            ?: "https://i.ytimg.com/vi/${search.best.videoId}/hqdefault.jpg")
        val coverFile = File(cacheDir, "cover_${track.spotifyTrackId}.jpg")
        try {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.LADEN))
            val downloaded =
                YtDlpBridge.downloadAudio(search.best.url, cacheDir.absolutePath, "raw_${track.spotifyTrackId}") { _, _ -> }
            // "Original" behaelt den Quell-Container bei (z. B. .webm mit Opus).
            val outputExt = if (format == AudioFormat.ORIGINAL) downloaded.ext.ifBlank { "webm" } else format.extension
            val mimeType = mimeTypeOf(format, outputExt)
            val targetFile = File(cacheDir, "converted_${track.spotifyTrackId}.$outputExt")
            convertedFile = targetFile

            // Cover (YouTube-Thumbnail) fuer die Einbettung in die Audiodatei laden;
            // ohne Netz/Cover laeuft die Konvertierung ohne Bild weiter.
            val coverPath = try {
                SpotifyRepository.downloadToFile(coverUrl, coverFile)
                coverFile.takeIf { it.length() > 0 }?.absolutePath
            } catch (e: Exception) {
                null
            }

            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.KONVERTIEREN))
            // Filename begrenzen (SAF-Limit ~255 Bytes) und bei Kollision die
            // Track-ID anhaengen, damit ein Song einen anderen nicht ueberschreibt.
            var baseName = StorageManager.sanitizeFolderName("${track.artist} - ${track.title}")
            if (baseName.length > 120) {
                baseName = baseName.take(120).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
            }
            var finalFilename = "$baseName.$outputExt"
            if (finalFilename in ownedFilenames) {
                // Bei Kollision im gemeinsamen Ordner Track-ID anhaengen;
                // bei weiterer Kollision zusaetzlichen Zaehler verwenden.
                var suffix = track.spotifyTrackId.take(8)
                var attempt = 1
                while ("$baseName [$suffix].$outputExt" in ownedFilenames) {
                    suffix = "${track.spotifyTrackId.take(8)}_${attempt++}"
                }
                finalFilename = "$baseName [$suffix].$outputExt"
            }
            val ok = AudioConverter.convert(
                downloaded.path, targetFile.absolutePath, format,
                title = track.title, artist = track.artist, album = album, coverPath = coverPath
            )
            if (!ok) {
                emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
                emit(SyncEvent.Status("Fehlgeschlagen: $label (Konvertierung)"))
                return null
            }

            StorageManager.writeLocalFileInto(context, folder, finalFilename, targetFile, mimeType)
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FERTIG))
            return IndexedTrack(
                spotifyTrackId = track.spotifyTrackId,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                filename = finalFilename,
                youtubeId = search.best.videoId,
                coverUrl = coverUrl
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
            emit(SyncEvent.Status("Fehlgeschlagen: $label (${e.message ?: "Unbekannter Fehler"})"))
            return null
        } finally {
            // yt-dlp legt je nach Quellformat raw_<id>.m4a / .webm / ... an.
            cacheDir.listFiles { f -> f.name.startsWith("raw_${track.spotifyTrackId}.") }
                ?.forEach { it.delete() }
            convertedFile?.delete()
            coverFile.delete()
        }
    }

    private fun mimeTypeOf(format: AudioFormat, ext: String): String = when (format) {
        AudioFormat.MP3 -> "audio/mpeg"
        AudioFormat.WAV -> "audio/wav"
        AudioFormat.FLAC -> "audio/flac"
        AudioFormat.ORIGINAL -> when (ext) {
            "m4a", "mp4" -> "audio/mp4"
            "opus", "ogg" -> "audio/ogg"
            else -> "audio/webm"
        }
    }

    /**
     * Eigener Arbeitsordner pro Lauf, damit ein abgebrochener und ein neuer
     * Sync sich nicht gegenseitig die raw-/converted-Dateien loeschen.
     */
    private fun prepareCacheDir(context: Context): File =
        File(context.cacheDir, "download_tmp_${System.nanoTime()}").apply { mkdirs() }

    private fun cleanupCacheDir(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }

    private fun nowTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(Date())
}
