package com.clefplay.core

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * A progress bar whose played part ripples while music plays.
 * Tap or drag it on a phone; press left or right on a TV remote to jump 10 seconds.
 */
@Composable
fun WaveSeekBar(positionMs: Long, durationMs: Long, playing: Boolean, modifier: Modifier = Modifier, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    var focused by remember { mutableStateOf(false) }
    val duration = durationMs.coerceAtLeast(1)
    val played by animateFloatAsState(
        (positionMs.toFloat() / duration).coerceIn(0f, 1f), tween(500, easing = LinearEasing), label = "played",
    )
    val swell by animateFloatAsState(if (playing && dragging == null) 1f else 0f, tween(400), label = "swell")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "phase",
    )
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val light = lerp(accent, ink, 0.45f)
    val seek by rememberUpdatedState(onSeek)
    val total by rememberUpdatedState(duration)

    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(36.dp)
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { event ->
                    val step = when (event.key) {
                        Key.DirectionLeft -> -10_000L
                        Key.DirectionRight -> 10_000L
                        else -> 0L
                    }
                    if (step != 0L && event.type == KeyEventType.KeyDown) seek((positionMs + step).coerceIn(0L, duration))
                    step != 0L
                }
                .focusable()
                .pointerInput(Unit) {
                    detectTapGestures { seek(((it.x / size.width).coerceIn(0f, 1f) * total).toLong()) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { seek((it * total).toLong()) }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        change.consume()
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
        ) {
            val edge = 10.dp.toPx()
            val middle = size.height / 2
            val end = edge + (size.width - 2 * edge) * (dragging ?: played)
            val active = focused || dragging != null
            val thickness = (if (active) 7.dp else 5.dp).toPx()
            val waveLength = 30.dp.toPx()
            val waveHeight = 4.dp.toPx() * swell
            fun waveY(x: Float) = middle + sin((x - edge) / waveLength * 2 * PI.toFloat() - phase) * waveHeight

            drawLine(ink.copy(alpha = 0.2f), Offset(end, middle), Offset(size.width - edge, middle), thickness, StrokeCap.Round)
            val wave = Path()
            var x = edge
            wave.moveTo(x, waveY(x))
            while (x < end) {
                x = min(x + 4f, end)
                wave.lineTo(x, waveY(x))
            }
            drawPath(
                wave,
                Brush.horizontalGradient(listOf(accent, light), startX = edge, endX = end + 1f),
                style = Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val thumb = Offset(end, waveY(end))
            if (active) drawCircle(accent.copy(alpha = 0.35f), 17.dp.toPx(), thumb)
            drawCircle(ink, (if (active) 10.dp else 7.dp).toPx(), thumb)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = dragging?.let { (it * duration).toLong() } ?: positionMs
            Text(formatTime(shown), style = MaterialTheme.typography.bodySmall)
            Text(formatTime(durationMs), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A round button that turns white and grows when a remote is on it. */
@Composable
fun RoundButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    filled: Boolean = false,
    tint: Color = Color.Unspecified,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val background = when {
        focused && filled -> MaterialTheme.colorScheme.primary
        focused || filled -> MaterialTheme.colorScheme.onSurface
        else -> Color.Transparent
    }
    val content = when {
        focused || filled -> MaterialTheme.colorScheme.surface
        tint == Color.Unspecified -> MaterialTheme.colorScheme.onSurface
        else -> tint
    }
    Box(
        modifier
            .graphicsLayer {
                val scale = if (focused) 1.12f else 1f
                scaleX = scale
                scaleY = scale
            }
            .size(size)
            .clip(CircleShape)
            .background(background)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(size * 0.58f), tint = content)
        if (loading) CircularProgressIndicator(Modifier.size(size - 4.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
    }
}
