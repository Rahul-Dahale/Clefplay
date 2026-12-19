@file:OptIn(ExperimentalMaterial3Api::class)
package com.clefplay.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.border
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clefplay.core.Repo
import com.clefplay.core.Song

/** Album art. Shows a music note while there is no picture. */
@Composable
fun Cover(song: Song?, size: Dp, radius: Dp = 10.dp, modifier: Modifier = Modifier) {
    val url = song?.let { Repo.cover(it) }.orEmpty()
    Box(modifier.size(size).clip(RoundedCornerShape(radius)).background(Surface2), Alignment.Center) {
        Icon(Icons.Filled.MusicNote, null, tint = TextSub, modifier = Modifier.size(size / 2.2f))
        if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun SongRow(song: Song, playing: Boolean, onClick: () -> Unit, onMenu: () -> Unit) {
    val downloaded by Repo.downloaded.collectAsState()
    Row(Modifier.fillMaxWidth().pressScale().clickable(onClick = onClick).padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, fontWeight = FontWeight.SemiBold, color = if (playing) Red else TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.id in downloaded) { Icon(Icons.Filled.DownloadDone, null, tint = Red, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
                Text(song.artist, color = TextSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onMenu) { Icon(Icons.Filled.MoreVert, "More", tint = TextSub) }
    }
}

@Composable
fun SongCard(song: Song, onClick: () -> Unit) {
    Column(Modifier.width(140.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(bottom = 4.dp)) {
        Cover(song, 140.dp, 14.dp)
        Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp), fontSize = 14.sp)
        Text(song.artist, color = TextSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(8.dp, 8.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.Filled.ArrowBack, "Back") } else Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun SectionLabel(t: String) = Text(t, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(16.dp, 18.dp, 16.dp, 8.dp))

@Composable
fun Empty(t: String) = Text(t, Modifier.fillMaxWidth().padding(28.dp), color = TextSub)

/** The "…" sheet for a song: like, playlist, queue, download, go to artist or album. */
@Composable
fun SongSheet(song: Song, onClose: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String, String) -> Unit) {
    val liked by Repo.liked.collectAsState(); val downloaded by Repo.downloaded.collectAsState(); val playlists by Repo.playlists.collectAsState()
    var picking by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Row(Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song, 56.dp); Spacer(Modifier.width(12.dp))
                Column { Text(song.title, fontWeight = FontWeight.Bold, maxLines = 1); Text(song.artist, color = TextSub, fontSize = 13.sp) }
            }
            if (!picking) {
                SheetItem(if (song.id in liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (song.id in liked) "Remove from liked songs" else "Add to liked songs") { Repo.toggleLike(song); onClose() }
                SheetItem(Icons.Filled.PlaylistAdd, "Add to playlist") { picking = true }
                SheetItem(Icons.Filled.SkipNext, "Play next") { com.clefplay.core.PlayerClient.playNext(song); onClose() }
                SheetItem(Icons.Filled.QueueMusic, "Add to queue") { com.clefplay.core.PlayerClient.addToQueue(song); onClose() }
                if (song.id in downloaded) SheetItem(Icons.Filled.Delete, "Remove download") { Repo.removeDownload(song); onClose() }
                else SheetItem(Icons.Filled.Download, "Download for offline") { Repo.download(song); onClose() }
                SheetItem(Icons.Filled.Person, "Go to artist") { onClose(); onArtist(song.artist) }
                if (song.album.isNotBlank()) SheetItem(Icons.Filled.Album, "Go to album") { onClose(); onAlbum(song.album, song.artist) }
            } else {
                var name by remember { mutableStateOf("") }
                SheetItem(Icons.Filled.Add, "New playlist") { name = " " }
                if (name.isNotEmpty()) Row(Modifier.padding(16.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name.trimStart(), { name = it.take(40).ifEmpty { " " } }, label = { Text("Playlist name") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton({ if (name.isNotBlank()) { Repo.createPlaylist(name.trim(), song.id); onClose() } }) { Text("Create") }
                }
                playlists.forEach { p -> SheetItem(Icons.Filled.QueueMusic, p.name + if (song.id in p.songIds) "  ✓" else "") { Repo.addToPlaylist(p.id, song.id); onClose() } }
            }
        }
    }
}

@Composable
private fun SheetItem(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TextMain); Spacer(Modifier.width(16.dp)); Text(text)
    }

@Composable
fun <T> Chips(items: List<T>, sel: T, label: (T) -> String, onSel: (T) -> Unit) =
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items.size) { i -> val it = items[i]; FilterChip(selected = it == sel, onClick = { onSel(it) }, label = { Text(label(it)) }, shape = RoundedCornerShape(50)) }
    }

/** Frosted-glass panel: a see-through fill with a light edge, so the background designs show through. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp)): Modifier {
    val dark = Look.dark
    val top = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f)
    val bottom = if (dark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.50f)
    val edge = if (dark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.95f)
    return this.clip(shape).background(Brush.verticalGradient(listOf(top, bottom)))
        .border(1.dp, Brush.verticalGradient(listOf(edge, edge.copy(alpha = 0.04f))), shape)
}
