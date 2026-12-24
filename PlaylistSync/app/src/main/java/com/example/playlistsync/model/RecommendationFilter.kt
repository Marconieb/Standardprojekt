package com.example.playlistsync.model

import java.text.Normalizer
import java.util.Locale

/**
 * Reine Filter-, Dedupe- und Mischlogik fuer Online-Vorschlaege.
 *
 * Bewusst ohne Android-/Netzwerkabhaengigkeiten, damit die Regeln in lokalen
 * Unit-Tests geprueft werden koennen. Ziel: keine Live-/Remix-/Karaoke-/
 * Reaction-Treffer, keine Dopplungen und eine ausgewogene Mischung aus
 * mehreren Quellen.
 */
object RecommendationFilter {

    // Bereits normalisiert (klein, ohne Sonderzeichen, Worte mit Leerzeichen).
    private val placeholderArtists = setOf(
        "",
        "unbekannt",
        "unbekannter interpret",
        "unknown",
        "unknown artist",
        "youtube",
        "online",
        "online vorschlag",
        "various artists",
        "verschiedene interpreten"
    )

    private val undesirablePatterns = listOf(
        // Klammer-Zusaetze wie "(Live)", "[Remix]", "(Karaoke Version)"
        Regex(
            """[\(\[\{]\s*(?:live|unplugged|remix|rmx|acoustic version|karaoke|instrumental|cover)\b[^\)\]\}]*[\)\]\}]""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """\b(?:live\s+(?:at|from|in|session|version|performance)|unplugged|remix|remixed|rmx|mashup|megamix|dj\s+mix|club\s+mix|karaoke|instrumental|reaction\s+video|tutorial|slowed(?:\s*\+\s*reverb)?|reverb|nightcore|8d\s+audio|bass\s+boosted|sped\s+up|speed\s+up|parody|full\s+(?:album|concert|show|movie|episode|set|live)|10\s+hours|1\s+hour|podcast|interview|trailer|teaser|behind\s+the\s+scenes|making\s+of|unboxing|shorts)\b""",
            RegexOption.IGNORE_CASE
        ),
        Regex("""#shorts\b""", RegexOption.IGNORE_CASE)
    )

    private val combiningMarks = Regex("""\p{Mn}+""")

    // Harmlose Zusaetze, die vor der Rauschpruefung entfernt werden
    // ("Radio Edit" und "Original Mix" sind normale Veroeffentlichungen).
    private val benignSuffixes = listOf(
        Regex(
            """\b(?:radio\s+edit|radio\s+version|album\s+version|single\s+version|original\s+mix|original\s+version|remaster(?:ed)?(?:\s+\d{4})?|official\s+(?:music\s+)?(?:video|audio)|lyrics?\s+video|lyric\s+video|lyrics|audio|visuali[sz]er|hd|hq|4k|explicit|clean\s+version|deluxe|bonus\s+track)\b""",
            RegexOption.IGNORE_CASE
        )
    )

    // Rauschmuster fuer die Song-Suche: Tutorials, Covers, Remixe, Edits,
    // Schleifen und Mischungen, die yt-dlp oft weit oben in den Treffern hat.
    private val searchNoisePatterns = listOf(
        Regex(
            """\b(?:tutorials?|lessons?|tabs?|how\s+to\s+play|remix(?:es|ed)?|rmx|mashup|megamix|bootleg|rework|re-?edit|(?:dj|club|extended|bootleg)\s+edit|edit|mix(?:es)?|chillout|karaoke|instrumental|acoustic|unplugged|reaction|parody|nightcore|slowed|reverb|8d(?:\s+audio)?|ringtone|free\s+download|download|full\s+(?:album|concert|show|movie|episode|set|live)|10\s+hours|1\s+hour|loops?|looped|cover(?:ed|s)?|tribute|type\s+beat|beat\s+remake)\b""",
            RegexOption.IGNORE_CASE
        )
    )

    // Suchbegriffe, die absichtlich nach Remix/Cover/Live usw. fragen.
    private val explicitSearchNoise = setOf(
        "tutorial", "lesson", "tab", "tabs", "remix", "remixes", "rmx", "mashup",
        "megamix", "bootleg", "edit", "mix", "chillout", "karaoke", "instrumental",
        "acoustic", "unplugged", "live", "reaction", "parody", "nightcore",
        "slowed", "reverb", "8d", "ringtone", "download", "cover", "covers",
        "tribute", "loop", "looped", "extended", "version"
    )

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return combiningMarks.replace(decomposed, "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }

    /** Stabiler Schluessel fuer Dedupe/Historie: normalisierter Interpret + Titel. */
    fun key(title: String, artist: String): String {
        val cleanTitle = normalize(title)
        val cleanArtist = normalize(artist)
        return if (cleanArtist.isBlank()) cleanTitle else "$cleanArtist|$cleanTitle"
    }

    fun isPlaceholderArtist(artist: String?): Boolean =
        artist == null || normalize(artist) in placeholderArtists

    fun isUndesirableTitle(title: String): Boolean {
        val raw = title.trim()
        if (raw.isEmpty()) return true
        return undesirablePatterns.any { it.containsMatchIn(raw) }
    }

    fun isAcceptable(track: RecommendedTrack): Boolean =
        track.title.isNotBlank() &&
            track.artist.isNotBlank() &&
            !isPlaceholderArtist(track.artist) &&
            !isUndesirableTitle(track.title)

    private fun isNoiseText(text: String): Boolean {
        var cleaned = " ${normalize(text)} "
        benignSuffixes.forEach { cleaned = it.replace(cleaned, " ") }
        return searchNoisePatterns.any { it.containsMatchIn(cleaned) }
    }

    /**
     * Erkennt Rauschtreffer in der Song-Suche (Tutorial, Cover, Remix, Edit,
     * Endlos-Schleife ...). Fragt der Nutzer ausdruecklich danach ("Song
     * Remix", "Gitarre Tutorial"), bleibt der Treffer erlaubt.
     */
    fun isNoisySearchResult(title: String, channel: String?, query: String): Boolean {
        val queryTokens = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (queryTokens.any { it in explicitSearchNoise }) return false
        if (isNoiseText(title)) return true
        return channel != null && isNoiseText(channel)
    }

    /**
     * Filtert ungeeignete Titel, entfernt Schluessel aus [excludeKeys] (bereits
     * gehoert/gesehen) und mischt die Quellen abwechselnd (Round-Robin), damit
     * nicht eine einzelne Quelle oder ein einzelner Interpret domininiert.
     */
    fun mergeRecommendations(
        sources: List<List<RecommendedTrack>>,
        excludeKeys: Set<String>,
        limit: Int
    ): List<RecommendedTrack> {
        if (limit <= 0 || sources.isEmpty()) return emptyList()
        val queues = sources.map { source ->
            val seenInSource = HashSet<String>()
            source.filter { track ->
                isAcceptable(track) &&
                    key(track.title, track.artist) !in excludeKeys &&
                    seenInSource.add(key(track.title, track.artist))
            }
        }
        val positions = IntArray(queues.size)
        val globalSeen = HashSet<String>()
        val result = ArrayList<RecommendedTrack>(limit)
        while (result.size < limit) {
            var addedAny = false
            for (sourceIndex in queues.indices) {
                val queue = queues[sourceIndex]
                while (positions[sourceIndex] < queue.size) {
                    val item = queue[positions[sourceIndex]++]
                    val itemKey = key(item.title, item.artist)
                    if (globalSeen.add(itemKey)) {
                        result.add(item)
                        addedAny = true
                        break
                    }
                }
                if (result.size >= limit) break
            }
            if (!addedAny) break
        }
        return result
    }
}
