package com.example.playlistsync.sync

import com.example.playlistsync.model.IndexedTrack

/** Local membership decisions only. A partial list must never remove entries. */
internal data class PlaylistMembershipPlan(
    val retained: List<IndexedTrack>,
    val newIds: List<String>,
    val removedCount: Int
) {
    companion object {
        fun create(existing: List<IndexedTrack>, incomingIds: List<String>, partial: Boolean): PlaylistMembershipPlan {
            val existingIds = existing.map { it.spotifyTrackId }.toSet()
            val incoming = incomingIds.toSet()
            val retained = if (partial) existing.toList() else existing.filter { it.spotifyTrackId in incoming }
            return PlaylistMembershipPlan(
                retained = retained,
                newIds = incomingIds.filter { it !in existingIds }.distinct(),
                removedCount = existing.size - retained.size
            )
        }
    }
}
