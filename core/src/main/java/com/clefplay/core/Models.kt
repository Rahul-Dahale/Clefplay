package com.clefplay.core

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONObject

/** One song. [id] is the YouTube video id. */
data class Song(val id: String, val title: String, val artist: String, val durationMs: Long = 0, val cover: String = "")

/** An album or an artist found by search. */
data class MusicPage(val url: String, val title: String, val subtitle: String, val cover: String, val artist: Boolean)

data class Shelf(val title: String, val songs: List<Song>)

data class Playlist(val id: String, val name: String, val songs: List<Song>)

fun Song.toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("artist", artist).put("ms", durationMs).put("cover", cover)

fun songFrom(o: JSONObject) = Song(o.getString("id"), o.optString("title"), o.optString("artist"), o.optLong("ms"), o.optString("cover"))

/** The address the playback service turns into a real stream (or a downloaded file). */
fun streamUri(id: String): Uri = Uri.parse("clefplay://yt/$id")

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(streamUri(id))
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist)
            .setArtworkUri(if (cover.isBlank()) null else Uri.parse(cover))
            .setIsPlayable(true).setIsBrowsable(false).build()
    ).build()

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
