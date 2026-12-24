package com.example.playlistsync.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Equalizer + BassBoost fuer die Audio-Session des Players.
 *
 * Der Equalizer haengt an der Audio-Session von ExoPlayer (im PlaybackService
 * erzeugt); die UI steuert ihn ueber dieses prozessweite Objekt. Der
 * "desired"-Zustand bleibt erhalten, auch wenn die Session neu aufgebaut wird.
 */
data class AudioFxState(
    val attached: Boolean = false,
    val enabled: Boolean = false,
    val presetIndex: Int = -1, // -1 = benutzerdefiniert
    val presetNames: List<String> = emptyList(),
    val bandCount: Int = 0,
    val bandLevels: List<Short> = emptyList(),
    val minLevel: Short = -1500,
    val maxLevel: Short = 1500,
    val bassStrength: Int = 0 // 0..1000
)

object AudioFx {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var savedBandLevels: List<Short> = emptyList()

    private val _state = MutableStateFlow(AudioFxState())
    val state: StateFlow<AudioFxState> = _state.asStateFlow()

    /** Wird vom PlaybackService aufgerufen, wenn ExoPlayer eine Audio-Session hat. */
    fun attach(sessionId: Int) {
        if (sessionId == 0) return
        release()
        try {
            equalizer = Equalizer(0, sessionId)
            bassBoost = BassBoost(0, sessionId)
            val e = equalizer!!
            _state.update {
                it.copy(
                    attached = true,
                    presetNames = List(e.numberOfPresets.toInt()) { i -> e.getPresetName(i.toShort()) },
                    bandCount = e.numberOfBands.toInt(),
                    minLevel = e.bandLevelRange[0],
                    maxLevel = e.bandLevelRange[1],
                    bandLevels = List(e.numberOfBands.toInt()) { b -> e.getBandLevel(b.toShort()) }
                )
            }
            if (savedBandLevels.isNotEmpty()) {
                savedBandLevels.forEachIndexed { band, level ->
                    runCatching { e.setBandLevel(band.toShort(), level) }
                }
                _state.update { s ->
                    s.copy(
                        presetIndex = -1,
                        bandLevels = List(e.numberOfBands.toInt()) { b -> e.getBandLevel(b.toShort()) }
                    )
                }
            }
            applyDesired()
        } catch (e: Exception) {
            _state.update { it.copy(attached = false) }
        }
    }

    /** Gespeicherte Bandpegel werden beim Attach auf die Audio-Session angewendet. */
    fun setSavedBandLevels(levels: List<Short>) {
        savedBandLevels = levels
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        applyDesired()
    }

    fun setPreset(index: Int) {
        _state.update { it.copy(presetIndex = index) }
        equalizer?.let {
            try {
                if (index >= 0) it.usePreset(index.toShort())
                _state.update { s ->
                    s.copy(bandLevels = List(it.numberOfBands.toInt()) { b -> it.getBandLevel(b.toShort()) })
                }
            } catch (e: Exception) {
                // ungültiges Preset ignorieren
            }
        }
    }

    fun setBandLevel(band: Int, level: Short) {
        equalizer?.let {
            try {
                it.setBandLevel(band.toShort(), level)
                _state.update { s ->
                    s.copy(
                        presetIndex = -1,
                        bandLevels = s.bandLevels.toMutableList().also { l -> if (band in l.indices) l[band] = level }
                    )
                }
            } catch (e: Exception) {
                // ignorieren
            }
        }
    }

    fun setBass(strength: Int) {
        _state.update { it.copy(bassStrength = strength.coerceIn(0, 1000)) }
        applyDesired()
    }

    private fun applyDesired() {
        val s = _state.value
        try {
            equalizer?.enabled = s.enabled
            bassBoost?.apply {
                enabled = s.enabled && s.bassStrength > 0
                setStrength(s.bassStrength.toShort())
            }
        } catch (e: Exception) {
            // AudioEffect kann auf manchen Geräten gesperrt sein
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        _state.update { it.copy(attached = false) }
    }
}
