package com.example.playlistsync.player

import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.Arrays
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fester 10-Band-Equalizer (ISO-Baender) als reine DSP-Logik.
 *
 * Android-Geraete liefern ueber android.media.audiofx.Equalizer meist nur
 * 5 Baender. Damit die App immer echte 10 Baender regelt, laeuft dieser
 * Equalizer als Media3-AudioProcessor auf dem PCM-Signal (16 Bit).
 */
object TenBandEqSpec {
    const val BAND_COUNT = 10
    const val MIN_LEVEL_MB = -1200
    const val MAX_LEVEL_MB = 1200
    const val LEVEL_STEP_MB = 100
    const val MAX_BASS_DB = 30.0

    // Logarithmisch verteilt: mehr Resolution im Bassbereich, weniger in den Höhen.
    // Dies gibt dem Bass-Boost mehr Frequenzbander und wirkt natürlicher.
    val FREQUENCIES_HZ = intArrayOf(20, 40, 80, 160, 320, 600, 1200, 2400, 4800, 10000)
    val LABELS = listOf("20", "40", "80", "160", "320", "600", "1.2k", "2.4k", "4.8k", "10k")

    data class Preset(val name: String, val levelsMb: List<Short>)

    val PRESETS: List<Preset> = listOf(
        Preset("Flach", List(BAND_COUNT) { 0 }),
        Preset("Bass", listOf(500, 400, 300, 100, 0, 0, 0, 0, 100, 100)),
        Preset("Höhen", listOf(-100, -100, 0, 0, 100, 200, 300, 400, 500, 600)),
        Preset("Gesang", listOf(-200, -100, 0, 200, 400, 400, 300, 100, 0, 0)),
        Preset("Rock", listOf(400, 300, 200, 100, -100, -100, 100, 300, 400, 400)),
        Preset("Elektronisch", listOf(500, 400, 200, 0, -100, 100, 200, 300, 400, 500)),
        Preset("Akustik", listOf(200, 200, 100, 100, 200, 300, 300, 200, 100, 100))
    )

    fun clampMillibel(value: Int): Short =
        value.coerceIn(MIN_LEVEL_MB, MAX_LEVEL_MB).toShort()

    fun snapMillibel(value: Double): Short {
        val snapped = (value / LEVEL_STEP_MB).roundToInt() * LEVEL_STEP_MB
        return clampMillibel(snapped)
    }

    /** Liefert immer genau 10 Werte; alte 5-Band-Pegel werden linear verteilt. */
    fun normalizeLevels(input: List<Short>?): List<Short> {
        if (input.isNullOrEmpty()) return List(BAND_COUNT) { 0 }
        if (input.size == BAND_COUNT) return input.map { clampMillibel(it.toInt()) }
        if (input.size == 1) {
            return List(BAND_COUNT) { clampMillibel(input[0].toInt()) }
        }
        val result = ArrayList<Short>(BAND_COUNT)
        val lastOld = input.lastIndex
        for (i in 0 until BAND_COUNT) {
            val pos = i * lastOld / (BAND_COUNT - 1.0)
            val low = pos.toInt().coerceIn(0, lastOld)
            val high = (low + 1).coerceAtMost(lastOld)
            val fraction = pos - low
            val value = input[low] + (input[high] - input[low]) * fraction
            result.add(clampMillibel(value.roundToInt()))
        }
        return result
    }

    fun formatDb(levelMb: Int): String {
        val db = (levelMb / 100.0).roundToInt()
        return if (db > 0) "+$db" else db.toString()
    }
}

/**
 * Biquad-Kette: 10 Peaking-Filter + Low-Shelf und Bass-Peaking fuer die
 * Bassverstaerkung (wirkt ueber mehrere Bassfrequenzen, auch ohne EQ).
 * Nicht threadsicher; wird ausschliesslich vom Audio-Thread benutzt.
 */
