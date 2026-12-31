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
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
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
    private val ink = 0xFFF1F0EC.toInt()
    private val soft = 0xFFA9ABB3.toInt()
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

    private val accent = 0xFFE9BC74.toInt()

    private fun shape(radius: Int, top: Int = 0xFF25272D.toInt(), bottom: Int = 0xFF1D1F24.toInt()) =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply { cornerRadius = dp(radius).toFloat() }

    private fun ripple(radius: Int, fill: Drawable = shape(radius)) = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), fill, shape(radius))

    private fun label(value: String, size: Float, color: Int = ink) = TextView(this).apply { text = value; textSize = size; setTextColor(color) }

    /** Shrinks under the finger and springs back. */
    private fun press(v: View, tap: () -> Unit) {
        v.isClickable = true
        v.setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); tap() }
        v.setOnTouchListener { view, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) view.animate().scaleX(.9f).scaleY(.9f).setInterpolator(null).setDuration(60).start()
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f)).setDuration(280).start()
            false
        }
    }

    private fun pic(id: Int) = ImageView(this).apply { setImageResource(id); scaleType = ImageView.ScaleType.CENTER }

    private fun key(id: Int, about: String, radius: Int = 18, fill: Drawable = shape(radius), tap: () -> Unit) =
        pic(id).apply { contentDescription = about; background = ripple(radius, fill); press(this, tap) }

    private fun tile(id: Int, name: String, tap: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = ripple(18)
        addView(pic(id)); addView(label(name, 11f).apply { gravity = Gravity.CENTER })
        press(this, tap)
    }

    private fun across(vararg views: View) = LinearLayout(this).apply {
        views.forEachIndexed { i, v -> addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = dp(8) }) }
    }

    private fun rocker(name: String, lessIcon: Int, moreIcon: Int, less: () -> Unit, more: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; background = shape(26)
        addView(key(lessIcon, "$name down", 26, tap = less), LinearLayout.LayoutParams(dp(56), -1))
        addView(label(name, 12f, soft).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(key(moreIcon, "$name up", 26, tap = more), LinearLayout.LayoutParams(dp(56), -1))
    }

    private fun LinearLayout.row(v: View, h: Int) = addView(v, LinearLayout.LayoutParams(-1, dp(h)).apply { topMargin = dp(10) })

    private fun showMode() {
        val bt = saved.contains("bt")
        mode.text = if (bt) "Bluetooth" else "Wi-Fi"
        mode.setCompoundDrawablesRelativeWithIntrinsicBounds(if (bt) R.drawable.ic_bt else R.drawable.ic_wifi, 0, 0, 0)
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
        val bg = 0xFF111216.toInt()
        window.statusBarColor = bg; window.navigationBarColor = bg
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(2), dp(16), dp(12)) }

        tv = label("My TV", 22f).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD; maxLines = 1 }
        status = label("", 12f, soft).apply { maxLines = 1 }
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(tv); addView(status) }
        mode = label("", 13f).apply {
            gravity = Gravity.CENTER_VERTICAL; compoundDrawablePadding = dp(6); setPadding(dp(14), 0, dp(14), 0)
            background = ripple(22); press(this) { switchLink() }
        }
        showMode()
        page.row(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(names, LinearLayout.LayoutParams(0, -2, 1f))
            addView(mode, LinearLayout.LayoutParams(-2, dp(44)).apply { marginEnd = dp(8) })
            addView(key(R.drawable.ic_qr, "Scan QR to pair", 22) { scan() }, LinearLayout.LayoutParams(dp(44), dp(44)))
        }, 52)

        title = label("Nothing playing", 14f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        volume = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { progressTintList = ColorStateList.valueOf(accent) }
        percent = label("", 12f, soft).apply { setPadding(dp(8), 0, 0, 0) }
        val level = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(volume, LinearLayout.LayoutParams(0, dp(10), 1f)); addView(percent) }
        page.row(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = shape(18); setPadding(dp(8), 0, dp(12), 0)
            addView(pic(R.drawable.ic_music).apply { background = shape(12, 0xFF2A2C33.toInt(), 0xFF2A2C33.toInt()) }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0); addView(title); addView(level) }, LinearLayout.LayoutParams(0, -2, 1f))
        }, 60)

        val dial = Dial(this) { send("key", it) }
        val pad = Pad(this, ::mouse) { send("mouse", "1 0 0 0") }
        val tabs = listOf("D-pad", "Mouse").map { label(it, 13f).apply { gravity = Gravity.CENTER } }
        fun show() {
            val m = saved.getBoolean("pad", false)
            dial.visibility = if (m) View.GONE else View.VISIBLE
            pad.visibility = if (m) View.VISIBLE else View.GONE
            tabs.forEachIndexed { i, t -> t.background = if ((i == 1) == m) shape(22, 0xFF34363F.toInt(), 0xFF34363F.toInt()) else null }
        }
        tabs.forEachIndexed { i, t -> press(t) { saved.edit().putBoolean("pad", i == 1).apply(); show() } }
        show()
        page.row(across(*tabs.toTypedArray()).apply { background = shape(22) }, 44)
        page.addView(FrameLayout(this).apply { addView(dial); addView(pad) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10) })

        page.row(across(key(R.drawable.ic_back, "Back") { send("key", "back") }, key(R.drawable.ic_home, "Home") { send("key", "home") },
            key(R.drawable.ic_menu, "Menu") { send("key", "menu") }, key(R.drawable.ic_keyboard, "Keyboard") { keyboard() }), 56)
        page.row(across(rocker("VOL", R.drawable.ic_minus, R.drawable.ic_plus, { send("volume", "down") }, { send("volume", "up") }),
            rocker("CH", R.drawable.ic_down, R.drawable.ic_up, { send("key", "chdown") }, { send("key", "chup") })), 52)
        page.row(across(key(R.drawable.ic_rewind, "Rewind") { send("key", "rewind") },
            key(R.drawable.ic_play, "Play or pause", fill = shape(18, 0xFF6B5330.toInt(), 0xFF574324.toInt())) { send("key", "play") },
            key(R.drawable.ic_forward, "Fast forward") { send("key", "forward") }, key(R.drawable.ic_mute, "Mute") { send("volume", "mute") }), 52)
        fun feature(id: Int, name: String, cmd: String) = tile(id, name) { send("feature", cmd) }
        page.row(across(feature(R.drawable.ic_control, "Control", "cc"), feature(R.drawable.ic_weather, "Weather", "weather"),
            feature(R.drawable.ic_livetv, "Live TV", "livetv"), feature(R.drawable.ic_chat, "Chat", "chat")), 62)
        page.row(across(feature(R.drawable.ic_shot, "Screenshot", "shot"), feature(R.drawable.ic_dim, "Dim", "dim"),
            feature(R.drawable.ic_sleep, "Sleep", "sleep"), tile(R.drawable.ic_apps, "Apps") { send("apps", "") { showApps(it) } }), 62)

        setContentView(FrameLayout(this).apply { fitsSystemWindows = true; setBackgroundColor(bg); addView(page) })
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
        if (saved.contains("bt")) { saved.edit().remove("bt").apply(); drop(); showMode(); return }
        if (android.os.Build.VERSION.SDK_INT >= 31 && checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0) {
            requestPermissions(arrayOf("android.permission.BLUETOOTH_CONNECT"), 1); return
        }
        val devices = adapter?.bondedDevices?.toList().orEmpty()
        if (devices.isEmpty()) { status.text = "Turn on Bluetooth and pair your TV first"; return }
        AlertDialog.Builder(this).setTitle("Which one is your TV?")
            .setItems(devices.map { it.name ?: it.address }.toTypedArray()) { _, i ->
                saved.edit().putString("bt", devices[i].address).apply(); drop(); showMode()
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
