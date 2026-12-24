package com.example.playlistsync.model

/**
 * Zerlegt YouTube-Titel ("Interpret - Titel (Official Video)") in anzeigbare
 * Metadaten. Kanalnamen helfen bei Titeln ohne "Interpret - "-Praefix und bei
 * automatisch erzeugten "Artist - Topic"-Kanaelen.
 */
object TrackMetadata {

    data class Parsed(val title: String, val artist: String)

    private val noiseWords = Regex(
        """\b(official|video|audio|lyric|lyrics|visualizer|visualiser|remaster(?:ed)?|hd|4k|1080p|clip|explicit|clean|stereo|mono|m/v|mv|topic|music)\b""",
        RegexOption.IGNORE_CASE
    )
    private val trailingBracket = Regex("""\s*[\(\[\{]([^\(\)\[\]\{\}]*)[\)\]\}]\s*$""")
    private val trailingNoise = Regex(
        """\s*(?:[-–—|]\s*)?(?:official\s+)?(?:music\s+)?(?:video|audio|lyric\s+video|visualizer|remaster(?:ed)?(?:\s+\d{4})?|hd|4k)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingTopic = Regex("""\s*-\s*Topic\s*$""", RegexOption.IGNORE_CASE)
    private val trailingVevo = Regex("""\s*VEVO\s*$""", RegexOption.IGNORE_CASE)
    private val genericChannels = setOf(
        "", "youtube", "youtube music", "various artists", "various", "topic",
        "music", "musik", "official", "vevo", "release", "unknown"
    )

    fun parse(rawTitle: String, channel: String? = null): Parsed {
        val title = rawTitle.trim()
        val cleanChannel = normalizeChannel(channel)
        if (title.isEmpty()) return Parsed("", cleanChannel)

        val separator = title.indexOf(" - ")
        if (separator > 0) {
            val left = title.substring(0, separator).trim()
            val rightRaw = title.substring(separator + 3).trim()
            val right = cleanDisplayTitle(rightRaw)
            val leftIsChannel = cleanChannel.isNotBlank() && namesMatch(left, cleanChannel)
            val rightIsJustNoise = right.isEmpty() || rightRaw.trimStart().startsWith("(") &&
                cleanDisplayTitle(rightRaw).isEmpty()
            val rightStartsLikeNoise = isNoiseOnly(rightRaw)

            val useChannelAsArtist = cleanChannel.isNotBlank() &&
                cleanChannel !in genericChannels &&
                (leftIsChannel || rightStartsLikeNoise || rightIsJustNoise)
            if (useChannelAsArtist) {
                val song = if (rightStartsLikeNoise || rightIsJustNoise) {
                    cleanDisplayTitle(left)
                } else {
                    right
                }
                return Parsed(song.ifBlank { left }, cleanChannel)
            }
            val artist = if (leftIsChannel) cleanChannel else left
            val song = cleanDisplayTitle(rightRaw)
            if (song.isNotBlank() && !isNoiseOnly(rightRaw)) {
                return Parsed(song, cleanArtist(artist))
            }
        }

        val artist = if (cleanChannel.isNotBlank() && cleanChannel !in genericChannels) cleanChannel else ""
        return Parsed(cleanDisplayTitle(title), cleanArtist(artist))
    }

    fun cleanDisplayTitle(raw: String): String {
        var text = raw.trim()
        // Mehrere bekannte Zusatz-Bloecke am Ende entfernen, z. B.
        // "Titel (Official Video) [HD] (Remastered 2011)".
        repeat(4) {
            val match = trailingBracket.find(text) ?: return@repeat
            if (!noiseWords.containsMatchIn(match.groupValues[1])) return@repeat
            text = text.removeRange(match.range).trim()
        }
        val withoutNoise = trailingNoise.replace(text, "").trim()
        if (withoutNoise.isNotEmpty()) text = withoutNoise
        return text.replace(Regex("""\s+"""), " ").trim()
    }

    fun normalizeChannel(channel: String?): String {
        var name = channel?.trim().orEmpty()
        if (name.isEmpty()) return ""
        name = trailingTopic.replace(name, "").trim()
        name = trailingVevo.replace(name, "").trim()
        return name
    }

    private fun cleanArtist(artist: String): String {
        val cleaned = normalizeChannel(artist)
        return if (cleaned.lowercase() in genericChannels) "" else cleaned
    }

    private fun namesMatch(left: String, channel: String): Boolean {
        val a = comparable(left)
        val b = comparable(channel)
        if (a.isBlank() || b.isBlank()) return false
        return a == b || a.startsWith(b) || b.startsWith(a)
    }

    private fun comparable(text: String): String =
        text.lowercase().replace(Regex("""[^a-z0-9]"""), "")

    private fun isNoiseOnly(raw: String): Boolean {
        val cleaned = cleanDisplayTitle(raw)
        if (cleaned.isBlank()) return true
        // Wenn der komplette Rest nur aus einem bekannten Zusatz bestand.
        return noiseWords.matches(cleaned) || cleaned.lowercase().replace(" ", "") in setOf(
            "officialvideo", "officialaudio", "video", "audio", "lyricvideo",
            "officialmusicvideo", "hd", "4k", "mv", "m/v", "remastered", "remaster"
        )
    }
}
