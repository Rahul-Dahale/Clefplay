package com.clefplay.core

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Song(
    val id: String, val title: String, val artist: String, val album: String, val genre: String,
    val language: String, val mood: String, val year: Int, val durationMs: Long,
    val audioUrl: String, val coverUrl: String, val createdAt: String
)

data class Playlist(val id: String, val name: String, val songIds: List<String>)
data class User(val id: String, val email: String, val name: String, val isAdmin: Boolean)
data class Session(val access: String, val refresh: String, val userId: String, val email: String)
data class Resume(val songId: String, val positionMs: Long)
data class AuthResult(val ok: Boolean, val message: String?)
class ApiException(message: String) : Exception(message)

/** A playable item for the player. Uses the downloaded file when there is one. */
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(Repo.playUri(this))
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).setGenre(genre)
            .setArtworkUri(Repo.cover(this).takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .setIsPlayable(true).setIsBrowsable(false).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(Bundle().apply { putLong("durationMs", durationMs) }).build()
    ).build()

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60)
}
