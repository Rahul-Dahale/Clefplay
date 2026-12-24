package com.clefplay.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clefplay.core.Cover
import com.clefplay.core.Library
import com.clefplay.core.Music
import com.clefplay.core.MusicPage
import com.clefplay.core.PlayerClient
import com.clefplay.core.Song
import com.clefplay.core.appear
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private class Found(val songs: List<Song>, val artists: List<MusicPage>, val albums: List<MusicPage>) {
    val isEmpty get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty()
}

private val filters = listOf("All", "Songs", "Artists", "Albums")
private val ideas = listOf("Top hits", "Hindi songs", "Punjabi songs", "Lofi", "Party songs", "Romantic songs")

@Composable
fun SearchScreen() {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<Found?>(null) }
    var failed by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<MusicPage?>(null) }
    val history by Library.searches.collectAsState()
    val focus = LocalFocusManager.current

    // Searches songs, artists and albums together shortly after typing stops.
    LaunchedEffect(query) {
        failed = false
        found = null
        val q = query.trim()
        if (q.isEmpty()) return@LaunchedEffect
        delay(450)
        runCatching {
            coroutineScope {
                val artists = async { Music.artists(q) }
                val albums = async { Music.albums(q) }
                val songs = runCatching { Music.search(q) }
                val result = Found(songs.getOrDefault(emptyList()), artists.await(), albums.await())
                if (result.isEmpty) songs.getOrThrow()
                result
            }
        }.onSuccess { found = it }.onFailure { failed = true }
    }

    val openPage = { next: MusicPage ->
        Library.searched(query)
        focus.clearFocus()
        page = next
    }
    val play = { song: Song ->
        Library.searched(query)
        focus.clearFocus()
        PlayerClient.playRadio(song)
    }

    val shown = page
    if (shown != null) {
        BackHandler { page = null }
        PageScreen(shown, onBack = { page = null }, onOpen = { page = it })
        return
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Songs, artists, albums") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Clear") }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                Library.searched(query)
                focus.clearFocus()
            }),
        )
        if (query.isNotBlank()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(filters) { i, name -> FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(name) }) }
            }
        }
        val results = found
        val space = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)
        when {
            query.isBlank() -> LazyColumn(Modifier.fillMaxSize(), contentPadding = space) {
                if (history.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent searches", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton(onClick = Library::clearSearches) { Text("Clear") }
                    }
                }
                items(history) { past -> Suggestion(past, true) { query = past } }
                item { SectionTitle("Try") }
                items(ideas) { idea -> Suggestion(idea, false) { query = idea } }
            }
            failed -> Message("Search failed. Check your connection.")
            results == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            results.isEmpty -> Message("No results")
            else -> LazyColumn(Modifier.fillMaxSize().animateContentSize(), contentPadding = space) {
                if ((filter == 0 || filter == 2) && results.artists.isNotEmpty()) {
                    if (filter == 0) {
                        item { SectionTitle("Artists") }
                        item { PageRow(results.artists, round = true, onOpen = openPage) }
                    } else {
                        items(results.artists) { PageLine(it) { openPage(it) } }
                    }
                }
                if ((filter == 0 || filter == 3) && results.albums.isNotEmpty()) {
                    if (filter == 0) {
                        item { SectionTitle("Albums") }
                        item { PageRow(results.albums, round = false, onOpen = openPage) }
                    } else {
                        items(results.albums) { PageLine(it) { openPage(it) } }
                    }
                }
                if (filter <= 1 && results.songs.isNotEmpty()) {
                    item { SectionTitle("Songs") }
                    items(results.songs) { song -> Box(Modifier.appear()) { SongRow(song) { play(song) } } }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize(), Alignment.Center) { Text(text) }
}

@Composable
private fun Suggestion(text: String, past: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { Icon(if (past) Icons.Filled.History else Icons.Filled.Search, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun PageRow(pages: List<MusicPage>, round: Boolean, onOpen: (MusicPage) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(pages) { page ->
            Column(Modifier.width(120.dp).appear().clickable { onOpen(page) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(page.cover, Modifier.size(120.dp), if (round) 60.dp else 16.dp)
                Text(page.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (!round) Text(page.subtitle, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PageLine(page: MusicPage, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(page.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(page.subtitle, maxLines = 1) },
        leadingContent = { Cover(page.cover, Modifier.size(56.dp), if (page.artist) 28.dp else 8.dp) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** An album's tracks, or an artist's songs and albums. */
@Composable
private fun PageScreen(page: MusicPage, onBack: () -> Unit, onOpen: (MusicPage) -> Unit) {
    var songs by remember(page) { mutableStateOf<List<Song>?>(null) }
    var albums by remember(page) { mutableStateOf<List<MusicPage>>(emptyList()) }

    LaunchedEffect(page) {
        if (page.artist) {
            songs = runCatching { Music.search(page.title) }.getOrDefault(emptyList())
                .filter { it.artist.contains(page.title, ignoreCase = true) }
            albums = Music.albums(page.title).filter { it.subtitle.contains(page.title, ignoreCase = true) }
        } else {
            songs = runCatching { Music.tracks(page) }.getOrDefault(emptyList())
        }
    }

    val list = songs
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().appear(), horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onBack, Modifier.align(Alignment.Start)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Cover(page.cover, Modifier.size(200.dp), if (page.artist) 100.dp else 20.dp, sharp = true)
                Text(page.title, Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text(page.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!list.isNullOrEmpty()) Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { PlayerClient.play(list, 0) }) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Text("Play")
                    }
                    FilledTonalButton(onClick = { PlayerClient.play(list.shuffled(), 0) }) {
                        Icon(Icons.Filled.Shuffle, null)
                        Text("Shuffle")
                    }
                }
            }
        }
        if (list == null) {
            item { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
        } else if (list.isEmpty()) {
            item { Text("No songs found", Modifier.padding(32.dp)) }
        } else {
            itemsIndexed(list) { i, song -> SongRow(song) { PlayerClient.play(list, i) } }
        }
        if (albums.isNotEmpty()) {
            item { SectionTitle("Albums") }
            item { PageRow(albums, round = false, onOpen = onOpen) }
        }
    }
}
