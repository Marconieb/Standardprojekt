package com.example.playlistsync.player

import com.example.playlistsync.model.Track
import kotlin.math.min

/**
 * Reine Warteschlangen-Logik (ohne Android-Laufzeit testbar).
 *
 * Die Warteschlange enthaelt den aktuell laufenden Titel an [QueueSetup.currentIndex]
 * und die naechsten Titel danach. Der [QueueSetup.cursor] zeigt auf den naechsten
 * noch nicht in die Warteschlange uebernommenen Titel des Wiedergabekontexts
 * (zuletzt gespielte Playlist). So kann die Warteschlange unabhaengig von
 * manuellen Einfuegungen, Sortierungen und Loeschungen in 10er-Bloecken nachfuellen.
 */
data class QueueSetup(
    val queue: List<Track>,
    val currentIndex: Int,
    val cursor: Int
)

data class QueueEdit(
    val queue: List<Track>,
    val currentIndex: Int
)

object QueueLogic {

    const val REFILL_BATCH = 10

    /** Ab dieser Anzahl verbleibender Titel wird der naechste 10er-Block nachgeladen. */
    const val REFILL_THRESHOLD = 3

    /**
     * Playlists bis zu dieser Laenge gelten als "kurz": Sie laufen immer in
     * einer Endlosschleife (auch bei Repeat = aus), und die Duplikat-Regel der
     * Warteschlange ist dort ausser Kraft, damit die Wiederholung durch
     * weitere Warteschlangen-Eintraege moeglich bleibt.
     */
    const val SHORT_PLAYLIST_MAX = 5

    fun isShortPlaylist(contextSize: Int): Boolean =
        contextSize in 1..SHORT_PLAYLIST_MAX

    /** Prueft, ob [track] bereits in [queue] enthalten ist (Datei oder ID). */
    fun containsTrack(queue: List<Track>, track: Track): Boolean =
        queue.any { sameTrack(it, track) }

    private fun sameTrack(a: Track, b: Track): Boolean =
        (a.filename.isNotBlank() && a.filename == b.filename) ||
            (a.id.isNotBlank() && a.id == b.id)

    /**
     * Start-Warteschlange fuer einen App-Start: [lastTrack] ist der zuletzt
     * gespielte Titel, [context] die zuletzt gespielte Playlist. Es werden
     * hoechstens [REFILL_BATCH] Titel nach [lastTrack] angehaengt. Ist [lastTrack]
     * nicht (mehr) in der Playlist, bleibt er als aktueller Titel erhalten und
     * die Playlist liefert die naechsten Titel ab ihrem Anfang.
     */
    fun initialQueue(context: List<Track>, lastTrack: Track?): QueueSetup {
        if (lastTrack == null) {
            return if (context.isEmpty()) QueueSetup(emptyList(), -1, 0)
            else queueFromIndex(context, 0)
        }
        val seedIndex = indexOfTrack(context, lastTrack)
        if (seedIndex >= 0) {
            val end = min(context.size, seedIndex + 1 + REFILL_BATCH)
            val upcoming = context.subList(seedIndex + 1, end)
            return QueueSetup(
                queue = listOf(context[seedIndex]) + upcoming,
                currentIndex = 0,
                cursor = end
            )
        }
        val take = min(context.size, REFILL_BATCH)
        return QueueSetup(
            queue = listOf(lastTrack) + context.subList(0, take),
            currentIndex = 0,
            cursor = take
        )
    }

    /** Warteschlange beim manuellen Start eines Titels aus einer Playlist. */
    fun queueFromIndex(context: List<Track>, startIndex: Int): QueueSetup {
        if (context.isEmpty() || startIndex !in context.indices) {
            return QueueSetup(emptyList(), -1, 0)
        }
        val end = min(context.size, startIndex + 1 + REFILL_BATCH)
        return QueueSetup(
            queue = listOf(context[startIndex]) + context.subList(startIndex + 1, end),
            currentIndex = 0,
            cursor = end
        )
    }

    fun indexOfTrack(tracks: List<Track>, track: Track): Int =
        tracks.indexOfFirst { candidate ->
            (track.id.isNotBlank() && candidate.id == track.id) ||
                (track.filename.isNotBlank() && candidate.filename == track.filename)
        }

