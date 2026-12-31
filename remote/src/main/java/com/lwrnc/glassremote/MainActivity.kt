package com.lwrnc.glassremote

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.*
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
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
    private val ink = 0xFF1C1C1E.toInt()
    private val soft = 0xFF6E6E73.toInt()
    private lateinit var title: TextView
    private lateinit var about: TextView
    private lateinit var volume: ProgressBar
    private lateinit var percent: TextView
    private lateinit var tv: TextView
    private val clock = android.os.Handler(android.os.Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (saved.contains("token") && !busy) send("status", "") {
                tv.text = it.optString("name", "My TV")
                title.text = it.optString("title").ifEmpty { "Nothing playing" }
                volume.progress = it.optInt("volume")
                percent.text = "${it.optInt("volume")}%"
            }
            clock.postDelayed(this, 3000)
        }
    }

    private fun card(radius: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0xFFFFFFFF.toInt(), 0xFFF4F3EF.toInt())).apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0xFFD6D4CE.toInt()) }

    private fun label(value: String, size: Float, color: Int = ink) = TextView(this).apply { text = value; textSize = size; setTextColor(color) }

    private fun press(v: View, tap: () -> Unit) {
        v.isClickable = true
        v.setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); tap() }
    }

    private fun icon(kind: String, about: String, radius: Int = 16, plain: Boolean = false, tap: () -> Unit) = Icon(this, kind).apply {
        contentDescription = about
        if (!plain) { background = card(radius); elevation = dp(2).toFloat() }
        press(this, tap)
    }

    private fun across(vararg views: View, height: Int) = LinearLayout(this).apply {
        for (v in views) addView(v, LinearLayout.LayoutParams(0, dp(height), 1f).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
    }

    private fun rocker(name: String, up: () -> Unit, down: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = card(36)
        elevation = dp(2).toFloat()
        fun half(text: String, about: String, tap: () -> Unit) = label(text, 28f).apply {
            gravity = Gravity.CENTER; contentDescription = about; press(this, tap)
        }
        addView(half("+", "$name up", up), LinearLayout.LayoutParams(-1, 0, 1f))
        addView(label(name, 11f, soft).apply { gravity = Gravity.CENTER })
        addView(half("\u2212", "$name down", down), LinearLayout.LayoutParams(-1, 0, 1f))
    }

    /** Google's own scanner screen: it needs no camera permission here. A failure shows as text, not a crash. */
    private fun scan() {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(this, options).startScan()
                .addOnSuccessListener { pair(it.rawValue.orEmpty()) }
                .addOnFailureListener { status.text = "Scanner failed: ${it.message}. Try again in a moment." }
        }.onFailure { status.text = "Scanner failed: ${it.message}" }
    }

    private fun pair(text: String) {
        val uri = android.net.Uri.parse(text)
        val token = uri.lastPathSegment
        if (uri.scheme != "glassremote" || uri.host == null || token == null) { status.text = "That isn't a Glass QR code"; return }
        saved.edit().putString("host", uri.host).putString("token", token).apply()
        status.text = "Paired"
        find()
    }

    private fun keyboard() {
        val field = EditText(this).apply {
            hint = "Type or paste here"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 8
            filters = arrayOf(android.text.InputFilter.LengthFilter(10_000))
        }
        AlertDialog.Builder(this).setTitle("Keyboard").setView(field)
            .setPositiveButton("Send") { _, _ -> if (field.text.isNotEmpty()) send("text", field.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(8)) }

        // Header: the TV, its connection and the phone's battery.
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tv = label("My TV", 24f).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD }
        status = label("", 14f, soft)
        names.addView(tv); names.addView(status)
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        val battery = (getSystemService(BATTERY_SERVICE) as android.os.BatteryManager).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        mode = label(if (saved.contains("bt")) "Bluetooth" else "Wi-Fi", 13f).apply {
            background = card(18); setPadding(dp(12), dp(6), dp(12), dp(6)); press(this) { switchLink() }
        }
        head.addView(mode, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        head.addView(label("$battery%", 13f, soft).apply { background = card(18); setPadding(dp(12), dp(6), dp(12), dp(6)) })
        page.addView(head)

        // Now playing.
        val now = LinearLayout(this).apply { background = card(18); elevation = dp(2).toFloat(); setPadding(dp(14), dp(14), dp(14), dp(14)); gravity = Gravity.CENTER_VERTICAL }
        now.addView(Icon(this, "play").apply { background = card(12) }, LinearLayout.LayoutParams(dp(64), dp(64)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0) }
        title = label("Nothing playing", 18f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        about = label("On your TV", 14f, soft)
        volume = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { progressTintList = android.content.res.ColorStateList.valueOf(soft) }
        percent = label("", 13f, soft)
        val level = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        level.addView(volume, LinearLayout.LayoutParams(0, dp(12), 1f)); level.addView(percent.apply { setPadding(dp(10), 0, 0, 0) })
        words.addView(title); words.addView(about); words.addView(level)
        now.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(now, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(14), dp(4), dp(10)) })

        val dial = Dial(this) { send("key", it) }
        val pad = Pad(this, ::mouse) { send("mouse", "1 0 0 0") }
        val swap = label("", 13f).apply { gravity = Gravity.CENTER; background = card(18); setPadding(dp(16), dp(8), dp(16), dp(8)) }
        fun show() {
            val touch = saved.getBoolean("pad", false)
            pad.visibility = if (touch) View.VISIBLE else View.GONE
            dial.visibility = if (touch) View.GONE else View.VISIBLE
            swap.text = if (touch) "Use buttons" else "Use mouse"
        }
        press(swap) { saved.edit().putBoolean("pad", !saved.getBoolean("pad", false)).apply(); show() }
        page.addView(swap, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        page.addView(pad, LinearLayout.LayoutParams(-1, dp(270)).apply { setMargins(dp(6), dp(8), dp(6), dp(12)) })
        show()
        page.addView(dial, LinearLayout.LayoutParams(dp(270), dp(270)).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, dp(8), 0, dp(12)) })

        page.addView(across(icon("back", "Back") { send("key", "back") }, icon("home", "Home") { send("key", "home") },
            icon("menu", "Menu") { send("key", "menu") }, icon("mute", "Mute") { send("volume", "mute") }, height = 56))

        // Launcher features, one tap each.
        fun feature(name: String, id: String) = label(name, 12f).apply {
            gravity = Gravity.CENTER; background = card(16); press(this) { send("feature", id) }
        }
        page.addView(across(feature("Control", "cc"), feature("Weather", "weather"), feature("Live TV", "livetv"), feature("Chat", "chat"), height = 48))
        page.addView(across(feature("Screenshot", "shot"), feature("Dim", "dim"), feature("Sleep", "sleep"), height = 48))

        // Volume on the left, channel on the right, pairing and playback between them.
        val lower = LinearLayout(this)
        lower.addView(rocker("VOL", { send("volume", "up") }, { send("volume", "down") }), LinearLayout.LayoutParams(dp(62), -1))
        val middle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, dp(8), 0) }
        middle.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = card(16); elevation = dp(2).toFloat()
            addView(label("Scan QR", 17f).apply { gravity = Gravity.CENTER })
            addView(label("Pair with your TV", 12f, soft).apply { gravity = Gravity.CENTER })
            press(this) { scan() }
        }, LinearLayout.LayoutParams(-1, dp(74)))
        middle.addView(across(icon("rewind", "Rewind", plain = true) { send("key", "rewind") },
            icon("playpause", "Play or pause", 32) { send("key", "play") },
            icon("forward", "Fast forward", plain = true) { send("key", "forward") }, height = 64))
        lower.addView(middle, LinearLayout.LayoutParams(0, -2, 1f))
        lower.addView(rocker("CH", { send("key", "chup") }, { send("key", "chdown") }), LinearLayout.LayoutParams(dp(62), -1))
        page.addView(lower, LinearLayout.LayoutParams(-1, dp(166)).apply { setMargins(dp(6), dp(10), dp(6), dp(6)) })

        // Bottom bar.
        fun tab(kind: String, name: String, tap: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(Icon(context, kind), LinearLayout.LayoutParams(dp(30), dp(30)))
            addView(label(name, 11f, soft))
            press(this, tap)
        }
        val bar = across(tab("remote", "Remote") {}, tab("apps", "Apps") { send("apps", "") { showApps(it) } },
            tab("keyboard", "Keyboard") { keyboard() }, tab("devices", "Devices") { scan() }, height = 52)

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(0xFFF7F6F3.toInt())
            addView(ScrollView(context).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bar)
        })
    }

    private val wifi by lazy {
        (applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager).createWifiLock(
            if (android.os.Build.VERSION.SDK_INT >= 29) android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            else android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "remote")
    }

    override fun onResume() {
        super.onResume()
        wifi.acquire()
        status.text = if (saved.contains("token")) "\u25CF Ready" else "Scan the QR code on your TV"
        if (saved.contains("token")) find()
        poll.run()
    }

    override fun onPause() { super.onPause(); drop(); if (wifi.isHeld) wifi.release(); clock.removeCallbacks(poll); stopFind() }

    override fun onDestroy() { queue.shutdownNow(); super.onDestroy() }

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

    private var busy = false
    private var link: java.io.Closeable? = null
    private var writer: java.io.OutputStream? = null
    private var reader: java.io.BufferedReader? = null
    private lateinit var mode: TextView
    private val adapter get() = (getSystemService(BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter

    private fun drop() { runCatching { link?.close() }; link = null }

    private fun exchange(input: java.io.BufferedReader, out: java.io.OutputStream, token: String, cmd: String, arg: String): JSONObject {
        val nonce = input.readLine()!!
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(token.toByteArray(), "HmacSHA256")) }
            .doFinal("$nonce|$cmd|$arg".toByteArray()).joinToString("") { "%02x".format(it) }
        out.write((JSONObject().put("c", cmd).put("a", arg).put("m", mac).toString() + "\n").toByteArray())
        return JSONObject(input.readLine()!!)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun talk(bt: String?, host: String, token: String, cmd: String, arg: String): JSONObject {
        val giveUp = Runnable { drop() }
        clock.postDelayed(giveUp, 8000)
        try {
            if (link == null) {
                if (bt == null) Socket().let { s ->
                    link = s; s.connect(InetSocketAddress(host, 8765), 2500); s.tcpNoDelay = true; s.soTimeout = 8000
                    reader = s.getInputStream().bufferedReader(); writer = s.getOutputStream()
                } else adapter.getRemoteDevice(bt)
                    .createRfcommSocketToServiceRecord(java.util.UUID.fromString("7a1c6f2e-3b9d-4e57-9c3a-2f6b8d1e4a90")).let { s ->
                        link = s; s.connect(); reader = s.inputStream.bufferedReader(); writer = s.outputStream
                    }
            }
            return exchange(reader!!, writer!!, token, cmd, arg)
        } catch (e: Exception) { drop(); throw e } finally { clock.removeCallbacks(giveUp) }
    }

    private var mx = 0f
    private var my = 0f
    private var mw = 0f
    private var moving = false

    /** Moves collect while one is on its way, so the pointer never falls behind. */
    private fun mouse(dx: Float, dy: Float, wheel: Float) {
        mx += dx; my += dy; mw += wheel
        val x = mx.toInt().coerceIn(-127, 127)
        val y = my.toInt().coerceIn(-127, 127)
        val w = mw.toInt().coerceIn(-127, 127)
        if (moving || !saved.contains("token") || (x == 0 && y == 0 && w == 0)) return
        mx -= x; my -= y; mw -= w; moving = true
        send("mouse", "0 $x $y $w", after = { moving = false; mouse(0f, 0f, 0f) })
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun switchLink() {
        if (saved.contains("bt")) { saved.edit().remove("bt").apply(); drop(); mode.text = "Wi-Fi"; return }
        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0) {
            requestPermissions(arrayOf("android.permission.BLUETOOTH_CONNECT"), 1); return
        }
        val devices = adapter?.bondedDevices?.toList().orEmpty()
        if (devices.isEmpty()) { status.text = "Turn on Bluetooth and pair your TV first"; return }
        AlertDialog.Builder(this).setTitle("Which one is your TV?")
            .setItems(devices.map { it.name ?: it.address }.toTypedArray()) { _, i ->
                saved.edit().putString("bt", devices[i].address).apply(); drop(); mode.text = "Bluetooth"
            }.show()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (results.firstOrNull() == 0) switchLink()
    }

    private fun send(cmd: String, arg: String, after: () -> Unit = {}, done: (JSONObject) -> Unit = {}) {
        val host = saved.getString("host", null)
        val token = saved.getString("token", null)
        if (host == null || token == null) { status.text = "Scan the QR code on your TV first"; return }
        busy = true
        queue.execute {
            val bt = saved.getString("bt", null)
            val reply = runCatching {
                runCatching { talk(bt, host, token, cmd, arg) }.getOrElse { talk(bt, host, token, cmd, arg) }
            }.getOrNull()
            runOnUiThread {
                busy = false
                after()
                status.text = when {
                    reply == null -> "Can't reach the TV. Check ${if (bt == null) "Wi-Fi" else "Bluetooth"}."
                    reply.getBoolean("ok") -> "\u25CF Connected"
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
