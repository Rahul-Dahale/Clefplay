@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.clefplay.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.*

/**
 * Any list of songs (a genre, an artist, liked songs, all songs…) with filters and sorting.
 * Filters: genre, language, decade. Sort: newest, title, artist, year.
 */
@Composable
fun SongListScreen(title: String, subtitle: String?, base: List<Song>, onBack: () -> Unit, onMenu: (Song) -> Unit, emptyText: String = "Nothing here yet.",
                   actions: @Composable RowScope.() -> Unit = {}) {
    var genre by remember { mutableStateOf<String?>(null) }; var language by remember { mutableStateOf<String?>(null) }; var decade by remember { mutableStateOf<Int?>(null) }
    var sort by remember { mutableStateOf(Sort.NEWEST) }; var sortMenu by remember { mutableStateOf(false) }
    val ui by PlayerClient.ui.collectAsState()
    val genres = base.map { it.genre }.filter { it.isNotBlank() }.distinct().sorted()
    val languages = base.map { it.language }.filter { it.isNotBlank() }.distinct().sorted()
    val decades = base.map { it.year / 10 * 10 }.filter { it > 0 }.distinct().sortedDescending()
    val list = remember(base, genre, language, decade, sort) { base.filter { matches(it, Filters(genre, language, decade)) }.ordered(sort) }
    Column(Modifier.fillMaxSize()) {
        Header(title, onBack, actions)
        if (subtitle != null) Text(subtitle, color = TextSub, modifier = Modifier.padding(start = 20.dp, bottom = 4.dp), fontSize = 13.sp)
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.padding(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button({ if (list.isNotEmpty()) PlayerClient.play(list, 0) }, shape = RoundedCornerShape(50), enabled = list.isNotEmpty()) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play") }
                    OutlinedButton({ if (list.isNotEmpty()) { val s = list.shuffled(); PlayerClient.play(s, 0) } }, shape = RoundedCornerShape(50), enabled = list.isNotEmpty()) { Icon(Icons.Filled.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle") }
                    Spacer(Modifier.weight(1f))
                    Box {
                        AssistChip({ sortMenu = true }, label = { Text(sort.label) }, leadingIcon = { Icon(Icons.Filled.Sort, null, Modifier.size(18.dp)) })
                        DropdownMenu(sortMenu, { sortMenu = false }) { Sort.values().forEach { s -> DropdownMenuItem({ Text(s.label) }, { sort = s; sortMenu = false }) } }
                    }
                }
            }
            if (genres.size > 1) item { FilterRow("Genre", genres, genre) { genre = it } }
            if (languages.size > 1) item { FilterRow("Language", languages, language) { language = it } }
            if (decades.size > 1) item { FilterRow("Decade", decades.map { "${it}s" }, decade?.let { "${it}s" }) { decade = it?.removeSuffix("s")?.toIntOrNull() } }
            item { Text("${list.size} song${if (list.size == 1) "" else "s"}", color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(20.dp, 8.dp)) }
            if (list.isEmpty()) item { Empty(emptyText) }
            itemsIndexed(list) { i, s -> SongRow(s, ui.item?.mediaId == s.id, { PlayerClient.play(list, i) }, { onMenu(s) }) }
        }
    }
}

@Composable
fun FilterRow(label: String, options: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        item { Text(label, color = TextSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        items(options) { o -> FilterChip(selected == o, { onSelect(if (selected == o) null else o) }, { Text(o) }, shape = RoundedCornerShape(50)) }
    }
}
