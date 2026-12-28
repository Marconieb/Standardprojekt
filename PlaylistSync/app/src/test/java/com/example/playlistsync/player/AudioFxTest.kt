package com.example.playlistsync.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioFxTest {

    @Before
    fun resetState() {
        AudioFx.restore(
            enabled = false,
            presetIndex = 0,
            bassStrength = 0,
            savedBandLevels = null,
            customPresets = emptyList(),
            loudnessNormalization = false
        )
    }

    @Test
    fun saveCustomPresetSelectsItAndRejectsEmptyNames() {
        AudioFx.setEnabled(true)
        AudioFx.setBandLevel(0, 600)
        AudioFx.setBandLevel(9, -300)
        val fixed = TenBandEqSpec.PRESETS.size
        assertFalse(AudioFx.saveCustomPreset("   "))
        assertTrue(AudioFx.saveCustomPreset("Mein Bass"))
        val state = AudioFx.state.value
        assertEquals(fixed, state.presetIndex)
        assertEquals(listOf("Mein Bass"), state.customPresets.map { it.name })
        assertEquals(600.toShort(), state.bandLevels[0])
        assertEquals((-300).toShort(), state.bandLevels[9])
        assertEquals(state.presetNames.last(), "Mein Bass")
    }

    @Test
    fun saveSameCustomPresetNameUpdatesInsteadOfDuplicating() {
        AudioFx.setBandLevel(0, 200)
        assertTrue(AudioFx.saveCustomPreset("Meins"))
        AudioFx.setBandLevel(0, 800)
        assertTrue(AudioFx.saveCustomPreset("meins"))
        val state = AudioFx.state.value
        assertEquals(1, state.customPresets.size)
        assertEquals(800.toShort(), state.customPresets[0].levelsMb[0])
        assertEquals(TenBandEqSpec.PRESETS.size, state.presetIndex)
    }

    @Test
    fun deletingCustomPresetKeepsSelectionConsistent() {
        assertTrue(AudioFx.saveCustomPreset("Erstes"))
        assertTrue(AudioFx.saveCustomPreset("Zweites"))
        val fixed = TenBandEqSpec.PRESETS.size
        // "Zweites" ist ausgewaehlt (Index fixed+1); "Erstes" loeschen -> Index rueckt auf fixed.
        assertTrue(AudioFx.deleteCustomPreset(0))
        assertEquals(fixed, AudioFx.state.value.presetIndex)
        assertEquals(listOf("Zweites"), AudioFx.state.value.customPresets.map { it.name })
        assertTrue(AudioFx.deleteCustomPreset(0))
        assertEquals(-1, AudioFx.state.value.presetIndex)
        assertTrue(AudioFx.state.value.customPresets.isEmpty())
        assertFalse(AudioFx.deleteCustomPreset(0))
    }

    @Test
    fun restoreLoadsCustomPresetsAndLoudnessAndFallsBackForInvalidPreset() {
        val custom = listOf(TenBandEqSpec.Preset("Neu", List(TenBandEqSpec.BAND_COUNT) { 100 }))
        AudioFx.restore(
            enabled = true,
            presetIndex = 99,
            bassStrength = 400,
            savedBandLevels = null,
            customPresets = custom,
            loudnessNormalization = true
        )
        val state = AudioFx.state.value
        assertEquals(-1, state.presetIndex)
        assertEquals(400, state.bassStrength)
        assertEquals(custom, state.customPresets)
        assertTrue(state.loudnessNormalization)

        AudioFx.restore(
            enabled = true,
            presetIndex = TenBandEqSpec.PRESETS.size,
            bassStrength = 0,
            savedBandLevels = null,
            customPresets = custom,
            loudnessNormalization = false
        )
        assertEquals(TenBandEqSpec.PRESETS.size, AudioFx.state.value.presetIndex)
        assertEquals(List(TenBandEqSpec.BAND_COUNT) { 100.toShort() }, AudioFx.state.value.bandLevels)
        assertFalse(AudioFx.state.value.loudnessNormalization)
    }
}
