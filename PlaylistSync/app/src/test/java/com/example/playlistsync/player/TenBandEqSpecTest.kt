package com.example.playlistsync.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TenBandEqSpecTest {

    @Test fun everyPresetHasExactlyTenBandsInRange() {
        assertEquals(10, TenBandEqSpec.BAND_COUNT)
        assertEquals(10, TenBandEqSpec.FREQUENCIES_HZ.size)
        assertEquals(10, TenBandEqSpec.LABELS.size)
        TenBandEqSpec.PRESETS.forEach { preset ->
            assertEquals("Preset ${preset.name}", 10, preset.levelsMb.size)
            preset.levelsMb.forEach { level ->
                assertTrue("Preset ${preset.name} out of range: $level",
                    level in TenBandEqSpec.MIN_LEVEL_MB.toShort()..TenBandEqSpec.MAX_LEVEL_MB.toShort())
            }
        }
    }

    @Test fun normalizeEmptyOrNullReturnsTenZeros() {
        assertEquals(List(10) { 0.toShort() }, TenBandEqSpec.normalizeLevels(null))
        assertEquals(List(10) { 0.toShort() }, TenBandEqSpec.normalizeLevels(emptyList()))
    }

    @Test fun normalizeLegacyFiveBandInputExpandsToTenBands() {
        val legacy = listOf<Short>(100, 200, 300, 400, 500)
        val result = TenBandEqSpec.normalizeLevels(legacy)
        assertEquals(10, result.size)
        assertEquals(100.toShort(), result.first())
        assertEquals(500.toShort(), result.last())
        // Werte muessen monoton zwischen den Alt-Baendern interpoliert sein.
        result.zipWithNext().forEach { (a, b) -> assertTrue(a <= b) }
    }

    @Test fun normalizeClampsOutOfRangeValues() {
        val result = TenBandEqSpec.normalizeLevels(listOf(5000, -5000))
        assertEquals(10, result.size)
        assertEquals(TenBandEqSpec.MAX_LEVEL_MB.toShort(), result.first())
        assertEquals(TenBandEqSpec.MIN_LEVEL_MB.toShort(), result.last())
    }

    @Test fun snapRoundsToWholeDecibels() {
        assertEquals(0.toShort(), TenBandEqSpec.snapMillibel(20.0))
        assertEquals(100.toShort(), TenBandEqSpec.snapMillibel(140.0))
        assertEquals((-100).toShort(), TenBandEqSpec.snapMillibel(-140.0))
        assertEquals(1200.toShort(), TenBandEqSpec.snapMillibel(9999.0))
        assertEquals((-1200).toShort(), TenBandEqSpec.snapMillibel(-9999.0))
    }

    @Test fun formatDbShowsSignAndWholeDecibels() {
        assertEquals("0", TenBandEqSpec.formatDb(0))
        assertEquals("+6", TenBandEqSpec.formatDb(600))
        assertEquals("-12", TenBandEqSpec.formatDb(-1200))
        assertEquals("+12", TenBandEqSpec.formatDb(1240))
    }
}
