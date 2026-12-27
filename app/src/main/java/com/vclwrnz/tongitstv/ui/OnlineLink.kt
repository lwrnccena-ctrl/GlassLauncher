package com.vclwrnz.tongitstv.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vclwrnz.tongitstv.BuildConfig
import com.vclwrnz.tongitstv.game.OnlineAccount
import com.vclwrnz.tongitstv.game.Profile
import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SeatInfo(val name: String, val bot: Boolean, val here: Boolean, val pic: ImageBitmap? = null)

/** The one online connection you have open (phone and TV alike). Everything the lobby screen shows is state here. */
object Online {
    var link by mutableStateOf<OnlineLink?>(null)
    /** PLAY ONLINE was pressed: connect to the server right away (the room is asked for later with [begin]). */
    fun prepare(ctx: Context) {
        link?.close()
        link = OnlineLink(ctx.applicationContext).also { it.prepare() }
    }
    fun begin(ctx: Context, kind: String, code: String?, mode: String = "classic") {
        val l = link
        if (l != null && l.ready && !l.closed && l.error == null && !l.started) { l.ask(kind, code, mode); return }   // already connected
        l?.close()
        link = OnlineLink(ctx.applicationContext).also { it.open(kind, code, mode) }
    }
    fun cancel() { link?.close(); link = null }

    /**
     * Wakes the server up in the background (call when the app opens). Free hosts like Render put the server to sleep after a
     * while with no visitors, and the first request then takes up to a minute. Sending one plain request early means the server
     * is already awake by the time PLAY ONLINE is pressed. Failures are ignored.
     */
    fun wake() {
        val url = BuildConfig.SERVER_URL
        if (url.contains("YOUR-SERVER")) return
        val http = url.replaceFirst("wss://", "https://").replaceFirst("ws://", "http://").substringBeforeLast("/ws") + "/"
        Thread {
            try {
                val c = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()
                c.newCall(Request.Builder().url(http).build()).execute().close()
            } catch (_: Exception) { }
        }.start()
    }
}

/**
 * A WebSocket to the game server. You play as a GUEST: the first time, the app makes a long random secret and keeps it on the
 * device; the server only ever sees that secret (it works out who you are from it), so nobody else can take your seat.
 * Game messages (the deal, the moves, fight questions) are queued in [inbox] for the [OnlineSession] to play back.
 *
 * If the connection drops DURING a game, the link keeps trying to get back (up to about two minutes; while the phone or TV has
 * no internet at all it just waits for it and tries again the moment it is back, without using up tries). The server keeps your
 * seat and plays for you meanwhile; when you are back it sends the whole round again and the table rebuilds itself from it.
 */
class OnlineLink(ctx: Context) {
    private val app = ctx.applicationContext
    private val prefs = ctx.getSharedPreferences("tongits", Context.MODE_PRIVATE)
    var status by mutableStateOf("Connecting...")
    var error by mutableStateOf<String?>(null)
    var code by mutableStateOf<String?>(null)
    var seats by mutableStateOf<List<SeatInfo>>(emptyList())
    var you by mutableStateOf(-1)
    var started by mutableStateOf(false)
    /** Player names in the SERVER's seat order, known once the first deal arrives. */
    @Volatile var names: List<String> = emptyList()
    /** "classic", "joker" or "time": what you asked for when creating; for a joined room the server tells us. */
    @Volatile var mode: String = "classic"
    /** Profile pictures in the SERVER's seat order (null = none), known with the first deal. */
    @Volatile var pics: List<ImageBitmap?> = emptyList()
    /** Every seat's chips before the antes, in the SERVER's seat order, known with the first deal. */
    @Volatile var startBals: List<Int> = emptyList()
    val inbox = Channel<JSONObject>(Channel.UNLIMITED)
    @Volatile var closed = false
    /** Connected to the server and signed in (the server has answered our hello). */
    var ready by mutableStateOf(false)
        private set
    /** True while the connection is down in a game and the link is trying to get back. */
    var reconnecting by mutableStateOf(false)
        private set
    /** Failed tries so far in this reconnect (shown on the reconnecting bar). */
    var attempts by mutableStateOf(0)
        private set
    val maxTries: Int get() = MAX_TRIES

