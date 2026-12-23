package com.example.playlistsync.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Markenfarbe (Spotify-Gruen) als Fallback, wenn Dynamic Color nicht verfuegbar ist.
private val AccentGreen = Color(0xFF1DB954)

private val LightColors = lightColorScheme(primary = AccentGreen)
private val DarkColors = darkColorScheme(primary = AccentGreen)

@Composable
fun PlaylistSyncTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    // Material You: ab Android 12 Farben aus dem Wallpaper, sonst Markenfarbe.
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(LocalContext.current)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(LocalContext.current)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
