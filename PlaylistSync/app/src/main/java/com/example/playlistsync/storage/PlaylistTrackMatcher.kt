package com.example.playlistsync.storage

import com.example.playlistsync.model.IndexedTrack

/** Local metadata matching used for duplicate detection. */
internal object PlaylistTrackMatcher {
    fun matches(track: IndexedTrack, title: String, artist: String = ""): Boolean {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        val titleMatch = track.title.trim().lowercase() == t ||
            (t.length >= 6 && track.title.contains(t, ignoreCase = true))
        val artistMatch = a.isBlank() ||
            a == "youtube" || a == "online-vorschlag" ||
            track.artist.trim().lowercase() == a ||
            track.artist.contains(a, ignoreCase = true)
        return titleMatch && artistMatch
    }
}
