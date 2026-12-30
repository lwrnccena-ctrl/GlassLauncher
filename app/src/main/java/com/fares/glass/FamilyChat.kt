package com.fares.glass

import com.fares.glass.ui.FocusMode
import android.content.Context
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.fares.glass.sys.Notice
import com.fares.glass.sys.Notices
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A very small Matrix client: it signs in once and shows new room messages as banners. */
object FamilyChat {
    private var worker: Thread? = null

    fun prefs(c: Context) = c.getSharedPreferences("family_chat", Context.MODE_PRIVATE)

    private fun call(url: String, token: String?, body: JSONObject? = null, method: String = "POST"): JSONObject {
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15_000
            con.readTimeout = 45_000
            if (token != null) con.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                con.requestMethod = method
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (con.responseCode != 200) {
                val why = runCatching { JSONObject(con.errorStream.bufferedReader().use { it.readText() }).optString("error") }.getOrDefault("")
                throw IllegalStateException("Server said ${con.responseCode} $why".trim())
            }
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } finally {
            con.disconnect()
        }
    }

    /** Turns what was typed into the server's real address (follows Matrix .well-known). */
    private fun findServer(typed: String): String {
        var s = typed.trim().replace(" ", "").trimEnd('/')
        val scheme = if (s.startsWith("http://", true)) "http://" else "https://"
        s = s.substringAfter("://").lowercase()
        val base = scheme + s
        return runCatching {
            call("$base/.well-known/matrix/client", null).getJSONObject("m.homeserver").getString("base_url").trimEnd('/')
        }.getOrDefault(base)
    }

    /** Blocking. The password is used once and never saved. */
    fun login(c: Context, server: String, user: String, password: String) {
        val base = findServer(server)
        val body = JSONObject()
            .put("type", "m.login.password")
            .put("identifier", JSONObject().put("type", "m.id.user").put("user", user.trim()))
            .put("password", password)
            .put("initial_device_display_name", "Glass TV")
        val r = call("$base/_matrix/client/v3/login", null, body)
        prefs(c).edit().clear().putString("base", base).putString("token", r.getString("access_token"))
            .putString("me", r.getString("user_id")).apply()
        start(c)
    }

    private fun state(c: Context, room: String, type: String): JSONObject {
        val p = prefs(c)
        return call(p.getString("base", "") + "/_matrix/client/v3/rooms/" + URLEncoder.encode(room, "UTF-8") + "/state/" + type,
            p.getString("token", null), null, "GET")
    }

    /** False for read-only rooms, such as matrix.org's welcome and server notices room. */
    private fun canPost(c: Context, room: String): Boolean = runCatching {
        val levels = state(c, room, "m.room.power_levels")
        val mine = levels.optJSONObject("users")?.opt(prefs(c).getString("me", "") ?: "") as? Number
        val need = levels.optJSONObject("events")?.opt("m.room.message") as? Number
        (mine?.toInt() ?: levels.optInt("users_default", 0)) >= (need?.toInt() ?: levels.optInt("events_default", 0))
    }.getOrDefault(true)

    private fun encrypted(c: Context, room: String) = runCatching { state(c, room, "m.room.encryption") }.isSuccess

    /** The saved room if it can be posted in, otherwise the first joined room that can (unencrypted). */
    private fun familyRoom(c: Context): String {
        val p = prefs(c)
        p.getString("room", null)?.let { if (canPost(c, it)) return it }
        val joined = call(p.getString("base", "") + "/_matrix/client/v3/joined_rooms", p.getString("token", null), null, "GET")
            .getJSONArray("joined_rooms")
        for (i in 0 until joined.length()) {
            val room = joined.getString(i)
            if (canPost(c, room) && !encrypted(c, room)) {
                p.edit().putString("room", room).apply()
                return room
            }
        }
        p.edit().remove("room").apply()
        throw IllegalStateException("No family room yet. Join an unencrypted room with this account")
    }

    /** Blocking. Answers in the room the latest message came from. */
    fun reply(c: Context, text: String): String {
        val p = prefs(c)
        val token = p.getString("token", null) ?: throw IllegalStateException("Sign in first")
        val room = p.getString("room", null) ?: throw IllegalStateException("Wait for a message from the family first")
        val url = p.getString("base", "") + "/_matrix/client/v3/rooms/" + URLEncoder.encode(room, "UTF-8") +
            "/send/m.room.message/tv" + System.currentTimeMillis()
        return call(url, token, JSONObject().put("msgtype", "m.text").put("body", text), "PUT").optString("event_id")
    }

    /** A small copy of a shared photo, or null if it can't be fetched. */
    private fun photo(c: Context, mxc: String): Bitmap? = runCatching {
        val p = prefs(c)
        require(mxc.startsWith("mxc://"))
        val url = p.getString("base", "") + "/_matrix/client/v1/media/thumbnail/" + mxc.removePrefix("mxc://") +
            "?width=640&height=480&method=scale"
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15_000
            con.readTimeout = 30_000
            con.setRequestProperty("Authorization", "Bearer " + p.getString("token", ""))
            con.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            con.disconnect()
        }
    }.getOrNull()

    /** Blocking. Saves a shared video or voice message to a file. */
    fun download(c: Context, mxc: String, into: File) {
        val p = prefs(c)
        require(mxc.startsWith("mxc://"))
        val con = URL(p.getString("base", "") + "/_matrix/client/v1/media/download/" + mxc.removePrefix("mxc://"))
            .openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15_000
            con.readTimeout = 60_000
            con.setRequestProperty("Authorization", "Bearer " + p.getString("token", ""))
            con.inputStream.use { input -> into.outputStream().use { input.copyTo(it) } }
        } finally {
            con.disconnect()
        }
    }

    /** One line of the conversation. mine = sent from this TV's account; voice = a voice message's address. */
    class Message(val id: String, val name: String, val text: String, val mine: Boolean, val voice: Voice?, val media: Media? = null)

    /** A shared photo, GIF or video. preview = a video's still picture, if the phone sent one. */
    class Media(val url: String, val video: Boolean, val preview: String?)

    private fun mediaOf(event: JSONObject): Media? {
        val content = event.optJSONObject("content") ?: return null
        val kind = if (event.optString("type") == "m.sticker") "m.image" else content.optString("msgtype")
        if (kind != "m.image" && kind != "m.video") return null
        val url = content.optString("url").ifBlank { return null }
        val preview = content.optJSONObject("info")?.optString("thumbnail_url")?.ifBlank { null }
        return Media(url, kind == "m.video", preview)
    }

    /** A voice message: its address, length, loudness bars (if the phone sent them) and when it was sent. */
    class Voice(val url: String, val durationMs: Long, val wave: IntArray?, val sentAt: Long)

    private fun voiceOf(event: JSONObject): Voice? {
        val content = event.optJSONObject("content") ?: return null
        if (content.optString("msgtype") != "m.audio") return null
        val url = content.optString("url").ifBlank { return null }
        val audio = content.optJSONObject("org.matrix.msc1767.audio")
        val bars = audio?.optJSONArray("waveform")?.let { a -> IntArray(a.length()) { a.optInt(it) } }
        val length = content.optJSONObject("info")?.optLong("duration") ?: 0L
        return Voice(url, if (length > 0) length else audio?.optLong("duration") ?: 0L, bars, event.optLong("origin_server_ts"))
    }

    /** Set while the reply box is on screen: new messages go into it, not onto another card. */
    @Volatile var live: ((Message) -> Unit)? = null

    /** Blocking. The latest messages of the family room, oldest first. */
    fun history(c: Context): List<Message> {
        val p = prefs(c)
        val token = p.getString("token", null) ?: throw IllegalStateException("Sign in first")
        val room = p.getString("room", null) ?: throw IllegalStateException("No messages yet")
        val url = p.getString("base", "") + "/_matrix/client/v3/rooms/" + URLEncoder.encode(room, "UTF-8") +
            "/messages?dir=b&limit=40"
        val events = call(url, token).getJSONArray("chunk")
        val found = ArrayList<Message>()
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            if (e.optString("type") != "m.room.message") continue
            val content = e.optJSONObject("content") ?: continue
            val text = when (content.optString("msgtype")) {
                "m.image" -> "Photo"
                "m.video" -> "Video"
                "m.audio" -> "Voice message"
                else -> content.optString("body")
            }
            if (text.isBlank() || text.trim().equals("!ping", ignoreCase = true)) continue
            val sender = e.optString("sender")
            val mine = sender == p.getString("me", "")
            found.add(Message(e.optString("event_id"), sender.removePrefix("@").substringBefore(':'), text.take(200), mine, voiceOf(e)))
            if (found.size == 8) break
        }
        return found.reversed()
    }

    /** The Messaging switch in Settings. Kept apart from the account, which signing out clears. */
    fun enabled(c: Context) = c.getSharedPreferences("family_settings", Context.MODE_PRIVATE).getBoolean("on", true)

    fun setEnabled(c: Context, on: Boolean) {
        c.getSharedPreferences("family_settings", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        if (on) start(c)
    }

    class Line(val id: String, val name: String, val text: String, val mine: Boolean, val voice: Voice?, val time: Long, val media: Media? = null)

    /** Blocking. One batch of messages, oldest first, and where the older ones start (null = no more). */
    fun page(c: Context, from: String?): Pair<List<Line>, String?> {
        val p = prefs(c)
        val token = p.getString("token", null) ?: throw IllegalStateException("Sign in first")
        val base = p.getString("base", "") ?: ""
        val room = familyRoom(c)
        val found = ArrayList<Line>()
        var next = from
        var tries = 0
        // A batch can hold only joins and other events: keep going until there is something to show
        do {
            var url = "$base/_matrix/client/v3/rooms/" + URLEncoder.encode(room, "UTF-8") + "/messages?dir=b&limit=40"
            next?.let { url += "&from=" + URLEncoder.encode(it, "UTF-8") }
            val r = call(url, token, null, "GET")
            val events = r.getJSONArray("chunk")
            for (i in 0 until events.length()) {
                val e = events.getJSONObject(i)
                val content = e.optJSONObject("content")
                val text = when (e.optString("type")) {
                    "m.room.encrypted" -> "Encrypted message"
                    "m.sticker" -> "Sticker"
                    "m.room.message" -> when (content?.optString("msgtype")) {
                        "m.image" -> "Photo"
                        "m.video" -> "Video"
                        "m.audio" -> "Voice message"
                        else -> content?.optString("body").orEmpty()
                    }
                    else -> ""
                }
                if (text.isBlank() || text.trim().equals("!ping", ignoreCase = true)) continue
                val sender = e.optString("sender")
                found.add(Line(e.optString("event_id"), sender.removePrefix("@").substringBefore(':'), text.take(2000),
                    sender == p.getString("me", ""), voiceOf(e), e.optLong("origin_server_ts"), mediaOf(e)))
            }
            next = if (events.length() == 0) null else r.optString("end").ifEmpty { null }
        } while (found.isEmpty() && next != null && ++tries < 5)
        return found.reversed() to next
    }

    fun signOut(c: Context) {
        prefs(c).edit().clear().apply()
    }

    @Synchronized
    fun start(context: Context) {
        val c = context.applicationContext
        if (!enabled(c) || worker?.isAlive == true || prefs(c).getString("token", null) == null) return
        worker = Thread {
            var since: String? = null
            var owner: String? = null
            while (true) {
                val p = prefs(c)
                val token = p.getString("token", null) ?: break
                if (!enabled(c)) break
                if (token != owner) {
                    owner = token
                    since = null
                }
                try {
                    val base = p.getString("base", "")
                    // The first call only finds "now", so old messages don't pop up.
                    val query = since?.let { "timeout=30000&since=" + URLEncoder.encode(it, "UTF-8") } ?: "timeout=0"
                    val r = call("$base/_matrix/client/v3/sync?$query", token)
                    if (since != null && enabled(c)) show(c, r, p.getString("me", "") ?: "")
                    since = r.getString("next_batch")
                } catch (e: Exception) {
                    Thread.sleep(10_000)
                }
            }
            synchronized(FamilyChat) { worker = null }
        }.apply { isDaemon = true; start() }
    }

    private fun show(c: Context, sync: JSONObject, me: String) {
        val rooms = sync.optJSONObject("rooms")?.optJSONObject("join") ?: return
        for (room in rooms.keys()) {
            val events = rooms.getJSONObject(room).optJSONObject("timeline")?.optJSONArray("events") ?: continue
            for (i in 0 until events.length()) {
                val e = events.getJSONObject(i)
                val sender = e.optString("sender")
                if (sender == me) continue
                val content = e.optJSONObject("content")
                val isPhoto = content?.optString("msgtype") == "m.image"
                val kind = content?.optString("msgtype")
                val playable = kind == "m.video" || kind == "m.audio"
                val text = when (e.optString("type")) {
                    "m.room.message" -> when (kind) {
                        "m.image" -> "Sent a photo"
                        "m.video" -> "Sent a video"
                        "m.audio" -> "Sent a voice message"
                        else -> content?.optString("body").orEmpty()
                    }
                    "m.room.encrypted" -> "Encrypted message. Use a room with encryption off."
                    else -> ""
                }.take(200)
                if (text.isEmpty()) continue
                val name = sender.removePrefix("@").substringBefore(':')
                // Server notices still pop up, but never become the family room.
                if (canPost(c, room)) prefs(c).edit().putString("room", room).apply()
                // "!ping" is a quiet check that the TV is listening.
                if (text.trim().equals("!ping", ignoreCase = true)) {
                    runCatching { reply(c, "TV is online") }
                    continue
                }
                val open = live
                // history() and the reply box follow one room, the latest one.
                if (open != null) {
                    open(Message(e.optString("event_id"), name, text, false, voiceOf(e), mediaOf(e)))
                    if (!FocusMode.on) FamilyBanner.chime(c)
                    continue
                }
                Notices.post(
                    Notice(
                        id = e.optString("event_id"), pkg = c.packageName, app = "Family chat", title = name,
                        text = text, icon = null, postedAt = System.currentTimeMillis(), ttlMs = Notices.SYSTEM_TTL_MS,
                    ),
                )
                // Focus mode: the message is kept and listed, but nothing pops up or sounds.
                if (FocusMode.on) continue
                // A video's card shows its preview picture, when the phone sent one.
                val picture = when {
                    isPhoto -> content?.optString("url")
                    kind == "m.video" -> content?.optJSONObject("info")?.optString("thumbnail_url")
                    else -> null
                }
                FamilyBanner.show(
                    c, name, text, picture?.let { photo(c, it) },
                    media = if (playable) content?.optString("url") else null, audio = voiceOf(e),
                )
            }
        }
    }
}
