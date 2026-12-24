package com.clefplay.tv

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.clefplay.core.ClefTheme
import com.clefplay.core.Library
import com.clefplay.core.PlayerClient

class TvActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Library.init(this)
        PlayerClient.connect(this)
        setContent { ClefTheme(forceDark = true) { Surface(Modifier.fillMaxSize()) { TvRoot() } } }
    }

    /** Remote media buttons work on every screen. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action: (() -> Unit)? = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> PlayerClient::toggle
            KeyEvent.KEYCODE_MEDIA_NEXT -> PlayerClient::next
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> PlayerClient::previous
            else -> null
        }
        if (action == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) action()
        return true
    }
}

@Composable
private fun TvRoot() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val ui by PlayerClient.ui.collectAsState()
    val message by PlayerClient.message.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            PlayerClient.message.value = null
        }
    }

    // The player replaces the screen, so the remote cannot wander behind it.
    if (playerOpen) {
        BackHandler { playerOpen = false }
        TvPlayer()
        return
    }

    Row(Modifier.fillMaxSize().padding(16.dp)) {
        NavigationRail {
            listOf("Home" to Icons.Filled.Home, "Search" to Icons.Filled.Search, "Library" to Icons.Filled.LibraryMusic)
                .forEachIndexed { i, (label, icon) ->
                    NavigationRailItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            if (ui.song != null) {
                NavigationRailItem(selected = false, onClick = { playerOpen = true }, icon = { Icon(Icons.Filled.Equalizer, null) },
                    label = { Text("Playing") })
            }
        }
        Box(Modifier.weight(1f).padding(start = 8.dp)) {
            val showPlayer = { playerOpen = true }
            when (tab) {
                0 -> TvHome(showPlayer)
                1 -> TvSearch(showPlayer)
                else -> TvLibrary(showPlayer)
            }
        }
    }
}
