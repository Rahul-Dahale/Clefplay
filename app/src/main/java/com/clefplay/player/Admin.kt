@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.clefplay.player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.Repo
import com.clefplay.core.Song
import com.clefplay.core.SongDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val GENRES = listOf("Pop", "Rock", "Hip-Hop", "Bollywood", "Classical", "Devotional", "Folk", "Jazz", "Electronic", "Romantic", "Sad", "Party", "Other")
private val LANGS = listOf("Hindi", "Marathi", "English", "Punjabi", "Tamil", "Telugu", "Bengali")

private class Meta(val title: String, val artist: String, val album: String, val genre: String, val year: Int, val durationMs: Long, val art: Uri?)

private fun readMeta(ctx: Context, uri: Uri): Meta? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(ctx, uri)
        fun m(k: Int) = r.extractMetadata(k).orEmpty()
        val art = r.embeddedPicture?.let { bytes -> File(ctx.cacheDir, "art_${System.currentTimeMillis()}.jpg").also { it.writeBytes(bytes) }.let { Uri.fromFile(it) } }
        Meta(m(MediaMetadataRetriever.METADATA_KEY_TITLE), m(MediaMetadataRetriever.METADATA_KEY_ARTIST), m(MediaMetadataRetriever.METADATA_KEY_ALBUM), m(MediaMetadataRetriever.METADATA_KEY_GENRE),
            m(MediaMetadataRetriever.METADATA_KEY_YEAR).take(4).toIntOrNull() ?: 0, m(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0L, art)
    } catch (e: Exception) { null } finally { runCatching { r.release() } }
}

/** Only for the admin account: upload songs with cover art and details, and manage what is already uploaded. */
@Composable
fun AdminScreen() {
    var tab by remember { mutableStateOf("Upload") }
    Column(Modifier.fillMaxSize()) {
        Header("Admin")
        Chips(listOf("Upload", "Manage"), tab, { it }) { tab = it }
        if (tab == "Upload") UploadForm() else ManageList()
    }
}

