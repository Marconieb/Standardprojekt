package com.example.playlistsync.sync

import com.example.playlistsync.model.IndexedTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistMembershipPlanTest {
    private fun track(id: String) = IndexedTrack(id, "Title $id", "Example", 1000, "$id.mp3")

    @Test fun completeListRetainsMatchesAndDeduplicatesNewIdsInOrder() {
        val existing = listOf(track("a"), track("b"))
        val plan = PlaylistMembershipPlan.create(existing, listOf("b", "c", "c", "d"), false)
        assertEquals(listOf(track("b")), plan.retained)
        assertEquals(listOf("c", "d"), plan.newIds)
        assertEquals(1, plan.removedCount)
        assertEquals(2, existing.size)
    }

    @Test fun partialListPreservesExistingMembership() {
        val existing = listOf(track("a"), track("b"))
        val plan = PlaylistMembershipPlan.create(existing, listOf("c"), true)
        assertEquals(existing, plan.retained)
        assertEquals(listOf("c"), plan.newIds)
        assertEquals(0, plan.removedCount)
    }

    @Test fun emptyCompleteListRemovesMembership() {
        val plan = PlaylistMembershipPlan.create(listOf(track("a")), emptyList(), false)
        assertEquals(emptyList<IndexedTrack>(), plan.retained)
        assertEquals(1, plan.removedCount)
        assertEquals(emptyList<String>(), plan.newIds)
    }
}
