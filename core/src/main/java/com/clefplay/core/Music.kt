package com.clefplay.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

private object NetDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.let { it.toRequestBody() }
        val builder = okhttp3.Request.Builder().url(request.url()).method(request.httpMethod(), body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        http.newCall(builder.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("YouTube asked for a check. Try again later.", request.url())
            return Response(r.code, r.message, r.headers.toMultimap(), r.body?.string(), r.request.url.toString())
        }
    }
}

/** Search and streaming straight from YouTube Music, on the device. There is no Clefplay server. */
object Music {
    private val youtube by lazy {
        NewPipe.init(NetDownloader)
        ServiceList.YouTube
    }

    private class Stream(val url: String, val until: Long)

    private val streams = ConcurrentHashMap<String, Stream>()
    private val searches = ConcurrentHashMap<String, List<Song>>()

    private fun videoId(url: String) = url.substringAfter("v=", "").substringBefore('&')

    private fun cover(images: List<Image>): String {
        val url = images.maxByOrNull { it.height }?.url.orEmpty()
        // YouTube Music covers carry their size in the address, so ask for a bigger one.
        return url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
    }

    private fun song(item: StreamInfoItem): Song? {
        val id = videoId(item.url)
        if (id.isEmpty()) return null
        return Song(id, item.name, item.uploaderName.orEmpty().removeSuffix(" - Topic"), item.duration.coerceAtLeast(0) * 1000, cover(item.thumbnails))
    }

    suspend fun search(query: String): List<Song> = withContext(Dispatchers.IO) {
        searches[query] ?: run {
            val handler = youtube.searchQHFactory.fromQuery(query, listOf("music_songs"), "")
            val songs = SearchInfo.getInfo(youtube, handler).relatedItems
                .filterIsInstance<StreamInfoItem>().mapNotNull { song(it) }.distinctBy { it.id }
            if (songs.isNotEmpty()) searches[query] = songs
            songs
        }
    }

    private fun find(query: String, filter: String) =
        SearchInfo.getInfo(youtube, youtube.searchQHFactory.fromQuery(query, listOf(filter), "")).relatedItems

    suspend fun albums(query: String): List<MusicPage> = withContext(Dispatchers.IO) {
        runCatching {
            find(query, "music_albums").filterIsInstance<PlaylistInfoItem>()
                .map { MusicPage(it.url, it.name, it.uploaderName.orEmpty(), cover(it.thumbnails), artist = false) }
        }.getOrDefault(emptyList())
    }

    suspend fun artists(query: String): List<MusicPage> = withContext(Dispatchers.IO) {
        runCatching {
            find(query, "music_artists").filterIsInstance<ChannelInfoItem>()
                .map { MusicPage(it.url, it.name, "Artist", cover(it.thumbnails), artist = true) }
        }.getOrDefault(emptyList())
    }

    /** The tracks of an album found by [albums]. */
    suspend fun tracks(album: MusicPage): List<Song> = withContext(Dispatchers.IO) {
        PlaylistInfo.getInfo(youtube, album.url).relatedItems.mapNotNull { song(it) }.map {
            it.copy(cover = album.cover, artist = it.artist.ifBlank { album.subtitle })
        }
    }

    /** YouTube's endless mix for a song, so the queue follows what is playing. */
    suspend fun radio(id: String): List<Song> = withContext(Dispatchers.IO) {
        val mix = runCatching {
            PlaylistInfo.getInfo(youtube, "https://www.youtube.com/watch?v=$id&list=RD$id").relatedItems
                .filter { it.duration in 60L..600L }.mapNotNull { song(it) }
        }.getOrDefault(emptyList())
        mix.ifEmpty { related(id) }.filter { it.id != id }.distinctBy { it.id }
    }

    private val homeRows = listOf(
        "Trending now" to "trending songs",
        "New releases" to "new songs this week",
        "Bollywood" to "latest hindi songs",
        "Punjabi" to "punjabi hits",
        "Global hits" to "global top hits",
        "Chill" to "lofi chill songs",
    )

    val moods = listOf("Relax", "Energize", "Workout", "Focus", "Party", "Romance", "Sad")

    suspend fun home(): List<Shelf> = coroutineScope {
        homeRows.map { (title, query) ->
            async { Shelf(title, runCatching { search(query) }.getOrDefault(emptyList())) }
        }.awaitAll().filter { it.songs.isNotEmpty() }
    }

    private fun info(id: String): StreamInfo = StreamInfo.getInfo(youtube, "https://www.youtube.com/watch?v=$id")

    /** Songs like [id], used to keep playing when the queue runs out. */
    suspend fun related(id: String): List<Song> = withContext(Dispatchers.IO) {
        runCatching {
            info(id).relatedItems.filterIsInstance<StreamInfoItem>()
                .filter { it.duration in 60L..600L }.mapNotNull { song(it) }
        }.getOrDefault(emptyList())
    }

    /** The audio address for a song. Blocks, so only call it off the main thread. */
    fun streamUrl(id: String): String {
        streams[id]?.takeIf { it.until > System.currentTimeMillis() }?.let { return it.url }
        try {
            val all = info(id).audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            val best = all.maxByOrNull { it.averageBitrate } ?: throw IOException("No audio for this song")
            streams[id] = Stream(best.content, System.currentTimeMillis() + 3_600_000)
            return best.content
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: "Could not load this song", e)
        }
    }

    fun forget(id: String) {
        streams.remove(id)
    }
}
