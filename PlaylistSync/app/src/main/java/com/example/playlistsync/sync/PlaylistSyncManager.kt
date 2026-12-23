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
import com.example.playlistsync.storage.PlaylistIndexStore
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

        val folder = StorageManager.getOrCreatePlaylistFolder(context, ref.name)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return
        }

        val existingIndex = PlaylistIndexStore.load(context, folder)
        val existingTracks = existingIndex?.tracks ?: mutableListOf()
        val existingIds = existingTracks.map { it.spotifyTrackId }.toSet()
        val remoteIds = ref.trackIds.toSet()

        // 1) Aus der Playlist entfernte Songs endgueltig loeschen.
        // SICHERHEITSREGEL: Wenn nur die Embed-Liste (max. 100 Tracks) erreichbar war,
        // wissen wir nichts ueber Songs jenseits der ersten 100 - niemals loeschen,
        // sonst zerstoert ein temporaerer Spotify-Ausfall die gesamte lokale Playlist.
        val removed = if (ref.limitedToEmbed) {
            emit(SyncEvent.Status("Hinweis: Loeschen uebersprungen, da nur die ersten ${ref.trackIds.size} Tracks von Spotify lesbar waren."))
            emptyList()
        } else {
            existingTracks.filter { it.spotifyTrackId !in remoteIds }
        }
        for (track in removed) {
            StorageManager.deleteFileIfExists(folder, track.filename)
        }
        val remainingTracks = if (ref.limitedToEmbed) {
            existingTracks.toMutableList()
        } else {
            existingTracks.filter { it.spotifyTrackId in remoteIds }.toMutableList()
        }
        if (removed.isNotEmpty()) {
            emit(SyncEvent.Status("${removed.size} entfernte(n) Song(s) geloescht."))
        }

        // 2) Neue Songs suchen, laden, konvertieren, ablegen.
        // distinct(): dieselbe Track-ID kann in einer Playlist mehrfach vorkommen.
        val newIds = ref.trackIds.filter { it !in existingIds }.distinct()
        val cacheDir = prepareCacheDir(context)

        coroutineScope {
            val failed = mutableListOf<String>()
            // Dateinamen, die bereits einem Index-Eintrag gehoeren.
            val ownedFilenames = remainingTracks.map { it.filename }.toMutableSet()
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

        // Auch bei Abbruch/Fehler sichern: bereits geladene Songs stehen sonst
        // nicht im Index und der naechste Lauf laedt sie erneut (Duplikate).
        persistIndex(context, folder, ref, remainingTracks)

        emit(SyncEvent.Finished)
    }

    private suspend fun persistIndex(
        context: Context,
        folder: DocumentFile,
        ref: PlaylistRef,
        tracks: List<IndexedTrack>
    ) {
        PlaylistIndexStore.save(
            context, folder,
            PlaylistIndex(
                spotifyPlaylistId = ref.playlistId,
                name = ref.name,
                lastSynced = nowTimestamp(),
                tracks = tracks.toMutableList(),
                coverUrl = ref.coverUrl,
                source = ref.source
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
        val folder = StorageManager.getOrCreatePlaylistFolder(context, ref.name)
        if (folder == null) {
            emit(SyncEvent.Status("Kein Speicherort gewaehlt."))
            return false
        }
        val index = PlaylistIndexStore.load(context, folder)
        val tracks = index?.tracks ?: mutableListOf()
        if (tracks.any { it.spotifyTrackId == trackId }) {
            emit(SyncEvent.Status("Song ist bereits vorhanden."))
            return true
        }

        val cacheDir = prepareCacheDir(context)
        val search = searchTrack(ref, trackId)
        val added = finishTrack(
            context, folder, search, trackId,
            index = 1, total = 1,
            format = format, album = ref.name, cacheDir = cacheDir,
            ownedFilenames = tracks.map { it.filename }.toSet(),
            emit = emit
        )
        if (added == null) return false

        tracks.add(added)
        PlaylistIndexStore.save(
            context, folder,
            PlaylistIndex(
                spotifyPlaylistId = index?.spotifyPlaylistId ?: ref.playlistId,
                name = index?.name ?: ref.name,
                lastSynced = nowTimestamp(),
                tracks = tracks
            )
        )
        emit(SyncEvent.Finished)
        return true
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
        val folder = StorageManager.getOrCreatePlaylistFolder(context, "SoundCloud")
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
        val existing = PlaylistIndexStore.load(context, folder)
        val added = finishTrack(
            context, folder, TrackSearch(track, best, null), track.spotifyTrackId,
            index = 1, total = 1, format = format, album = "SoundCloud",
            cacheDir = prepareCacheDir(context),
            ownedFilenames = existing?.tracks?.map { it.filename }?.toSet() ?: emptySet(),
            emit = emit,
            coverOverride = info.thumbnail.ifBlank { null }
        )
        if (added != null) {
            val tracks = existing?.tracks ?: mutableListOf()
            tracks.add(added)
            PlaylistIndexStore.save(
                context, folder,
                PlaylistIndex(
                    "soundcloud", "SoundCloud", nowTimestamp(), tracks,
                    coverUrl = existing?.coverUrl, source = "soundcloud"
                )
            )
            emit(SyncEvent.Finished)
        }
    }

    /** Laedt einen gewaehlten YouTube-Treffer in die Playlist "Einzelne Songs". */
    suspend fun downloadCandidate(
        context: Context,
        candidate: MatchScorer.Candidate,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ) {
        val folder = StorageManager.getOrCreatePlaylistFolder(context, "Einzelne Songs")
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
        val existing = PlaylistIndexStore.load(context, folder)
        val added = finishTrack(
            context, folder, TrackSearch(track, candidate, null), track.spotifyTrackId,
            index = 1, total = 1, format = format, album = "Einzelne Songs",
            cacheDir = prepareCacheDir(context),
            ownedFilenames = existing?.tracks?.map { it.filename }?.toSet() ?: emptySet(),
            emit = emit
        )
        if (added != null) {
            val tracks = existing?.tracks ?: mutableListOf()
            tracks.add(added)
            PlaylistIndexStore.save(
                context, folder,
                PlaylistIndex(
                    "single-songs", "Einzelne Songs", nowTimestamp(), tracks,
                    coverUrl = existing?.coverUrl, source = "youtube"
                )
            )
            emit(SyncEvent.Finished)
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
            convertedFile = File(cacheDir, "converted_${track.spotifyTrackId}.$outputExt")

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
                // Nur bei echter Kollision mit einem anderen Index-Eintrag umbenennen.
                // Verwaiste Dateien (abgebrochener Lauf) werden einfach ueberschrieben.
                finalFilename = "$baseName [${track.spotifyTrackId.take(8)}].$outputExt"
            }
            val ok = AudioConverter.convert(
                downloaded.path, convertedFile!!.absolutePath, format,
                title = track.title, artist = track.artist, album = album, coverPath = coverPath
            )
            if (!ok) {
                emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
                emit(SyncEvent.Status("Fehlgeschlagen: $label (Konvertierung)"))
                return null
            }

            StorageManager.writeLocalFileInto(context, folder, finalFilename, convertedFile!!, mimeType)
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
     * Leerer Arbeitsordner fuer einen neuen Lauf. Raeumt Reste eines
     * abgebrochenen Syncs weg (Prozess-Tod laesst raw- und converted-Dateien liegen).
     */
    private fun prepareCacheDir(context: Context): File =
        File(context.cacheDir, "download_tmp").apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }

    private fun nowTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
}
