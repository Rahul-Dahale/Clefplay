package com.clefplay.player

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.clefplay.core.ClefTheme
import com.clefplay.core.Library
import com.clefplay.core.PlayerClient
import com.clefplay.core.isDarkTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

/** Room the floating bars take at the bottom, so lists can scroll clear of them. */
val LocalBottomSpace = compositionLocalOf<Dp> { 0.dp }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Library.init(this)
        PlayerClient.connect(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { ClefTheme { Surface(Modifier.fillMaxSize()) { Root() } } }
    }
}

@Composable
private fun Root() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val message by PlayerClient.message.collectAsState()
    val dark = isDarkTheme()
    val view = LocalView.current
    val density = LocalDensity.current
    val haze = remember { HazeState() }
    var barHeight by remember { mutableIntStateOf(0) }
    val typing = WindowInsets.ime.getBottom(density) > 0

    SideEffect {
        (view.context as? Activity)?.window?.let {
            val controller = WindowCompat.getInsetsController(it, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            PlayerClient.message.value = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBottomSpace provides with(density) { barHeight.toDp() }) {
            // Everything in here is what the glass bars blur.
            Box(Modifier.fillMaxSize().haze(haze).background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(160)) },
                    label = "tab",
                ) { shown ->
                    when (shown) {
                        0 -> HomeScreen()
                        1 -> SearchScreen()
                        else -> LibraryScreen()
                    }
                }
            }
        }
        // Sits above the keyboard while typing, and above the system bar otherwise.
        Column(
            Modifier.align(Alignment.BottomCenter)
                .onSizeChanged { barHeight = it.height }
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            MiniPlayer(haze, onOpen = { playerOpen = true })
            if (!typing) GlassNavigationBar(haze, tab) { tab = it }
        }
        AnimatedVisibility(
            visible = playerOpen,
            enter = slideInVertically(tween(350)) { it },
            exit = slideOutVertically(tween(300)) { it },
        ) {
            BackHandler { playerOpen = false }
            PlayerScreen(onClose = { playerOpen = false })
        }
    }
}
