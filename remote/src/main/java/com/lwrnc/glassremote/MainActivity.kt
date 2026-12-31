package com.lwrnc.glassremote

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.*
import com.google.zxing.integration.android.IntentIntegrator
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class MainActivity : Activity() {
    private val saved by lazy { getSharedPreferences("tv", MODE_PRIVATE) }
    private val queue = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private var search: NsdManager.DiscoveryListener? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun glass(radius: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0x40FFFFFF, 0x1AFFFFFF)).apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0x40FFFFFF) }

    private fun button(label: String, round: Int = 22, tap: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 18f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = glass(round)
        isClickable = true
        setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); tap() }
    }

    private fun row(vararg views: android.view.View?, height: Int = 72) = LinearLayout(this).apply {
        for (v in views) addView(v ?: Space(context), LinearLayout.LayoutParams(0, dp(height), 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(40), dp(16), dp(24)) }
        status = TextView(this).apply { setTextColor(0xFFC9C9D6.toInt()); gravity = Gravity.CENTER; textSize = 14f }
        box.addView(status)
        fun key(label: String, name: String) = button(label) { send("key", name) }
        box.addView(row(button("Scan QR") { IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE).setPrompt("Scan the code on your TV").initiateScan() },
            button("Apps") { send("apps", "") { showApps(it) } }, height = 52))
        box.addView(row(null, key("\u25B2", "up"), null))
        box.addView(row(key("\u25C0", "left"), button("OK", 36) { send("key", "ok") }, key("\u25B6", "right")))
        box.addView(row(null, key("\u25BC", "down"), null))
        box.addView(row(key("Back", "back"), key("Home", "home"), key("Play", "play"), height = 58))
        box.addView(row(button("Vol \u2212") { send("volume", "down") }, button("Mute") { send("volume", "mute") },
            button("Vol +") { send("volume", "up") }, height = 58))
        val field = EditText(this).apply { hint = "Type on the TV"; setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(0xFF9A9AAA.toInt()) }
        box.addView(field)
        box.addView(row(button("Send text") { if (field.text.isNotEmpty()) { send("text", field.text.toString()); field.text.clear() } }, height = 52))
        setContentView(ScrollView(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF2A1B52.toInt(), 0xFF0B1020.toInt(), 0xFF07070B.toInt()))
            isFillViewport = true
            addView(box)
        })
    }

    override fun onResume() {
        super.onResume()
        status.text = if (saved.contains("token")) "Ready" else "Scan the QR code on your TV"
        if (saved.contains("token")) find()
    }

    override fun onPause() { super.onPause(); stopFind() }

    override fun onDestroy() { queue.shutdownNow(); super.onDestroy() }

    @Deprecated("Used by the QR scanner")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val text = IntentIntegrator.parseActivityResult(request, result, data)?.contents ?: return
        val uri = android.net.Uri.parse(text)
        val token = uri.lastPathSegment
        if (uri.scheme != "glassremote" || uri.host == null || token == null) { status.text = "That isn't a Glass QR code"; return }
        saved.edit().putString("host", uri.host).putString("token", token).apply()
        status.text = "Paired"
    }

    /** Finds the TV again if its address changed. A wrong TV can't accept commands without the pairing key. */
    private fun find() {
        stopFind()
        val nsd = getSystemService(NSD_SERVICE) as NsdManager
        search = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(found: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(found, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        i.host?.hostAddress?.let { saved.edit().putString("host", it).apply() }
                    }
                })
            }
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onServiceLost(i: NsdServiceInfo) {}
            override fun onStartDiscoveryFailed(type: String, e: Int) {}
            override fun onStopDiscoveryFailed(type: String, e: Int) {}
        }
        runCatching { nsd.discoverServices("_glassremote._tcp", NsdManager.PROTOCOL_DNS_SD, search) }
    }

    private fun stopFind() {
        search?.let { runCatching { (getSystemService(NSD_SERVICE) as NsdManager).stopServiceDiscovery(it) } }
        search = null
    }

    private fun send(cmd: String, arg: String, done: (JSONObject) -> Unit = {}) {
        val host = saved.getString("host", null)
        val token = saved.getString("token", null)
        if (host == null || token == null) { status.text = "Scan the QR code on your TV first"; return }
        queue.execute {
            val reply = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, 8765), 2500)
                    s.soTimeout = 8000
                    val input = s.getInputStream().bufferedReader()
                    val nonce = input.readLine()
                    val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(token.toByteArray(), "HmacSHA256")) }
                        .doFinal("$nonce|$cmd|$arg".toByteArray()).joinToString("") { "%02x".format(it) }
                    s.getOutputStream().write((JSONObject().put("c", cmd).put("a", arg).put("m", mac).toString() + "\n").toByteArray())
                    JSONObject(input.readLine())
                }
            }.getOrNull()
            runOnUiThread {
                status.text = when {
                    reply == null -> "Can't reach the TV. Check Wi-Fi."
                    reply.getBoolean("ok") -> "Connected"
                    else -> reply.getString("msg")
                }
                if (reply != null && reply.getBoolean("ok") && !isFinishing) done(reply)
            }
        }
    }

    /** Tap opens an app. Hold force stops it, after asking. */
    private fun showApps(reply: JSONObject) {
        val list = reply.getJSONArray("apps")
        val apps = (0 until list.length()).map { list.getJSONObject(it).let { a -> a.getString("n") to a.getString("p") } }.sortedBy { it.first.lowercase() }
        val view = ListView(this)
        view.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, apps.map { it.first })
        val dialog = AlertDialog.Builder(this).setTitle("Tap to open, hold to force stop").setView(view).setNegativeButton("Close", null).show()
        view.setOnItemClickListener { _, _, i, _ -> send("open", apps[i].second); dialog.dismiss() }
        view.setOnItemLongClickListener { _, _, i, _ ->
            AlertDialog.Builder(this).setTitle("Force stop ${apps[i].first}?")
                .setPositiveButton("Force stop") { _, _ -> send("stop", apps[i].second) }
                .setNegativeButton("Cancel", null).show()
            true
        }
    }
}
