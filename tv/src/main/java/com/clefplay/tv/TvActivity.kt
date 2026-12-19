package com.clefplay.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clefplay.core.*
import kotlinx.coroutines.launch

private val Red = Color(0xFFF2394B); private val Bg = Color(0xFF0C101B); private val Card = Color(0xFF161B28); private val Sub = Color(0xFF9AA3B5)

class TvActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this); PlayerClient.connect(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Red, background = Bg, surface = Card, onBackground = Color.White, onSurface = Color.White)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { val user by Repo.user.collectAsState(); if (user == null) TvLogin() else TvHome() }
            }
        }
    }
}

@Composable
private fun Focusable(onClick: () -> Unit, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp), modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val sc by animateFloatAsState(if (focused) 1.08f else 1f, label = "focus")
    Box(modifier.scale(sc).onFocusChanged { focused = it.isFocused }.clip(shape).border(if (focused) 3.dp else 0.dp, Red, shape).clickable(onClick = onClick)) { content() }
}

@Composable
private fun TvButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) =
    Focusable(onClick, RoundedCornerShape(50)) {
        Row(Modifier.background(Card).padding(24.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null); Spacer(Modifier.width(8.dp)) }
            Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }

@Composable
private fun TvCover(song: Song?, size: androidx.compose.ui.unit.Dp) {
    val url = song?.let { Repo.cover(it) }.orEmpty()
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(Card), Alignment.Center) {
        Icon(Icons.Filled.MusicNote, null, tint = Sub, modifier = Modifier.size(size / 3))
        if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun TvSong(list: List<Song>, i: Int) {
    val s = list[i]
    Focusable({ PlayerClient.play(list, i) }, RoundedCornerShape(16.dp), Modifier.width(190.dp)) {
        Column(Modifier.background(Card).padding(10.dp)) {
            TvCover(s, 170.dp)
            Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp), fontSize = 16.sp)
            Text(s.artist, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TvRow(title: String, list: List<Song>) {
    if (list.isEmpty()) return
    Column {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 48.dp, top = 20.dp, bottom = 10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { items(list.size) { i -> TvSong(list, i) } }
    }
}

/**
 * Sign in by scanning the QR code with the Clefplay phone app (Settings > Scan a TV or watch code).
 * Typing an email and password is still available as a fallback.
 */
@Composable
private fun TvLogin() {
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    var status by remember { mutableStateOf("Getting a code…") }
    var manual by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val r = Pairing.signIn { id ->
            status = "Scan this code with the Clefplay app on a phone"
            qr = Pairing.qrBitmap(Pairing.link(id), 640).asImageBitmap()
        }
        if (!r.ok) status = r.message ?: "Could not sign in. Try again."
    }
    Row(Modifier.fillMaxSize().padding(64.dp), horizontalArrangement = Arrangement.spacedBy(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(160.dp).clip(RoundedCornerShape(36.dp)))
            Text("Clefplay", fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
            Text("Sign in with the Clefplay phone app", color = Sub, fontSize = 18.sp)
        }
        if (!manual) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.size(300.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(18.dp), Alignment.Center) {
                    val code = qr
                    if (code != null) Image(code, "Sign-in code", Modifier.fillMaxSize()) else CircularProgressIndicator(color = Red)
                }
                Text(status, fontSize = 18.sp, color = Sub)
                TvButton("Use email and password") { manual = true }
            }
        } else {
            var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }; var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(email, { email = it.trim() }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                error?.let { Text(it, color = Color(0xFFFF8A8A)) }
                TvButton(if (busy) "Please wait…" else "Log in") { if (!busy) { busy = true; scope.launch { val res = Repo.signIn(email, pw); busy = false; if (!res.ok) error = res.message } } }
                TvButton("Show the code instead") { manual = false }
            }
        }
    }
}

@Composable
private fun TvHome() {
    DisposableEffect(Unit) { Remote.start("player", "TV"); onDispose { Remote.stop() } }
    val songs by Repo.songs.collectAsState(); val recent by Repo.recent.collectAsState(); val resume by Repo.resume.collectAsState(); val liked by Repo.liked.collectAsState()
    val ui by PlayerClient.ui.collectAsState()
    var page by remember { mutableStateOf("Home") }; var query by remember { mutableStateOf("") }
    BackHandler(page != "Home") { page = "Home" }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(48.dp, 24.dp, 48.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
            Text("Clefplay", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(end = 24.dp))
            TvButton("Home", Icons.Filled.Home) { page = "Home" }; TvButton("Search", Icons.Filled.Search) { page = "Search" }; TvButton("Liked", Icons.Filled.Favorite) { page = "Liked" }
            Spacer(Modifier.weight(1f)); TvButton("Log out", Icons.Filled.Logout) { PlayerClient.stop(); Repo.signOut() }
        }
        Box(Modifier.weight(1f)) {
            AnimatedContent(targetState = page, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }) { p -> when (p) {
                "Search" -> Column(Modifier.padding(horizontal = 48.dp, vertical = 16.dp)) {
                    OutlinedTextField(query, { query = it.take(60) }, label = { Text("Search songs, artists or albums") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val res = remember(songs, query) { search(songs, query).songs }
                    LazyColumn(Modifier.padding(top = 12.dp)) {
                        items(res.size) { i -> val s = res[i]
                            Focusable({ PlayerClient.play(res, i) }, RoundedCornerShape(12.dp), Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(Modifier.background(Card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) { TvCover(s, 56.dp); Spacer(Modifier.width(16.dp)); Column { Text(s.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Text(s.artist, color = Sub) } }
                            }
                        }
                    }
                }
                "Liked" -> LazyColumn { item { TvRow("Liked songs", songs.filter { it.id in liked }) }; if (liked.isEmpty()) item { Text("Like songs on your phone and they appear here.", color = Sub, modifier = Modifier.padding(48.dp)) } }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    val rs = resume?.let { r -> songs.firstOrNull { it.id == r.songId } }
                    if (rs != null) item { TvRow("Continue listening", listOf(rs)) }
                    item { TvRow("Recently played", recent.mapNotNull { id -> songs.firstOrNull { it.id == id } }) }
                    item { TvRow("Recently added", songs.sortedByDescending { it.createdAt }.take(20)) }
                    songs.groupBy { it.genre }.entries.sortedByDescending { it.value.size }.forEach { (g, l) -> item { TvRow(g, l) } }
                    if (songs.isEmpty()) item { Text("No music yet. The admin can upload songs from the Clefplay phone app.", color = Sub, modifier = Modifier.padding(48.dp)) }
                }
            } }
        }
        val item = ui.item
        AnimatedVisibility(visible = item != null, enter = slideInVertically(tween(320)) { it } + fadeIn(tween(320)), exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(260))) { if (item != null) Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF3A0F1B), Card))).padding(48.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TvCover(Repo.songById(item.mediaId), 64.dp); Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { Text(item.mediaMetadata.title?.toString().orEmpty(), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(item.mediaMetadata.artist?.toString().orEmpty(), color = Sub, maxLines = 1) }
            Text("${formatTime(ui.positionMs)} / ${formatTime(ui.durationMs)}", color = Sub, modifier = Modifier.padding(end = 20.dp))
            TvButton("", Icons.Filled.SkipPrevious) { PlayerClient.previous() }; Spacer(Modifier.width(8.dp))
            TvButton(if (ui.playing) "Pause" else "Play", if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow) { PlayerClient.toggle() }; Spacer(Modifier.width(8.dp))
            TvButton("", Icons.Filled.SkipNext) { PlayerClient.next() }
        } }
    }
}
