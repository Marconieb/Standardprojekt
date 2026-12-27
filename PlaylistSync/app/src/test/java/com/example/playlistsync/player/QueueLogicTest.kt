package com.example.playlistsync.player

import com.example.playlistsync.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {

    private fun tracks(count: Int): List<Track> = (0 until count).map { i ->
        Track(id = "t$i", title = "Titel $i", artist = "Künstler", filename = "t$i.mp3")
    }

    @Test
    fun initialQueueStartsAtLastTrackAndTakesNextTen() {
        val context = tracks(30)
        val setup = QueueLogic.initialQueue(context, context[5])
        assertEquals(11, setup.queue.size)
        assertEquals("t5", setup.queue.first().id)
        assertEquals("t15", setup.queue.last().id)
        assertEquals(0, setup.currentIndex)
        assertEquals(16, setup.cursor)
    }

    @Test
    fun initialQueueWorksAtEndOfPlaylist() {
        val context = tracks(30)
        val setup = QueueLogic.initialQueue(context, context[29])
        assertEquals(1, setup.queue.size)
        assertEquals("t29", setup.queue.first().id)
        assertEquals(30, setup.cursor)
    }

    @Test
    fun initialQueueKeepsUnknownLastTrackAndStartsPlaylistFromBeginning() {
        val context = tracks(25)
        val last = Track(id = "removed", title = "Weg", filename = "removed.mp3")
        val setup = QueueLogic.initialQueue(context, last)
        assertEquals(11, setup.queue.size)
        assertEquals("removed", setup.queue.first().id)
        assertEquals("t0", setup.queue[1].id)
        assertEquals("t9", setup.queue.last().id)
        assertEquals(10, setup.cursor)
    }

    @Test
    fun initialQueueWithoutLastTrackStartsPlaylist() {
        val context = tracks(25)
        val setup = QueueLogic.initialQueue(context, null)
        assertEquals(11, setup.queue.size)
        assertEquals("t0", setup.queue.first().id)
        assertEquals(11, setup.cursor)
    }

    @Test
    fun initialQueueWithEmptyContextAndLastTrackStillPlays() {
        val last = Track(id = "solo", title = "Solo", filename = "solo.mp3")
        val setup = QueueLogic.initialQueue(emptyList(), last)
        assertEquals(listOf(last), setup.queue)
        assertEquals(0, setup.currentIndex)
        assertEquals(0, setup.cursor)
    }

    @Test
    fun queueFromIndexStartsAtChosenTrackAndTakesNextTen() {
        val context = tracks(40)
        val setup = QueueLogic.queueFromIndex(context, 12)
        assertEquals(11, setup.queue.size)
        assertEquals("t12", setup.queue.first().id)
        assertEquals("t22", setup.queue.last().id)
        assertEquals(23, setup.cursor)
    }

    @Test
    fun refillAppendsNextTenWithoutTouchingExistingOrder() {
        val context = tracks(40)
        val setup = QueueLogic.initialQueue(context, context[5])
        var queue = setup.queue
        var cursor = setup.cursor
        val existing = queue.toList()

        // Am Anfang ist genug Puffer: kein Nachladen noetig.
        assertFalse(QueueLogic.shouldRefill(queue.size, 0, cursor, context.size))

        // Bei 3 verbleibenden Titeln wird der naechste 10er-Block geladen.
        val currentIndex = 7
        assertTrue(QueueLogic.shouldRefill(queue.size, currentIndex, cursor, context.size))
        val (refilled, newCursor) = QueueLogic.refill(queue, cursor, context)
        assertEquals(existing, refilled.take(existing.size))
        assertEquals(21, refilled.size)
        assertEquals("t25", refilled.last().id)
        assertEquals(26, newCursor)
        queue = refilled
        cursor = newCursor

        // Naechster 10er-Block (t26..t35), danach der Rest bis zum Playlist-Ende.
        val (secondBlock, secondCursor) = QueueLogic.refill(queue, cursor, context)
        assertEquals(31, secondBlock.size)
        assertEquals("t35", secondBlock.last().id)
        assertEquals(36, secondCursor)

        val (lastBlock, endCursor) = QueueLogic.refill(secondBlock, secondCursor, context)
        // Am Playlist-Ende faellt der Block auf den Anfang zurueck (t36..t39, dann t0..t5):
        // Die Warteschlange hoert nie auf.
        assertEquals(41, lastBlock.size)
        assertEquals("t39", lastBlock[34].id)
        assertEquals("t0", lastBlock[35].id)
        assertEquals("t5", lastBlock.last().id)
        assertEquals(6, endCursor)
        assertTrue(QueueLogic.shouldRefill(lastBlock.size, 37, endCursor, context.size))
        // Mit 4 verbleibenden Titeln ist der Puffer wieder gross genug.
        assertFalse(QueueLogic.shouldRefill(lastBlock.size, 36, endCursor, context.size))
    }

    @Test
    fun refillWrapsToPlaylistStartInsteadOfStopping() {
        val context = tracks(5)
        val (queue, cursor) = QueueLogic.refill(context, 5, context)
        assertEquals(15, queue.size)
        assertEquals("t0", queue[5].id)
        assertEquals("t4", queue[14].id)
        assertEquals(0, cursor)
        // Endlos weiter: Auch am gewickelten Ende wird wieder nachgefuellt.
        val (again, againCursor) = QueueLogic.refill(queue, cursor, context)
        assertEquals(25, again.size)
        assertEquals("t0", again[15].id)
        assertEquals(0, againCursor)
        assertTrue(QueueLogic.shouldRefill(queue.size, queue.lastIndex, cursor, context.size))
    }

    @Test
    fun refillWithSingleContextRepeatsForever() {
        val single = tracks(1)
        val (singleQueue, singleCursor) = QueueLogic.refill(single, 1, single)
        assertEquals(11, singleQueue.size)
        assertTrue(singleQueue.all { it.id == "t0" })
        assertEquals(0, singleCursor)
        // Am Queue-Ende wird bei 1 Titel ebenso nachgefuellt wie bei langen Playlists.
        assertTrue(
            QueueLogic.shouldRefill(
                singleQueue.size, singleQueue.lastIndex, singleCursor, single.size
            )
        )

        // Auch bei 1 Titel endlos weiter: Duplikat-Regel hier ausser Kraft.
        val (again, againCursor) = QueueLogic.refill(singleQueue, singleCursor, single)
        assertEquals(21, again.size)
        assertTrue(again.all { it.id == "t0" })
        assertEquals(0, againCursor)
    }

    @Test
    fun refillWithEmptyContextDoesNothing() {
        val queue = tracks(3)
        val (emptyQueue, emptyCursor) = QueueLogic.refill(queue, 0, emptyList())
        assertEquals(queue, emptyQueue)
        assertEquals(0, emptyCursor)
        assertFalse(QueueLogic.shouldRefill(queue.size, 2, emptyCursor, 0))
    }

    @Test
    fun shortPlaylistDetectionIncludesSingleTrackAndEndsAtFive() {
        assertFalse(QueueLogic.isShortPlaylist(0))
        for (size in 1..QueueLogic.SHORT_PLAYLIST_MAX) {
            assertTrue("size=$size", QueueLogic.isShortPlaylist(size))
        }
        assertFalse(QueueLogic.isShortPlaylist(QueueLogic.SHORT_PLAYLIST_MAX + 1))
    }

    @Test
    fun insertRespectsDuplicateRuleUnlessAllowed() {
        val queue = tracks(3)
        val duplicate = tracks(1).first()
        val blocked = QueueLogic.insert(
            queue, currentIndex = 0, track = duplicate, index = 2, allowDuplicate = false
        )
        assertEquals(queue.map { it.id }, blocked.queue.map { it.id })
        assertEquals(0, blocked.currentIndex)

        val allowed = QueueLogic.insert(
            queue, currentIndex = 0, track = duplicate, index = 2, allowDuplicate = true
        )
        assertEquals(listOf("t0", "t1", "t0", "t2"), allowed.queue.map { it.id })
        assertEquals(0, allowed.currentIndex)
    }

    @Test
    fun containsTrackMatchesFilenameOrId() {
        val queue = listOf(
            Track(id = "a", title = "A", filename = "a.mp3"),
            Track(id = "b", title = "B", filename = "b.mp3")
        )
        assertTrue(QueueLogic.containsTrack(queue, Track(id = "", title = "X", filename = "a.mp3")))
        assertTrue(QueueLogic.containsTrack(queue, Track(id = "b", title = "X", filename = "other.mp3")))
        assertFalse(QueueLogic.containsTrack(queue, Track(id = "c", title = "C", filename = "c.mp3")))
    }

    @Test
    fun moveKeepsCurrentTrackSelected() {
        val queue = tracks(4)
        // Aktueller Titel ist Index 1 (t1). t0 ans Ende ziehen -> t1 rueckt auf 0.
        val edit = QueueLogic.move(queue, currentIndex = 1, from = 0, to = 2)
        assertEquals(listOf("t1", "t2", "t0", "t3"), edit.queue.map { it.id })
        assertEquals(0, edit.currentIndex)
        assertEquals("t1", edit.queue[edit.currentIndex].id)
    }

    @Test
    fun moveCurrentTrackUpdatesIndex() {
        val queue = tracks(4)
        val edit = QueueLogic.move(queue, currentIndex = 1, from = 1, to = 3)
        assertEquals(listOf("t0", "t2", "t3", "t1"), edit.queue.map { it.id })
        assertEquals(3, edit.currentIndex)
        assertEquals("t1", edit.queue[edit.currentIndex].id)
    }

    @Test
    fun removeBeforeCurrentAndCurrent() {
        val queue = tracks(3)
        val before = QueueLogic.remove(queue, currentIndex = 1, index = 0)
        assertEquals(listOf("t1", "t2"), before.queue.map { it.id })
        assertEquals(0, before.currentIndex)

        val current = QueueLogic.remove(queue, currentIndex = 1, index = 1)
        assertEquals(listOf("t0", "t2"), current.queue.map { it.id })
        assertEquals(1, current.currentIndex)
        assertEquals("t2", current.queue[current.currentIndex].id)

        val last = QueueLogic.remove(queue, currentIndex = 2, index = 2)
        assertEquals(listOf("t0", "t1"), last.queue.map { it.id })
        assertEquals(1, last.currentIndex)
    }

    @Test
    fun removeOnlyTrackEmptiesQueue() {
        val edit = QueueLogic.remove(tracks(1), currentIndex = 0, index = 0)
        assertTrue(edit.queue.isEmpty())
        assertEquals(-1, edit.currentIndex)
    }

    @Test
    fun insertAtBeginningShiftsCurrentIndex() {
        val queue = tracks(3)
        val added = Track(id = "x", title = "Extra", filename = "x.mp3")
        val edit = QueueLogic.insert(queue, currentIndex = 1, track = added, index = 0)
        assertEquals(listOf("x", "t0", "t1", "t2"), edit.queue.map { it.id })
        assertEquals(2, edit.currentIndex)
        assertEquals("t1", edit.queue[edit.currentIndex].id)
    }

    @Test
    fun insertAfterCurrentKeepsCurrentIndex() {
        val queue = tracks(3)
        val added = Track(id = "x", title = "Extra", filename = "x.mp3")
        val edit = QueueLogic.insert(queue, currentIndex = 0, track = added, index = 2)
        assertEquals(listOf("t0", "t1", "x", "t2"), edit.queue.map { it.id })
        assertEquals(0, edit.currentIndex)
    }

    @Test
    fun insertIntoEmptyQueueSelectsTrack() {
        val added = Track(id = "x", title = "Extra", filename = "x.mp3")
        val edit = QueueLogic.insert(emptyList(), currentIndex = -1, track = added, index = 5)
        assertEquals(listOf(added), edit.queue)
        assertEquals(0, edit.currentIndex)
    }

    @Test
    fun sequentialNextAndPreviousRespectRepeat() {
        assertEquals(1, QueueLogic.nextSequentialIndex(3, 0, repeatAll = false))
        assertNull(QueueLogic.nextSequentialIndex(3, 2, repeatAll = false))
        assertEquals(0, QueueLogic.nextSequentialIndex(3, 2, repeatAll = true))
        assertNull(QueueLogic.nextSequentialIndex(0, 0, repeatAll = true))

        assertEquals(1, QueueLogic.previousSequentialIndex(3, 2, repeatAll = false))
        assertEquals(0, QueueLogic.previousSequentialIndex(3, 0, repeatAll = false))
        assertEquals(2, QueueLogic.previousSequentialIndex(3, 0, repeatAll = true))
    }
}
