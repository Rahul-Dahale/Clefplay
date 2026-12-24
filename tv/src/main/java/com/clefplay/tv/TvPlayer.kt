package com.clefplay.tv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.Cover
import com.clefplay.core.Library
import com.clefplay.core.PlayerClient
import com.clefplay.core.RoundButton
import com.clefplay.core.SongCard
import com.clefplay.core.WaveSeekBar
import kotlinx.coroutines.delay

@Composable
fun TvPlayer() {
    val ui by PlayerClient.ui.collectAsState()
    val liked by Library.liked.collectAsState()
    val playFocus = remember { FocusRequester() }
    val song = ui.song

    LaunchedEffect(song != null) {
        if (song != null) {
            delay(100)
            runCatching { playFocus.requestFocus() }
        }
    }

    if (song == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Loading…") }
        return
    }
    val isLiked = liked.any { it.id == song.id }
    val on = MaterialTheme.colorScheme.primary
    val off = Color.White.copy(alpha = 0.6f)

    Box(Modifier.fillMaxSize()) {
        // The cover fills the screen faintly behind everything.
        Crossfade(song.cover, animationSpec = tween(900), label = "backdrop") { url ->
            Cover(url, Modifier.fillMaxSize().alpha(0.3f), 0.dp)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), MaterialTheme.colorScheme.surface)
                )
            )
        )
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp)) {
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.cover, Modifier.fillMaxHeight().aspectRatio(1f).shadow(30.dp, RoundedCornerShape(20.dp)), 20.dp, sharp = true)
                Column(Modifier.weight(1f).padding(start = 40.dp)) {
                    Text("NOW PLAYING", style = MaterialTheme.typography.labelMedium, letterSpacing = 3.sp, color = on)
                    Text(song.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.titleLarge, maxLines = 1, color = off)
                    WaveSeekBar(ui.positionMs, ui.durationMs, ui.playing, Modifier.padding(top = 16.dp), onSeek = PlayerClient::seekTo)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        Alignment.CenterVertically,
                    ) {
                        RoundButton(Icons.Filled.Shuffle, "Shuffle", tint = if (ui.shuffle) on else off, onClick = PlayerClient::toggleShuffle)
                        RoundButton(Icons.Filled.SkipPrevious, "Previous", size = 56.dp, onClick = PlayerClient::previous)
                        RoundButton(
                            if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause",
                            Modifier.focusRequester(playFocus), size = 72.dp, filled = true, loading = ui.buffering,
                            onClick = PlayerClient::toggle,
                        )
                        RoundButton(Icons.Filled.SkipNext, "Next", size = 56.dp, onClick = PlayerClient::next)
                        RoundButton(
                            if (ui.repeat == 1) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat",
                            tint = if (ui.repeat != 0) on else off, onClick = PlayerClient::cycleRepeat,
                        )
                        RoundButton(
                            if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like",
                            tint = if (isLiked) on else off, onClick = { Library.toggleLike(song) },
                        )
                    }
                }
            }
            val upcoming = ui.queue.drop(ui.index + 1).take(6)
            if (upcoming.isNotEmpty()) {
                Text("Up next", Modifier.padding(top = 16.dp, bottom = 8.dp), fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    upcoming.forEachIndexed { i, next ->
                        SongCard(next, 104.dp) { PlayerClient.jumpTo(ui.index + 1 + i) }
                    }
                }
            }
        }
    }
}
