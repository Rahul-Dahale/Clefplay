package com.clefplay.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clefplay.core.Library
import com.clefplay.core.PlayerClient

@Composable
fun LibraryScreen() {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val liked by Library.liked.collectAsState()
    val recent by Library.recent.collectAsState()
    val downloads by Library.downloads.collectAsState()
    val playlists by Library.playlists.collectAsState()
    val colours by Library.coverColours.collectAsState()
    val theme by Library.themeMode.collectAsState()

    val current = selected
    if (current != null) {
        BackHandler { selected = null }
        val playlist = playlists.firstOrNull { it.id == current }
        val title = when (current) {
            "liked" -> "Liked songs"
            "recent" -> "Recently played"
            "downloads" -> "Downloads"
            else -> playlist?.name.orEmpty()
        }
        val songs = when (current) {
            "liked" -> liked
            "recent" -> recent
            "downloads" -> downloads
            else -> playlist?.songs.orEmpty()
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
            item {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selected = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    if (playlist != null) IconButton(onClick = { Library.deletePlaylist(playlist.id); selected = null }) {
                        Icon(Icons.Filled.Delete, "Delete playlist")
                    }
                }
            }
            if (songs.isEmpty()) item { Text("Nothing here yet", Modifier.padding(32.dp)) }
            itemsIndexed(songs) { i, song -> SongRow(song) { PlayerClient.play(songs, i) } }
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
        item { SectionTitle("Library") }
        items(
            listOf(
                Triple("liked", "Liked songs", Icons.Filled.Favorite),
                Triple("recent", "Recently played", Icons.Filled.History),
                Triple("downloads", "Downloads", Icons.Filled.Download),
            )
        ) { (key, label, icon) ->
            ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(icon, null) }, modifier = Modifier.clickable { selected = key })
        }
        item { SectionTitle("Playlists") }
        items(playlists) { list ->
            ListItem(
                headlineContent = { Text(list.name) },
                supportingContent = { Text("${list.songs.size} songs") },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                modifier = Modifier.clickable { selected = list.id },
            )
        }
        item {
            ListItem(headlineContent = { Text("New playlist") }, leadingContent = { Icon(Icons.Filled.Add, null) },
                modifier = Modifier.clickable { creating = true })
        }
        item { SectionTitle("Settings") }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("System", "Light", "Dark").forEachIndexed { i, label ->
                    FilterChip(selected = theme == i, onClick = { Library.setThemeMode(i) }, label = { Text(label) })
                }
            }
        }
        item {
            ListItem(
                headlineContent = { Text("Cover art colours") },
                supportingContent = { Text("Colour the app to match the song") },
                trailingContent = { Switch(colours, { Library.setCoverColours(it) }) },
            )
        }
    }
    if (creating) PlaylistDialog(null) { creating = false }
}