@Composable
private fun UploadForm() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val all by Repo.allSongs.collectAsState()
    var audio by remember { mutableStateOf<Uri?>(null) }; var cover by remember { mutableStateOf<Uri?>(null) }; var fileName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }; var artist by remember { mutableStateOf("") }; var album by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }; var language by remember { mutableStateOf("") }; var mood by remember { mutableStateOf("") }; var year by remember { mutableStateOf("") }
    var duration by remember { mutableLongStateOf(0L) }
    var busy by remember { mutableStateOf(false) }; var prog by remember { mutableFloatStateOf(0f) }; var status by remember { mutableStateOf("") }; var ok by remember { mutableStateOf(false) }
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            audio = u; fileName = u.lastPathSegment?.substringAfterLast('/').orEmpty(); status = ""
            val m = withContext(Dispatchers.IO) { readMeta(ctx, u) }
            if (m != null) { if (title.isBlank()) title = m.title.ifBlank { fileName.substringBeforeLast('.') }; if (artist.isBlank()) artist = m.artist; if (album.isBlank()) album = m.album
                if (genre.isBlank()) genre = m.genre; if (year.isBlank() && m.year > 0) year = m.year.toString(); duration = m.durationMs; if (cover == null) cover = m.art }
            else if (title.isBlank()) title = fileName.substringBeforeLast('.')
        }
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) cover = u }
    val genreOptions = (GENRES + all.map { it.genre }).filter { it.isNotBlank() }.distinct()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Upload only music you own or have permission to share.", color = TextSub, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ pickAudio.launch(arrayOf("audio/*")) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.AudioFile, null); Spacer(Modifier.width(8.dp)); Text(if (audio == null) "Choose song" else "Change song") }
            OutlinedButton({ pickCover.launch("image/*") }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.Image, null); Spacer(Modifier.width(8.dp)); Text(if (cover == null) "Choose cover" else "Change cover") }
        }
        if (audio != null) Text("Song: $fileName" + if (duration > 0) " · ${com.clefplay.core.formatTime(duration)}" else "", color = TextSub, fontSize = 13.sp)
        if (cover != null) Row(verticalAlignment = Alignment.CenterVertically) {
            coil.compose.AsyncImage(cover, null, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop); Spacer(Modifier.width(12.dp)); Text("Cover ready", color = TextSub, fontSize = 13.sp)
        }
        OutlinedTextField(title, { title = it.take(100) }, label = { Text("Song name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(artist, { artist = it.take(100) }, label = { Text("Artist name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(album, { album = it.take(100) }, label = { Text("Album name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(genre, { genre = it.take(40) }, label = { Text("Genre (category)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { genreOptions.forEach { g -> FilterChip(genre.equals(g, true), { genre = g }, { Text(g) }, shape = RoundedCornerShape(50)) } }
        OutlinedTextField(language, { language = it.take(30) }, label = { Text("Language") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LANGS.forEach { l -> FilterChip(language.equals(l, true), { language = l }, { Text(l) }, shape = RoundedCornerShape(50)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(mood, { mood = it.take(30) }, label = { Text("Mood (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        if (busy) { LinearProgressIndicator(progress = { prog }, Modifier.fillMaxWidth(), color = Red); Text("$status ${(prog * 100).toInt()}%", color = TextSub, fontSize = 13.sp) }
        else if (status.isNotBlank()) Text(status, color = if (ok) TextMain else androidx.compose.ui.graphics.Color(0xFFFF8A8A))
        Button({
            val a = audio ?: return@Button
            busy = true; ok = false; prog = 0f
            scope.launch {
                val err = Repo.uploadSong(SongDraft(title.trim(), artist.trim(), album.trim(), genre.trim(), language.trim(), mood.trim(), year.toIntOrNull() ?: 0, duration), a, cover) { p, s -> prog = p; status = s }
                busy = false
                if (err == null) { ok = true; status = "Uploaded ✓ “${title.trim()}” is now in everyone's library."; audio = null; cover = null; title = ""; album = ""; genre = ""; mood = ""; year = ""; fileName = "" } else status = err
            }
        }, Modifier.fillMaxWidth().height(54.dp), enabled = audio != null && title.isNotBlank() && artist.isNotBlank() && !busy, shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Filled.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text("Upload song", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ManageList() {
    val all by Repo.allSongs.collectAsState(); val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<Song?>(null) }; var del by remember { mutableStateOf<Song?>(null) }; var msg by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Text("${all.size} songs uploaded", color = TextSub, modifier = Modifier.padding(20.dp, 8.dp)) }
        msg?.let { m -> item { Text(m, color = androidx.compose.ui.graphics.Color(0xFFFF8A8A), modifier = Modifier.padding(20.dp, 4.dp)) } }
        items(all) { s ->
            Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(s, 48.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1); Text("${s.artist} · ${s.genre}", color = TextSub, fontSize = 12.sp, maxLines = 1) }
                IconButton({ edit = s }) { Icon(Icons.Filled.Edit, "Edit") }
                IconButton({ del = s }) { Icon(Icons.Filled.Delete, "Delete", tint = Red) }
            }
        }
    }
    edit?.let { s ->
        var t by remember(s) { mutableStateOf(s.title) }; var a by remember(s) { mutableStateOf(s.artist) }; var al by remember(s) { mutableStateOf(s.album) }
        var g by remember(s) { mutableStateOf(s.genre) }; var l by remember(s) { mutableStateOf(s.language) }; var m by remember(s) { mutableStateOf(s.mood) }; var y by remember(s) { mutableStateOf(if (s.year > 0) s.year.toString() else "") }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text("Edit song") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(t, { t = it }, label = { Text("Song name") }, singleLine = true); OutlinedTextField(a, { a = it }, label = { Text("Artist") }, singleLine = true)
                OutlinedTextField(al, { al = it }, label = { Text("Album") }, singleLine = true); OutlinedTextField(g, { g = it }, label = { Text("Genre") }, singleLine = true)
                OutlinedTextField(l, { l = it }, label = { Text("Language") }, singleLine = true); OutlinedTextField(m, { m = it }, label = { Text("Mood") }, singleLine = true)
                OutlinedTextField(y, { y = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true)
            }
        }, confirmButton = { Button({ scope.launch { msg = Repo.updateSong(s, SongDraft(t.trim(), a.trim(), al.trim(), g.trim(), l.trim(), m.trim(), y.toIntOrNull() ?: 0, s.durationMs)) }; edit = null }, enabled = t.isNotBlank() && a.isNotBlank()) { Text("Save") } },
            dismissButton = { TextButton({ edit = null }) { Text("Cancel") } })
    }
    del?.let { s -> AlertDialog(onDismissRequest = { del = null }, title = { Text("Delete “${s.title}”?") }, text = { Text("The song and its files are removed for everyone. This cannot be undone.") },
        confirmButton = { TextButton({ scope.launch { msg = Repo.deleteSong(s) }; del = null }) { Text("Delete", color = Red) } }, dismissButton = { TextButton({ del = null }) { Text("Cancel") } }) }
}
