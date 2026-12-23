package com.example.playlistsync.sync

import android.content.Context
import com.example.playlistsync.download.AudioConverter
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.model.PlaylistIndex
import com.example.playlistsync.model.SyncEvent
import com.example.playlistsync.spotify.SpotifyRepository
import com.example.playlistsync.storage.PlaylistIndexStore
import com.example.playlistsync.storage.StorageManager
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PlaylistSyncManager {

    /**
     * Lädt eine Playlist erstmalig herunter oder gleicht eine bereits
     * heruntergeladene Playlist mit dem aktuellen Spotify-Stand ab:
     * entfernte Songs werden gelöscht, neue nachgeladen. Sendet laufend
     * Status-Events über [emit] (Fortschritt + Log je Song-Phase).
     */
    suspend fun sync(
        context: Context,
        playlistId: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ) {
        emit(SyncEvent.Status("Lade Playlist-Infos von Spotify..."))
        val ref = SpotifyRepository.fetchPlaylistRef(playlistId)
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
        // SICHHEITSREGEL: Wenn nur die Embed-Liste (max. 100 Tracks) erreichbar war,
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
        // distinct(): dieselbe Track-ID kann in einer Playlist mehrfach vorkommen
        // (Embed-Fallback liefert Duplikate); sonst wuerde doppelt geladen.
        val newIds = ref.trackIds.filter { it !in existingIds }.distinct()
        val cacheDir = File(context.cacheDir, "download_tmp").apply { mkdirs() }
        val mimeType = mimeTypeOf(format)

        for ((processed, trackId) in newIds.withIndex()) {
            val added = processTrack(
                context, folder, ref, trackId,
                index = processed + 1, total = newIds.size,
                format = format, mimeType = mimeType, cacheDir = cacheDir, emit = emit
            )
            if (added != null) remainingTracks.add(added)
        }

        val newIndex = PlaylistIndex(
            spotifyPlaylistId = ref.playlistId,
            name = ref.name,
            lastSynced = nowTimestamp(),
            tracks = remainingTracks
        )
        PlaylistIndexStore.save(context, folder, newIndex)

        emit(SyncEvent.Finished)
    }

    /**
     * Laedt genau einen Song erneut (Detail-Screen: einzelne fehlgeschlagene
     * Songs erneut versuchen). Aktualisiert den Playlist-Index direkt.
     * @return true, wenn der Song danach im Index liegt.
     */
    suspend fun syncSingleTrack(
        context: Context,
        playlistId: String,
        trackId: String,
        format: AudioFormat,
        emit: suspend (SyncEvent) -> Unit
    ): Boolean {
        emit(SyncEvent.Status("Lade Playlist-Infos von Spotify..."))
        val ref = SpotifyRepository.fetchPlaylistRef(playlistId)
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

        val cacheDir = File(context.cacheDir, "download_tmp").apply { mkdirs() }
        val added = processTrack(
            context, folder, ref, trackId,
            index = 1, total = 1,
            format = format, mimeType = mimeTypeOf(format), cacheDir = cacheDir, emit = emit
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
     * Sucht/laedt/konvertiert einen einzelnen Song und legt ihn im SAF-Ordner ab.
     * Fehler werden isoliert behandelt (Log-Event) und als null zurueckgegeben -
     * der Gesamtprozess laeuft weiter.
     */
    private suspend fun processTrack(
        context: Context,
        folder: DocumentFile,
        ref: SpotifyRepository.PlaylistRef,
        trackId: String,
        index: Int,
        total: Int,
        format: AudioFormat,
        mimeType: String,
        cacheDir: File,
        emit: suspend (SyncEvent) -> Unit
    ): IndexedTrack? {
        // Metadaten fuer Tracks jenseits der ersten 100 werden hier lazy nachgeladen.
        val track = ref.knownTracks[trackId] ?: SpotifyRepository.fetchTrack(trackId)
        val label = if (track != null) "${track.artist} - ${track.title}" else trackId
        if (track == null) {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
            emit(SyncEvent.Status("Fehlgeschlagen: $label (Metadaten nicht verfuegbar)"))
            return null
        }

        val convertedFile = File(cacheDir, "converted_${track.spotifyTrackId}.${format.extension}")
        var downloadedPath: String? = null
        try {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.SUCHEN))
            val query = "${track.artist} ${track.title} audio"
            val candidates = YtDlpBridge.searchCandidates(query, limit = 5)
            val best = MatchScorer.pickBest(candidates, track.title, track.artist, track.durationMs)
            if (best == null) {
                emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
                emit(SyncEvent.Status("Fehlgeschlagen: $label (kein passender YouTube-Treffer)"))
                return null
            }

            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.LADEN))
            val downloaded = YtDlpBridge.downloadAudio(best.url, cacheDir.absolutePath, "raw_${track.spotifyTrackId}") { _, _ -> }
            downloadedPath = downloaded.path

            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.KONVERTIEREN))
            // Filename begrenzen (SAF-Limit ~255 Bytes) und bei Kollision die
            // Track-ID anhaengen, damit ein Song einen anderen nicht ueberschreibt.
            var baseName = StorageManager.sanitizeFolderName("${track.artist} - ${track.title}")
            if (baseName.length > 120) {
                baseName = baseName.take(120).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
            }
            var finalFilename = "$baseName.${format.extension}"
            if (folder.findFile(finalFilename) != null) {
                finalFilename = "$baseName [${track.spotifyTrackId.take(8)}].${format.extension}"
            }
            val ok = AudioConverter.convert(downloaded.path, convertedFile.absolutePath, format)
            if (!ok) {
                emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
                emit(SyncEvent.Status("Fehlgeschlagen: $label (Konvertierung)"))
                return null
            }

            StorageManager.writeLocalFileInto(context, folder, finalFilename, convertedFile, mimeType)
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FERTIG))
            return IndexedTrack(
                spotifyTrackId = track.spotifyTrackId,
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                filename = finalFilename,
                youtubeId = best.videoId
            )
        } catch (e: Exception) {
            emit(SyncEvent.SongStatus(index, total, label, SyncEvent.Phase.FEHLGESCHLAGEN))
            emit(SyncEvent.Status("Fehlgeschlagen: $label (${e.message ?: "Unbekannter Fehler"})"))
            return null
        } finally {
            // yt-dlp legt je nach Quellformat raw_<id>.m4a / .webm / ... an.
            downloadedPath?.let { File(it).delete() }
            cacheDir.listFiles { f -> f.name.startsWith("raw_${track.spotifyTrackId}.") }
                ?.forEach { it.delete() }
            convertedFile.delete()
        }
    }

    private fun mimeTypeOf(format: AudioFormat): String = when (format) {
        AudioFormat.MP3 -> "audio/mpeg"
        AudioFormat.WAV -> "audio/wav"
        AudioFormat.FLAC -> "audio/flac"
    }

    private fun nowTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
}
