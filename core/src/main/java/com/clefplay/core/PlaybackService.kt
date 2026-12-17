package com.clefplay.core

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays music in the background with a notification and lock-screen controls.
 * It also publishes a browse tree, which is what Android Auto, Wear OS and Bluetooth controls use.
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { mediaItem?.mediaId?.let { Repo.recordPlay(it) } }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) saveResume() }
        })
        main.launch { while (true) { delay(20_000); if (player.isPlaying) saveResume() } }
        session = MediaLibrarySession.Builder(this, player, LibraryCallback()).build()
    }

    private fun saveResume() {
        val p = session?.player ?: return
        p.currentMediaItem?.mediaId?.let { Repo.saveResume(it, p.currentPosition) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run { player.release(); release() }; session = null
        super.onDestroy()
    }

    private fun folder(id: String, title: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()
    ).build()

    private fun children(parent: String): List<MediaItem> {
        val songs = Repo.songs.value
        fun byIds(ids: List<String>) = ids.mapNotNull { id -> songs.firstOrNull { it.id == id } }.map { it.toMediaItem() }
        return when {
            parent == "root" -> listOf(folder("recent", "Recently played"), folder("liked", "Liked songs"), folder("playlists", "Playlists"),
                folder("genres", "Genres"), folder("all", "All songs"), folder("downloads", "Downloads"))
            parent == "recent" -> byIds(Repo.recent.value)
            parent == "liked" -> songs.filter { it.id in Repo.liked.value }.map { it.toMediaItem() }
            parent == "all" -> songs.sortedBy { it.title.lowercase() }.map { it.toMediaItem() }
            parent == "downloads" -> Repo.allSongs.value.filter { it.id in Repo.downloaded.value }.map { it.toMediaItem() }
            parent == "playlists" -> Repo.playlists.value.map { folder("pl:${it.id}", it.name) }
            parent == "genres" -> songs.map { it.genre }.distinct().sorted().map { folder("genre:$it", it) }
            parent.startsWith("pl:") -> byIds(Repo.playlists.value.firstOrNull { it.id == parent.removePrefix("pl:") }?.songIds.orEmpty())
            parent.startsWith("genre:") -> songs.filter { it.genre == parent.removePrefix("genre:") }.map { it.toMediaItem() }
            else -> emptyList()
        }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder("root", "Clefplay"), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> {
            val item = if (mediaId == "root") folder("root", "Clefplay") else Repo.songById(mediaId)?.toMediaItem()
            return Futures.immediateFuture(if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE))
        }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val all = children(parentId); val from = (page * pageSize).coerceAtMost(all.size); val to = (from + pageSize).coerceAtMost(all.size)
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params))
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item -> if (item.localConfiguration != null) item else Repo.songById(item.mediaId)?.toMediaItem() ?: item }.toMutableList()
            return Futures.immediateFuture(resolved)
        }
    }
}
