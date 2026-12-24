package com.clefplay.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/** Likes, history, playlists, downloads and settings, all kept on this device. */
object Library {
    private lateinit var prefs: SharedPreferences
    private lateinit var folder: File
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val liked = MutableStateFlow<List<Song>>(emptyList())
    val recent = MutableStateFlow<List<Song>>(emptyList())
    val downloads = MutableStateFlow<List<Song>>(emptyList())
    val playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val downloading = MutableStateFlow<Set<String>>(emptySet())
    val coverColours = MutableStateFlow(true)

    /** 0 follows the device, 1 is light, 2 is dark. */
    val themeMode = MutableStateFlow(0)
    val searches = MutableStateFlow<List<String>>(emptyList())

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        val app = context.applicationContext
        prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)
        folder = File(app.filesDir, "downloads").apply { mkdirs() }
        liked.value = read("liked")
        recent.value = read("recent")
        downloads.value = read("downloads").filter { file(it.id).exists() }
        coverColours.value = prefs.getBoolean("coverColours", true)
        themeMode.value = prefs.getInt("themeMode", 0)
        searches.value = prefs.getString("searches", "").orEmpty().split('\n').filter { it.isNotBlank() }
        playlists.value = runCatching {
            val a = JSONArray(prefs.getString("playlists", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map { Playlist(it.getString("id"), it.getString("name"), songs(it.getJSONArray("songs"))) }
        }.getOrDefault(emptyList())
    }

    private fun songs(a: JSONArray) = (0 until a.length()).map { songFrom(a.getJSONObject(it)) }
    private fun json(list: List<Song>) = JSONArray(list.map { it.toJson() })
    private fun read(key: String) = runCatching { songs(JSONArray(prefs.getString(key, "[]"))) }.getOrDefault(emptyList())
    private fun write(key: String, list: List<Song>) = prefs.edit().putString(key, json(list).toString()).apply()

    fun toggleLike(song: Song) {
        liked.value = if (liked.value.any { it.id == song.id }) liked.value.filter { it.id != song.id } else listOf(song) + liked.value
        write("liked", liked.value)
    }

    fun played(song: Song) {
        recent.value = (listOf(song) + recent.value.filter { it.id != song.id }).take(50)
        write("recent", recent.value)
    }

    fun setCoverColours(on: Boolean) {
        coverColours.value = on
        prefs.edit().putBoolean("coverColours", on).apply()
    }

    fun setThemeMode(mode: Int) {
        themeMode.value = mode
        prefs.edit().putInt("themeMode", mode).apply()
    }

    fun searched(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        saveSearches((listOf(q) + searches.value.filter { !it.equals(q, ignoreCase = true) }).take(8))
    }

    fun clearSearches() = saveSearches(emptyList())

    private fun saveSearches(list: List<String>) {
        searches.value = list
        prefs.edit().putString("searches", list.joinToString("\n")).apply()
    }

    private fun savePlaylists() {
        val a = JSONArray(playlists.value.map { JSONObject().put("id", it.id).put("name", it.name).put("songs", json(it.songs)) })
        prefs.edit().putString("playlists", a.toString()).apply()
    }

    fun createPlaylist(name: String, first: Song? = null) {
        playlists.value = playlists.value + Playlist(UUID.randomUUID().toString(), name, listOfNotNull(first))
        savePlaylists()
    }

    fun addToPlaylist(id: String, song: Song) {
        playlists.value = playlists.value.map {
            if (it.id == id) it.copy(songs = it.songs.filter { s -> s.id != song.id } + song) else it
        }
        savePlaylists()
    }

    fun deletePlaylist(id: String) {
        playlists.value = playlists.value.filter { it.id != id }
        savePlaylists()
    }

    fun file(id: String) = File(folder, "$id.audio")

    fun removeDownload(id: String) {
        file(id).delete()
        downloads.value = downloads.value.filter { it.id != id }
        write("downloads", downloads.value)
    }

    fun download(song: Song) {
        if (song.id in downloading.value || downloads.value.any { it.id == song.id }) return
        downloading.value = downloading.value + song.id
        io.launch {
            val part = File(folder, "${song.id}.part")
            try {
                fetch(Music.streamUrl(song.id), part)
                if (!part.renameTo(file(song.id))) throw IOException("Could not save the file")
                synchronized(this@Library) {
                    downloads.value = listOf(song) + downloads.value
                    write("downloads", downloads.value)
                }
            } catch (e: Exception) {
                part.delete()
                Music.forget(song.id)
                PlayerClient.message.value = "Download failed: ${song.title}"
            } finally {
                synchronized(this@Library) { downloading.value = downloading.value - song.id }
            }
        }
    }

    /** Fetches in 1 MB pieces, because YouTube slows down one long request. */
    private fun fetch(url: String, target: File) {
        val step = 1L shl 20
        var start = 0L
        target.outputStream().use { out ->
            while (true) {
                val request = okhttp3.Request.Builder().url(url).header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=$start-${start + step - 1}").build()
                var done = false
                http.newCall(request).execute().use { r ->
                    if (r.code != 200 && r.code != 206) throw IOException("HTTP ${r.code}")
                    val bytes = r.body!!.bytes()
                    out.write(bytes)
                    start += bytes.size
                    val total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                    done = r.code == 200 || bytes.isEmpty() || (if (total != null) start >= total else bytes.size < step)
                }
                if (done) break
            }
        }
    }
}
