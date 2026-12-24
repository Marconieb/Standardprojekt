package com.example.playlistsync.player

import android.content.Context
import android.content.SharedPreferences
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.model.RecommendationFilter
import com.example.playlistsync.model.TrackMetadata
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class PlayedTrack(
    val title: String = "",
    val artist: String = "",
    val videoId: String? = null,
    val playedAt: Long = 0L
)

/**
 * Persistente Hoer-Historie (app-intern in SharedPreferences).
 *
 * Sie steuert zwei Dinge:
 * 1. Bereits gehoerte Titel werden bei Vorschlaegen/Radio nicht sofort wieder
 *    vorgeschlagen (auch nach einem Neustart).
 * 2. Die zuletzt gehoerten Interpreten dienen als Geschmacks-Seeds fuer die
 *    "Vorschlaege fuer dich" auf der Startseite.
 *
 * Die Historie bleibt rein lokal auf dem Geraet und wird nie an einen Server
 * gesendet.
 */
object ListeningHistory {

    private const val PREFS_NAME = "playlist_sync_history"
    private const val KEY_RECENT = "recent_tracks"
    private const val MAX_RECENT = 80

    private val gson = Gson()
    private val lock = Any()
    private val recent = mutableListOf<PlayedTrack>()
    private var prefs: SharedPreferences? = null
    private var initialized = false

    fun init(context: Context) {
        synchronized(lock) {
            if (initialized) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = p
            val loaded = runCatching {
                val type = object : TypeToken<List<PlayedTrack>>() {}.type
                gson.fromJson<List<PlayedTrack>>(p.getString(KEY_RECENT, null), type)
            }.getOrNull().orEmpty()
            recent.clear()
            recent.addAll(
                loaded.filterNotNull().filter {
                    it.title.isNotBlank() && !RecommendationFilter.isPlaceholderArtist(it.artist)
                }.take(MAX_RECENT)
            )
            initialized = true
        }
    }

    fun record(track: IndexedTrack) {
        val title = TrackMetadata.cleanDisplayTitle(track.title).ifBlank { track.title.trim() }
        record(title, track.artist, track.youtubeId)
    }

    fun record(title: String, artist: String, videoId: String? = null, playedAt: Long = System.currentTimeMillis()) {
        val cleanTitle = TrackMetadata.cleanDisplayTitle(title).ifBlank { title.trim() }
        val cleanArtist = artist.trim()
        if (cleanTitle.isBlank() || RecommendationFilter.isPlaceholderArtist(cleanArtist)) return
        val entry = PlayedTrack(
            title = cleanTitle,
            artist = cleanArtist,
            videoId = videoId?.takeIf { it.isNotBlank() },
            playedAt = playedAt
        )
        synchronized(lock) {
            val key = RecommendationFilter.key(entry.title, entry.artist)
            recent.removeAll { RecommendationFilter.key(it.title, it.artist) == key }
            recent.add(0, entry)
            while (recent.size > MAX_RECENT) {
                recent.removeAt(recent.lastIndex)
            }
            persistLocked()
        }
    }

    fun recentTracks(): List<PlayedTrack> = synchronized(lock) { recent.toList() }

    /** Schluessel aller zuletzt gehoerten Titel (fuer Ausschluss aus Vorschlaegen). */
    fun recentKeys(): Set<String> = synchronized(lock) {
        recent.map { RecommendationFilter.key(it.title, it.artist) }.toSet()
    }

    /** Zuletzt gehoerte Interpreten, neueste zuerst, ohne Platzhalter/Duplikate. */
    fun recentArtists(limit: Int = 4): List<String> = synchronized(lock) {
        recent.asSequence()
            .map { it.artist.trim() }
            .filter { !RecommendationFilter.isPlaceholderArtist(it) }
            .distinctBy { RecommendationFilter.normalize(it) }
            .take(limit.coerceAtLeast(0))
            .toList()
    }

    /** Nur fuer Tests/Diagnose: leert Historie und Speicher. */
    fun clear() {
        synchronized(lock) {
            recent.clear()
            prefs?.edit()?.remove(KEY_RECENT)?.apply()
        }
    }

    private fun persistLocked() {
        val p = prefs ?: return
        runCatching {
            p.edit().putString(KEY_RECENT, gson.toJson(recent.take(MAX_RECENT))).apply()
        }
    }
}
