@file:OptIn(ExperimentalMaterial3Api::class)
package com.clefplay.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clefplay.core.*

private val TILE_COLORS = listOf(Color(0xFFB02A3C), Color(0xFF8A3FA8), Color(0xFF2F6FB0), Color(0xFF1F8A70), Color(0xFFC77A1A), Color(0xFF5B5BD6), Color(0xFFB04A86), Color(0xFF3C8D2F))

/** Search by song name, artist name or album name, with filters. Empty search shows categories to browse. */
@Composable
fun SearchScreen(onDest: (Dest) -> Unit, onMenu: (Song) -> Unit) {
    val songs by Repo.songs.collectAsState(); val history by Repo.searches.collectAsState(); val ui by PlayerClient.ui.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("All") }
    var genre by remember { mutableStateOf<String?>(null) }; var language by remember { mutableStateOf<String?>(null) }
    val filters = Filters(genre, language)
    val result = remember(songs, query, genre, language) { search(songs, query, filters) }
    val genres = songs.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted()
    val languages = songs.map { it.language }.filter { it.isNotBlank() }.distinct().sorted()
    val searching = query.isNotBlank() || genre != null || language != null

    Column(Modifier.fillMaxSize()) {
        OfflineBanner()
        Text("Search", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(20.dp, 16.dp, 16.dp, 8.dp))
        OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, shape = RoundedCornerShape(50),
            placeholder = { Text("Songs, artists or albums") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Filled.Clear, "Clear") } })
        if (genres.size > 1) FilterRow("Genre", genres, genre) { genre = it }
        if (languages.size > 1) FilterRow("Language", languages, language) { language = it }
        if (searching) {
            Chips(listOf("All", "Songs", "Artists", "Albums"), tab, { it }) { tab = it }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                val noHits = result.songs.isEmpty() && result.artists.isEmpty() && result.albums.isEmpty()
                if (noHits) item { Empty("No results for “$query”. Check the spelling or clear a filter.") }
                if ((tab == "All" || tab == "Artists") && result.artists.isNotEmpty()) {
                    item { SectionLabel("Artists") }
                    items(result.artists.let { if (tab == "All") it.take(3) else it }.size) { i ->
                        val a = result.artists.let { if (tab == "All") it.take(3) else it }[i]
                        Row(Modifier.fillMaxWidth().clickable { Repo.addSearch(query); onDest(Dest.Artist(a.name)) }.padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(CircleShape).background(Surface2), Alignment.Center) { if (a.cover.isNotBlank()) AsyncImage(a.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Filled.Search, null, tint = TextSub) }
                            Spacer(Modifier.width(12.dp)); Column { Text(a.name, fontWeight = FontWeight.SemiBold); Text("Artist · ${a.songCount} songs", color = TextSub, fontSize = 13.sp) }
                        }
                    }
                }
                if ((tab == "All" || tab == "Albums") && result.albums.isNotEmpty()) {
                    item { SectionLabel("Albums") }
                    val albums = if (tab == "All") result.albums.take(3) else result.albums
                    items(albums.size) { i ->
                        val a = albums[i]
                        Row(Modifier.fillMaxWidth().clickable { Repo.addSearch(query); onDest(Dest.Album(a.name, a.artist)) }.padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Surface2), Alignment.Center) { if (a.cover.isNotBlank()) AsyncImage(a.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            Spacer(Modifier.width(12.dp)); Column { Text(a.name, fontWeight = FontWeight.SemiBold); Text("Album · ${a.artist} · ${a.songCount} songs", color = TextSub, fontSize = 13.sp) }
                        }
                    }
                }
                if ((tab == "All" || tab == "Songs") && result.songs.isNotEmpty()) {
                    item { SectionLabel("Songs") }
                    val list = if (tab == "All") result.songs.take(25) else result.songs
                    items(list.size) { i -> val s = list[i]; SongRow(s, ui.item?.mediaId == s.id, { Repo.addSearch(query); PlayerClient.play(list, i) }, { onMenu(s) }) }
                }
            }
        } else {
            if (history.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { SectionLabel("Recent searches"); Spacer(Modifier.weight(1f)); TextButton({ Repo.clearSearches() }) { Text("Clear") } }
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history.size) { i -> AssistChip({ query = history[i] }, label = { Text(history[i]) }, leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) }) }
                }
            }
            SectionLabel("Browse categories")
            LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Tile("All songs", Red) { onDest(Dest.AllSongs) } }
                items(genres) { g -> Tile(g, TILE_COLORS[(g.hashCode() and 0x7fffffff) % TILE_COLORS.size]) { onDest(Dest.Genre(g)) } }
            }
        }
    }
}

@Composable
private fun Tile(title: String, color: Color, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(16.dp)).background(color).clickable(onClick = onClick).padding(14.dp)) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color.White, modifier = Modifier.align(Alignment.TopStart))
    }
