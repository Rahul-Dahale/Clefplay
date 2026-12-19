package com.clefplay.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.*
import com.clefplay.core.*
import kotlinx.coroutines.launch

private val Red = Color(0xFFF2394B)

class WearActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this); PlayerClient.connect(this)
        setContent {
            MaterialTheme(colors = Colors(primary = Red, secondary = Color(0xFFED6277), background = Color.Black, surface = Color(0xFF161B28), onPrimary = Color.White, onSurface = Color.White, onBackground = Color.White)) {
                val user by Repo.user.collectAsState()
                if (user == null) WearLogin() else WearApp()
            }
        }
    }
}

@Composable
private fun Field(value: String, hint: String, secret: Boolean, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).border(1.dp, Color(0xFF3A4256), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(hint, color = Color(0xFF9AA3B5), fontSize = 13.sp)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 13.sp), cursorBrush = SolidColor(Red),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Email))
    }
}

/** A round-cornered list button for the watch (replaces Chip, which did not compile with these Wear libraries). */
@Composable
private fun WearRow(title: String, onClick: () -> Unit, subtitle: String? = null, icon: ImageVector? = null, primary: Boolean = false) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(if (subtitle != null) 56.dp else 44.dp),
        colors = if (primary) ButtonDefaults.primaryButtonColors() else ButtonDefaults.secondaryButtonColors()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
            Column {
                Text(title, maxLines = 1, fontSize = 13.sp)
                if (subtitle != null) Text(subtitle, maxLines = 1, fontSize = 10.sp, color = Color(0xFF9AA3B5))
            }
        }
    }
}

/** Shows a QR code to scan with the phone app. The email form is still there as a fallback. */
@Composable
private fun WearLogin() {
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    var status by remember { mutableStateOf("Getting a code…") }
    var manual by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val r = Pairing.signIn { id ->
            status = "Scan with the Clefplay app on a phone"
            qr = Pairing.qrBitmap(Pairing.link(id), 360).asImageBitmap()
        }
        if (!r.ok) status = r.message ?: "Could not sign in. Try again."
    }
    if (manual) WearEmailLogin { manual = false }
    else ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Text("Clefplay", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Red) }
        item {
            Box(Modifier.size(132.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(6.dp), Alignment.Center) {
                val code = qr
                if (code != null) Image(code, "Sign-in code", Modifier.fillMaxSize()) else Text("…", fontSize = 16.sp, color = Red)
            }
        }
        item { Text(status, fontSize = 10.sp, color = Color(0xFF9AA3B5), textAlign = TextAlign.Center) }
        item { WearRow("Use email", onClick = { manual = true }) }
    }
}

@Composable
private fun WearEmailLogin(onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }; var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Text("Log in", fontSize = 13.sp, color = Color(0xFF9AA3B5)) }
        item { Field(email, "Email", false) { email = it.trim() } }
        item { Field(pw, "Password", true) { pw = it } }
        error?.let { e -> item { Text(e, fontSize = 11.sp, color = Color(0xFFFF8A8A), textAlign = TextAlign.Center) } }
        item {
            WearRow(if (busy) "Please wait…" else "Log in", primary = true, onClick = {
                if (!busy) { busy = true; scope.launch { val r = Repo.signIn(email, pw); busy = false; if (!r.ok) error = r.message } }
            })
        }
        item { WearRow("Show code", onClick = onBack) }
    }
}

