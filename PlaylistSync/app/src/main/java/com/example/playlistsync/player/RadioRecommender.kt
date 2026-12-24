package com.example.playlistsync.player

import com.example.playlistsync.deezer.DeezerRepository
import com.example.playlistsync.download.MatchScorer
import com.example.playlistsync.download.YtDlpBridge
import com.example.playlistsync.model.IndexedTrack
import com.example.playlistsync.model.RecommendationFilter
import com.example.playlistsync.model.RecommendedTrack
import com.example.playlistsync.model.TrackMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Geschmacksnahe Online-Vorschlaege und Radio-Wellen.
 *
 * Quellen:
 * - Deezer-Artist-Radio (oeffentliche API, ohne Login): liefert thematisch
 *   passende Titel verwandter Interpreten zum Seed-Interpreten.
 * - YouTube-Auto-Mix zum Seed-Video (yt-dlp, extract_flat): liefert aehnliche
 *   Titel mit bereits bekannter Video-ID.
 * - Deezer-Charts nur als Fallback, wenn Radio/Mix zu wenig hergeben.
 *
 * Bereits gehoerte Titel (ListeningHistory) und der Seed selbst werden
 * ausgeschlossen; Live-/Remix-/Karaoke-/Reaction-Titel filtert
 * [RecommendationFilter].
 */
object RadioRecommender {

    data class ResolvedStream(val videoId: String, val url: String)

    suspend fun recommendationsForSeed(
        title: String,
        artist: String,
        videoId: String? = null,
        count: Int = 8,
        excludeKeys: Set<String> = emptySet()
    ): List<RecommendedTrack> = withContext(Dispatchers.IO) {
        val cleanTitle = TrackMetadata.cleanDisplayTitle(title).ifBlank { title.trim() }
        val cleanArtist = artist.trim().takeIf { !RecommendationFilter.isPlaceholderArtist(it) }.orEmpty()
        val excluded = HashSet<String>().apply {
            addAll(excludeKeys)
            add(RecommendationFilter.key(cleanTitle, cleanArtist))
            addAll(ListeningHistory.recentKeys())
        }

        val sources = ArrayList<List<RecommendedTrack>>()
        if (cleanArtist.isNotBlank()) {
            sources.add(
                runCatching { DeezerRepository.artistRadioTracks(cleanArtist, 25) }
                    .getOrDefault(emptyList())
            )
        }
        if (!videoId.isNullOrBlank()) {
            val mix = runCatching { YtDlpBridge.youtubeMix(videoId, 18) }
                .getOrDefault(emptyList())
                .map { it.toRecommended() }
            if (mix.isNotEmpty()) sources.add(mix)
        }

        val picked = RecommendationFilter.mergeRecommendations(sources, excluded, count)
        if (picked.size >= count) return@withContext picked

        // Radio/Mix zu duenn (z. B. obskurer Interpret oder alle Titel gehoert):
        // mit Charts auffuellen, damit die Wiedergabe nicht unnoetig abbricht.
        val charts = runCatching { DeezerRepository.chartTracks(35) }.getOrDefault(emptyList())
        val fallbackExcluded = excluded + picked.map { RecommendationFilter.key(it.title, it.artist) }
        val fallback = RecommendationFilter.mergeRecommendations(
            listOf(charts), fallbackExcluded, count - picked.size
        )
        picked + fallback
    }

