package com.example.playlistsync.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationFilterTest {

    private fun rec(title: String, artist: String, id: String? = null) =
        RecommendedTrack(title = title, artist = artist, deezerId = id)

    @Test fun normalizeRemovesCaseAccentsAndPunctuation() {
        assertEquals("cafe del mar", RecommendationFilter.normalize("  Café-Del   Mar! "))
        assertEquals("bjork", RecommendationFilter.normalize("Björk"))
    }

    @Test fun rejectsPlaceholderArtists() {
        assertTrue(RecommendationFilter.isPlaceholderArtist(null))
        assertTrue(RecommendationFilter.isPlaceholderArtist(""))
        assertTrue(RecommendationFilter.isPlaceholderArtist("Unbekannter Interpret"))
        assertTrue(RecommendationFilter.isPlaceholderArtist("YouTube"))
        assertFalse(RecommendationFilter.isPlaceholderArtist("Daft Punk"))
    }

    @Test fun rejectsLiveRemixKaraokeAndOtherUndesirableTitles() {
        listOf(
            "Song (Live at Wembley)",
            "Song - Remix",
            "Song (Karaoke Version)",
            "Song [Instrumental]",
            "Song (Reaction Video)",
            "10 hours of rain",
            "Song (Cover)",
            "Song (Acoustic Version)"
        ).forEach { title ->
            assertTrue("sollte abgelehnt werden: $title", RecommendationFilter.isUndesirableTitle(title))
        }
        assertFalse(RecommendationFilter.isUndesirableTitle("Get Lucky"))
        assertFalse(RecommendationFilter.isUndesirableTitle("Get Lucky (Remastered 2011)"))
    }

    @Test fun acceptNormalTrackWithArtist() {
        assertTrue(RecommendationFilter.isAcceptable(rec("Get Lucky", "Daft Punk")))
        assertTrue(RecommendationFilter.isAcceptable(rec("Get Lucky (Remastered 2011)", "Daft Punk")))
        assertFalse(RecommendationFilter.isAcceptable(rec("Get Lucky", "YouTube")))
        assertFalse(RecommendationFilter.isAcceptable(rec("", "Daft Punk")))
    }

    @Test fun mergeExcludesKeysAndDeduplicatesAcrossSources() {
        val sourceA = listOf(
            rec("Get Lucky", "Daft Punk", "1"),
            rec("Harder Better", "Daft Punk", "2"),
            rec("Get Lucky (Live)", "Daft Punk", "3")
        )
        val sourceB = listOf(
            rec("get lucky", "daft punk", "4"),
            rec("Instant Crush", "Daft Punk", "5")
        )
        val excluded = setOf(RecommendationFilter.key("Harder Better", "Daft Punk"))
        val merged = RecommendationFilter.mergeRecommendations(listOf(sourceA, sourceB), excluded, 10)
        assertEquals(listOf("Get Lucky", "Instant Crush"), merged.map { it.title })
    }

    @Test fun mergeInterleavesSourcesAndRespectsLimit() {
        val a = (1..5).map { rec("A$it", "Artist A", "a$it") }
        val b = (1..5).map { rec("B$it", "Artist B", "b$it") }
        val merged = RecommendationFilter.mergeRecommendations(listOf(a, b), emptySet(), 5)
        assertEquals(listOf("A1", "B1", "A2", "B2", "A3"), merged.map { it.title })
    }

    @Test fun mergeReturnsEmptyForInvalidLimitOrEmptySources() {
        assertTrue(RecommendationFilter.mergeRecommendations(emptyList(), emptySet(), 5).isEmpty())
        assertTrue(RecommendationFilter.mergeRecommendations(listOf(listOf(rec("A", "B"))), emptySet(), 0).isEmpty())
    }

    @Test fun noisySearchResultsAreDetected() {
        listOf(
            "Get Lucky (Quick Guitar Tutorial + Tabs)" to "Guitar Lessons",
            "Random Access Memories | Get Lucky (Astre edit)" to "Daft Punk",
            "Loose your self to dance (Wigleg Remix)" to "Daft punk",
            "Get Lucky (Solo Acoustic Cover with FREE TAB)" to "Daft Punk",
            "The Grid (Brightside Remix) Free Download" to "Daft Punk",
            "One More Time (Cybeerio Remix)" to "Daft Punk",
            "Song (Slowed + Reverb)" to "Nightcore World",
            "Song (10 hours loop)" to "Loops",
            "Alive 2007 [Full Concert]" to "Daft Punk",
            "Greatest Hits Full Album 2022" to "Music EDM 2022"
        ).forEach { (title, channel) ->
            assertTrue(
                "sollte als Rauschen gelten: $title",
                RecommendationFilter.isNoisySearchResult(title, channel, "Daft Punk")
            )
        }
        assertTrue(
            RecommendationFilter.isNoisySearchResult("Some Song", "Karaoke Hits", "Artist")
        )
    }

    @Test fun cleanSearchResultsAndRequestedNoiseStay() {
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "Get Lucky ft. Pharrell Williams", "Daft Punk", "Daft Punk"
            )
        )
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "Get Lucky (Radio Edit - feat. Pharrell Williams)", "Daft Punk", "Get Lucky"
            )
        )
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "One More Time (Original Mix)", "Daft Punk", "One More Time"
            )
        )
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "Get Lucky (Official Audio)", "Daft Punk - Topic", "Daft Punk"
            )
        )
        // Ausdrueckliche Suche nach Remix/Cover/Live bleibt erlaubt.
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "One More Time (Remix)", "DJ X", "One More Time Remix"
            )
        )
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "Song (Acoustic Cover)", "Someone", "Song Cover"
            )
        )
        assertFalse(
            RecommendationFilter.isNoisySearchResult(
                "Song (Live at Wembley)", "Band", "Band Live"
            )
        )
    }
}
