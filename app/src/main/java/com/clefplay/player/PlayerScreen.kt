package com.clefplay.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.clefplay.core.Cover
import com.clefplay.core.Library
import com.clefplay.core.LyricLine
import com.clefplay.core.Lyrics
import com.clefplay.core.PlayerClient
import com.clefplay.core.PlayerUi
import com.clefplay.core.RoundButton
import com.clefplay.core.Song
import com.clefplay.core.WaveSeekBar
import dev.chrisbanes.haze.HazeState

@Composable
fun MiniPlayer(haze: HazeState, onOpen: () -> Unit) {
    val ui by PlayerClient.ui.collectAsState()
    val song = ui.song ?: return
    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).glass(haze, RoundedCornerShape(36.dp)).clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(song.cover, Modifier.size(48.dp), 24.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = PlayerClient::toggle) { Icon(if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause") }
            IconButton(onClick = PlayerClient::next) { Icon(Icons.Filled.SkipNext, "Next") }
        }
        val progress = if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp))
    }
}

@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val ui by PlayerClient.ui.collectAsState()
    var view by remember { mutableIntStateOf(SONG) }
    val song = ui.song ?: return
    val lyrics by produceState<List<LyricLine>?>(null, song.id) {
        value = null
        value = Lyrics.find(song)
    }
    BackHandler(enabled = view != SONG) { view = SONG }

    // A Surface, so taps do not fall through to the screen underneath.
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.primaryContainer,
                        0.75f to MaterialTheme.colorScheme.surface,
                    )
                )
                .systemBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (view == SONG) onClose() else view = SONG }) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Close")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val heading = when (view) {
                        QUEUE -> "UP NEXT"
                        LYRICS -> "LYRICS"
                        else -> "NOW PLAYING"
                    }
                    Text(heading, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
                    Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                }
                SleepMenu()
            }
            if (view == SONG) {
                SongView(ui, song, lyrics, onQueue = { view = QUEUE }, onLyrics = { view = LYRICS })
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (view == QUEUE) Queue(ui) else LyricsView(lyrics, ui.positionMs)
                }
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    WaveSeekBar(ui.positionMs, ui.durationMs, ui.playing, onSeek = PlayerClient::seekTo)
                    Transport(ui)
                }
            }
        }
    }
}

private const val SONG = 0
private const val QUEUE = 1
private const val LYRICS = 2

/**
 * Large artwork that shrinks into a small one beside the title as the page scrolls up,
 * so it stays on screen with the controls and lyrics below it.
 */
@Composable
private fun SongView(ui: PlayerUi, song: Song, lyrics: List<LyricLine>?, onQueue: () -> Unit, onLyrics: () -> Unit) {
    val liked by Library.liked.collectAsState()
    val isLiked = liked.any { it.id == song.id }
    // The cover shrinks a little while paused.
    val scale by animateFloatAsState(if (ui.playing) 1f else 0.9f, tween(450), label = "cover")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val small = 56.dp
        val big = min(width - 48.dp, maxHeight * 0.5f)
        val range = with(LocalDensity.current) { (big - small + 24.dp).toPx() }.coerceAtLeast(1f)
        var scrolled by remember { mutableFloatStateOf(0f) }
        val connection = remember(range) {
            object : NestedScrollConnection {
                // Scrolling up shrinks the cover first; scrolling down grows it last.
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (available.y < 0) move(available.y) else Offset.Zero

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (available.y > 0) move(available.y) else Offset.Zero

                private fun move(dy: Float): Offset {
                    val next = (scrolled - dy).coerceIn(0f, range)
                    val used = scrolled - next
                    scrolled = next
                    return Offset(0f, used)
                }
            }
        }
        val t = (scrolled / range).coerceIn(0f, 1f)
        val size = lerp(big, small, t)

        Column(Modifier.fillMaxSize().nestedScroll(connection)) {
            Box(Modifier.fillMaxWidth().height(lerp(big + 32.dp, small + 16.dp, t))) {
                Box(
                    Modifier.offset(x = lerp((width - big) / 2, 24.dp, t), y = lerp(16.dp, 8.dp, t)).size(size)
                        .pointerInput(Unit) {
                            var moved = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { moved = 0f },
                                onDragEnd = {
                                    if (moved < -100f) PlayerClient.next()
                                    if (moved > 100f) PlayerClient.previous()
                                },
                            ) { _, amount -> moved += amount }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .shadow(lerp(28.dp, 6.dp, t), RoundedCornerShape(lerp(22.dp, 12.dp, t)))
                ) {
                    Crossfade(song.cover, animationSpec = tween(500), label = "art") { url ->
                        Cover(url, Modifier.fillMaxSize(), lerp(22.dp, 12.dp, t), sharp = true)
                    }
                }
                // The title appears beside the small cover.
                Column(
                    Modifier.align(Alignment.CenterStart).padding(start = 96.dp, end = 24.dp)
                        .graphicsLayer { alpha = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                ) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.ExtraBold)
                    Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { Library.toggleLike(song) }) {
                        Icon(
                            if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                            tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    SongMenu(song)
                }
                WaveSeekBar(ui.positionMs, ui.durationMs, ui.playing, Modifier.padding(top = 10.dp), onSeek = PlayerClient::seekTo)
                Transport(ui)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onLyrics) { Text("Lyrics") }
                    TextButton(onClick = onQueue) { Text("Up next") }
                }
                LyricsCard(lyrics, ui.positionMs, onLyrics)
            }
        }
    }
}

@Composable
private fun Transport(ui: PlayerUi) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        RoundButton(Icons.Filled.Shuffle, "Shuffle", tint = if (ui.shuffle) on else off, onClick = PlayerClient::toggleShuffle)
        RoundButton(Icons.Filled.SkipPrevious, "Previous", size = 60.dp, onClick = PlayerClient::previous)
        RoundButton(
            if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause",
            size = 76.dp, filled = true, loading = ui.buffering, onClick = PlayerClient::toggle,
        )
        RoundButton(Icons.Filled.SkipNext, "Next", size = 60.dp, onClick = PlayerClient::next)
        RoundButton(
            if (ui.repeat == 1) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat",
            tint = if (ui.repeat != 0) on else off, onClick = PlayerClient::cycleRepeat,
        )
    }
}

@Composable
private fun LyricsCard(lines: List<LyricLine>?, positionMs: Long, onOpen: () -> Unit) {
    if (lines.isNullOrEmpty()) return
    val active = lines.indexOfLast { it.timeMs >= 0 && it.timeMs <= positionMs }.coerceAtLeast(0)
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 32.dp).clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).clickable(onClick = onOpen).padding(20.dp)
    ) {
        Text("Lyrics", fontWeight = FontWeight.Bold)
        AnimatedContent(
            targetState = active,
            transitionSpec = { (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut()) },
            label = "preview",
        ) { from ->
            Column {
                lines.drop(from).take(6).forEachIndexed { i, line ->
                    Text(
                        line.text,
                        Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = ink.copy(alpha = if (i == 0) 1f else 0.45f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepMenu() {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.Timer, "Sleep timer") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(0, 15, 30, 60).forEach { minutes ->
                val label = if (minutes == 0) "Timer off" else "Stop in $minutes minutes"
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        PlayerClient.sleepIn(minutes)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun Queue(ui: PlayerUi) {
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(ui.queue) { i, song ->
            Box(Modifier.background(if (i == ui.index) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)) {
                SongRow(song) { PlayerClient.jumpTo(i) }
            }
        }
    }
}
