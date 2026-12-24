package com.example.playlistsync.download

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

object MatchScorer {

    private const val DURATION_TOLERANCE_SEC = 5
    private const val MIN_ACCEPTABLE_SCORE = 0.5

    data class Candidate(
        val videoId: String,
        val title: String,
        val durationSec: Int?,
        val url: String,
        val downloadable: Boolean = true,
        /** YouTube-Kanal/Uploader (hilft beim Erkennen von Interpret/Titel). */
        val channel: String? = null
    )

    /** Liefert den besten Treffer oder null, wenn kein Kandidat den Mindest-Score erreicht. */
    fun pickBest(
        candidates: List<Candidate>,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long
    ): Candidate? {
        var best: Candidate? = null
        var bestScore = -1.0
        for (candidate in candidates) {
            val score = score(candidate, targetTitle, targetArtist, targetDurationMs)
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return if (bestScore >= MIN_ACCEPTABLE_SCORE) best else null
    }

    private fun score(candidate: Candidate, targetTitle: String, targetArtist: String, targetDurationMs: Long): Double {
        val candidateText = normalize(candidate.title)
        val titleScore = maxOf(
            similarity(normalize("$targetArtist $targetTitle"), candidateText),
            // Spotify-Titel tragen oft Zusaetze wie "- Spider-Man: Into the Spider-Verse"
            // oder "- Remastered 2011". Den Kern-Titel separat bewerten, damit der
            // Zusatz die Aehnlichkeit nicht verwassert.
            if (targetTitle.contains(" - ")) {
                similarity(normalize("$targetArtist ${targetTitle.substringBefore(" - ")}"), candidateText)
            } else {
                0.0
            }
        )

        val durationSec = candidate.durationSec
        if (durationSec != null) {
            val targetSec = targetDurationMs / 1000.0
            val diff = abs(durationSec - targetSec)
            if (diff > DURATION_TOLERANCE_SEC) {
                // Deutliche Abweichung (z.B. Live-Version, Mix, Reaction-Video) -> stark abwerten.
                return titleScore * 0.2
            }
        }
        return titleScore
    }

    private val combiningMarks = Regex("""\p{Mn}+""")

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return combiningMarks.replace(decomposed, "")
            .replace(Regex("""\(.*?\)|\[.*?]"""), " ")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    /** 1.0 = identisch, 0.0 = komplett verschieden (normierte Levenshtein-Aehnlichkeit). */
    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val distance = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        return 1.0 - (distance.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }
}
