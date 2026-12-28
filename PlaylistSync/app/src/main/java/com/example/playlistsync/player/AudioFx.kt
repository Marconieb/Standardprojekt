package com.example.playlistsync.player

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Zustand des festen 10-Band-Equalizers + Bassverstaerkung + Lautheitsregelung.
 *
 * Die Klangregelung laeuft unabhaengig von der Android-Audio-Session im
 * Player (TenBandEqProcessor). Dadurch sind immer genau 10 Baender vorhanden
 * und bereits vor dem ersten Song einstellbar.
 */
data class AudioFxState(
    val enabled: Boolean = false,
    /** Index in [presetNames] (eingebaute Presets zuerst, dann eigene); -1 = manuell. */
    val presetIndex: Int = 0,
    val bandCount: Int = TenBandEqSpec.BAND_COUNT,
    val bandLevels: List<Short> = List(TenBandEqSpec.BAND_COUNT) { 0 },
    val minLevel: Short = TenBandEqSpec.MIN_LEVEL_MB.toShort(),
    val maxLevel: Short = TenBandEqSpec.MAX_LEVEL_MB.toShort(),
    val bassStrength: Int = 0,
    /** Vom Nutzer gespeicherte eigene Presets. */
    val customPresets: List<TenBandEqSpec.Preset> = emptyList(),
    /** Lautere Titel leiser, leise Titel lauter (RMS-Angleichung im Player). */
    val loudnessNormalization: Boolean = false
) {
    val presetNames: List<String>
        get() = TenBandEqSpec.PRESETS.map { it.name } + customPresets.map { it.name }

    fun presetLevels(index: Int): List<Short>? {
        val fixed = TenBandEqSpec.PRESETS.getOrNull(index)
        if (fixed != null) return TenBandEqSpec.normalizeLevels(fixed.levelsMb)
        val custom = customPresets.getOrNull(index - TenBandEqSpec.PRESETS.size)
        return custom?.let { TenBandEqSpec.normalizeLevels(it.levelsMb) }
    }
}

object AudioFx {

    val processor = TenBandEqProcessor()

    private val _state = MutableStateFlow(AudioFxState())
    val state: StateFlow<AudioFxState> = _state.asStateFlow()

    /** Stellt den gespeicherten Zustand beim App-Start wieder her. */
    fun restore(
        enabled: Boolean,
        presetIndex: Int,
        bassStrength: Int,
        savedBandLevels: List<Short>?,
        customPresets: List<TenBandEqSpec.Preset> = emptyList(),
        loudnessNormalization: Boolean = false
    ) {
        val cleanCustom = customPresets.map {
            TenBandEqSpec.Preset(it.name.trim().take(40), TenBandEqSpec.normalizeLevels(it.levelsMb))
        }
        val presetCount = TenBandEqSpec.PRESETS.size + cleanCustom.size
        val safePreset = presetIndex.takeIf { it in 0 until presetCount } ?: -1
        val presetLevels = when {
            safePreset >= 0 && safePreset < TenBandEqSpec.PRESETS.size ->
                TenBandEqSpec.PRESETS[safePreset].levelsMb
            safePreset >= 0 ->
                cleanCustom[safePreset - TenBandEqSpec.PRESETS.size].levelsMb
            else -> null
        }
        val levels = when {
            savedBandLevels != null && savedBandLevels.isNotEmpty() ->
                TenBandEqSpec.normalizeLevels(savedBandLevels)
            presetLevels != null -> TenBandEqSpec.normalizeLevels(presetLevels)
            else -> List(TenBandEqSpec.BAND_COUNT) { 0.toShort() }
        }
        _state.value = AudioFxState(
            enabled = enabled,
            presetIndex = safePreset,
            bandLevels = levels,
            bassStrength = bassStrength.coerceIn(0, 1000),
            customPresets = cleanCustom,
            loudnessNormalization = loudnessNormalization
        )
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
    }

    fun setPreset(index: Int) {
        val state = _state.value
        val levels = state.presetLevels(index) ?: return
        _state.update {
            it.copy(presetIndex = index, bandLevels = TenBandEqSpec.normalizeLevels(levels))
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

    fun setLoudnessNormalization(enabled: Boolean) {
        _state.update { it.copy(loudnessNormalization = enabled) }
    }

    /** Loescht ein eigenes Preset (Index innerhalb [AudioFxState.customPresets]). */
    fun deleteCustomPreset(customIndex: Int): Boolean {
        val state = _state.value
        if (customIndex !in state.customPresets.indices) return false
        val customs = state.customPresets.toMutableList().apply { removeAt(customIndex) }
        val removedPresetIndex = TenBandEqSpec.PRESETS.size + customIndex
        val nextPreset = when {
            state.presetIndex == removedPresetIndex -> -1
            state.presetIndex > removedPresetIndex -> state.presetIndex - 1
            else -> state.presetIndex
        }
        _state.update { it.copy(customPresets = customs, presetIndex = nextPreset) }
        return true
    }

    /**
     * Speichert die aktuellen Bandpegel als eigenes Preset und waehlt es aus.
     * Leerer Name oder bestehender Name (gross/klein egal) wird abgelehnt bzw.
     * ersetzt den gleichnamigen eigenen Eintrag.
     */
    fun saveCustomPreset(rawName: String): Boolean {
        val name = rawName.trim().take(40)
        if (name.isEmpty()) return false
        val levels = TenBandEqSpec.normalizeLevels(_state.value.bandLevels)
        val preset = TenBandEqSpec.Preset(name, levels)
        _state.update { state ->
            val existing = state.customPresets.indexOfFirst {
                it.name.lowercase(Locale.ROOT) == name.lowercase(Locale.ROOT)
            }
            val customs = state.customPresets.toMutableList()
            val customIndex = if (existing >= 0) {
                customs[existing] = preset
                existing
            } else {
                customs.add(preset)
                customs.lastIndex
            }
            state.copy(
                customPresets = customs,
                presetIndex = TenBandEqSpec.PRESETS.size + customIndex,
                bandLevels = levels
            )
        }
        return true
    }
}