    /**
     * "Vorschlaege fuer dich": Radio zu den Geschmacks-Seeds (zuletzt gehoerte
     * und/oder in der lokalen Bibliothek haeufigste Interpreten). Ohne Seeds
     * werden Charts als Kaltstart genutzt.
     */
    suspend fun homeRecommendations(
        seedArtists: List<String>,
        excludeKeys: Set<String> = emptySet(),
        count: Int = 8
    ): List<RecommendedTrack> = withContext(Dispatchers.IO) {
        val excluded = excludeKeys + ListeningHistory.recentKeys()
        val seeds = seedArtists
            .map { it.trim() }
            .filter { !RecommendationFilter.isPlaceholderArtist(it) }
            .distinctBy { RecommendationFilter.normalize(it) }
            .take(3)

        val radioSources: List<List<RecommendedTrack>> = if (seeds.isNotEmpty()) {
            coroutineScope {
                seeds.map { seed ->
                    async {
                        runCatching { DeezerRepository.artistRadioTracks(seed, 25) }
                            .getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
        } else {
            emptyList()
        }

        val radioPicked = RecommendationFilter.mergeRecommendations(radioSources, excluded, count)
        if (radioPicked.size >= count) return@withContext radioPicked

        val charts = runCatching { DeezerRepository.chartTracks(40) }.getOrDefault(emptyList())
        val fallbackExcluded = excluded + radioPicked.map { RecommendationFilter.key(it.title, it.artist) }
        val fallback = RecommendationFilter.mergeRecommendations(
            listOf(charts), fallbackExcluded, count - radioPicked.size
        )
        radioPicked + fallback
    }

    /**
     * Sucht zu Titel/Interpret den besten YouTube-Treffer (Metadaten + Video-ID).
     * Die zurueckgegebenen Titel-/Interpreten-Felder sind bereits bereinigt,
     * damit Downloads/Verlauf saubere Namen erhalten.
     */
    suspend fun resolveCandidate(
        title: String,
        artist: String,
        durationMs: Long = 0L
    ): MatchScorer.Candidate? = withContext(Dispatchers.IO) {
        val cleanTitle = TrackMetadata.cleanDisplayTitle(title).ifBlank { title.trim() }
        val cleanArtist = artist.trim().takeIf { !RecommendationFilter.isPlaceholderArtist(it) }.orEmpty()
        if (cleanTitle.isBlank()) return@withContext null
        val queries = buildList {
            if (cleanArtist.isNotBlank()) add("$cleanArtist $cleanTitle audio") else add("$cleanTitle audio")
            if (cleanArtist.isNotBlank()) add("$cleanArtist $cleanTitle")
            add("$cleanTitle lyrics")
        }
        for (query in queries) {
            val candidates = runCatching { YtDlpBridge.searchCandidates(query, 5) }
                .getOrDefault(emptyList())
            val best = MatchScorer.pickBest(candidates, cleanTitle, cleanArtist, durationMs)
            if (best != null) {
                return@withContext best.copy(
                    title = if (cleanArtist.isNotBlank()) "$cleanArtist - $cleanTitle" else cleanTitle,
                    channel = cleanArtist.ifBlank { null }
                )
            }
        }
        null
    }

    /** Loest fuer einen Online-Queue-Titel die direkte Stream-URL auf (lazy). */
    suspend fun resolveStreamUrl(track: IndexedTrack): ResolvedStream? = withContext(Dispatchers.IO) {
        var videoId = track.youtubeId?.takeIf { it.isNotBlank() }
        if (videoId == null) {
            videoId = resolveCandidate(track.title, track.artist, track.durationMs)?.videoId
        }
        if (videoId.isNullOrBlank()) return@withContext null
        val info = runCatching {
            YtDlpBridge.getStreamUrl("https://www.youtube.com/watch?v=$videoId")
        }.getOrNull() ?: return@withContext null
        val url = info.url.takeIf { it.isNotBlank() } ?: return@withContext null
        ResolvedStream(videoId, url)
    }

}

fun MatchScorer.Candidate.toRecommended(): RecommendedTrack {
    val parsed = TrackMetadata.parse(title, channel)
    return RecommendedTrack(
        title = parsed.title.ifBlank { title.trim() },
        artist = parsed.artist,
        durationMs = (durationSec ?: 0).toLong() * 1000L,
        coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
        videoId = videoId
    )
}

fun MatchScorer.Candidate.toIndexedTrack(): IndexedTrack {
    val parsed = TrackMetadata.parse(title, channel)
    return IndexedTrack(
        spotifyTrackId = videoId,
        title = parsed.title.ifBlank { title.trim() },
        artist = parsed.artist.ifBlank { "Unbekannter Interpret" },
        durationMs = (durationSec ?: 0).toLong() * 1000L,
        filename = "",
        youtubeId = videoId,
        coverUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    )
}

fun RecommendedTrack.toIndexedTrack(index: Int): IndexedTrack {
    val cleanTitle = TrackMetadata.cleanDisplayTitle(title).ifBlank { title.trim() }
    val cleanArtist = artist.trim().ifBlank { "Unbekannter Interpret" }
    val id = videoId?.takeIf { it.isNotBlank() }
        ?: deezerId?.takeIf { it.isNotBlank() }?.let { "dz_$it" }
        ?: "rec_${index}_${RecommendationFilter.key(cleanTitle, cleanArtist).hashCode()}"
    return IndexedTrack(
        spotifyTrackId = id,
        title = cleanTitle,
        artist = cleanArtist,
        durationMs = durationMs.coerceAtLeast(0L),
        filename = "",
        youtubeId = videoId?.takeIf { it.isNotBlank() },
        coverUrl = coverUrl ?: videoId?.takeIf { it.isNotBlank() }
            ?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
    )
}