class TenBandEqualizer(
    private val sampleRate: Int,
    private val channelCount: Int
) {
    private val filterCount = TenBandEqSpec.BAND_COUNT + 2
    private val b0 = DoubleArray(filterCount)
    private val b1 = DoubleArray(filterCount)
    private val b2 = DoubleArray(filterCount)
    private val a1 = DoubleArray(filterCount)
    private val a2 = DoubleArray(filterCount)
    private val activeFilters = IntArray(filterCount)
    private var activeCount = 0
    private val z1 = Array(filterCount) { DoubleArray(channelCount) }
    private val z2 = Array(filterCount) { DoubleArray(channelCount) }
    private val lastLevels = ShortArray(TenBandEqSpec.BAND_COUNT)
    private var lastEnabled = false
    private var lastBass = -1
    private var lastNormalize = false
    private var normalize = false
    /** Geglaetteter Verstaerkungsfaktor der Lautheitsregelung. */
    private var currentGain = 1.0
    /** Ob die Lautheitsnormalisierung bereits einmal pro Song initialisiert wurde. */
    private var songNormalizationInitialized = false
    private var configured = false

    init {
        bypassAll()
    }

    private fun bypassAll() {
        for (i in 0 until filterCount) {
            b0[i] = 1.0
            b1[i] = 0.0
            b2[i] = 0.0
            a1[i] = 0.0
            a2[i] = 0.0
        }
        activeCount = 0
    }

    /** Aktualisiert die Filter, sobald sich Einstellungen geaendert haben. */
    fun updateConfig(
        enabled: Boolean,
        levels: List<Short>,
        bassStrength: Int,
        normalizeLoudness: Boolean = false
    ) {
        val normalized = TenBandEqSpec.normalizeLevels(levels)
        val bass = bassStrength.coerceIn(0, 1000)
        val levelsArray = ShortArray(TenBandEqSpec.BAND_COUNT) { normalized[it] }
        if (configured && enabled == lastEnabled && bass == lastBass &&
            normalizeLoudness == lastNormalize && Arrays.equals(levelsArray, lastLevels)
        ) {
            return
        }
        resetStates()
        lastEnabled = enabled
        lastBass = bass
        lastNormalize = normalizeLoudness
        normalize = normalizeLoudness
        System.arraycopy(levelsArray, 0, lastLevels, 0, lastLevels.size)
        bypassAll()
        configured = true

        // Bänder nur bei eingeschaltetem EQ; Bassverstärkung wirkt auch
        // bei ausgeschaltetem EQ (eigener Regler in den Einstellungen).
        if (enabled) for (band in 0 until TenBandEqSpec.BAND_COUNT) {
            val gainDb = normalized[band] / 100.0
            if (abs(gainDb) < 0.05) continue
            val freq = TenBandEqSpec.FREQUENCIES_HZ[band].toDouble()
                .coerceAtMost(sampleRate * 0.45)
            if (setPeaking(band, freq, gainDb, PEAKING_Q)) {
                activeFilters[activeCount++] = band
            }
        }
        val bassGainDb = bass / 1000.0 * TenBandEqSpec.MAX_BASS_DB
        if (bassGainDb >= 0.05) {
            // Tiefer Low-Shelf (30-80 Hz) plus breiter Bass-Peak (~160 Hz):
            // verstaerkt den Bass ueber mehrere Frequenzen statt nur einer.
            val shelfFreq = BASS_SHELF_FREQ_HZ.coerceAtMost(sampleRate * 0.2)
            if (setLowShelf(
                    TenBandEqSpec.BAND_COUNT,
                    shelfFreq,
                    bassGainDb * BASS_SHELF_SHARE
                )
            ) {
                activeFilters[activeCount++] = TenBandEqSpec.BAND_COUNT
            }
            val peakFreq = BASS_PEAK_FREQ_HZ.coerceAtMost(sampleRate * 0.4)
            if (setPeaking(
                    TenBandEqSpec.BAND_COUNT + 1,
                    peakFreq,
                    bassGainDb * BASS_PEAK_SHARE,
                    BASS_PEAK_Q
                )
            ) {
                activeFilters[activeCount++] = TenBandEqSpec.BAND_COUNT + 1
            }
        }
    }

    fun process(input: ShortBuffer, output: ShortBuffer, frames: Int) {
        val samples = frames * channelCount
        if (samples <= 0) return
        val gain = if (normalize) updateNormalizationGain(input, samples) else 1.0
        if (activeCount == 0 && !normalize) {
            for (i in 0 until samples) output.put(input.get())
            return
        }
        for (s in 0 until samples) {
            val channel = s % channelCount
            var sample = input.get().toDouble() / 32768.0
            for (k in 0 until activeCount) {
                val f = activeFilters[k]
                val y = b0[f] * sample + z1[f][channel]
                z1[f][channel] = b1[f] * sample - a1[f] * y + z2[f][channel]
                z2[f][channel] = b2[f] * sample - a2[f] * y
                sample = y
            }
            sample *= gain
            output.put((sample * 32768.0).roundToInt().coerceIn(-32768, 32767).toShort())
        }
    }

    /**
     * Berechnet den geglaetteten Verstaerkungsfaktor fuer die
     * Lautheitsnormalisierung: RMS des aktuellen Blocks gegen ~-18 dBFS,
     * begrenzt auf 0.25x..2.5x. Stille Bloecke bleiben unveraendert.
     */
    private fun updateNormalizationGain(input: ShortBuffer, samples: Int): Double {
        val probe = input.duplicate()
        val count = probe.remaining().coerceAtMost(samples)
        var sum = 0.0
        for (i in 0 until count) {
            val v = probe.get().toDouble() / 32768.0
            sum += v * v
        }
        val rms = sqrt(sum / count.coerceAtLeast(1))
        val desired = if (rms < 0.004) 1.0 else (NORMALIZE_TARGET_RMS / rms).coerceIn(0.25, 2.5)
        if (!songNormalizationInitialized) {
            currentGain = desired
            songNormalizationInitialized = true
        }
        return currentGain
    }

    fun resetStates() {
        for (f in 0 until filterCount) {
            Arrays.fill(z1[f], 0.0)
            Arrays.fill(z2[f], 0.0)
        }
        currentGain = 1.0
        songNormalizationInitialized = false
    }

    /** Setzt die Lautheitsnormalisierung pro Song zurück (wird z. B. bei
     *  Titelwechsel aufgerufen). */
    fun resetSongNormalization() {
        songNormalizationInitialized = false
        currentGain = 1.0
    }

    private fun setPeaking(index: Int, freq: Double, gainDb: Double, q: Double): Boolean {
        val w0 = 2.0 * PI * freq / sampleRate
        if (w0 <= 0.0 || w0 >= PI) return false
        val amplitude = 10.0.pow(gainDb / 40.0)
        val alpha = sin(w0) / (2.0 * q)
        val cosW0 = cos(w0)
        val a0 = 1.0 + alpha / amplitude
        if (a0 == 0.0) return false
        b0[index] = (1.0 + alpha * amplitude) / a0
        b1[index] = (-2.0 * cosW0) / a0
        b2[index] = (1.0 - alpha * amplitude) / a0
        a1[index] = (-2.0 * cosW0) / a0
        a2[index] = (1.0 - alpha / amplitude) / a0
        return true
    }

    private fun setLowShelf(index: Int, freq: Double, gainDb: Double): Boolean {
        val w0 = 2.0 * PI * freq / sampleRate
        if (w0 <= 0.0 || w0 >= PI) return false
        val amplitude = 10.0.pow(gainDb / 40.0)
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        // Shelf-Slope S = 1
        val alpha = sinW0 / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(amplitude) * alpha
        val a0 = (amplitude + 1.0) + (amplitude - 1.0) * cosW0 + twoSqrtAAlpha
        if (a0 == 0.0) return false
        b0[index] = amplitude * ((amplitude + 1.0) - (amplitude - 1.0) * cosW0 + twoSqrtAAlpha) / a0
        b1[index] = 2.0 * amplitude * ((amplitude - 1.0) - (amplitude + 1.0) * cosW0) / a0
        b2[index] = amplitude * ((amplitude + 1.0) - (amplitude - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        a1[index] = -2.0 * ((amplitude - 1.0) + (amplitude + 1.0) * cosW0) / a0
        a2[index] = ((amplitude + 1.0) + (amplitude - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        return true
    }

    companion object {
        private const val PEAKING_Q = 1.4
        private const val BASS_SHELF_FREQ_HZ = 70.0
        private const val BASS_PEAK_FREQ_HZ = 160.0
        private const val BASS_PEAK_Q = 1.1
        private const val BASS_SHELF_SHARE = 0.72
        private const val BASS_PEAK_SHARE = 0.42
        /** Ziel-RMS fuer die Lautheitsnormalisierung (~ -18,4 dBFS). */
        const val NORMALIZE_TARGET_RMS = 0.12
        private const val NORMALIZE_SMOOTHING = 0.2
    }
}

/**
 * Media3-Prozessor fuer den 10-Band-EQ. Arbeitet auf PCM 16 Bit und bleibt
 * immer in der Renderer-Kette, damit ein Umschalten ohne Neuaufbau wirkt.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TenBandEqProcessor : androidx.media3.common.audio.BaseAudioProcessor() {

    private var equalizer: TenBandEqualizer? = null
    private var channelCount = 2

    override fun onConfigure(
        inputAudioFormat: androidx.media3.common.audio.AudioProcessor.AudioFormat
    ): androidx.media3.common.audio.AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != android.media.AudioFormat.ENCODING_PCM_16BIT) {
            throw androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        equalizer = TenBandEqualizer(inputAudioFormat.sampleRate.coerceAtLeast(8000), channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: java.nio.ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return
        val eq = equalizer ?: return
        val state = AudioFx.state.value
        eq.updateConfig(
            enabled = state.enabled,
            levels = state.bandLevels,
            bassStrength = state.bassStrength,
            normalizeLoudness = state.loudnessNormalization
        )

        val frameBytes = 2 * channelCount
        val frames = remaining / frameBytes
        val usedBytes = frames * frameBytes
        val output = replaceOutputBuffer(remaining)
        if (frames > 0) {
            inputBuffer.order(ByteOrder.nativeOrder())
            output.order(ByteOrder.nativeOrder())
            eq.process(inputBuffer.asShortBuffer(), output.asShortBuffer(), frames)
        }
        inputBuffer.position(inputBuffer.limit())
        output.position(0)
        output.limit(usedBytes)
    }

    override fun onFlush() {
        equalizer?.resetStates()
    }

    override fun onReset() {
        equalizer = null
    }
}
