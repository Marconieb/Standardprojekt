package com.example.playlistsync.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.playlistsync.storage.CoverStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache

/**
 * Touch-Feedback wie bei Apple: beim Druecken schrumpft das Element leicht
 * (zusaetzlich zum Material-Ripple). Gibt den aktuellen Skalierungsfaktor.
 */
@Composable
fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pressScale"
    )
    return scale
}

enum class AppleButtonStyle { Primary, Secondary }

/** Pill-Button im Apple-Web-Stil mit Press-Feedback. */
@Composable
fun AppleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AppleButtonStyle = AppleButtonStyle.Primary,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val container = when (style) {
        AppleButtonStyle.Primary -> MaterialTheme.colorScheme.primary
        AppleButtonStyle.Secondary -> MaterialTheme.colorScheme.surfaceVariant
    }
    val content = when (style) {
        AppleButtonStyle.Primary -> MaterialTheme.colorScheme.onPrimary
        AppleButtonStyle.Secondary -> MaterialTheme.colorScheme.onSurface
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Zentrierte Sektions-Ueberschrift mit Untertrennung - wie die Produkt-
 * Sektionen auf apple.com: grosser Titel, kurze Subline, dann ein Divider.
 */
@Composable
fun AppleSectionHeader(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private val coverCache = LruCache<String, Bitmap>(60)

/**
 * Kleines Cover-Bild (z. B. YouTube-Thumbnail) mit In-Memory-Cache.
 * Ohne URL/Netz erscheint ein neutraler Platzhalter.
 */
@Composable
fun CoverThumb(url: String?, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf(url?.let { coverCache.get(it) }) }
    LaunchedEffect(url) {
        if (url != null && bitmap == null) {
            bitmap = withContext(Dispatchers.IO) {
                coverCache.get(url) ?: runCatching {
                    when {
                        // Cover aus dem Musikordner (Sidecar-Datei).
                        url.startsWith("file://") -> {
                            val path = Uri.parse(url).path ?: return@runCatching null
                            val file = File(path)
                            if (file.exists()) CoverStorage.decodeScaled(file) else null
                        }
                        // MediaStore-Album-Cover oder SAF-Dokument.
                        url.startsWith("content://") -> {
                            context.contentResolver.openInputStream(Uri.parse(url))?.use { input ->
                                val bytes = input.readBytes()
                                CoverStorage.decodeScaled(bytes)
                            }
                        }
                        // Online-Cover (z. B. YouTube-Thumbnail), falls noch kein lokales vorliegt.
                        url.startsWith("http://") || url.startsWith("https://") -> {
                            val conn = URL(url).openConnection() as HttpURLConnection
                            conn.connectTimeout = 8_000
                            conn.readTimeout = 8_000
                            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                            conn.disconnect()
                            bmp
                        }
                        else -> {
                            val file = File(url)
                            if (file.exists()) CoverStorage.decodeScaled(file) else null
                        }
                    }
                }.getOrNull()?.also { coverCache.put(url, it) }
            }
        }
    }
    val shape = RoundedCornerShape(8.dp)
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape)
        )
    } else {
        Box(modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.outlineVariant))
    }
}
