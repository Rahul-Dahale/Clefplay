package com.clefplay.core

import java.text.Normalizer

data class ArtistHit(val name: String, val songCount: Int, val cover: String)
data class AlbumHit(val name: String, val artist: String, val songCount: Int, val cover: String)
data class SearchResult(val songs: List<Song>, val artists: List<ArtistHit>, val albums: List<AlbumHit>)
data class Filters(val genre: String? = null, val language: String? = null, val decade: Int? = null, val mood: String? = null)

private val MARKS = Regex("[\\u0300-\\u036f]")
private val JUNK = Regex("[^\\p{L}\\p{N}]+")

fun norm(s: String): String = JUNK.replace(MARKS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), ""), " ").trim()

private fun edit(a: String, b: String, max: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > max) return max + 1
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1); cur[0] = i
        for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        prev = cur
    }
    return prev[b.length]
}

/** How well [tokens] match one text: starts-with beats word-start beats contains beats a small typo. 0 = a token did not match. */
private fun fieldScore(text: String, tokens: List<String>): Double {
    if (text.isEmpty()) return 0.0
    val words = text.split(' ').filter { it.isNotEmpty() }
    var total = 0.0
    for (t in tokens) {
        total += when {
            text.startsWith(t) -> 3.0
            words.any { it.startsWith(t) } -> 2.0
            text.contains(t) -> 1.0
            t.length >= 4 && words.any { edit(it, t, if (t.length >= 7) 2 else 1) <= (if (t.length >= 7) 2 else 1) } -> 0.8
            else -> return 0.0
        }
    }
    return total
}

fun matches(s: Song, f: Filters) =
    (f.genre == null || s.genre.equals(f.genre, true)) && (f.language == null || s.language.equals(f.language, true)) &&
        (f.mood == null || s.mood.equals(f.mood, true)) && (f.decade == null || (s.year / 10 * 10) == f.decade)

/** Searches song name, artist name, album name and genre. Typo tolerant, no accents needed. */
fun search(all: List<Song>, query: String, f: Filters = Filters()): SearchResult {
    val tokens = norm(query).split(' ').filter { it.isNotEmpty() }
    val pool = all.filter { matches(it, f) }
    if (tokens.isEmpty()) return SearchResult(pool, emptyList(), emptyList())
    val scored = pool.mapNotNull { s ->
        val t = fieldScore(norm(s.title), tokens) * 3; val a = fieldScore(norm(s.artist), tokens) * 2
        val al = fieldScore(norm(s.album), tokens) * 1.5; val g = fieldScore(norm(s.genre), tokens)
        val best = maxOf(t, a, al, g)
        // every word of the search may be spread over title, artist and album ("kesariya arijit")
        val combined = fieldScore(norm("${s.title} ${s.artist} ${s.album}"), tokens)
        val score = maxOf(best, combined)
        if (score > 0) s to score else null
    }.sortedWith(compareByDescending<Pair<Song, Double>> { it.second }.thenBy { it.first.title.lowercase() })
    val songs = scored.map { it.first }
    val artists = pool.groupBy { it.artist }.filter { fieldScore(norm(it.key), tokens) > 0 }.map { (n, l) -> ArtistHit(n, l.size, l.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()) }.sortedByDescending { it.songCount }
    val albums = pool.filter { it.album.isNotBlank() }.groupBy { it.album to it.artist }.filter { fieldScore(norm(it.key.first), tokens) > 0 }.map { (k, l) -> AlbumHit(k.first, k.second, l.size, l.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()) }
    return SearchResult(songs, artists, albums)
}

enum class Sort(val label: String) { NEWEST("Newest"), TITLE("Title A–Z"), ARTIST("Artist A–Z"), YEAR("Year") }

fun List<Song>.ordered(sort: Sort): List<Song> = when (sort) {
    Sort.NEWEST -> sortedByDescending { it.createdAt }
    Sort.TITLE -> sortedBy { it.title.lowercase() }
    Sort.ARTIST -> sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    Sort.YEAR -> sortedByDescending { it.year }
}