@Composable
private fun WearApp() {
    DisposableEffect(Unit) { Remote.start("player", "Watch"); onDispose { Remote.stop() } }
    val songs by Repo.songs.collectAsState(); val liked by Repo.liked.collectAsState(); val recent by Repo.recent.collectAsState(); val resume by Repo.resume.collectAsState()
    val ui by PlayerClient.ui.collectAsState()
    var screen by remember { mutableStateOf("menu") }
    BackHandler(screen != "menu") { screen = "menu" }
    val list: Pair<String, List<Song>>? = when {
        screen == "liked" -> "Liked songs" to songs.filter { it.id in liked }
        screen == "recent" -> "Recently played" to recent.mapNotNull { id -> songs.firstOrNull { it.id == id } }
        screen == "all" -> "All songs" to songs.sortedBy { it.title.lowercase() }
        screen.startsWith("genre:") -> screen.removePrefix("genre:") to songs.filter { it.genre == screen.removePrefix("genre:") }
        else -> null
    }
    val state = rememberScalingLazyListState()
    Scaffold(timeText = { TimeText() }, vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) }, positionIndicator = { PositionIndicator(scalingLazyListState = state) }) {
        when {
            screen == "now" -> NowPlaying(ui)
            screen == "genres" -> ScalingLazyColumn(Modifier.fillMaxSize(), state = state) {
                item { ListHeader { Text("Genres") } }
                songs.map { it.genre }.distinct().sorted().forEach { g -> item { WearRow(g, onClick = { screen = "genre:$g" }) } }
            }
            list != null -> ScalingLazyColumn(Modifier.fillMaxSize(), state = state) {
                item { ListHeader { Text(list.first) } }
                if (list.second.isEmpty()) item { Text("Nothing here yet", fontSize = 12.sp, color = Color(0xFF9AA3B5)) }
                list.second.forEachIndexed { i, s ->
                    item { WearRow(s.title, subtitle = s.artist, onClick = { PlayerClient.play(list.second, i); screen = "now" }) }
                }
            }
            else -> ScalingLazyColumn(Modifier.fillMaxSize(), state = state) {
                item { ListHeader { Text("Clefplay") } }
                if (ui.item != null) item {
                    WearRow("Now playing", subtitle = ui.item?.mediaMetadata?.title?.toString().orEmpty(), icon = Icons.Filled.GraphicEq, primary = true, onClick = { screen = "now" })
                }
                val rs = resume?.let { r -> songs.firstOrNull { it.id == r.songId } }
                if (rs != null) item {
                    WearRow("Continue listening", subtitle = rs.title, icon = Icons.Filled.PlayArrow, onClick = {
                        PlayerClient.play(songs, songs.indexOfFirst { it.id == rs.id }.coerceAtLeast(0), resume?.positionMs ?: 0L); screen = "now"
                    })
                }
                item { WearRow("Liked songs", icon = Icons.Filled.Favorite, onClick = { screen = "liked" }) }
                item { WearRow("Recently played", icon = Icons.Filled.History, onClick = { screen = "recent" }) }
                item { WearRow("Genres", icon = Icons.Filled.LibraryMusic, onClick = { screen = "genres" }) }
                item { WearRow("All songs", icon = Icons.Filled.QueueMusic, onClick = { screen = "all" }) }
                item { WearRow("Log out", icon = Icons.Filled.Logout, onClick = { PlayerClient.stop(); Repo.signOut() }) }
            }
        }
    }
}

@Composable
private fun NowPlaying(ui: PlayerUi) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(ui.item?.mediaMetadata?.title?.toString() ?: "Nothing playing", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
        Text(ui.item?.mediaMetadata?.artist?.toString().orEmpty(), fontSize = 12.sp, color = Color(0xFF9AA3B5), maxLines = 1)
        Text("${formatTime(ui.positionMs)} / ${formatTime(ui.durationMs)}", fontSize = 11.sp, color = Color(0xFF9AA3B5), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button({ PlayerClient.previous() }, Modifier.size(40.dp), colors = ButtonDefaults.secondaryButtonColors()) { Icon(Icons.Filled.SkipPrevious, "Previous") }
            Button({ PlayerClient.toggle() }, Modifier.size(52.dp)) { Icon(if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause") }
            Button({ PlayerClient.next() }, Modifier.size(40.dp), colors = ButtonDefaults.secondaryButtonColors()) { Icon(Icons.Filled.SkipNext, "Next") }
        }
    }
}
