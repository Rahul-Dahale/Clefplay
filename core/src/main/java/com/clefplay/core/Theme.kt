package com.clefplay.core

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest

private val DefaultAccent = Color(0xFF8ECAE6)
private val Night = Color(0xFF0F1013)

@Composable
fun isDarkTheme(): Boolean {
    val mode by Library.themeMode.collectAsState()
    return mode == 2 || (mode == 0 && isSystemInDarkTheme())
}

/** The app's colours follow the cover of the song that is playing. */
@Composable
fun ClefTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val ui by PlayerClient.ui.collectAsState()
    val enabled by Library.coverColours.collectAsState()
    val cover = if (enabled) ui.song?.cover.orEmpty() else ""

    val picked by produceState(DefaultAccent, cover) {
        value = if (cover.isBlank()) {
            DefaultAccent
        } else {
            runCatching {
                val request = ImageRequest.Builder(context).data(cover).size(128).allowHardware(false).build()
                val bitmap = (context.imageLoader.execute(request).drawable as BitmapDrawable).bitmap
                val palette = Palette.from(bitmap).generate()
                val rgb = palette.getVibrantColor(palette.getLightVibrantColor(palette.getMutedColor(palette.getDominantColor(0))))
                if (rgb == 0) DefaultAccent else Color(rgb)
            }.getOrDefault(DefaultAccent)
        }
    }
    val dark = forceDark || isDarkTheme()
    // Lift colours on a dark background and deepen them on a light one, so text stays readable.
    val accent by animateColorAsState(
        if (dark) lerp(picked, Color.White, 0.3f) else lerp(picked, Color.Black, 0.4f), tween(700), label = "accent",
    )

    val scheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF101114),
            primaryContainer = lerp(Night, accent, 0.32f),
            onPrimaryContainer = Color.White,
            secondaryContainer = lerp(Night, accent, 0.28f),
            onSecondaryContainer = Color.White,
            background = lerp(Night, accent, 0.05f),
            onBackground = Color(0xFFF2F2F4),
            surface = lerp(Night, accent, 0.05f),
            onSurface = Color(0xFFF2F2F4),
            surfaceVariant = lerp(Color(0xFF1C1E23), accent, 0.08f),
            onSurfaceVariant = Color(0xFFB9BBC2),
            surfaceContainer = lerp(Color(0xFF1B1D22), accent, 0.1f),
            surfaceContainerHigh = lerp(Color(0xFF22252B), accent, 0.1f),
            surfaceContainerHighest = lerp(Color(0xFF2B2F36), accent, 0.1f),
            surfaceContainerLow = lerp(Color(0xFF16181C), accent, 0.08f),
        )
    } else {
        val paper = Color(0xFFFBFAFC)
        val ink = Color(0xFF17181C)
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = lerp(Color.White, accent, 0.2f),
            onPrimaryContainer = ink,
            secondaryContainer = lerp(Color.White, accent, 0.16f),
            onSecondaryContainer = ink,
            background = lerp(paper, accent, 0.03f),
            onBackground = ink,
            surface = lerp(paper, accent, 0.03f),
            onSurface = ink,
            surfaceVariant = lerp(Color(0xFFEDEDF1), accent, 0.08f),
            onSurfaceVariant = Color(0xFF55575F),
            surfaceContainer = lerp(Color(0xFFF2F1F5), accent, 0.07f),
            surfaceContainerHigh = lerp(Color(0xFFECEBF0), accent, 0.07f),
            surfaceContainerHighest = lerp(Color(0xFFE5E4EA), accent, 0.07f),
            surfaceContainerLow = lerp(Color(0xFFF7F6FA), accent, 0.05f),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
