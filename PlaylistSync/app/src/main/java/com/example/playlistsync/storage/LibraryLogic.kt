package com.example.playlistsync.storage

import com.example.playlistsync.model.LibraryTrack
import com.example.playlistsync.model.Playlist
import java.util.Locale

/** Sortierung der lokalen Bibliothek ("Alle Songs"). */
enum class LibrarySort(val label: String) {
    TITLE("Titel"),
    ARTIST("Interpret"),
    ALBUM("Album"),
    DURATION("Dauer"),
    FORMAT("Format"),
    ADDED("Hinzugefügt")
}

/**
 * Reine Bibliotheks-Logik ohne Android-Laufzeit: Duplikatpruefung ueber
 * Titel-/Interpret-Tags, Suche, Filter, Sortierung und verwaiste Dateien.
 */
object LibraryLogic {

    fun normalize(value: String?): String =
        value.orEmpty().trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** Schluessel fuer die Duplikatpruefung (Titel + Interpret); null wenn unvollstaendig. */
    fun duplicateKey(title: String?, artist: String?): String? {
        val t = normalize(title)
        val a = normalize(artist)
        if (t.isEmpty() || a.isEmpty()) return null
        return "$t\u0000$a"
    }

    /** Sucht in gescannten Dateien (inkl. Tags vom PC kopierter Dateien) ein Duplikat. */
    fun findDuplicate(scanned: List<ScannedAudio>, title: String, artist: String): ScannedAudio? {
        val wanted = duplicateKey(title, artist) ?: return null
        return scanned.firstOrNull { file ->
            val parsed = LocalLibrary.parseFilename(file.filename)
            val fileTitle = file.title?.takeIf { it.isNotBlank() } ?: parsed.first
            val fileArtist = file.artist?.takeIf { it.isNotBlank() } ?: parsed.second
            duplicateKey(fileTitle, fileArtist) == wanted
        }
    }

    fun filterAndSort(
        tracks: List<LibraryTrack>,
        query: String,
        sort: LibrarySort,
        formatFilter: String? = null
    ): List<LibraryTrack> {
        val q = normalize(query)
        val filtered = tracks.filter { track ->
            matchesFormat(track, formatFilter) && (
                q.isEmpty() ||
                    normalize(track.title).contains(q) ||
                    normalize(track.artist).contains(q) ||
                    normalize(track.album).contains(q) ||
                    normalize(track.filename).contains(q)
                )
        }
        val comparator: Comparator<LibraryTrack> = when (sort) {
            LibrarySort.TITLE -> compareBy { normalize(it.title) }
            LibrarySort.ARTIST -> compareBy({ normalize(it.artist) }, { normalize(it.title) })
            LibrarySort.ALBUM -> compareBy({ normalize(it.album) }, { normalize(it.artist) }, { normalize(it.title) })
            LibrarySort.DURATION -> compareBy { it.durationMs }
            LibrarySort.FORMAT -> compareBy({ it.format }, { normalize(it.title) })
            LibrarySort.ADDED -> compareByDescending { it.dateAddedMs }
        }
        return filtered.sortedWith(comparator.thenBy { normalize(it.title) })
    }

    fun matchesFormat(track: LibraryTrack, formatFilter: String?): Boolean {
        val filter = formatFilter?.trim()?.uppercase(Locale.ROOT).orEmpty()
        if (filter.isEmpty() || filter == "ALLE") return true
        return if (filter == "ANDERE") {
            track.format !in setOf("MP3", "WAV", "FLAC")
        } else {
            track.format == filter
        }
    }

    /** Lokale Dateien, die in keiner Playlist enthalten sind. */
    fun orphanTracks(localTracks: List<LibraryTrack>, playlists: List<Playlist>): List<LibraryTrack> {
        val used = playlists.asSequence()
            .flatMap { it.tracks.asSequence() }
            .flatMap { sequenceOf(it.filename, it.id) }
            .filter { it.isNotBlank() }
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
        return localTracks.filter { it.filename.lowercase(Locale.ROOT) !in used }
    }
}

/** Reine Listenoperationen fuer die Playlist-Mehrfachauswahl. */
object PlaylistEditLogic {

    fun removeAt(tracks: List<LibraryTrack>, indices: Set<Int>): List<LibraryTrack> =
        tracks.filterIndexed { index, _ -> index !in indices }

    /**
     * Verschiebt die ausgewaehlten Eintraege um einen Platz nach oben (-1)
     * oder unten (+1). Die relative Reihenfolge der Auswahl bleibt erhalten.
     */
    fun <T> shiftSelection(tracks: List<T>, selected: Set<Int>, direction: Int): List<T> {
        if (direction != -1 && direction != 1) return tracks
        val valid = selected.filter { it in tracks.indices }.toSet()
        if (valid.isEmpty()) return tracks
        // Am Rand wird die ganze Auswahl nicht bewegt, damit die Auswahl
        // konsistent mit shiftedIndices bleibt.
        if (direction < 0 && valid.min() == 0) return tracks
        if (direction > 0 && valid.max() == tracks.lastIndex) return tracks
        val mutable = tracks.toMutableList()
        val order = if (direction < 0) valid.sorted() else valid.sortedDescending()
        for (index in order) {
            val target = index + direction
            if (target !in mutable.indices || target in valid) continue
            val item = mutable.removeAt(index)
            mutable.add(target, item)
        }
        return mutable
    }

    fun shiftedIndices(selected: Set<Int>, direction: Int, itemCount: Int): Set<Int> {
        if (selected.isEmpty() || itemCount <= 0) return emptySet()
        val valid = selected.filter { it in 0 until itemCount }.toSet()
        if (valid.isEmpty()) return emptySet()
        return if (direction < 0) {
            if (valid.min() <= 0) selected else selected.map { it - 1 }.toSet()
        } else {
            if (valid.max() >= itemCount - 1) selected else selected.map { it + 1 }.toSet()
        }
    }
}
