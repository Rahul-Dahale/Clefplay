package com.clefplay.core

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class SongDraft(val title: String, val artist: String, val album: String, val genre: String, val language: String, val mood: String, val year: Int, val durationMs: Long)

/**
 * The one place that knows about the music, likes, playlists, downloads and account.
 * Everything is cached on the phone, so the app opens instantly and works offline.
 */
object Repo {
    private var inited = false
    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var dir: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val allSongs = MutableStateFlow<List<Song>>(emptyList())
    val downloaded = MutableStateFlow<Set<String>>(emptySet())
    val offline = MutableStateFlow(false)
    val online = MutableStateFlow(true)
    val user = MutableStateFlow<User?>(null)
    val liked = MutableStateFlow<Set<String>>(emptySet())
    val playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val recent = MutableStateFlow<List<String>>(emptyList())
    val resume = MutableStateFlow<Resume?>(null)
    val progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val notice = MutableStateFlow<String?>(null)

    /** Songs you can see right now. In offline mode only downloaded songs are shown. */
    val songs: StateFlow<List<Song>> = combine(allSongs, downloaded, offline) { s, d, o -> if (o) s.filter { it.id in d } else s }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun init(c: Context) {
        if (inited) return; inited = true
        app = c.applicationContext; prefs = app.getSharedPreferences("clefplay", Context.MODE_PRIVATE)
        dir = File(app.filesDir, "music").apply { mkdirs() }
        prefs.getString("session", null)?.let { s -> runCatching { val o = JSONObject(s); Api.session = Session(o.getString("a"), o.getString("r"), o.getString("u"), o.getString("e")) } }
        Api.onSession = { s ->
            val e = prefs.edit()
            // "Remember me" off: the session is kept only in memory, so the next launch asks for a login
            if (s != null && prefs.getBoolean("remember", true)) e.putString("session", JSONObject().put("a", s.access).put("r", s.refresh).put("u", s.userId).put("e", s.email).toString())
            else e.remove("session")
            e.apply()
            if (s == null) user.value = null
        }
        prefs.getString("user", null)?.let { s -> runCatching { val o = JSONObject(s); user.value = User(o.getString("id"), o.optString("email"), o.optString("name"), o.optBoolean("admin")) } }
        offline.value = prefs.getBoolean("offline", false)
        runCatching { val f = File(app.filesDir, "catalog.json"); if (f.exists()) allSongs.value = parseSongs(JSONArray(f.readText())) }
        runCatching { val a = JSONArray(prefs.getString("searches", "[]")); searches.value = (0 until a.length()).map { a.getString(it) } }
        readLibrary(); scanDownloads(); watchNetwork()
        if (Api.session != null) scope.launch { refreshAll() }
    }

    // ---------------- account ----------------
    suspend fun signIn(email: String, password: String, remember: Boolean = true): AuthResult = withContext(Dispatchers.IO) {
        prefs.edit().putBoolean("remember", remember).apply()
        try { val s = Api.signIn(email.trim(), password); startSession(s); AuthResult(true, null) } catch (e: Exception) { AuthResult(false, friendly(e)) }
    }

