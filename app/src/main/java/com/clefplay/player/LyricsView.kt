package com.clefplay.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clefplay.core.LyricLine
import com.clefplay.core.PlayerClient
import kotlin.math.abs
import kotlin.math.min

/**
 * Lyrics where the current line fills with colour as it is sung, springs forward and glows,
 * while the lines around it shrink, fade and blur.
 */
@Composable
fun LyricsView(lines: List<LyricLine>?, positionMs: Long) {
    if (lines == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingDots() }
        return
    }
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("No lyrics found") }
        return
    }
    val synced = lines.any { it.timeMs >= 0 }
    val active = if (synced) lines.indexOfLast { it.timeMs <= positionMs } else -1
    val state = rememberLazyListState()
    LaunchedEffect(active) { if (active >= 0) state.animateScrollToItem(active) }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(start = 24.dp, end = 40.dp, top = if (synced) 120.dp else 16.dp, bottom = 280.dp),
    ) {
        itemsIndexed(lines) { i, line ->
            var progress = 0f
            if (i == active) {
                val end = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4000)
                progress = ((positionMs - line.timeMs + 500).toFloat() / (end - line.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            LyricRow(line, if (synced) i - active else 0, synced, progress)
        }
    }
}

@Composable
private fun LyricRow(line: LyricLine, distance: Int, synced: Boolean, progress: Float) {
    val current = synced && distance == 0
    val scale by animateFloatAsState(
        if (current || !synced) 1f else 0.84f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow), label = "scale",
    )
    val fade by animateFloatAsState(
        if (current || !synced) 1f else (0.6f - 0.08f * abs(distance)).coerceAtLeast(0.2f), tween(350), label = "fade",
    )
    val soft by animateDpAsState(if (current || !synced) 0.dp else (min(abs(distance), 4) * 0.8f).dp, tween(350), label = "blur")
    val shift by animateDpAsState(if (current) 6.dp else 0.dp, spring(dampingRatio = 0.5f), label = "shift")
    val sung by animateFloatAsState(progress, tween(if (current) 500 else 0, easing = LinearEasing), label = "sung")

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)

    Box(
        Modifier.fillMaxWidth()
            .clickable(enabled = line.timeMs >= 0) { PlayerClient.seekTo(line.timeMs) }
            .padding(vertical = 10.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = fade
                translationX = shift.toPx()
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .blur(soft, BlurredEdgeTreatment.Unbounded)
    ) {
        Text(line.text, style = style, color = if (current) ink.copy(alpha = 0.3f) else ink, onTextLayout = { layout = it })
        if (current) {
            // A bright copy on top, uncovered line by line from the left.
            Text(
                line.text,
                Modifier.drawWithContent {
                    val text = layout ?: return@drawWithContent
                    val widths = (0 until text.lineCount).map { text.getLineRight(it) - text.getLineLeft(it) }
                    var left = widths.sum() * sung
                    widths.forEachIndexed { i, width ->
                        val filled = left.coerceIn(0f, width)
                        if (filled > 0f) clipRect(
                            left = text.getLineLeft(i), top = text.getLineTop(i),
                            right = text.getLineLeft(i) + filled, bottom = text.getLineBottom(i),
                        ) { this@drawWithContent.drawContent() }
                        left -= width
                    }
                },
                style = style.copy(shadow = Shadow(accent.copy(alpha = 0.7f), blurRadius = 28f)),
                color = accent,
            )
        }
    }
}

@Composable
private fun LoadingDots() {
    val step = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(3) { i ->
            val size by step.animateFloat(
                0.4f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 140), RepeatMode.Reverse), label = "dot",
            )
            Box(
                Modifier.size(14.dp).graphicsLayer {
                    scaleX = size
                    scaleY = size
                }.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}
