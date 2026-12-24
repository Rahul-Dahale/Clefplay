package com.clefplay.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/** Frosted glass: blurs what is behind on Android 12 and later, and is nearly solid on older phones. */
@Composable
fun Modifier.glass(haze: HazeState, shape: Shape): Modifier {
    val surface = MaterialTheme.colorScheme.surfaceContainer
    return clip(shape)
        .hazeChild(
            haze,
            HazeStyle(
                backgroundColor = MaterialTheme.colorScheme.background,
                tint = HazeTint(surface.copy(alpha = 0.55f)),
                blurRadius = 28.dp,
                fallbackTint = HazeTint(surface.copy(alpha = 0.95f)),
            ),
        )
        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
}

@Composable
fun GlassNavigationBar(haze: HazeState, selected: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf("Home" to Icons.Filled.Home, "Search" to Icons.Filled.Search, "Library" to Icons.Filled.LibraryMusic)
    Row(
        Modifier.padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 10.dp).fillMaxWidth()
            .glass(haze, CircleShape).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEachIndexed { i, (label, icon) ->
            val on = selected == i
            val fill by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent, label = "fill",
            )
            val tint by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, label = "tint",
            )
            Row(
                Modifier.clip(CircleShape).background(fill).clickable { onSelect(i) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, label, tint = tint)
                AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    Text(label, Modifier.padding(start = 8.dp), color = tint, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