    private var ws: WebSocket? = null
    private var first: JSONObject? = null
    private var request: Request? = null
    private var gen = 0          // which socket we are listening to; callbacks of an older one are ignored
    private var lobbyTries = 0      // quiet retries used so far while connecting from the lobby
    private var since = 0L           // when the connection was lost (elapsedRealtime)
    private val main = Handler(Looper.getMainLooper())
    private val netListener: (Boolean) -> Unit = { on -> onNet(on) }
    private val offlineCheck = Runnable { if (!closed && !reconnecting && !Net.online) dropped("No internet connection") }
    private val retry = Runnable { if (!closed) tryAgain() }
    init { Net.listen(netListener) }
    private val http = OkHttpClient.Builder().pingInterval(15, TimeUnit.SECONDS).connectTimeout(20, TimeUnit.SECONDS).build()

    private fun token(): String {
        var s = prefs.getString("online_secret", null)
        if (s == null) {
            s = java.util.UUID.randomUUID().toString().replace("-", "") + java.util.UUID.randomUUID().toString().replace("-", "")
            prefs.edit().putString("online_secret", s).apply()
        }
        return "guest:$s"
    }

    private fun roomRequest(kind: String, roomCode: String?, wantMode: String) =
        JSONObject().put("t", kind).put("mode", wantMode).also { if (roomCode != null) it.put("code", roomCode.trim().uppercase()) }

    /** Connects and signs in right now ([ready] turns true when the server has answered); the room is asked for later with [ask]. */
    fun prepare() { dial() }

    /** kind: "quick", "create" or "join" (with the room code). Connects first, then asks for the room. */
    fun open(kind: String, roomCode: String?, wantMode: String = "classic") {
        mode = wantMode
        first = roomRequest(kind, roomCode, wantMode)
        dial()
    }

    /** Already connected and signed in (after [prepare]): ask for the room now. */
    fun ask(kind: String, roomCode: String?, wantMode: String = "classic") {
        mode = wantMode
        val r = roomRequest(kind, roomCode, wantMode)
        first = r
        status = "Joining..."
        send(r)
    }

    private fun dial() {
        if (!Net.isOnline(app)) { error = "No internet connection"; return }
        val url = BuildConfig.SERVER_URL
        if (url.contains("YOUR-SERVER")) { error = "The online server isn't set up yet (see server/README.md)"; return }
        request = try { Request.Builder().url(url).build() } catch (e: Exception) { error = "The server address is wrong"; return }
        status = "Connecting..."
        connect()
    }

    private fun connect() {
        val r = request ?: return
        val my = ++gen
        ws = http.newWebSocket(r, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (my != gen) return
                val hi = JSONObject().put("t", "hello").put("token", token()).put("name", Profile.username)
                Profile.pictureForOnline()?.let { hi.put("pic", it) }
                webSocket.send(hi.toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) { if (my == gen) handle(text) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { try { webSocket.close(code, null) } catch (_: Exception) {} }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { if (my == gen) dropped("Can't reach the server") }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { if (my == gen) dropped("Connection closed") }
        })
    }

    /** The socket died. In the lobby that ends it; in a game we keep trying to get back. */
    private fun dropped(msg: String) {
        if (closed) return
        gen++                                           // whatever still arrives from the dead socket is ignored
        try { ws?.cancel() } catch (_: Exception) {}
        if (!started) {
            // Still in the lobby: a sleeping server needs a few tries to wake up, so retry quietly before showing an error.
            if (Net.online && lobbyTries < LOBBY_TRIES) {
                lobbyTries++
                status = if (lobbyTries == 1) "Connecting..." else "Waking up the server..."
                later(if (lobbyTries == 1) 500L else 3000L)
                return
            }
            lost(if (!Net.online) "No internet connection" else msg); return
        }
        if (!reconnecting) {
            reconnecting = true
            since = SystemClock.elapsedRealtime()
            inbox.trySend(JSONObject().put("t", "reconnecting"))
        }
        if (SystemClock.elapsedRealtime() - since > GIVE_UP_MS) { lost("Couldn't get back into the game"); return }
        if (!Net.online) { later(2000); return }       // no network at all: wait for it (onNet also wakes us), no try used
        if (attempts >= MAX_TRIES) { lost("Couldn't get back into the game"); return }
        val wait = minOf(8000L, 1000L shl minOf(attempts, 3))   // 1, 2, 4, 8, 8, 8 ... seconds
        attempts++
        later(wait)
    }

    private fun later(ms: Long) { main.removeCallbacks(retry); main.postDelayed(retry, ms) }

    /** A scheduled try: go ahead if there is a network, otherwise keep waiting (until we give up). */
    private fun tryAgain() {
        if (Net.online) connect()
        else if (SystemClock.elapsedRealtime() - since > GIVE_UP_MS) lost("Couldn't get back into the game")
        else later(2000)
    }

