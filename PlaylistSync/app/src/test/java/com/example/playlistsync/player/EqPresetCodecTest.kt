package com.example.playlistsync.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetCodecTest {

    @Test
    fun roundTripKeepsNamesAndLevels() {
        val presets = listOf(
            TenBandEqSpec.Preset("Mein Bass", listOf(300, 200, 100, 0, -100, 0, 0, 0, 0, 100)),
            TenBandEqSpec.Preset("Höhen & mehr", List(TenBandEqSpec.BAND_COUNT) { (it * 50).toShort() })
        )
        val decoded = EqPresetCodec.decode(EqPresetCodec.encode(presets))
        assertEquals(presets, decoded)
    }

    @Test
    fun encodeSanitizesSeparatorsAndNewlines() {
        val preset = TenBandEqSpec.Preset("A|B\nC", List(TenBandEqSpec.BAND_COUNT) { 0 })
        val decoded = EqPresetCodec.decode(EqPresetCodec.encode(listOf(preset)))
        assertEquals(1, decoded.size)
        assertEquals("A B C", decoded[0].name)
        assertEquals(List(TenBandEqSpec.BAND_COUNT) { 0.toShort() }, decoded[0].levelsMb)
    }

    @Test
    fun decodeSkipsMalformedLinesAndDuplicatesCaseInsensitive() {
        val levels = List(TenBandEqSpec.BAND_COUNT) { 100 }.joinToString(",")
        val raw = listOf(
            "Gut|$levels",
            "kaputt|1,2,3",
            "|$levels",
            "NurName|",
            "gut|$levels",
            "OhneTrenner",
            "Gültig|$levels"
        ).joinToString("\n")
        val decoded = EqPresetCodec.decode(raw)
        assertEquals(listOf("Gut", "Gültig"), decoded.map { it.name })
    }

    @Test
    fun decodeClampsOutOfRangeLevelsAndNormalizes() {
        val raw = "Extrem|" + List(TenBandEqSpec.BAND_COUNT) { "9999" }.joinToString(",")
        val decoded = EqPresetCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertTrue(decoded[0].levelsMb.all { it == TenBandEqSpec.MAX_LEVEL_MB.toShort() })
        assertTrue(EqPresetCodec.decode(null).isEmpty())
        assertTrue(EqPresetCodec.decode("   ").isEmpty())
    }
}
