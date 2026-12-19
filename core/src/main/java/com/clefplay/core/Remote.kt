package com.clefplay.core

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** What a TV or watch is playing. It sends this to the phone every two seconds. */
data class DeviceState(
    val name: String, val songId: String, val title: String, val artist: String, val playing: Boolean,
    val positionMs: Long, val durationMs: Long, val queue: List<String>, val index: Int, val seenAt: Long
)

/**
 * Remote control over Supabase Realtime: a live connection, nothing is written to the database.
 * Every device signed in to the same account joins one channel for that account.
 *  - A TV or watch (role "player") plays what the phone sends and reports what it is playing.
 *  - The phone (role "controller") lists the players and sends them play, pause, next, previous and seek.
 * Like Android Auto, the phone is the remote and the TV or watch does the playing.
 */
object Remote {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val http: OkHttpClient by lazy { Api.http.newBuilder().pingInterval(20, TimeUnit.SECONDS).build() }
    private val jobs = mutableListOf<Job>()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var running = false
    private var role = ""
    private var name = ""
    private var topic = ""
    private var refNo = 0
    private var lastQueue: List<String> = emptyList()

    /** Players that are open right now, by name ("TV", "Watch"). */
    val devices = MutableStateFlow<Map<String, DeviceState>>(emptyMap())
    /** The player the phone is controlling, or null to play on the phone itself. */
    val target = MutableStateFlow<String?>(null)

    /** Joins the account's channel. Calling it again with the same role and name does nothing. */
    fun start(role: String, name: String) {
        val uid = Api.session?.userId ?: return
        if (running && this.role == role && this.name == name) return
        halt()
        this.role = role; this.name = name; topic = "realtime:clef-$uid"; running = true
        connect()
        jobs += scope.launch { while (isActive) { delay(25_000); send("phoenix", "heartbeat", JSONObject()) } }
        if (role == "player") jobs += scope.launch { while (isActive) { delay(2_000); report() } }
    }

    /** Leaves the channel (on log out, or when the TV or watch screen closes). */
    fun stop() {
        running = false
        halt()
        devices.value = emptyMap(); target.value = null
    }

    private fun halt() {
        jobs.forEach { it.cancel() }; jobs.clear()
        socket?.cancel(); socket = null
    }

    private fun connect() {
        val base = Config.SUPABASE_URL.replaceFirst("https://", "wss://")
        val req = Request.Builder().url("$base/realtime/v1/websocket?apikey=${Config.ANON_KEY}&vsn=1.0.0").build()
        socket = http.newWebSocket(req, listener)
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val config = JSONObject().put("broadcast", JSONObject().put("self", false)).put("presence", JSONObject().put("key", ""))
            send(topic, "phx_join", JSONObject().put("config", config).put("access_token", Api.session?.access.orEmpty()))
        }
        override fun onMessage(webSocket: WebSocket, text: String) = handle(text)
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = retry(webSocket)
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = retry(webSocket)
    }

    private fun retry(ws: WebSocket) {
        if (ws !== socket) return          // an old connection that we already closed
        socket = null
        if (running) scope.launch { delay(4_000); if (running && socket == null) connect() }
    }

    @Synchronized private fun send(topic: String, event: String, payload: JSONObject): Boolean {
        val s = socket ?: return false
        val envelope = JSONObject().put("topic", topic).put("event", event).put("payload", payload).put("ref", (++refNo).toString())
        return s.send(envelope.toString())
    }

    /** Wraps a message in a Realtime broadcast. */
    private fun broadcast(m: JSONObject) = JSONObject().put("type", "broadcast").put("event", "msg").put("payload", m)

    private fun handle(text: String) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (o.optString("event") != "broadcast") return
        val msg = o.optJSONObject("payload")?.optJSONObject("payload") ?: return
        when (msg.optString("t")) {
            "state" -> if (role == "controller") onState(msg)
            "cmd" -> if (role == "player" && msg.optString("to") == name) main.post { onCommand(msg) }
        }
    }

    // ---------------- phone: watching the players and sending commands ----------------
    private fun onState(m: JSONObject) {
        val who = m.optString("dev").ifBlank { return }
        val old = devices.value[who]
        val queue = if (m.has("queue")) m.getJSONArray("queue").let { a -> (0 until a.length()).map { a.getString(it) } } else old?.queue.orEmpty()
        val d = DeviceState(
            who, m.optString("song"), m.optString("title"), m.optString("artist"), m.optBoolean("playing"),
            m.optLong("pos"), m.optLong("dur"), queue, m.optInt("index"), System.currentTimeMillis()
        )
        devices.update { it + (who to d) }
    }

    /** Phone: sends a command to the player it is controlling. Returns false when there is none. */
    fun command(op: String, build: JSONObject.() -> Unit = {}): Boolean {
        val to = target.value ?: return false
        val m = JSONObject().put("t", "cmd").put("to", to).put("op", op).apply(build)
        return send(topic, "broadcast", broadcast(m))
    }

    // ---------------- TV or watch: playing what the phone sends ----------------
    private fun onCommand(m: JSONObject) {
        when (m.optString("op")) {
            "play" -> {
                val a = m.optJSONArray("ids") ?: return
                val ids = (0 until a.length()).map { a.getString(it) }
                val songs = ids.mapNotNull { Repo.songById(it) }
                if (songs.isEmpty()) return
                val wanted = ids.getOrNull(m.optInt("i"))
                PlayerClient.play(songs, songs.indexOfFirst { it.id == wanted }.coerceAtLeast(0), m.optLong("pos"))
            }
            "toggle" -> PlayerClient.toggle()
            "pause" -> PlayerClient.pause()
            "next" -> PlayerClient.next()
            "prev" -> PlayerClient.previous()
            "seek" -> PlayerClient.seekTo(m.optLong("pos"))
        }
    }

    /** TV or watch: tells the phone what is playing. The queue is sent only when it changes. */
    private fun report() {
        val s = PlayerClient.ui.value
        val ids = s.queue.map { it.mediaId }
        val m = JSONObject().put("t", "state").put("dev", name)
            .put("song", s.item?.mediaId.orEmpty())
            .put("title", s.item?.mediaMetadata?.title?.toString().orEmpty())
            .put("artist", s.item?.mediaMetadata?.artist?.toString().orEmpty())
            .put("playing", s.playing).put("pos", s.positionMs).put("dur", s.durationMs).put("index", s.index)
        if (ids != lastQueue) { m.put("queue", JSONArray(ids)); lastQueue = ids }
        send(topic, "broadcast", broadcast(m))
    }
}
