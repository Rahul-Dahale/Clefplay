@file:OptIn(ExperimentalMaterial3Api::class)
package com.clefplay.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.clefplay.core.Remote
import com.clefplay.core.Repo
import com.clefplay.core.Song

sealed class Dest {
    object Recent : Dest(); object AllSongs : Dest(); object Liked : Dest(); object Downloads : Dest(); object Settings : Dest()
    data class Genre(val name: String) : Dest()
    data class Artist(val name: String) : Dest()
    data class Album(val name: String, val artist: String) : Dest()
    data class Playlist(val id: String) : Dest()
}

@Composable
fun MainScreen() {
    val user by Repo.user.collectAsState(); val notice by Repo.notice.collectAsState()
    val isAdmin = user?.isAdmin == true
    var tab by rememberSaveable { mutableStateOf(0) }
    val stack = remember { mutableStateListOf<Dest>() }
    var showPlayer by remember { mutableStateOf(false) }; var menuSong by remember { mutableStateOf<Song?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(notice) { notice?.let { snack.showSnackbar(it); Repo.notice.value = null } }
    BackHandler(showPlayer) { showPlayer = false }
    BackHandler(!showPlayer && stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }
    BackHandler(!showPlayer && stack.isEmpty() && tab != 0) { tab = 0 }
    val go: (Dest) -> Unit = { stack.add(it) }
    DisposableEffect(Unit) { Remote.start("controller", "Phone"); onDispose { Remote.stop() } }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0, 0, 0, 0), snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column {
                    MiniPlayer { showPlayer = true }
                    NavigationBar(containerColor = Surface1.copy(alpha = if (Look.dark) 0.72f else 0.86f)) {
                        val tabs = buildList<Pair<String, ImageVector>> { add("Home" to Icons.Filled.Home); add("Search" to Icons.Filled.Search); add("Library" to Icons.Filled.LibraryMusic); if (isAdmin) add("Admin" to Icons.Filled.CloudUpload) }
                        tabs.forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(selected = tab == i && stack.isEmpty(), onClick = { stack.clear(); tab = i }, icon = { Icon(icon, label) }, label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, selectedTextColor = Red, indicatorColor = Red, unselectedIconColor = TextSub, unselectedTextColor = TextSub))
                        }
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).statusBarsPadding()) {
                val top = stack.lastOrNull()
                val key: Any = top ?: tab
                AnimatedContent(
                    targetState = key,
                    transitionSpec = {
                        when {
                            // opening a screen from a list: slide in from the right
                            targetState is Dest && initialState !is Dest ->
                                (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 4 }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -it / 6 })
                            // going back: slide in from the left
                            initialState is Dest && targetState !is Dest ->
                                (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { -it / 4 }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { it / 6 })
                            // another screen of a stack or tab: soft crossfade
                            else -> fadeIn(tween(280)) togetherWith fadeOut(tween(160))
                        }
                    }
                ) { target ->
                    if (target is Dest) DestScreen(target, { stack.removeAt(stack.lastIndex) }, go) { menuSong = it }
                    else when (tab) {
                        0 -> HomeScreen({ go(Dest.Settings) }, go) { menuSong = it }
                        1 -> SearchScreen(go) { menuSong = it }
                        2 -> LibraryScreen(go)
                        else -> AdminScreen()
                    }
                }
            }
        }
        AnimatedVisibility(showPlayer, enter = slideInVertically(tween(380)) { it } + fadeIn(tween(380)), exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(300))) { PlayerScreen { showPlayer = false } }
    }
    menuSong?.let { s -> SongSheet(s, { menuSong = null }, { a -> stack.add(Dest.Artist(a)) }, { al, ar -> stack.add(Dest.Album(al, ar)) }) }
}

@Composable
private fun DestScreen(d: Dest, back: () -> Unit, go: (Dest) -> Unit, onMenu: (Song) -> Unit) {
    val songs by Repo.songs.collectAsState(); val all by Repo.allSongs.collectAsState(); val liked by Repo.liked.collectAsState()
    val recent by Repo.recent.collectAsState(); val downloaded by Repo.downloaded.collectAsState(); val playlists by Repo.playlists.collectAsState()
    when (d) {
        Dest.Settings -> SettingsScreen(back)
        Dest.AllSongs -> SongListScreen("All songs", null, songs, back, onMenu)
        Dest.Recent -> SongListScreen("Recently played", null, recent.mapNotNull { id -> songs.firstOrNull { it.id == id } }, back, onMenu, "Play something and it will show up here.")
        Dest.Liked -> SongListScreen("Liked songs", null, songs.filter { it.id in liked }, back, onMenu, "Tap the heart on a song to like it.")
        Dest.Downloads -> SongListScreen("Downloads", "Available without internet", all.filter { it.id in downloaded }, back, onMenu, "Download songs from their ⋮ menu to listen offline.")
        is Dest.Genre -> SongListScreen(d.name, "Genre", songs.filter { it.genre == d.name }, back, onMenu)
        is Dest.Artist -> SongListScreen(d.name, "Artist", songs.filter { it.artist == d.name }, back, onMenu)
        is Dest.Album -> SongListScreen(d.name, "Album · ${d.artist}", songs.filter { it.album == d.name && it.artist == d.artist }, back, onMenu)
        is Dest.Playlist -> {
            val p = playlists.firstOrNull { it.id == d.id }
            if (p == null) { LaunchedEffect(Unit) { back() } } else {
                var rename by remember { mutableStateOf(false) }; var confirm by remember { mutableStateOf(false) }
                SongListScreen(p.name, "Playlist", p.songIds.mapNotNull { id -> songs.firstOrNull { it.id == id } }, back, onMenu, "Add songs from their ⋮ menu.") {
                    IconButton({ rename = true }) { Icon(Icons.Filled.Edit, "Rename") }
                    IconButton({ confirm = true }) { Icon(Icons.Filled.Delete, "Delete playlist") }
                }
                if (rename) { var n by remember { mutableStateOf(p.name) }
                    AlertDialog(onDismissRequest = { rename = false }, title = { Text("Rename playlist") }, text = { OutlinedTextField(n, { n = it.take(40) }, singleLine = true) },
                        confirmButton = { Button({ if (n.isNotBlank()) { Repo.renamePlaylist(p.id, n); rename = false } }) { Text("Save") } }, dismissButton = { TextButton({ rename = false }) { Text("Cancel") } }) }
                if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete “${p.name}”?") }, text = { Text("The songs stay in your library.") },
                    confirmButton = { TextButton({ Repo.deletePlaylist(p.id); confirm = false; back() }) { Text("Delete", color = Red) } }, dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
            }
        }
    }
}