    /**
     * Haengt [batch] weitere Kontext-Titel an und faellt am Playlist-Ende auf
     * den Anfang zurueck: Die Warteschlange hoert nie auf, egal wie lang die
     * Playlist ist. Der Cursor laeuft modulo der Kontextgroesse weiter.
     * Auch eine Playlist mit nur einem Titel wird endlos wiederholt
     * (kurze Playlists: Loop; Duplikat-Regel hier absichtlich ausser Kraft).
     */
    fun refill(
        queue: List<Track>,
        cursor: Int,
        context: List<Track>,
        batch: Int = REFILL_BATCH
    ): Pair<List<Track>, Int> {
        if (context.isEmpty() || batch <= 0) return queue to cursor
        val start = if (cursor in context.indices) cursor else 0
        val appended = (0 until batch).map { context[(start + it) % context.size] }
        return (queue + appended) to ((start + batch) % context.size)
    }

    /** Nur waehrend des normalen Fortschreitens aufrufen (nicht direkt nach Loeschungen). */
    fun shouldRefill(
        queueSize: Int,
        currentIndex: Int,
        cursor: Int,
        contextSize: Int
    ): Boolean {
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) return false
        // cursor >= contextSize ist kein Ende mehr: refill faellt auf den
        // Playlist-Anfang zurueck und fuellt endlos weiter nach.
        if (contextSize <= 0) return false
        val upcoming = (queueSize - 1 - currentIndex).coerceAtLeast(0)
        return upcoming <= REFILL_THRESHOLD
    }

    /**
     * Fuegt [track] vor Index [index] ein (0 = Anfang, queue.size = Ende).
     * Mit [allowDuplicate] = false wird ein bereits vorhandener Titel nicht
     * erneut eingefuegt (Duplikat-Regel der Warteschlange).
     */
    fun insert(
        queue: List<Track>,
        currentIndex: Int,
        track: Track,
        index: Int,
        allowDuplicate: Boolean = true
    ): QueueEdit {
        if (!allowDuplicate && containsTrack(queue, track)) {
            return QueueEdit(queue, currentIndex)
        }
        val position = index.coerceIn(0, queue.size)
        val updated = queue.toMutableList().apply { add(position, track) }
        if (queue.isEmpty()) return QueueEdit(updated, 0)
        val adjusted = if (position <= currentIndex) currentIndex + 1 else currentIndex
        return QueueEdit(updated, adjusted.coerceIn(0, updated.lastIndex))
    }

    /** Verschiebt ein Element; [to] ist der Zielindex in der resultierenden Liste. */
    fun move(queue: List<Track>, currentIndex: Int, from: Int, to: Int): QueueEdit {
        if (from !in queue.indices) return QueueEdit(queue, currentIndex)
        val target = to.coerceIn(0, queue.lastIndex)
        if (from == target) return QueueEdit(queue, currentIndex)
        val updated = queue.toMutableList()
        val moved = updated.removeAt(from)
        updated.add(target, moved)
        val adjusted = when {
            from == currentIndex -> target
            from < currentIndex && target >= currentIndex -> currentIndex - 1
            from > currentIndex && target <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return QueueEdit(updated, adjusted.coerceIn(0, updated.lastIndex))
    }

    /** Entfernt Index [index]; der aktuelle Titel rueckt ggf. auf den naechsten. */
    fun remove(queue: List<Track>, currentIndex: Int, index: Int): QueueEdit {
        if (index !in queue.indices) return QueueEdit(queue, currentIndex)
        val updated = queue.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) return QueueEdit(emptyList(), -1)
        val adjusted = when {
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> currentIndex.coerceAtMost(updated.lastIndex)
            else -> currentIndex
        }
        return QueueEdit(updated, adjusted.coerceIn(0, updated.lastIndex))
    }

    /** Naechster Index sequenziell (ohne Shuffle); null = Ende ohne Wiederholung. */
    fun nextSequentialIndex(queueSize: Int, currentIndex: Int, repeatAll: Boolean): Int? {
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
        val next = currentIndex + 1
        return when {
            next < queueSize -> next
            repeatAll -> 0
            else -> null
        }
    }

    /** Vorheriger Index; am Anfang wird ohne Wiederholung auf 0 geklemmt. */
    fun previousSequentialIndex(queueSize: Int, currentIndex: Int, repeatAll: Boolean): Int {
        if (queueSize <= 0) return -1
        val previous = currentIndex - 1
        return when {
            previous >= 0 -> previous
            repeatAll -> queueSize - 1
            else -> 0
        }
    }
}
