package com.clefplay.core

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Background playback with notification, lock screen, headset and Android Auto controls. */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var retried: String? = null
    private var loadingMore = false

    override fun onCreate() {
        super.onCreate()
        Library.init(this)

        val web = DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT).setAllowCrossProtocolRedirects(true)
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, web)) { spec ->
            if (spec.uri.scheme != "clefplay") {
                spec
            } else {
                val id = spec.uri.lastPathSegment.orEmpty()
                val file = Library.file(id)
                spec.withUri(if (file.exists()) Uri.fromFile(file) else Uri.parse(Music.streamUrl(id)))
            }
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val item = mediaItem ?: return
                Library.played(songOf(item))
                keepPlaying(player)
            }

            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId ?: return
                // Stream addresses expire, so get a new one and try once more.
                if (retried != id) {
                    retried = id
                    Music.forget(id)
                    player.prepare()
                } else {
                    PlayerClient.message.value = "Could not play this song"
                    if (player.hasNextMediaItem()) {
                        player.seekToNextMediaItem()
                        player.prepare()
                    }
                }
            }
        })

        val builder = MediaLibrarySession.Builder(this, player, Callback())
        (packageManager.getLaunchIntentForPackage(packageName) ?: packageManager.getLeanbackLaunchIntentForPackage(packageName))?.let {
            builder.setSessionActivity(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        session = builder.build()
    }

    /** Adds songs like the current one when the last one in the queue starts. */
    private fun keepPlaying(player: Player) {
        if (loadingMore || player.repeatMode != Player.REPEAT_MODE_OFF || player.hasNextMediaItem()) return
        val id = player.currentMediaItem?.mediaId ?: return
        loadingMore = true
        scope.launch {
            val found = Music.radio(id)
            loadingMore = false
            // The listener moved on while this was loading, so look again for the new song.
            if (player.currentMediaItem?.mediaId != id) {
                keepPlaying(player)
                return@launch
            }
            val queue = (0 until player.mediaItemCount).map { songOf(player.getMediaItemAt(it)) }
            val ids = queue.map { it.id }.toSet()
            val titles = queue.map { plainTitle(it.title) }.toMutableSet()
            // Skips other uploads of songs that are already queued.
            val more = found.filter { it.id !in ids && titles.add(plainTitle(it.title)) }.take(15)
            if (more.isNotEmpty()) player.addMediaItems(more.map { it.toMediaItem() })
        }
    }

    private fun plainTitle(title: String) = title.lowercase().substringBefore('(').substringBefore('[').substringBefore('|').trim()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).build()
    ).build()

    private fun known() = Library.liked.value + Library.recent.value + Library.downloads.value + Library.playlists.value.flatMap { it.songs }

    private fun children(parent: String): List<MediaItem> = when {
        parent == "root" -> listOf(folder("recent", "Recently played"), folder("liked", "Liked songs"), folder("playlists", "Playlists"), folder("downloads", "Downloads"))
        parent == "recent" -> Library.recent.value.map { it.toMediaItem() }
        parent == "liked" -> Library.liked.value.map { it.toMediaItem() }
        parent == "downloads" -> Library.downloads.value.map { it.toMediaItem() }
        parent == "playlists" -> Library.playlists.value.map { folder("pl:${it.id}", it.name) }
        parent.startsWith("pl:") -> Library.playlists.value.firstOrNull { it.id == parent.removePrefix("pl:") }?.songs.orEmpty().map { it.toMediaItem() }
        else -> emptyList()
    }

    private inner class Callback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(folder("root", "Clefplay"), params))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val all = children(parentId)
            val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceAtMost(all.size.toLong()).toInt()
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params))
        }

        // Items arrive without their address, so it is added back here.
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val items = mediaItems.map { item ->
                val full = known().firstOrNull { it.id == item.mediaId }?.toMediaItem() ?: item
                full.buildUpon().setUri(streamUri(full.mediaId)).build()
            }.toMutableList()
            return Futures.immediateFuture(items)
        }
    }
}

fun songOf(item: MediaItem): Song {
    val m = item.mediaMetadata
    return Song(item.mediaId, m.title?.toString().orEmpty(), m.artist?.toString().orEmpty(), cover = m.artworkUri?.toString().orEmpty())
}
