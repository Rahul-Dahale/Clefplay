package com.clefplay.player

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.clefplay.core.PlayerClient
import com.clefplay.core.Repo

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Repo.init(this)
        Look.load(this)
        PlayerClient.connect(this)
        handleEmailLink(intent)
        setContent { ClefTheme { Surface(Modifier.fillMaxSize(), color = Bg) { Root() } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleEmailLink(intent)
    }

    /** The confirmation email links to clefplay://auth#access_token=...: opening it signs the user in. */
    private fun handleEmailLink(i: Intent?) {
        val uri: Uri = i?.data ?: return
        if (uri.scheme != "clefplay" || uri.host != "auth") return
        val params = (uri.fragment ?: uri.query).orEmpty().split("&").mapNotNull { part ->
            part.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to Uri.decode(it[1]) }
        }.toMap()
        val access = params["access_token"]; val refresh = params["refresh_token"]
        if (access != null && refresh != null) Repo.completeEmailLink(access, refresh)
    }
}

@Composable
fun Root() {
    val user by Repo.user.collectAsState()
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(user != null) { if (user != null && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    // The song that is playing sets the accent and background colours (see AlbumColors).
    val mediaId = PlayerClient.ui.collectAsState().value.item?.mediaId
    val songs by Repo.allSongs.collectAsState()
    LaunchedEffect(mediaId, songs.size, Look.albumColors) { AlbumColors.apply(ctx, mediaId?.let { Repo.songById(it) }) }
    Box(Modifier.fillMaxSize()) {
        Decor()
        if (user == null) AuthScreen() else MainScreen()
    }
}
