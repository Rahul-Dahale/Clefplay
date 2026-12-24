package com.clefplay.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clefplay.core.HeroBanner
import com.clefplay.core.HomeData
import com.clefplay.core.Library
import com.clefplay.core.Music
import com.clefplay.core.PlayerClient
import com.clefplay.core.Recommend
import com.clefplay.core.Song
import com.clefplay.core.SongCard
import com.clefplay.core.appear
import com.clefplay.core.isDarkTheme
import java.util.Calendar

@Composable
fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
}

@Composable
private fun ShelfRow(title: String, songs: List<Song>) {
    if (songs.isEmpty()) return
    Column(Modifier.appear()) {
        SectionTitle(title)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(songs) { song -> SongCard(song, 140.dp) { PlayerClient.playRadio(song) } }
        }
    }
}

@Composable
fun HomeScreen() {
    var home by remember { mutableStateOf<HomeData?>(null) }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var mood by rememberSaveable { mutableStateOf<String?>(null) }
    var moodSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var refresh by remember { mutableStateOf(false) }
    val recent by Library.recent.collectAsState()
    val dark = isDarkTheme()

    LaunchedEffect(attempt) {
        home = null
        home = Recommend.home(refresh)
        refresh = false
    }
    LaunchedEffect(mood) {
        moodSongs = emptyList()
        mood?.let { moodSongs = runCatching { Music.search("$it songs") }.getOrDefault(emptyList()) }
    }
    val reload = {
        refresh = true
        attempt++
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = if (hour < 12) "Good morning" else if (hour < 17) "Good afternoon" else "Good evening"
    val heroHeight = (LocalConfiguration.current.screenWidthDp * 1.05f).coerceIn(280f, 420f).dp

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomSpace.current + 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(greeting, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { reload() }) { Icon(Icons.Filled.Refresh, "Refresh") }
                IconButton(onClick = { Library.setThemeMode(if (dark) 1 else 2) }) {
                    Icon(if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode, "Light or dark mode")
                }
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Music.moods) { name ->
                    FilterChip(selected = mood == name, onClick = { mood = if (mood == name) null else name }, label = { Text(name) })
                }
            }
        }
        val loaded = home
        if (mood != null) {
            items(moodSongs) { song -> SongRow(song) { PlayerClient.playRadio(song) } }
        } else if (loaded == null) {
            item { Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) { CircularProgressIndicator() } }
        } else if (loaded.shelves.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Could not load music. Check your connection.")
                    Button(onClick = { reload() }, Modifier.padding(top = 12.dp)) { Text("Try again") }
                }
            }
        } else {
            item {
                HeroBanner(loaded.hero, heroHeight, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).appear(), loaded.badges)
            }
            item { ShelfRow("Recently played", recent.take(20)) }
            items(loaded.shelves) { shelf -> ShelfRow(shelf.title, shelf.songs) }
        }
    }
}