    /** The device's network went away or came back (on the main thread). */
    private fun onNet(on: Boolean) {
        if (closed) return
        if (!on) {
            main.removeCallbacks(offlineCheck)
            main.postDelayed(offlineCheck, 1500)        // a short blip is ignored; a real loss shows the reconnecting bar at once
        } else {
            main.removeCallbacks(offlineCheck)
            if (started && reconnecting) {              // back online: don't wait for the next scheduled try
                main.removeCallbacks(retry)
                try { ws?.cancel() } catch (_: Exception) {}
                connect()
            }
        }
    }

    private fun lost(msg: String) {
        if (closed) return
        closed = true
        reconnecting = false
        ready = false
        Net.unlisten(netListener)
        main.removeCallbacksAndMessages(null)
        if (!started) error = msg else inbox.trySend(JSONObject().put("t", "lost").put("msg", msg))
    }

    private fun handle(text: String) {
        val o = try { JSONObject(text) } catch (e: Exception) { return }
        o.optString("mode", "").takeIf { it.isNotEmpty() }?.let { mode = it }
        // Your online chips and stats (sent when you connect and after every round).
        o.optJSONObject("acct")?.let { a -> OnlineAccount.update(a.optInt("chips", OnlineAccount.chips), a.optInt("games"), a.optInt("wins"), a.optInt("streak"), a.optInt("best")) }
        when (o.optString("t")) {
            "hello" -> {
                if (o.has("you")) {
                    you = o.optInt("you"); code = o.optString("code", "").ifEmpty { null }
                    if (reconnecting) {                       // the server gave our seat back
                        reconnecting = false; attempts = 0
                        inbox.trySend(JSONObject().put("t", "reconnected"))
                    }
                }
                else if (started) lost("The game is no longer running")   // the server restarted: the room is gone
                else { ready = true; lobbyTries = 0; first?.let { send(it) } }     // connected and signed in: now ask for the room (if we already know it)
            }
            "lobby" -> {
                you = o.optInt("you", you)
                code = o.optString("code", "").ifEmpty { code }
                val a = o.optJSONArray("seats")
                if (a != null) seats = (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { SeatInfo(it.optString("name"), it.optBoolean("bot"), it.optBoolean("here"), lobbyPic(it.optString("pic", ""))) }
                }
                status = if (seats.count { it.name != "(empty)" } < 3) "Waiting for players..." else "Starting..."
            }
            "start" -> {
                val names = o.optJSONObject("view")?.optJSONArray("names")
                if (names != null) this.names = (0 until names.length()).map { names.getString(it) }
                val pa = o.optJSONArray("pics")
                if (pa != null) this.pics = (0 until pa.length()).map { i ->
                    if (pa.isNull(i)) null else try {
                        val b = android.util.Base64.decode(pa.getString(i), android.util.Base64.DEFAULT)
                        android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
                    } catch (_: Exception) { null }
                }
                o.optJSONArray("bals")?.let { b -> startBals = (0 until b.length()).map { b.optInt(it) } }
                started = true
                inbox.trySend(o)
            }
            "events", "ask", "over" -> inbox.trySend(o)
            "error" -> if (!started) error = o.optString("msg") else inbox.trySend(o)
        }
    }

    fun send(o: JSONObject) { ws?.send(o.toString()) }

    // A lobby picture arrives with every lobby message; each one is decoded only once (kept by its text).
    private val picCache = HashMap<String, ImageBitmap?>()
    private fun lobbyPic(b64: String): ImageBitmap? {
        if (b64.isEmpty()) return null
        return picCache.getOrPut(b64) {
            try {
                val b = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }

    /** The two other players' names, turned so they sit to your right and left (seat 1, then seat 2 on screen). */
    fun opponentNames(): List<String> = (1..2).map { u -> names.getOrNull((u + you) % 3) ?: "Player" }

    /** The two other players' pictures, in the same order as [opponentNames] (null = use the usual face). */
    fun opponentPics(): List<ImageBitmap?> = (1..2).map { u -> pics.getOrNull((u + you) % 3) }

    fun close() {
        Net.unlisten(netListener)
        if (closed && ws == null) return
        closed = true
        reconnecting = false
        main.removeCallbacksAndMessages(null)
        gen++
        try { ws?.send(JSONObject().put("t", "leave").toString()) } catch (_: Exception) {}
        try { ws?.close(1000, null) } catch (_: Exception) {}
        ws = null
    }

    private companion object { const val LOBBY_TRIES = 8; const val MAX_TRIES = 12; const val GIVE_UP_MS = 120_000L }
}
