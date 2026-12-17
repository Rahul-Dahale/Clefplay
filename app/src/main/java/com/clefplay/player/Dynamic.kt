package com.clefplay.player

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.clefplay.core.Repo
import com.clefplay.core.Song

/** Reads the colours of a song's cover and applies them to the whole app. */
object AlbumColors {
    private class Pick(val tint: Color?, val accent: Color?)
    private val cache = LinkedHashMap<String, Pick>()

    /** Call whenever the playing song changes. With album colours off, the default colours come back. */
    suspend fun apply(ctx: Context, song: Song?) {
        if (song == null || !Look.albumColors) { Look.tint = null; Look.accent = DefaultAccent; return }
        val pick = cache[song.id] ?: read(ctx, song) ?: Pick(null, null)
        cache[song.id] = pick
        if (cache.size > 80) cache.remove(cache.keys.first())
        Look.tint = pick.tint
        Look.accent = pick.accent ?: DefaultAccent
    }

    private suspend fun read(ctx: Context, song: Song): Pick? {
        val url = Repo.cover(song).takeIf { it.isNotBlank() } ?: return null
        val request = ImageRequest.Builder(ctx).data(url).size(128).allowHardware(false).build()
        val bitmap = (ctx.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return null
        val p = Palette.from(bitmap).maximumColorCount(16).generate()
        fun colour(v: Int) = v.takeIf { it != 0 }?.let { Color(it) }
        val accent = colour(p.getVibrantColor(0)) ?: colour(p.getLightVibrantColor(0)) ?: colour(p.getMutedColor(0))
        return Pick(colour(p.getDominantColor(0)), accent)
    }
}
