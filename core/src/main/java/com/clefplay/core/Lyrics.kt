package com.clefplay.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder

/** [timeMs] is -1 for lyrics without timing. */
data class LyricLine(val timeMs: Long, val text: String)

/** Lyrics from the free LRCLIB service. */
object Lyrics {
    private val stamp = Regex("""^\[(\d+):(\d+(?:\.\d+)?)]\s?(.*)$""")

    suspend fun find(song: Song): List<LyricLine> = withContext(Dispatchers.IO) {
        runCatching {
            val title = song.title.replace(Regex("""\s*[(\[].*?[)\]]"""), "")
            val url = "https://lrclib.net/api/search?track_name=" + URLEncoder.encode(title, "UTF-8") +
                "&artist_name=" + URLEncoder.encode(song.artist, "UTF-8")
            val request = okhttp3.Request.Builder().url(url).header("User-Agent", "Clefplay").build()
            val results = http.newCall(request).execute().use { JSONArray(it.body!!.string()) }
            val all = (0 until results.length()).map { results.getJSONObject(it) }
            fun text(key: String) = all.firstNotNullOfOrNull { o ->
                if (o.isNull(key)) null else o.optString(key).takeIf { it.isNotBlank() }
            }
            val synced = text("syncedLyrics")
            if (synced != null) {
                synced.lines().mapNotNull { line ->
                    stamp.find(line.trim())?.destructured?.let { (m, s, words) ->
                        LyricLine((m.toLong() * 60_000) + (s.toDouble() * 1000).toLong(), words.ifBlank { "♪" })
                    }
                }
            } else {
                text("plainLyrics")?.lines()?.map { LyricLine(-1, it) }.orEmpty()
            }
        }.getOrDefault(emptyList())
    }
}
