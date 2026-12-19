@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.clefplay.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.clefplay.core.DeviceState
import com.clefplay.core.PlayerClient
import com.clefplay.core.Remote
import com.clefplay.core.Repo
import com.clefplay.core.formatTime

/** Small bar above the tab bar. Slides up when a song starts; tap it to open the full player. */
@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val ui by PlayerClient.ui.collectAsState()
    var last by remember { mutableStateOf(ui.item) }
    if (ui.item != null) last = ui.item
    AnimatedVisibility(visible = ui.item != null,
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(320)), exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(260))) {
        val item = last ?: return@AnimatedVisibility
        val song = Repo.songById(item.mediaId)
        Column(Modifier.fillMaxWidth().padding(8.dp, 0.dp).glass(RoundedCornerShape(18.dp)).clickable(onClick = onOpen)) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song, 44.dp, 10.dp); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.mediaMetadata.title?.toString().orEmpty(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(item.mediaMetadata.artist?.toString().orEmpty(), color = TextSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton({ PlayerClient.toggle() }, Modifier.pressScale()) { Icon(if (ui.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause") }
                IconButton({ PlayerClient.next() }, Modifier.pressScale()) { Icon(Icons.Filled.SkipNext, "Next") }
            }
            LinearProgressIndicator(progress = { if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().height(2.dp), color = Red, trackColor = Color.Transparent)
        }
    }
}

@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val ui by PlayerClient.ui.collectAsState(); val liked by Repo.liked.collectAsState(); val downloaded by Repo.downloaded.collectAsState(); val progress by Repo.progress.collectAsState()
    val target by Remote.target.collectAsState(); val devices by Remote.devices.collectAsState()
    val item = ui.item; val song = item?.let { Repo.songById(it.mediaId) }
    var dragging by remember { mutableStateOf(false) }; var dragPos by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }; var sleepMenu by remember { mutableStateOf(false) }; var addToPlaylist by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    val dur = ui.durationMs.coerceAtLeast(1L)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Haze, Bg, Bg)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Filled.KeyboardArrowDown, "Close", modifier = Modifier.size(32.dp)) }
                Text(if (target != null) "Playing on $target" else "Now playing", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.SemiBold, color = TextSub)
                IconButton({ showDevices = true }) { Icon(Icons.Filled.Cast, "Play on TV or watch", tint = if (target != null) Red else TextMain) }
                Box {
                    IconButton({ sleepMenu = true }) { Icon(Icons.Filled.Bedtime, "Sleep timer") }
                    DropdownMenu(sleepMenu, { sleepMenu = false }) {
                        listOf(15, 30, 60).forEach { m -> DropdownMenuItem({ Text("Pause in $m minutes") }, { PlayerClient.sleepIn(m); sleepMenu = false }) }
                        DropdownMenuItem({ Text("Turn off timer") }, { PlayerClient.sleepIn(0); sleepMenu = false })
                    }
                }
            }
            Spacer(Modifier.weight(.4f))
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Crossfade(song?.id, animationSpec = tween(450)) { id -> Cover(id?.let { Repo.songById(it) }, minOf(maxWidth, 340.dp), 24.dp) }
            }
            Spacer(Modifier.weight(.4f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item?.mediaMetadata?.title?.toString() ?: "Nothing playing", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item?.mediaMetadata?.artist?.toString().orEmpty(), color = TextSub, fontSize = 16.sp, maxLines = 1)
                }
                if (song != null) IconButton({ Repo.toggleLike(song) }) { Icon(if (song.id in liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, "Like", tint = if (song.id in liked) Red else TextMain, modifier = Modifier.size(28.dp)) }
            }
            Slider(if (dragging) dragPos else ui.positionMs.toFloat(), { dragging = true; dragPos = it }, Modifier.fillMaxWidth(),
                onValueChangeFinished = { PlayerClient.seekTo(dragPos.toLong()); dragging = false }, valueRange = 0f..dur.toFloat(),
                colors = SliderDefaults.colors(thumbColor = Red, activeTrackColor = Red))
            Row(Modifier.fillMaxWidth()) { Text(formatTime(if (dragging) dragPos.toLong() else ui.positionMs), color = TextSub, fontSize = 12.sp); Spacer(Modifier.weight(1f)); Text(formatTime(ui.durationMs), color = TextSub, fontSize = 12.sp) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(50.dp)).padding(6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ PlayerClient.toggleShuffle() }) { Icon(Icons.Filled.Shuffle, "Shuffle", tint = if (ui.shuffle) Red else TextMain) }
                IconButton({ PlayerClient.previous() }, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipPrevious, "Previous", modifier = Modifier.size(38.dp)) }
                Box(Modifier.size(72.dp).pressScale().clip(CircleShape).background(Red).clickable { PlayerClient.toggle() }, Alignment.Center) {
                    if (ui.buffering) CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp)
                    else AnimatedContent(ui.playing, transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(120)) }) { playing ->
                        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                }
                IconButton({ PlayerClient.next() }, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipNext, "Next", modifier = Modifier.size(38.dp)) }
                IconButton({ PlayerClient.cycleRepeat() }) { Icon(if (ui.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat", tint = if (ui.repeat != Player.REPEAT_MODE_OFF) Red else TextMain) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (song != null) {
                    val p = progress[song.id]
                    if (p != null) CircularProgressIndicator(progress = { p }, Modifier.size(26.dp), color = Red, strokeWidth = 3.dp)
                    else IconButton({ if (song.id in downloaded) Repo.removeDownload(song) else Repo.download(song) }) { Icon(if (song.id in downloaded) Icons.Filled.DownloadDone else Icons.Filled.Download, "Download", tint = if (song.id in downloaded) Red else TextMain) }
                    IconButton({ addToPlaylist = true }) { Icon(Icons.Filled.PlaylistAdd, "Add to playlist") }
                }
                IconButton({ showQueue = true }) { Icon(Icons.Filled.QueueMusic, "Queue") }
            }
        }
    }
    if (addToPlaylist && song != null) SongSheet(song, { addToPlaylist = false }, { _ -> onClose() }, { _, _ -> onClose() })
    if (showDevices) DeviceSheet(target, devices) { showDevices = false }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }) {
        Text("Up next", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp))
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            itemsIndexed(ui.queue) { i, q ->
                Row(Modifier.fillMaxWidth().clickable { PlayerClient.jumpTo(i); showQueue = false }.padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = TextSub, modifier = Modifier.width(28.dp))
                    Column { Text(q.mediaMetadata.title?.toString().orEmpty(), color = if (i == ui.index) Red else TextMain, fontWeight = FontWeight.SemiBold, maxLines = 1); Text(q.mediaMetadata.artist?.toString().orEmpty(), color = TextSub, fontSize = 12.sp, maxLines = 1) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** "Play on": choose this phone, or a TV or watch that is open on the same account. */
@Composable
fun DeviceSheet(target: String?, devices: Map<String, DeviceState>, onClose: () -> Unit) {
    val now = System.currentTimeMillis()
    ModalBottomSheet(onDismissRequest = onClose) {
        Text("Play on", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp))
        DeviceRow(Icons.Filled.PhoneAndroid, "This phone", if (target == null) "Playing here" else "Tap to play here", target == null) { PlayerClient.moveTo(null); onClose() }
        listOf("TV" to Icons.Filled.Tv, "Watch" to Icons.Filled.Watch).forEach { (name, icon) ->
            val d = devices[name]
            val online = d != null && now - d.seenAt < 8_000
            val status = if (d == null || !online) "Not open right now" else if (d.playing) "Playing ${d.title}" else "Ready"
            DeviceRow(icon, name, status, target == name, enabled = online) { PlayerClient.moveTo(name); onClose() }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DeviceRow(icon: ImageVector, title: String, sub: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (selected) Red else if (enabled) TextMain else TextSub)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (selected) Red else if (enabled) TextMain else TextSub)
            Text(sub, color = TextSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(Icons.Filled.Check, null, tint = Red)
    }