    suspend fun signUp(email: String, password: String, name: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            val s = Api.signUp(email.trim(), password, name.trim())
            if (s == null) AuthResult(true, "Check your email to confirm your account, then log in.") else { startSession(s); AuthResult(true, null) }
        } catch (e: Exception) { AuthResult(false, friendly(e)) }
    }

    suspend fun resetPassword(email: String): AuthResult = withContext(Dispatchers.IO) {
        try { Api.recover(email.trim()); AuthResult(true, "We sent a reset link to $email. Check your inbox and spam folder.") } catch (e: Exception) { AuthResult(false, friendly(e)) }
    }

    suspend fun resendConfirmation(email: String): AuthResult = withContext(Dispatchers.IO) {
        try { Api.resendConfirmation(email.trim()); AuthResult(true, "Sent. Check your inbox and spam folder.") } catch (e: Exception) { AuthResult(false, friendly(e)) }
    }

    /** Signs in with the one-time code that a TV or watch received from the phone (see Pairing). */
    suspend fun signInWithCode(tokenHash: String): AuthResult = withContext(Dispatchers.IO) {
        try { startSession(Api.verifyOtp(tokenHash)); AuthResult(true, null) } catch (e: Exception) { AuthResult(false, friendly(e)) }
    }

    /** Opens the app from the link in a confirmation email: clefplay://auth#access_token=...&refresh_token=... */
    fun completeEmailLink(access: String, refresh: String) = scope.launch {
        val r = try { startSession(Api.sessionFromTokens(access, refresh)); AuthResult(true, "Email confirmed. Welcome to Clefplay!") } catch (e: Exception) { AuthResult(false, friendly(e)) }
        notice.value = r.message
    }

    private fun friendly(e: Exception) = when {
        !Config.configured -> "Add the Supabase URL and key in Config.kt first."
        e is java.io.IOException -> "No internet connection."
        e.message?.contains("not confirmed", true) == true -> "Confirm your email first. Open the link we sent you, then log in."
        else -> e.message ?: "Something went wrong."
    }

    private suspend fun startSession(s: Session) {
        Api.session = s; Api.onSession(s)
        try { loadProfile() } catch (e: Exception) { user.value = User(s.userId, s.email, s.email.substringBefore("@"), false) }
        scope.launch { refreshAll() }
    }

    fun signOut() {
        val s = Api.session
        scope.launch { if (s != null) Api.logout() }
        Remote.stop()
        Api.session = null; Api.onSession(null)
        user.value = null; liked.value = emptySet(); playlists.value = emptyList(); recent.value = emptyList(); resume.value = null
        prefs.edit().remove("user").remove("lib").apply()
    }

    private fun loadProfile() {
        val uid = Api.session?.userId ?: return
        val a = Api.get("profiles?select=*&id=eq.$uid")
        val o = a.optJSONObject(0)
        val u = if (o != null) User(uid, str(o, "email"), str(o, "name"), o.optBoolean("is_admin")) else User(uid, Api.session?.email.orEmpty(), Api.session?.email.orEmpty().substringBefore("@"), false)
        user.value = u
        prefs.edit().putString("user", JSONObject().put("id", u.id).put("email", u.email).put("name", u.name).put("admin", u.isAdmin).toString()).apply()
    }

    // ---------------- syncing ----------------
    suspend fun refreshAll() {
        if (!online.value || Api.session == null) return
        withContext(Dispatchers.IO) {
            try { loadProfile(); loadCatalog(); loadLibrary() } catch (e: Exception) { if (e is ApiException) notice.value = e.message }
        }
    }

    private fun str(o: JSONObject, k: String) = if (o.isNull(k)) "" else o.optString(k)

    private fun parseSongs(a: JSONArray): List<Song> = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        Song(o.getString("id"), str(o, "title"), str(o, "artist"), str(o, "album"), str(o, "genre").ifBlank { "Other" }, str(o, "language"), str(o, "mood"),
            if (o.isNull("year")) 0 else o.optInt("year"), if (o.isNull("duration_ms")) 0 else o.optLong("duration_ms"), str(o, "audio_url"), str(o, "cover_url"), str(o, "created_at"))
    }

    suspend fun loadCatalog() {
        val a = Api.get("songs?select=*&order=created_at.desc&limit=2000")
        File(app.filesDir, "catalog.json").writeText(a.toString())
        allSongs.value = parseSongs(a)
    }

    private fun loadLibrary() {
        val uid = Api.session?.userId ?: return
        val likes = Api.get("likes?select=song_id&user_id=eq.$uid"); val l = (0 until likes.length()).map { likes.getJSONObject(it).getString("song_id") }.toSet()
        val pl = Api.get("playlists?select=id,name,playlist_songs(song_id,position)&user_id=eq.$uid&order=created_at.asc")
        val lists = (0 until pl.length()).map { i ->
            val o = pl.getJSONObject(i); val ps = o.optJSONArray("playlist_songs") ?: JSONArray()
            Playlist(o.getString("id"), str(o, "name"), (0 until ps.length()).map { ps.getJSONObject(it) }.sortedBy { it.optInt("position") }.map { it.getString("song_id") })
        }
        val pa = Api.get("plays?select=song_id&user_id=eq.$uid&order=played_at.desc&limit=80")
        val rec = (0 until pa.length()).map { pa.getJSONObject(it).getString("song_id") }.distinct().take(30)
        val st = Api.get("playback_state?select=*&user_id=eq.$uid").optJSONObject(0)
        liked.value = l; playlists.value = lists; recent.value = rec
        resume.value = st?.let { if (it.isNull("song_id")) null else Resume(it.getString("song_id"), it.optLong("position_ms")) }
        writeLibrary()
    }

    private fun writeLibrary() {
        val o = JSONObject().put("liked", JSONArray(liked.value.toList())).put("recent", JSONArray(recent.value))
            .put("playlists", JSONArray(playlists.value.map { JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songIds)) }))
        resume.value?.let { o.put("resumeSong", it.songId).put("resumePos", it.positionMs) }
        prefs.edit().putString("lib", o.toString()).apply()
    }

    private fun readLibrary() {
        val s = prefs.getString("lib", null) ?: return
        runCatching {
            val o = JSONObject(s)
            liked.value = o.getJSONArray("liked").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            recent.value = o.getJSONArray("recent").let { a -> (0 until a.length()).map { a.getString(it) } }
            playlists.value = o.getJSONArray("playlists").let { a -> (0 until a.length()).map { i -> val p = a.getJSONObject(i); Playlist(p.getString("id"), p.getString("name"), p.getJSONArray("songs").let { x -> (0 until x.length()).map { x.getString(it) } }) } }
            if (o.has("resumeSong")) resume.value = Resume(o.getString("resumeSong"), o.optLong("resumePos"))
        }
    }

    // ---------------- recent searches ----------------
    val searches = MutableStateFlow<List<String>>(emptyList())
    fun addSearch(q: String) {
        val t = q.trim(); if (t.length < 2) return
        searches.value = (listOf(t) + searches.value.filter { !it.equals(t, true) }).take(8)
        prefs.edit().putString("searches", JSONArray(searches.value).toString()).apply()
    }
    fun clearSearches() { searches.value = emptyList(); prefs.edit().remove("searches").apply() }

    // ---------------- likes, playlists, history ----------------
    fun isLiked(id: String) = id in liked.value

    fun toggleLike(song: Song) {
        val uid = Api.session?.userId ?: return
        val now = !isLiked(song.id)
        liked.value = if (now) liked.value + song.id else liked.value - song.id; writeLibrary()
        scope.launch { try {
            if (now) Api.send("POST", "likes", JSONObject().put("user_id", uid).put("song_id", song.id).toString(), "resolution=ignore-duplicates")
            else Api.send("DELETE", "likes?user_id=eq.$uid&song_id=eq.${song.id}")
        } catch (e: Exception) { } }
    }

    fun createPlaylist(name: String, firstSong: String? = null) {
        val uid = Api.session?.userId ?: return
        scope.launch { try {
            val r = JSONArray(Api.send("POST", "playlists", JSONObject().put("user_id", uid).put("name", name.trim()).toString(), "return=representation"))
            val id = r.getJSONObject(0).getString("id")
            playlists.value = playlists.value + Playlist(id, name.trim(), emptyList())
            if (firstSong != null) addToPlaylist(id, firstSong) else writeLibrary()
        } catch (e: Exception) { notice.value = e.message } }
    }

    fun addToPlaylist(pid: String, songId: String) {
        val p = playlists.value.firstOrNull { it.id == pid } ?: return
        if (songId in p.songIds) return
        playlists.value = playlists.value.map { if (it.id == pid) it.copy(songIds = it.songIds + songId) else it }; writeLibrary()
        scope.launch { try { Api.send("POST", "playlist_songs", JSONObject().put("playlist_id", pid).put("song_id", songId).put("position", p.songIds.size).toString(), "resolution=ignore-duplicates") } catch (e: Exception) { } }
    }

    fun removeFromPlaylist(pid: String, songId: String) {
        playlists.value = playlists.value.map { if (it.id == pid) it.copy(songIds = it.songIds - songId) else it }; writeLibrary()
        scope.launch { try { Api.send("DELETE", "playlist_songs?playlist_id=eq.$pid&song_id=eq.$songId") } catch (e: Exception) { } }
    }

    fun deletePlaylist(pid: String) {
        playlists.value = playlists.value.filter { it.id != pid }; writeLibrary()
        scope.launch { try { Api.send("DELETE", "playlists?id=eq.$pid") } catch (e: Exception) { } }
    }

    fun renamePlaylist(pid: String, name: String) {
        playlists.value = playlists.value.map { if (it.id == pid) it.copy(name = name.trim()) else it }; writeLibrary()
        scope.launch { try { Api.send("PATCH", "playlists?id=eq.$pid", JSONObject().put("name", name.trim()).toString()) } catch (e: Exception) { } }
    }

    private var lastPlayed = ""
    fun recordPlay(songId: String) {
        val uid = Api.session?.userId ?: return
        if (songId == lastPlayed) return; lastPlayed = songId
        recent.value = (listOf(songId) + recent.value).distinct().take(30); writeLibrary()
        scope.launch { try { Api.send("POST", "plays", JSONObject().put("user_id", uid).put("song_id", songId).toString(), "return=minimal") } catch (e: Exception) { } }
    }

    /** Saves where you stopped, so any other device of yours can continue from the same spot. */
    fun saveResume(songId: String, positionMs: Long) {
        val uid = Api.session?.userId ?: return
        resume.value = Resume(songId, positionMs); writeLibrary()
        scope.launch { try {
            Api.send("POST", "playback_state?on_conflict=user_id", JSONObject().put("user_id", uid).put("song_id", songId).put("position_ms", positionMs).put("updated_at", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())).toString(), "resolution=merge-duplicates,return=minimal")
        } catch (e: Exception) { } }
    }

    // ---------------- offline downloads ----------------
    private fun audioFile(id: String) = File(dir, "$id.audio")
    private fun coverFile(id: String) = File(dir, "$id.cover")

    fun playUri(song: Song): Uri = audioFile(song.id).takeIf { it.exists() }?.let { Uri.fromFile(it) } ?: Uri.parse(song.audioUrl)
    fun cover(song: Song): String = coverFile(song.id).takeIf { it.exists() }?.toURI()?.toString() ?: song.coverUrl

    private fun scanDownloads() {
        downloaded.value = dir.listFiles { f -> f.name.endsWith(".audio") }?.map { it.name.removeSuffix(".audio") }?.toSet().orEmpty()
    }

    fun download(song: Song) {
        if (song.id in downloaded.value || progress.value.containsKey(song.id)) return
        progress.value = progress.value + (song.id to 0f)
        scope.launch {
            try {
                val tmp = File(dir, "${song.id}.part")
                var last = 0
                Api.download(song.audioUrl, tmp) { p -> val pct = (p * 100).toInt(); if (pct != last) { last = pct; progress.value = progress.value + (song.id to p) } }
                tmp.renameTo(audioFile(song.id))
                if (song.coverUrl.isNotBlank()) runCatching { Api.download(song.coverUrl, coverFile(song.id)) { } }
                downloaded.value = downloaded.value + song.id
            } catch (e: Exception) { notice.value = "Download failed: ${e.message}" }
            finally { progress.value = progress.value - song.id }
        }
    }

    fun removeDownload(song: Song) {
        audioFile(song.id).delete(); coverFile(song.id).delete(); downloaded.value = downloaded.value - song.id
    }

    fun removeAllDownloads() { dir.listFiles()?.forEach { it.delete() }; downloaded.value = emptySet() }
    fun downloadsBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    fun setOffline(v: Boolean) { offline.value = v; prefs.edit().putBoolean("offline", v).apply() }

    private fun watchNetwork() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        online.value = cm.activeNetwork != null
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { online.value = true; scope.launch { refreshAll() } }
                override fun onLost(network: Network) { online.value = cm.activeNetwork != null }
            })
        }
    }

    // ---------------- admin: upload and manage songs ----------------
    private fun extFor(mime: String) = when {
        mime.contains("mpeg") -> "mp3"; mime.contains("mp4") || mime.contains("m4a") -> "m4a"; mime.contains("flac") -> "flac"
        mime.contains("ogg") -> "ogg"; mime.contains("wav") -> "wav"; mime.contains("aac") -> "aac"; mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"; mime.startsWith("image") -> "jpg"; else -> "mp3"
    }

    private fun sizeOf(uri: Uri): Long = app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L

    suspend fun uploadSong(d: SongDraft, audio: Uri, cover: Uri?, onProgress: (Float, String) -> Unit): String? = withContext(Dispatchers.IO) {
        try {
            val cr = app.contentResolver
            val aMime = cr.getType(audio) ?: "audio/mpeg"; val aPath = UUID.randomUUID().toString() + "." + extFor(aMime)
            onProgress(0f, "Uploading song…")
            val audioUrl = Api.upload("music", aPath, aMime, sizeOf(audio), { cr.openInputStream(audio) ?: throw ApiException("Cannot read the song file") }) { onProgress(it * 0.9f, "Uploading song…") }
            var coverUrl = ""
            if (cover != null) {
                onProgress(0.92f, "Uploading cover…")
                val cMime = cr.getType(cover) ?: "image/jpeg"
                coverUrl = Api.upload("covers", UUID.randomUUID().toString() + "." + extFor(cMime), cMime, sizeOf(cover), { cr.openInputStream(cover) ?: throw ApiException("Cannot read the cover") }) { }
            }
            onProgress(0.97f, "Saving…")
            val row = JSONObject().put("title", d.title).put("artist", d.artist).put("album", d.album).put("genre", d.genre.ifBlank { "Other" }).put("language", d.language)
                .put("mood", d.mood).put("year", d.year).put("duration_ms", d.durationMs).put("audio_url", audioUrl).put("cover_url", coverUrl)
            Api.send("POST", "songs", row.toString(), "return=minimal")
            loadCatalog(); onProgress(1f, "Done"); null
        } catch (e: Exception) { friendly(e) }
    }

    suspend fun updateSong(s: Song, d: SongDraft): String? = withContext(Dispatchers.IO) {
        try {
            val row = JSONObject().put("title", d.title).put("artist", d.artist).put("album", d.album).put("genre", d.genre.ifBlank { "Other" }).put("language", d.language).put("mood", d.mood).put("year", d.year)
            Api.send("PATCH", "songs?id=eq.${s.id}", row.toString()); loadCatalog(); null
        } catch (e: Exception) { friendly(e) }
    }

    suspend fun deleteSong(s: Song): String? = withContext(Dispatchers.IO) {
        try {
            Api.send("DELETE", "songs?id=eq.${s.id}")
            runCatching { Api.deleteObject("music", s.audioUrl.substringAfter("/object/public/music/")) }
            if (s.coverUrl.isNotBlank()) runCatching { Api.deleteObject("covers", s.coverUrl.substringAfter("/object/public/covers/")) }
            removeDownload(s); loadCatalog(); null
        } catch (e: Exception) { friendly(e) }
    }

    fun songById(id: String): Song? = allSongs.value.firstOrNull { it.id == id }
}
