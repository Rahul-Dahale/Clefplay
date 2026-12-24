package com.clefplay.core

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class PlayerUi(
    val song: Song? = null, val playing: Boolean = false, val buffering: Boolean = false,
    val positionMs: Long = 0, val durationMs: Long = 0, val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF, val queue: List<Song> = emptyList(), val index: Int = 0,
)

/** What the screens use to control the playback service. */
object PlayerClient {
    private var controller: MediaController? = null
    private var connecting = false
    private var pending: ((MediaController) -> Unit)? = null
    private val main: CoroutineScope = MainScope()
    private var sleepJob: Job? = null

    val ui = MutableStateFlow(PlayerUi())
    val message = MutableStateFlow<String?>(null)

    fun connect(context: Context) {
        if (controller != null || connecting) return
        connecting = true
        val app = context.applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener({
            runCatching { future.get() }.onSuccess { c ->
                controller = c
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = publish()
                })
                publish()
                main.launch {
                    while (true) {
                        delay(500)
                        if (c.isPlaying) publish()
                    }
                }
                pending?.invoke(c)
                pending = null
            }
            connecting = false
        }, ContextCompat.getMainExecutor(app))
    }

    private fun publish() {
        val c = controller ?: return
        ui.value = PlayerUi(
            song = c.currentMediaItem?.let { songOf(it) },
            playing = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = if (c.duration == C.TIME_UNSET) 0L else c.duration,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            queue = (0 until c.mediaItemCount).map { songOf(c.getMediaItemAt(it)) },
            index = c.currentMediaItemIndex,
        )
    }

    private fun run(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending = block
    }

    fun play(songs: List<Song>, index: Int) = run { c ->
        if (songs.isNotEmpty()) {
            c.setMediaItems(songs.map { it.toMediaItem() }, index.coerceIn(0, songs.lastIndex), 0L)
            c.prepare()
            c.play()
        }
    }

    /** Plays one song; the service then fills the queue with songs like it. */
    fun playRadio(song: Song) = play(listOf(song), 0)

    fun toggle() = run { c ->
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.prepare()
            c.play()
        }
    }

    fun next() = run { it.seekToNextMediaItem() }
    fun previous() = run { if (it.currentPosition > 4000) it.seekTo(0) else it.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) = run { it.seekTo(ms.coerceAtLeast(0)) }
    fun jumpTo(index: Int) = run { it.seekTo(index, 0L) }
    fun toggleShuffle() = run { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = run {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun playNext(song: Song) = run { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem())
    }
    fun addToQueue(song: Song) = run { c ->
        if (c.mediaItemCount == 0) play(listOf(song), 0) else c.addMediaItem(song.toMediaItem())
    }

    /** Pauses after [minutes]; 0 cancels. */
    fun sleepIn(minutes: Int) {
        sleepJob?.cancel()
        if (minutes > 0) sleepJob = main.launch {
            delay(minutes * 60_000L)
            this@PlayerClient.run { it.pause() }
        }
    }
}
