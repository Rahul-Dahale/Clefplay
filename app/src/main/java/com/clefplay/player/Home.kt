package com.clefplay.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.PlayerClient
import com.clefplay.core.Repo
import com.clefplay.core.Song
import java.util.Calendar

@Composable
fun OfflineBanner() {
    val offline by Repo.offline.collectAsState(); val online by Repo.online.collectAsState()
    if (offline || !online) Row(Modifier.fillMaxWidth().background(Surface2).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.CloudOff, null, tint = TextSub, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
        Text(if (offline) "Offline mode: only your downloads are shown" else "No connection: showing what is saved on this phone", fontSize = 13.sp, color = TextSub)
    }
}

@Composable
fun HomeScreen(onSettings: () -> Unit, onDest: (Dest) -> Unit, onMenu: (Song) -> Unit) {
    val songs by Repo.songs.collectAsState(); val recent by Repo.recent.collectAsState(); val resume by Repo.resume.collectAsState(); val user by Repo.user.collectAsState()
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greet = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
    val recentSongs = recent.mapNotNull { id -> songs.firstOrNull { it.id == id } }
    val newest = songs.sortedByDescending { it.createdAt }.take(15)
    val genres = songs.groupBy { it.genre }.entries.sortedByDescending { it.value.size }.take(5)
    val resumeSong = resume?.let { r -> songs.firstOrNull { it.id == r.songId } }
    Column(Modifier.fillMaxSize()) {
        OfflineBanner()
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(20.dp, 16.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(greet, color = TextSub, fontSize = 14.sp); Text(user?.name?.ifBlank { "there" } ?: "there", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold) }
                    IconButton(onSettings) { Icon(Icons.Filled.Settings, "Settings") }
                }
            }
            if (songs.isEmpty()) item { Empty(if (Repo.offline.value) "No downloads yet. Turn off offline mode or download some songs." else "No music yet. If you are the admin, open the Admin tab to upload songs.") }
            if (resumeSong != null) item {
                Card(Modifier.fillMaxWidth().padding(16.dp, 8.dp).clickable {
                    PlayerClient.play(songs, songs.indexOfFirst { it.id == resumeSong.id }.coerceAtLeast(0), resume?.positionMs ?: 0L)
                }, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Surface2)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(resumeSong, 64.dp, 14.dp); Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) { Text("Continue listening", color = Red, fontSize = 12.sp, fontWeight = FontWeight.Bold); Text(resumeSong.title, fontWeight = FontWeight.Bold, maxLines = 1); Text(resumeSong.artist, color = TextSub, fontSize = 13.sp, maxLines = 1) }
                        Icon(Icons.Filled.PlayArrow, null, tint = Red, modifier = Modifier.size(36.dp))
                    }
                }
            }
            if (recentSongs.isNotEmpty()) item { SongRowSection("Recently played", recentSongs, { onDest(Dest.Recent) }, onMenu) }
            if (newest.isNotEmpty()) item { SongRowSection("Recently added", newest, { onDest(Dest.AllSongs) }, onMenu) }
            genres.forEach { (g, list) -> item { SongRowSection(g, list.take(15), { onDest(Dest.Genre(g)) }, onMenu) } }
        }
    }
}

@Composable
private fun SongRowSection(title: String, list: List<Song>, onAll: () -> Unit, onMenu: (Song) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(16.dp, 16.dp, 16.dp, 8.dp))
            TextButton(onAll) { Text("See all") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list.size) { i -> SongCard(list[i]) { PlayerClient.play(list, i) } }
        }
    }
}
