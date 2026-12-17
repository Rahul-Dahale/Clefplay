package com.clefplay.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.Repo

@Composable
fun LibraryScreen(onDest: (Dest) -> Unit) {
    val liked by Repo.liked.collectAsState(); val playlists by Repo.playlists.collectAsState(); val downloaded by Repo.downloaded.collectAsState()
    val songs by Repo.songs.collectAsState(); val recent by Repo.recent.collectAsState()
    var creating by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        OfflineBanner()
        Header("Library") { IconButton({ creating = true }) { Icon(Icons.Filled.Add, "New playlist") } }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item { LibRow(Icons.Filled.Favorite, "Liked songs", "${songs.count { it.id in liked }} songs", true) { onDest(Dest.Liked) } }
            item { LibRow(Icons.Filled.DownloadDone, "Downloads", "${downloaded.size} songs saved on this device") { onDest(Dest.Downloads) } }
            item { LibRow(Icons.Filled.History, "Recently played", "${recent.size} songs") { onDest(Dest.Recent) } }
            item { LibRow(Icons.Filled.LibraryMusic, "All songs", "${songs.size} songs") { onDest(Dest.AllSongs) } }
            item { SectionLabel("Playlists") }
            if (playlists.isEmpty()) item { Empty("No playlists yet. Tap + to create one, or add a song from its ⋮ menu.") }
            items(playlists) { p -> LibRow(Icons.Filled.QueueMusic, p.name, "${p.songIds.size} songs") { onDest(Dest.Playlist(p.id)) } }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { creating = false }, title = { Text("New playlist") },
            text = { OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true) },
            confirmButton = { Button({ if (name.isNotBlank()) { Repo.createPlaylist(name); creating = false } }) { Text("Create") } },
            dismissButton = { TextButton({ creating = false }) { Text("Cancel") } })
    }
}

@Composable
private fun LibRow(icon: ImageVector, title: String, sub: String, accent: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(if (accent) Red else Surface2), Alignment.Center) { Icon(icon, null, tint = androidx.compose.ui.graphics.Color.White) }
        Spacer(Modifier.width(14.dp))
        Column { Text(title, fontWeight = FontWeight.SemiBold); Text(sub, color = TextSub, fontSize = 13.sp) }
    }
