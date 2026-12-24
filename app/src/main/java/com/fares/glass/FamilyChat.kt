package com.fares.glass

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.fares.glass.sys.Notice
import com.fares.glass.sys.Notices
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A very small Matrix client: it signs in once and shows new room messages as banners. */
object FamilyChat {
    private var worker: Thread? = null
    private val main = Handler(Looper.getMainLooper())

    fun prefs(c: Context) = c.getSharedPreferences("family_chat", Context.MODE_PRIVATE)

    private fun call(url: String, token: String?, body: JSONObject? = null): JSONObject {
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 15_000
            con.readTimeout = 45_000
            if (token != null) con.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (con.responseCode != 200) throw IllegalStateException("Server said ${con.responseCode}")
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } finally {
            con.disconnect()
        }
    }

    /** Blocking. The password is used once and never saved. */
    fun login(c: Context, server: String, user: String, password: String) {
        val base = "https://" + server.trim().removePrefix("https://").trimEnd('/')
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

    fun signOut(c: Context) {
        prefs(c).edit().clear().apply()
    }

    @Synchronized
    fun start(context: Context) {
        val c = context.applicationContext
        if (worker?.isAlive == true || prefs(c).getString("token", null) == null) return
        worker = Thread {
            var since: String? = null
            var owner: String? = null
            while (true) {
                val p = prefs(c)
                val token = p.getString("token", null) ?: break
                if (token != owner) {
                    owner = token
                    since = null
                }
                try {
                    val base = p.getString("base", "")
                    // The first call only finds "now", so old messages don't pop up.
                    val query = since?.let { "timeout=30000&since=" + URLEncoder.encode(it, "UTF-8") } ?: "timeout=0"
                    val r = call("$base/_matrix/client/v3/sync?$query", token)
                    if (since != null) show(c, r, p.getString("me", "") ?: "")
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
                val text = when (e.optString("type")) {
                    "m.room.message" -> e.optJSONObject("content")?.optString("body").orEmpty()
                    "m.room.encrypted" -> "Encrypted message. Use a room with encryption off."
                    else -> ""
                }.take(200)
                if (text.isEmpty()) continue
                val name = sender.removePrefix("@").substringBefore(':')
                Notices.post(
                    Notice(
                        id = e.optString("event_id"), pkg = c.packageName, app = "Family chat", title = name,
                        text = text, icon = null, postedAt = System.currentTimeMillis(), ttlMs = Notices.SYSTEM_TTL_MS,
                    ),
                )
                main.post { Toast.makeText(c, "$name: $text", Toast.LENGTH_LONG).show() }
            }
        }
    }
}
