package com.example.playlistsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Palette nach apple.com (Light) und Apple-Systemfarben (Dark).
private val AppleBlue = Color(0xFF0071E3)
private val AppleBlueDark = Color(0xFF2997FF)
private val AppleInk = Color(0xFF1D1D1F)
private val AppleSecondary = Color(0xFF6E6E73)
private val AppleSection = Color(0xFFF5F5F7)
private val AppleOutline = Color(0xFFD2D2D7)
private val AppleRed = Color(0xFFD70015)

private val AppleLight = lightColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    background = Color.White,
    onBackground = AppleInk,
    surface = Color.White,
    onSurface = AppleInk,
    surfaceVariant = AppleSection,
    onSurfaceVariant = AppleSecondary,
    surfaceContainer = AppleSection,
    outline = AppleOutline,
    outlineVariant = AppleOutline,
    error = AppleRed
)

private val AppleDark = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFF5F5F7),
    surface = Color.Black,
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF1D1D1F),
    onSurfaceVariant = Color(0xFFA1A1A6),
    surfaceContainer = Color(0xFF1D1D1F),
    outline = Color(0xFF424245),
    outlineVariant = Color(0xFF424245),
    error = Color(0xFFFF6961)
)

// Grosse, selbstbewusste Titel wie auf der Apple-Website.
private val AppleTypography = Typography(
    displaySmall = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun PlaylistSyncTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) AppleDark else AppleLight
    MaterialTheme(colorScheme = colors, typography = AppleTypography, content = content)
}
