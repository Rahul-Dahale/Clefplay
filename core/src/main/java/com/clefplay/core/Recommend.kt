package com.clefplay.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class HomeData(val hero: List<Song>, val badges: Map<String, String>, val shelves: List<Shelf>)

/** Builds Home from what was played and liked on this device. */
object Recommend {
    private var cached: HomeData? = null
    private var cachedAt = 0L

    private fun mainArtist(song: Song) = song.artist.split(",", "&", " and ", " feat", " x ").first().trim()

    /** The artists listened to most, with recent plays counting more. */
    private fun topArtists(recent: List<Song>, liked: List<Song>): List<String> {
        val score = HashMap<String, Int>()
        fun add(name: String, points: Int) {
            score[name] = (score[name] ?: 0) + points
        }
        recent.forEachIndexed { i, song -> add(mainArtist(song), (50 - i).coerceAtLeast(5)) }
        liked.take(50).forEach { add(mainArtist(it), 30) }
        return score.filterKeys { it.length > 1 }.entries.sortedByDescending { it.value }.take(3).map { it.key }
    }

    private class Release(val date: String, val title: String, val artist: String, val art: String)

    /** Songs released in the last six months, with release dates and artwork from Apple's iTunes Search. */
    private fun releasesBy(artist: String): List<Release> = runCatching {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = day.format(Calendar.getInstance().time)
        val since = day.format(Calendar.getInstance().apply { add(Calendar.MONTH, -6) }.time)
        val country = Locale.getDefault().country.ifBlank { "US" }
        val url = "https://itunes.apple.com/search?entity=song&attribute=artistTerm&limit=100&country=$country&term=" +
            URLEncoder.encode(artist, "UTF-8")
        val body = http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { it.body!!.string() }
        val results = JSONObject(body).getJSONArray("results")
        (0 until results.length()).map { results.getJSONObject(it) }
            .map {
                Release(
                    it.optString("releaseDate").take(10), it.optString("trackName"), it.optString("artistName"),
                    it.optString("artworkUrl100").replace("100x100bb", "1000x1000bb"),
                )
            }
            .filter { it.date >= since && it.date <= today && it.artist.contains(artist, ignoreCase = true) }
            .sortedByDescending { it.date }
            .distinctBy { it.title.lowercase().substringBefore('(').trim() }
            .take(4)
    }.getOrDefault(emptyList())

    private suspend fun newReleases(artists: List<String>): List<Song> = coroutineScope {
        val found = withContext(Dispatchers.IO) { artists.flatMap { releasesBy(it) } }
        found.sortedByDescending { it.date }.take(10).map { release ->
            async {
                val name = release.title.substringBefore('(').trim()
                runCatching { Music.search("$name ${release.artist}") }.getOrDefault(emptyList())
                    .firstOrNull { it.title.contains(name, ignoreCase = true) }
                    ?.copy(cover = release.art)
            }
        }.awaitAll().filterNotNull().distinctBy { it.id }
    }

    /** Only square album art looks good at banner size. */
    private fun sharp(song: Song) = song.cover.contains("mzstatic.com") || song.cover.contains("googleusercontent.com")

    suspend fun home(refresh: Boolean = false): HomeData {
        cached?.takeIf { !refresh && System.currentTimeMillis() - cachedAt < 20 * 60_000 }?.let { return it }
        return build().also {
            if (it.shelves.isNotEmpty()) {
                cached = it
                cachedAt = System.currentTimeMillis()
            }
        }
    }

    private suspend fun build(): HomeData = coroutineScope {
        val recent = Library.recent.value
        val liked = Library.liked.value
        val artists = topArtists(recent, liked)
        val heard = recent.map { it.id }.toSet()

        val mixes = (recent.take(2) + liked.take(1)).distinctBy { it.id }.map { async { Music.radio(it.id) } }
        val byArtist = artists.map { name ->
            async { Shelf("More from $name", runCatching { Music.search(name) }.getOrDefault(emptyList())) }
        }
        val fresh = async { newReleases(artists) }
        val general = async { Music.home() }

        // Takes one song from each mix in turn.
        val lists = mixes.awaitAll()
        val forYou = (0 until (lists.maxOfOrNull { it.size } ?: 0))
            .flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
            .distinctBy { it.id }.filter { it.id !in heard }.take(25)
        val releases = fresh.await()
        val others = general.await()
        val favourites = byArtist.awaitAll().filter { it.songs.isNotEmpty() }

        val shelves = listOf(Shelf("Made for you", forYou), Shelf("New releases for you", releases)).filter { it.songs.isNotEmpty() } +
            favourites + others

        val newOnes = releases.filter { sharp(it) }.take(3)
        val picks = (favourites.flatMap { it.songs.take(2) } + forYou).filter { sharp(it) && it.id !in heard }
        val trending = others.flatMap { it.songs.take(3) }.filter { sharp(it) }
        val hero = (newOnes + picks.take(5 - newOnes.size) + trending).distinctBy { it.id }.take(5)
        val badges = hero.associate { song ->
            song.id to when (song) {
                in newOnes -> "NEW RELEASE"
                in picks -> "FOR YOU"
                else -> "TRENDING"
            }
        }
        HomeData(hero, badges, shelves)
    }
}
