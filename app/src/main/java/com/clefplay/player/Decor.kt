package com.clefplay.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Soft colour glows and thin wave lines behind every screen. They use the accent colour and sit under the content. */
@Composable
fun Decor(modifier: Modifier = Modifier) {
    val accent = Red
    val glow = if (Look.dark) 0.30f else 0.14f
    val line = if (Look.dark) 0.16f else 0.12f
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val topRight = Offset(w * 0.95f, h * 0.02f)
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = glow), Color.Transparent), center = topRight, radius = w * 0.75f), size = size)
        val bottomLeft = Offset(w * 0.05f, h * 0.98f)
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = glow * 0.7f), Color.Transparent), center = bottomLeft, radius = w * 0.6f), size = Size(w, h))
        for (i in 0 until 4) {
            val y = h * (0.52f + i * 0.13f)
            val amp = h * (0.025f + i * 0.007f)
            val path = Path().apply {
                moveTo(-20f, y)
                cubicTo(w * 0.25f, y - amp, w * 0.6f, y + amp, w + 20f, y - amp * 0.5f)
            }
            drawPath(path, accent.copy(alpha = line * (1f - i * 0.18f)), style = Stroke(width = 1.4.dp.toPx()))
        }
    }
}
