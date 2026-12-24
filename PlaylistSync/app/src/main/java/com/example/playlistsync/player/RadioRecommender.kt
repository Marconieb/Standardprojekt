package com.example.playlistsync.player

import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Spotify-artige Song-Vorschlaege: sucht zu einem gespielten Titel aehnliche
 * Songs, mischt die Reihenfolge leicht und schliesst bereits gehoerte Videos
 * aus, damit nicht immer dieselben Songs kommen.
 */
object RadioRecommender {

    private val heardVideoIds = LinkedHashSet<String>()
    private val lock = Any()
    private const val MAX_HISTORY = 200

    suspend fun suggestionsFor(title: String, artist: String, count: Int = 8): List<MatchScorer.Candidate> =
        withContext(Dispatchers.IO) {
            // Mehr Treffer anfordern als noetig, damit nach dem Ausschluss
            // gehoerter Songs genug Neues uebrig bleibt.
            val queries = listOf(
                "$artist $title similar",
                "$artist songs",
                "$title remix live acoustic"
            )
            val pool = linkedMapOf<String, MatchScorer.Candidate>()
            for (q in queries) {
                runCatching { YtDlpBridge.searchCandidates(q, limit = 12) }
                    .getOrDefault(emptyList())
                    .forEach { pool.putIfAbsent(it.videoId, it) }
            }
            // Auswahl: zuerst ungehoerte, leicht gemischt; gehoerte nur als Fallback
            val heardSnapshot = synchronized(lock) { heardVideoIds.toSet() }
            val fresh = pool.values.filter { it.videoId !in heardSnapshot }
            (fresh.ifEmpty { pool.values.toList() })
                .shuffled(Random(System.currentTimeMillis().toInt()))
                .take(count)
        }

    fun markHeard(videoId: String) {
        synchronized(lock) {
            heardVideoIds.add(videoId)
            while (heardVideoIds.size > MAX_HISTORY) {
                heardVideoIds.remove(heardVideoIds.first())
            }
        }
    }

    fun markAllHeard(videoIds: List<String>) {
        synchronized(lock) {
            videoIds.forEach { heardVideoIds.add(it) }
            while (heardVideoIds.size > MAX_HISTORY) {
                heardVideoIds.remove(heardVideoIds.first())
            }
        }
    }

    fun isHeard(videoId: String): Boolean = synchronized(lock) { videoId in heardVideoIds }

    fun reset() = synchronized(lock) { heardVideoIds.clear() }
}
