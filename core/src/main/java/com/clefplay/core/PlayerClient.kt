package com.clefplay.core

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

data class PlayerUi(
    val item: MediaItem? = null, val playing: Boolean = false, val buffering: Boolean = false,
    val positionMs: Long = 0, val durationMs: Long = 0, val shuffle: Boolean = false, val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<MediaItem> = emptyList(), val index: Int = 0
)

/**
 * The remote control that every screen (phone, TV, watch) uses to talk to the playback service.
 * On the phone, when a TV or watch is chosen in "Play on", the same calls are sent to that device instead.
 */
object PlayerClient {
    private var controller: MediaController? = null
    private var connecting = false
    private var pending: (() -> Unit)? = null
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepJob: Job? = null
    val ui = MutableStateFlow(PlayerUi())

    fun connect(ctx: Context) {
        if (controller != null || connecting) return
        connecting = true
        val app = ctx.applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener({
            try { controller = future.get(); attach() } catch (e: Exception) { } finally { connecting = false }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun attach() {
        val c = controller ?: return
        c.addListener(object : Player.Listener { override fun onEvents(player: Player, events: Player.Events) { publish() } })
        publish()
        main.launch { while (isActive) { delay(500); if (Remote.target.value != null || controller?.isPlaying == true) publish() } }
        pending?.invoke(); pending = null
    }

    private fun publish() {
        val device = Remote.target.value
        if (device != null) { publishRemote(device); return }
        val c = controller ?: return
        ui.value = PlayerUi(
            item = c.currentMediaItem, playing = c.isPlaying, buffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0), durationMs = c.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            shuffle = c.shuffleModeEnabled, repeat = c.repeatMode,
            queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }, index = c.currentMediaItemIndex
        )
    }

    /** Shows what the chosen TV or watch is playing. Its position is moved on from the time it last reported. */
    private fun publishRemote(device: String) {
        val d = Remote.devices.value[device]
        val now = System.currentTimeMillis()
        val pos = if (d == null) 0L else if (d.playing) d.positionMs + (now - d.seenAt) else d.positionMs
        ui.value = PlayerUi(
            item = d?.let { Repo.songById(it.songId)?.toMediaItem() },
            playing = d?.playing == true, positionMs = pos.coerceAtLeast(0), durationMs = d?.durationMs ?: 0L,
            queue = d?.queue.orEmpty().mapNotNull { Repo.songById(it)?.toMediaItem() }, index = d?.index ?: 0
        )
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending = { controller?.let(block) }
    }

    private fun remote() = Remote.target.value != null

    /** Plays [songs] as a queue, starting at [index]. When a TV or watch is chosen, that device plays it. */
    fun play(songs: List<Song>, index: Int, startMs: Long = 0L) {
        if (remote()) {
            Remote.command("play") { put("ids", JSONArray(songs.map { it.id })); put("i", index); put("pos", startMs) }
            withController { it.pause() }
            return
        }
        withController { c ->
            c.setMediaItems(songs.map { it.toMediaItem() }, index.coerceIn(0, (songs.size - 1).coerceAtLeast(0)), startMs); c.prepare(); c.play()
        }
    }

    /** Moves playback to a TV or watch ([device]), carrying the current queue over, or back to this phone (null). */
    fun moveTo(device: String?) {
        if (device == null) { Remote.target.value = null; return }
        val s = ui.value
        Remote.target.value = device
        withController { it.pause() }
        if (s.queue.isNotEmpty()) Remote.command("play") {
            put("ids", JSONArray(s.queue.map { it.mediaId })); put("i", s.index); put("pos", s.positionMs)
        }
    }

    fun toggle() { if (remote()) Remote.command("toggle") else withController { c -> if (c.isPlaying) c.pause() else c.play() } }
    fun pause() { if (remote()) Remote.command("pause") else withController { it.pause() } }
    fun next() { if (remote()) Remote.command("next") else withController { it.seekToNextMediaItem() } }
    fun previous() { if (remote()) Remote.command("prev") else withController { c -> if (c.currentPosition > 4000) c.seekTo(0) else c.seekToPreviousMediaItem() } }
    fun seekTo(ms: Long) { if (remote()) Remote.command("seek") { put("pos", ms) } else withController { it.seekTo(ms) } }
    fun jumpTo(index: Int) { if (!remote()) withController { it.seekTo(index, 0L) } }
    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withController { it.repeatMode = when (it.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF } }
    fun playNext(song: Song) = withController { c -> c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem()) }
    fun addToQueue(song: Song) = withController { it.addMediaItem(song.toMediaItem()) }
    fun stop() = withController { it.pause() }

    /** Pauses after [minutes] on the device being played. Pass 0 to cancel the timer. */
    fun sleepIn(minutes: Int) {
        sleepJob?.cancel()
        if (minutes > 0) sleepJob = main.launch { delay(minutes * 60_000L); pause() }
    }
}
