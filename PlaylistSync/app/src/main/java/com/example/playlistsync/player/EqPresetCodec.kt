package com.example.playlistsync.player

import java.util.Locale

/** Reiner Codec fuer benutzerdefinierte EQ-Presets (SharedPreferences-Text). */
object EqPresetCodec {

    /** Format: `Name|level,level,...` je Preset in einer Zeile. */
    fun encode(presets: List<TenBandEqSpec.Preset>): String =
        presets.joinToString("\n") { preset ->
            val name = preset.name.replace("|", " ").replace("\n", " ").trim()
            val levels = TenBandEqSpec.normalizeLevels(preset.levelsMb).joinToString(",")
            "$name|$levels"
        }

    fun decode(raw: String?): List<TenBandEqSpec.Preset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val sep = line.lastIndexOf('|')
            if (sep <= 0 || sep >= line.length - 1) return@mapNotNull null
            val name = line.substring(0, sep).trim().take(40)
            if (name.isEmpty()) return@mapNotNull null
            val levels = line.substring(sep + 1)
                .split(',')
                .mapNotNull { it.trim().toShortOrNull() }
            if (levels.size != TenBandEqSpec.BAND_COUNT) return@mapNotNull null
            TenBandEqSpec.Preset(
                name = name,
                levelsMb = TenBandEqSpec.normalizeLevels(levels)
            )
        }.distinctBy { it.name.lowercase(Locale.ROOT) }
    }
}
