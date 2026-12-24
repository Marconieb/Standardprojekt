package com.example.playlistsync.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMetadataTest {

    @Test fun parsesArtistAndTitleFromVideoTitle() {
        val parsed = TrackMetadata.parse("Daft Punk - Get Lucky (Official Video)", "Daft Punk")
        assertEquals("Get Lucky", parsed.title)
        assertEquals("Daft Punk", parsed.artist)
    }

    @Test fun removesNoiseSuffixesFromDisplayTitle() {
        assertEquals("Get Lucky", TrackMetadata.cleanDisplayTitle("Get Lucky (Official Audio) [HD]"))
        assertEquals("Song", TrackMetadata.cleanDisplayTitle("Song (Remastered 2011)"))
        assertEquals("Song", TrackMetadata.cleanDisplayTitle("Song - Official Video"))
        assertEquals("Song", TrackMetadata.cleanDisplayTitle("Song (Lyrics)"))
    }

    @Test fun usesTopicChannelAsArtist() {
        val parsed = TrackMetadata.parse("Get Lucky", "Daft Punk - Topic")
        assertEquals("Get Lucky", parsed.title)
        assertEquals("Daft Punk", parsed.artist)
    }

    @Test fun usesChannelWhenTitleHasNoArtistPrefix() {
        val parsed = TrackMetadata.parse("Get Lucky", "Daft Punk")
        assertEquals("Get Lucky", parsed.title)
        assertEquals("Daft Punk", parsed.artist)
    }

    @Test fun stripsVevoFromChannel() {
        val parsed = TrackMetadata.parse("Someone Like You", "AdeleVEVO")
        assertEquals("Someone Like You", parsed.title)
        assertEquals("AdeleVEVO".removeSuffix("VEVO"), parsed.artist)
        assertEquals("Adele", TrackMetadata.normalizeChannel("AdeleVEVO"))
        assertEquals("Adele", TrackMetadata.normalizeChannel("Adele - Topic"))
    }

    @Test fun handlesGenericOrEmptyChannels() {
        val parsed = TrackMetadata.parse("Artist - Title", "YouTube")
        assertEquals("Title", parsed.title)
        assertEquals("Artist", parsed.artist)
        val empty = TrackMetadata.parse("", "")
        assertEquals("", empty.title)
        assertEquals("", empty.artist)
    }

    @Test fun doesNotTreatChannelAsArtistWhenTitleHasDifferentArtist() {
        val parsed = TrackMetadata.parse("Original Artist - Song Name", "Cover Channel")
        assertEquals("Song Name", parsed.title)
        assertEquals("Original Artist", parsed.artist)
    }
}
