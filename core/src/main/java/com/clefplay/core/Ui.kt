package com.clefplay.core

import androidx.compose.animation.Crossfade
import androidx.compose.ui.composed
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/** [sharp] asks for the largest version of the picture, for big artwork. */
@Composable
fun Cover(url: String, modifier: Modifier = Modifier, corner: Dp = 12.dp, sharp: Boolean = false) {
    var model by remember(url, sharp) { mutableStateOf(if (sharp) sharpCover(url) else url) }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { if (model != url) model = url },
        modifier = modifier.clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

private val videoImage = Regex("""i\.ytimg\.com/vi(?:_webp)?/([^/]+)/""")

fun sharpCover(url: String): String {
    val video = videoImage.find(url)?.groupValues?.get(1)
    return if (video != null) "https://i.ytimg.com/vi/$video/maxresdefault.jpg"
    else url.replace(Regex("=w\\d+-h\\d+"), "=w1080-h1080")
}

/** Fades and slides its content in when it first appears. */
fun Modifier.appear(): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(450)) }
    graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 60f
    }
}

/** A cover with its title, which grows and gets an outline when a remote is on it. */
@Composable
fun SongCard(song: Song, width: Dp, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.width(width)
            .graphicsLayer {
                val scale = if (focused) 1.07f else 1f
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
    ) {
        Cover(
            song.cover,
            Modifier.fillMaxWidth().aspectRatio(1f)
                .border(3.dp, if (focused) accent else Color.Transparent, RoundedCornerShape(12.dp)),
        )
        Text(song.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The large featured banner at the top of Home, cycling through five songs. */
@Composable
fun HeroBanner(
    songs: List<Song>,
    height: Dp,
    modifier: Modifier = Modifier,
    badges: Map<String, String> = emptyMap(),
    playFocus: FocusRequester? = null,
    onPlayed: () -> Unit = {},
) {
    val items = songs.take(5)
    if (items.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    val current = index % items.size
    val song = items[current]
    val liked by Library.liked.collectAsState()
    val isLiked = liked.any { it.id == song.id }

    // Holds still while a button is selected with the remote.
    LaunchedEffect(index, focused, items.size) {
        if (!focused) {
            delay(7000)
            index = (current + 1) % items.size
        }
    }

    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(24.dp))
            .onFocusChanged { focused = it.hasFocus }
            .pointerInput(items.size) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged != 0f) index = (index + if (dragged < 0) 1 else items.size - 1) % items.size },
                ) { _, amount -> dragged += amount }
            }
    ) {
        // The picture drifts slowly closer, then starts again on the next song.
        val zoom = remember { Animatable(1f) }
        LaunchedEffect(current) {
            zoom.snapTo(1f)
            zoom.animateTo(1.1f, tween(8000, easing = LinearEasing))
        }
        Crossfade(song.cover, animationSpec = tween(700), label = "hero") { url ->
            Cover(
                url,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                },
                0.dp, sharp = true,
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color(0xF5000000))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp)) {
            badges[song.id]?.let {
                Text(
                    it,
                    Modifier.padding(bottom = 8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(song.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        PlayerClient.playRadio(song)
                        onPlayed()
                    },
                    modifier = if (playFocus != null) Modifier.focusRequester(playFocus) else Modifier,
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Text("Play")
                }
                Spacer(Modifier.width(10.dp))
                FilledTonalIconButton(onClick = { Library.toggleLike(song) }) {
                    Icon(if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like")
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items.indices.forEach { i ->
                        Box(Modifier.size(if (i == current) 16.dp else 6.dp, 6.dp).clip(CircleShape)
                            .background(if (i == current) Color.White else Color.White.copy(alpha = 0.4f)))
                    }
                }
            }
        }
    }
}
