package com.clefplay.player

import androidx.compose.foundation.clickable
import kotlin.math.sin
import kotlin.math.abs
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clefplay.core.Cover
import com.clefplay.core.Library
import com.clefplay.core.PlayerClient
import com.clefplay.core.Song

@Composable
fun SongRow(song: Song, onClick: () -> Unit) {
    val downloads by Library.downloads.collectAsState()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Cover(song.cover, Modifier.size(52.dp), 8.dp)
            NowPlayingBars(song.id)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (downloads.any { it.id == song.id }) Icon(Icons.Filled.DownloadDone, "Downloaded", Modifier.size(18.dp))
        SongMenu(song)
    }
}

@Composable
fun SongMenu(song: Song) {
    var expanded by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val liked by Library.liked.collectAsState()
    val downloads by Library.downloads.collectAsState()
    val downloading by Library.downloading.collectAsState()

    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "More") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val close = { expanded = false }
            MenuItem("Play next", close) { PlayerClient.playNext(song) }
            MenuItem("Add to queue", close) { PlayerClient.addToQueue(song) }
            MenuItem(if (liked.any { it.id == song.id }) "Remove from liked" else "Like", close) { Library.toggleLike(song) }
            MenuItem("Add to playlist", close) { choosing = true }
            when {
                downloads.any { it.id == song.id } -> MenuItem("Remove download", close) { Library.removeDownload(song.id) }
                song.id in downloading -> MenuItem("Downloading…", close) {}
                else -> MenuItem("Download", close) { Library.download(song) }
            }
        }
    }
    if (choosing) PlaylistDialog(song) { choosing = false }
}

@Composable
private fun MenuItem(label: String, close: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            close()
            action()
        }
    )
}

/** Creates a playlist, or adds [song] to one. */
@Composable
fun PlaylistDialog(song: Song?, onDone: () -> Unit) {
    val playlists by Library.playlists.collectAsState()
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (song == null) "New playlist" else "Add to playlist") },
        text = {
            Column {
                if (song != null) playlists.forEach { list ->
                    TextButton(onClick = { Library.addToPlaylist(list.id, song); onDone() }) { Text(list.name) }
                }
                OutlinedTextField(name, { name = it }, label = { Text("New playlist name") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { Library.createPlaylist(name.trim(), song); onDone() }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** Dancing bars over the cover of the song that is playing. */
@Composable
private fun NowPlayingBars(id: String) {
    val state by remember(id) {
        PlayerClient.ui.map { if (it.song?.id == id) it.playing else null }.distinctUntilChanged()
    }.collectAsState(null)
    val playing = state ?: return
    val phase by rememberInfiniteTransition(label = "bars").animateFloat(
        0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase",
    )
    val colour = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(14.dp)) {
        val width = size.width / 5
        for (i in 0..2) {
            val level = if (playing) 0.35f + 0.65f * abs(sin(phase + i * 1.3f)) else 0.3f
            drawRoundRect(
                colour,
                topLeft = Offset(i * width * 2, size.height * (1 - level)),
                size = Size(width, size.height * level),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }
}
