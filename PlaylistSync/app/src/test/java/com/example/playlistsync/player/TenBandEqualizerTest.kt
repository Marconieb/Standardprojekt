package com.example.playlistsync.player

import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TenBandEqualizerTest {

    private fun sine(freq: Double, frames: Int, sampleRate: Int = 44100, amplitude: Double = 3000.0): ShortArray {
        val out = ShortArray(frames)
        for (i in 0 until frames) {
            out[i] = (sin(2.0 * PI * freq * i / sampleRate) * amplitude).toInt().toShort()
        }
        return out
    }

    private fun run(
        eq: TenBandEqualizer,
        input: ShortArray,
        channels: Int = 1
    ): ShortArray {
        if (channels == 2) {
            val stereo = ShortArray(input.size * 2)
            for (i in input.indices) {
                stereo[i * 2] = input[i]
                stereo[i * 2 + 1] = input[i]
            }
            return process(eq, stereo, channels)
        }
        return process(eq, input, channels)
    }

    private fun process(eq: TenBandEqualizer, samples: ShortArray, channels: Int): ShortArray {
        val inBuf = ShortBuffer.wrap(samples)
        val out = ShortArray(samples.size)
        val outBuf = ShortBuffer.wrap(out)
        eq.process(inBuf, outBuf, samples.size / channels)
        return out
    }

    private fun rms(samples: ShortArray, from: Int, to: Int): Double {
        var sum = 0.0
        for (i in from until to) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / (to - from))
    }

    @Test fun disabledEqualizerPassesSignalThroughUnchanged() {
        val eq = TenBandEqualizer(44100, 1)
        eq.updateConfig(enabled = false, levels = List(10) { 600.toShort() }, bassStrength = 0)
        val input = sine(1000.0, 2000)
        val output = run(eq, input)
        for (i in input.indices) assertEquals(input[i], output[i])
    }

    @Test fun bassWorksWhileEqBandsAreDisabled() {
        val input = sine(80.0, 30000)
        val flat = TenBandEqualizer(44100, 1).apply {
            updateConfig(enabled = false, levels = List(10) { 0 }, bassStrength = 0)
        }
        val bass = TenBandEqualizer(44100, 1).apply {
            updateConfig(enabled = false, levels = List(10) { 0 }, bassStrength = 1000)
        }
        val flatRms = rms(run(flat, input), 20000, 30000)
        val bassRms = rms(run(bass, input), 20000, 30000)
        assertTrue("Bass auch ohne EQ verstaerkt: flat=$flatRms bass=$bassRms", bassRms > flatRms * 1.8)
    }

    @Test fun boostAtBandFrequencyIncreasesThatFrequency() {
        // Band 6 liegt bei 1200 Hz (logarithmische Baender).
        val bandIndex = TenBandEqSpec.FREQUENCIES_HZ.indexOf(1200)
        val input = sine(1200.0, 20000)
        val flat = TenBandEqualizer(44100, 1).apply {
            updateConfig(enabled = true, levels = List(10) { 0 }, bassStrength = 0)
        }
        val boosted = TenBandEqualizer(44100, 1).apply {
            updateConfig(
                enabled = true,
                levels = List<Short>(10) { 0.toShort() }.toMutableList().also {
                    it[bandIndex] = 1200.toShort()
                },
                bassStrength = 0
            )
        }
        val flatOut = run(flat, input)
        val boostedOut = run(boosted, input)
        val flatRms = rms(flatOut, 12000, 20000)
        val boostedRms = rms(boostedOut, 12000, 20000)
        assertTrue("erwartet deutlich verstaerkt: flat=$flatRms boosted=$boostedRms",
            boostedRms > flatRms * 2.5)
    }

    @Test fun cutAtBandFrequencyReducesThatFrequency() {
        val bandIndex = TenBandEqSpec.FREQUENCIES_HZ.indexOf(1200)
        val input = sine(1200.0, 20000)
        val flat = TenBandEqualizer(44100, 1).apply {
            updateConfig(enabled = true, levels = List(10) { 0 }, bassStrength = 0)
        }
        val cut = TenBandEqualizer(44100, 1).apply {
            updateConfig(
                enabled = true,
                levels = List<Short>(10) { 0.toShort() }.toMutableList().also {
                    it[bandIndex] = (-1200).toShort()
                },
                bassStrength = 0
            )
        }
        val flatRms = rms(run(flat, input), 12000, 20000)
        val cutRms = rms(run(cut, input), 12000, 20000)
        assertTrue("erwartet abgeschwaecht: flat=$flatRms cut=$cutRms", cutRms < flatRms * 0.5)
    }

    @Test fun bassEnhancementCoversMultipleLowFrequencies() {
        // Bassverstaerkung wirkt ueber mehrere Bassfrequenzen (Shelf + Peak),
        // nicht nur bei einer einzelnen Frequenz.
        for (freq in listOf(50.0, 100.0, 150.0)) {
            val input = sine(freq, 30000)
            val flat = TenBandEqualizer(44100, 1).apply {
                updateConfig(enabled = true, levels = List(10) { 0 }, bassStrength = 0)
            }
            val bass = TenBandEqualizer(44100, 1).apply {
                updateConfig(enabled = true, levels = List(10) { 0 }, bassStrength = 1000)
            }
            val flatRms = rms(run(flat, input), 20000, 30000)
            val bassRms = rms(run(bass, input), 20000, 30000)
            assertTrue(
                "erwartet Bassverstaerkung bei $freq Hz: flat=$flatRms bass=$bassRms",
                bassRms > flatRms * 1.8
            )
        }
    }

    @Test fun loudnessNormalizationBoostsQuietAndAttenuatesLoudSignals() {
        // Leiser Titel (RMS ~ -27 dBFS) wird Richtung Ziel-RMS angehoben.
        val quietInput = sine(440.0, 1024, amplitude = 2000.0)
        val quietEq = TenBandEqualizer(44100, 1)
        quietEq.updateConfig(false, List(10) { 0 }, 0, normalizeLoudness = true)
        var quietOut = ShortArray(0)
        repeat(120) { quietOut = process(quietEq, quietInput, 1) }
        val quietInRms = rms(quietInput, 0, quietInput.size)
        val quietOutRms = rms(quietOut, 0, quietOut.size)
        assertTrue(
            "leiser Titel wird angehoben: in=$quietInRms out=$quietOutRms",
            quietOutRms > quietInRms * 1.4
        )

        // Laute Aufnahme wird abgesenkt.
        val loudInput = sine(440.0, 1024, amplitude = 20000.0)
        val loudEq = TenBandEqualizer(44100, 1)
        loudEq.updateConfig(false, List(10) { 0 }, 0, normalizeLoudness = true)
        var loudOut = ShortArray(0)
        repeat(120) { loudOut = process(loudEq, loudInput, 1) }
        val loudInRms = rms(loudInput, 0, loudInput.size)
        val loudOutRms = rms(loudOut, 0, loudOut.size)
        assertTrue(
            "lauter Titel wird abgesenkt: in=$loudInRms out=$loudOutRms",
            loudOutRms < loudInRms * 0.5
        )

        // Ausgeschaltet bleibt das Signal unveraendert.
        val offEq = TenBandEqualizer(44100, 1)
        offEq.updateConfig(false, List(10) { 0 }, 0, normalizeLoudness = false)
        val offOut = process(offEq, quietInput, 1)
        for (i in quietInput.indices) assertEquals(quietInput[i], offOut[i])
    }

    @Test fun stereoProcessingKeepsBothChannelsIndependentAndFinite() {
        val input = sine(440.0, 4000)
        val eq = TenBandEqualizer(44100, 2)
        eq.updateConfig(
            enabled = true,
            levels = TenBandEqSpec.PRESETS.first { it.name == "Rock" }.levelsMb,
            bassStrength = 400
        )
        val out = run(eq, input, channels = 2)
        assertEquals(input.size * 2, out.size)
        // Linker und rechter Kanal erhalten dasselbe Signal -> identische Ausgabe.
        for (i in input.indices) assertEquals(out[i * 2], out[i * 2 + 1])
        assertTrue(out.any { it.toInt() != 0 })
    }
}
