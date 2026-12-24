package com.example.playlistsync.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Zustand des festen 10-Band-Equalizers + Bassverstaerkung.
 *
 * Die Klangregelung laeuft unabhaengig von der Android-Audio-Session im
 * Player (TenBandEqProcessor). Dadurch sind immer genau 10 Baender vorhanden
 * und bereits vor dem ersten Song einstellbar.
 */
data class AudioFxState(
    val enabled: Boolean = false,
    val presetIndex: Int = 0,
    val presetNames: List<String> = TenBandEqSpec.PRESETS.map { it.name },
    val bandCount: Int = TenBandEqSpec.BAND_COUNT,
    val bandLevels: List<Short> = List(TenBandEqSpec.BAND_COUNT) { 0 },
    val minLevel: Short = TenBandEqSpec.MIN_LEVEL_MB.toShort(),
    val maxLevel: Short = TenBandEqSpec.MAX_LEVEL_MB.toShort(),
    val bassStrength: Int = 0
)

object AudioFx {

    val processor = TenBandEqProcessor()

    private val _state = MutableStateFlow(AudioFxState())
    val state: StateFlow<AudioFxState> = _state.asStateFlow()

    /** Stellt den gespeicherten Zustand beim App-Start wieder her. */
    fun restore(
        enabled: Boolean,
        presetIndex: Int,
        bassStrength: Int,
        savedBandLevels: List<Short>?
    ) {
        val safePreset = presetIndex.takeIf { it in TenBandEqSpec.PRESETS.indices } ?: -1
        val levels = when {
            savedBandLevels != null && savedBandLevels.isNotEmpty() ->
                TenBandEqSpec.normalizeLevels(savedBandLevels)
            safePreset >= 0 -> TenBandEqSpec.normalizeLevels(TenBandEqSpec.PRESETS[safePreset].levelsMb)
            else -> List(TenBandEqSpec.BAND_COUNT) { 0.toShort() }
        }
        _state.value = AudioFxState(
            enabled = enabled,
            presetIndex = safePreset,
            bandLevels = levels,
            bassStrength = bassStrength.coerceIn(0, 1000)
        )
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
    }

    fun setPreset(index: Int) {
        val preset = TenBandEqSpec.PRESETS.getOrNull(index) ?: return
        _state.update {
            it.copy(
                presetIndex = index,
                bandLevels = TenBandEqSpec.normalizeLevels(preset.levelsMb)
            )
        }
    }

    fun setBandLevel(band: Int, level: Short) {
        if (band !in 0 until TenBandEqSpec.BAND_COUNT) return
        val clamped = TenBandEqSpec.clampMillibel(level.toInt())
        _state.update { state ->
            val levels = state.bandLevels.toMutableList()
            while (levels.size < TenBandEqSpec.BAND_COUNT) levels.add(0)
            levels[band] = clamped
            state.copy(presetIndex = -1, bandLevels = levels.take(TenBandEqSpec.BAND_COUNT))
        }
    }

    fun setBass(strength: Int) {
        _state.update { it.copy(bassStrength = strength.coerceIn(0, 1000)) }
    }
}
