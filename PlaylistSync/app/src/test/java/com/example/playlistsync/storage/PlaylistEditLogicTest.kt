package com.example.playlistsync.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistEditLogicTest {

    @Test
    fun shiftSelectionMovesBlockUpAndKeepsRelativeOrder() {
        val list = listOf("a", "b", "c", "d", "e")
        // Auswahl b,d: b rueckt vor a, d rueckt vor c -> b,a,d,c,e
        assertEquals(
            listOf("b", "a", "d", "c", "e"),
            PlaylistEditLogic.shiftSelection(list, setOf(1, 3), -1)
        )
    }

    @Test
    fun shiftSelectionMovesBlockDownAndKeepsRelativeOrder() {
        val list = listOf("a", "b", "c", "d", "e")
        // Auswahl b,d: d rueckt hinter e, b hinter c -> a,c,b,e,d
        assertEquals(
            listOf("a", "c", "b", "e", "d"),
            PlaylistEditLogic.shiftSelection(list, setOf(1, 3), 1)
        )
    }

    @Test
    fun shiftSelectionRespectsEdgesAndInvalidInput() {
        val list = listOf("a", "b", "c")
        assertEquals(list, PlaylistEditLogic.shiftSelection(list, setOf(0), -1))
        assertEquals(list, PlaylistEditLogic.shiftSelection(list, setOf(2), 1))
        assertEquals(list, PlaylistEditLogic.shiftSelection(list, emptySet(), 1))
        assertEquals(list, PlaylistEditLogic.shiftSelection(list, setOf(99), -1))
        assertEquals(list, PlaylistEditLogic.shiftSelection(list, setOf(0), 2))
    }

    @Test
    fun shiftedIndicesTracksMovedSelectionAndStopsAtEdges() {
        assertEquals(setOf(0, 2), PlaylistEditLogic.shiftedIndices(setOf(1, 3), -1, 5))
        assertEquals(setOf(2, 4), PlaylistEditLogic.shiftedIndices(setOf(1, 3), 1, 5))
        // Am Rand bleibt die Auswahl stehen, weil shiftSelection nicht bewegt.
        assertEquals(setOf(0, 2), PlaylistEditLogic.shiftedIndices(setOf(0, 2), -1, 5))
        assertEquals(setOf(2, 4), PlaylistEditLogic.shiftedIndices(setOf(2, 4), 1, 5))
        assertEquals(emptySet<Int>(), PlaylistEditLogic.shiftedIndices(emptySet(), -1, 5))
        assertEquals(emptySet<Int>(), PlaylistEditLogic.shiftedIndices(setOf(0), 1, 0))
    }

    @Test
    fun removeAtDropsExactlySelectedIndices() {
        val tracks = listOf("a", "b", "c", "d").map { entry ->
            com.example.playlistsync.model.LibraryTrack(
                id = entry, filename = "$entry.mp3", uri = "file:///$entry.mp3",
                title = entry, artist = "X", durationMs = 1L
            )
        }
        assertEquals(listOf("b", "d"), PlaylistEditLogic.removeAt(tracks, setOf(0, 2)).map { it.id })
        assertEquals(tracks, PlaylistEditLogic.removeAt(tracks, emptySet()))
    }
}
