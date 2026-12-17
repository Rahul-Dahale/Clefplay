package com.clefplay.player

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode { SYSTEM, DARK, LIGHT }

val DefaultAccent = Color(0xFFF2394B)   // the coral red of the Clefplay logo

/**
 * The look of the app. Every colour below reads from here, so changing the mode or the
 * colours of the playing song updates the whole app at once.
 */
object Look {
    var mode by mutableStateOf(ThemeMode.SYSTEM)
    var systemDark by mutableStateOf(true)
    /** When on, the accent and background take their colours from the cover of the song that is playing. */
    var albumColors by mutableStateOf(true)
    var accent by mutableStateOf(DefaultAccent)
    /** The dominant colour of the current cover. It tints the background. Null means no tint. */
    var tint by mutableStateOf<Color?>(null)

    val dark: Boolean get() = when (mode) { ThemeMode.SYSTEM -> systemDark; ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("clefplay", Context.MODE_PRIVATE)
        mode = runCatching { ThemeMode.valueOf(p.getString("theme", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
        albumColors = p.getBoolean("albumColors", true)
    }

    fun setMode(ctx: Context, m: ThemeMode) {
        mode = m
        ctx.getSharedPreferences("clefplay", Context.MODE_PRIVATE).edit().putString("theme", m.name).apply()
    }

    fun setAlbumColors(ctx: Context, on: Boolean) {
        albumColors = on
        if (!on) { accent = DefaultAccent; tint = null }
        ctx.getSharedPreferences("clefplay", Context.MODE_PRIVATE).edit().putBoolean("albumColors", on).apply()
    }
}

private fun tinted(base: Color, amount: Float): Color = Look.tint?.let { lerp(base, it, amount) } ?: base

val Red: Color get() = Look.accent
val RedSoft: Color get() = lerp(Look.accent, Color.White, if (Look.dark) 0.2f else 0f)
/** A soft wash of the accent colour, used behind the player and the sign-in screen. */
val Haze: Color get() = lerp(Bg, Look.accent, if (Look.dark) 0.35f else 0.18f)
val Bg: Color get() = if (Look.dark) tinted(Color(0xFF0C101B), 0.22f) else tinted(Color(0xFFF5F7FB), 0.14f)
val Surface1: Color get() = if (Look.dark) tinted(Color(0xFF161B28), 0.2f) else tinted(Color(0xFFFFFFFF), 0.1f)
val Surface2: Color get() = if (Look.dark) tinted(Color(0xFF222836), 0.2f) else tinted(Color(0xFFE6EBF3), 0.1f)
val TextMain: Color get() = if (Look.dark) Color(0xFFF2F4F8) else Color(0xFF121622)
val TextSub: Color get() = if (Look.dark) Color(0xFF9AA3B5) else Color(0xFF5B6478)

private fun schemeFor(dark: Boolean): ColorScheme =
    if (dark) darkColorScheme(
        primary = Red, onPrimary = Color.White, secondary = RedSoft, onSecondary = Color.White,
        background = Bg, onBackground = TextMain, surface = Surface1, onSurface = TextMain,
        surfaceVariant = Surface2, onSurfaceVariant = TextSub, outline = Color(0xFF3A4256),
        primaryContainer = lerp(Bg, Red, 0.35f), onPrimaryContainer = Color.White,
        secondaryContainer = lerp(Bg, Red, 0.35f), onSecondaryContainer = Color.White,
        surfaceContainerLowest = Bg, surfaceContainerLow = Surface1, surfaceContainer = Surface1,
        surfaceContainerHigh = Surface2, surfaceContainerHighest = Surface2
    ) else lightColorScheme(
        primary = Red, onPrimary = Color.White, secondary = RedSoft, onSecondary = Color.White,
        background = Bg, onBackground = TextMain, surface = Surface1, onSurface = TextMain,
        surfaceVariant = Surface2, onSurfaceVariant = TextSub, outline = Color(0xFFB8C0CF),
        primaryContainer = lerp(Color.White, Red, 0.2f), onPrimaryContainer = TextMain,
        secondaryContainer = lerp(Color.White, Red, 0.2f), onSecondaryContainer = TextMain,
        surfaceContainerLowest = Bg, surfaceContainerLow = Surface1, surfaceContainer = Surface1,
        surfaceContainerHigh = Surface2, surfaceContainerHighest = Surface2
    )

@Composable
fun ClefTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    val systemDark = isSystemInDarkTheme()
    SideEffect { Look.systemDark = systemDark }
    val dark = Look.dark
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) { val c = WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !dark; c.isAppearanceLightNavigationBars = !dark }
    }
    MaterialTheme(colorScheme = schemeFor(dark), content = content)
}
