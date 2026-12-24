package com.clefplay.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.clefplay.core.HeroBanner
import com.clefplay.core.HomeData
import com.clefplay.core.Recommend
import com.clefplay.core.Library
import com.clefplay.core.Music
import com.clefplay.core.PlayerClient
import com.clefplay.core.Song
import com.clefplay.core.SongCard

@Composable
private fun TvShelf(title: String, songs: List<Song>, onPlayed: () -> Unit, radio: Boolean = true) {
    if (songs.isEmpty()) return
    Column {
        Text(title, Modifier.padding(start = 12.dp, top = 16.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            itemsIndexed(songs) { i, song ->
                SongCard(song, 140.dp) {
                    if (radio) PlayerClient.playRadio(song) else PlayerClient.play(songs, i)
                    onPlayed()
                }
            }
        }
    }
}

@Composable
fun TvHome(onPlayed: () -> Unit) {
    var home by remember { mutableStateOf<HomeData?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val recent by Library.recent.collectAsState()
    val playFocus = remember { FocusRequester() }

    LaunchedEffect(attempt) {
        home = null
        home = Recommend.home(refresh = attempt > 0)
    }
    LaunchedEffect(home) {
        if (home?.hero?.isNotEmpty() == true) {
            // Waits for the banner to be laid out before selecting its Play button.
            kotlinx.coroutines.delay(100)
            runCatching { playFocus.requestFocus() }
        }
    }

    val loaded = home
    when {
        loaded == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        loaded.shelves.isEmpty() -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Could not load music. Check your connection.")
            Button(onClick = { attempt++ }) { Text("Try again") }
        }
        else -> LazyColumn(Modifier.fillMaxSize()) {
            item {
                HeroBanner(
                    loaded.hero, (LocalConfiguration.current.screenHeightDp * 0.6f).dp,
                    badges = loaded.badges, playFocus = playFocus, onPlayed = onPlayed,
                )
            }
            item { TvShelf("Recently played", recent.take(20), onPlayed) }
            items(loaded.shelves) { shelf -> TvShelf(shelf.title, shelf.songs, onPlayed) }
        }
    }
}

@Composable
fun TvSearch(onPlayed: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect
        busy = true
        results = runCatching { Music.search(query) }.getOrDefault(emptyList())
        busy = false
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text("Songs and artists") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = text.trim() }),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(listOf("Top hits", "Hindi songs", "Punjabi songs", "Lofi", "Party songs", "Romantic songs")) { suggestion ->
                FilterChip(selected = query == suggestion, onClick = { query = suggestion }, label = { Text(suggestion) })
            }
        }
        if (busy) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        else if (query.isNotBlank() && results.isEmpty()) Text("No results", Modifier.padding(24.dp))
        else TvShelf("Results", results, onPlayed)
    }
}

@Composable
fun TvLibrary(onPlayed: () -> Unit) {
    val liked by Library.liked.collectAsState()
    val recent by Library.recent.collectAsState()
    val colours by Library.coverColours.collectAsState()

    LazyColumn(Modifier.fillMaxSize()) {
        item { TvShelf("Liked songs", liked, onPlayed, radio = false) }
        item { TvShelf("Recently played", recent, onPlayed, radio = false) }
        if (liked.isEmpty() && recent.isEmpty()) item { Text("Songs you play and like appear here", Modifier.padding(12.dp)) }
        item {
            Row(Modifier.padding(12.dp)) {
                FilterChip(selected = colours, onClick = { Library.setCoverColours(!colours) }, label = { Text("Cover art colours") })
            }
        }
    }
}
