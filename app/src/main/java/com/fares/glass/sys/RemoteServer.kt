package com.fares.glass.sys

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import androidx.compose.runtime.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.ServerSocket
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/** The TV side of the phone remote (Wi-Fi). Only a phone that scanned the QR code can send commands. */
object RemoteServer {
    private const val PORT = 8765
    var on by mutableStateOf(false); private set
    private var socket: ServerSocket? = null
    private var listener: NsdManager.RegistrationListener? = null

    private fun prefs(c: Context) = c.getSharedPreferences("glass_remote", Context.MODE_PRIVATE)
    private fun random() = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private fun token(c: Context) = prefs(c).getString("token", null)
        ?: random().also { prefs(c).edit().putString("token", it).apply() }

    fun load(c: Context) {
        on = prefs(c).getBoolean("on", false)
        if (on) start(c.applicationContext)
    }

    fun toggle(c: Context) {
        on = !on
        prefs(c).edit().putBoolean("on", on).apply()
        if (on) start(c.applicationContext) else stop(c.applicationContext)
    }

    /** Removes every paired phone. */
    fun forget(c: Context) { prefs(c).edit().remove("token").apply() }

    private fun start(c: Context) {
        if (socket != null) return
        val server = runCatching { ServerSocket(PORT) }.getOrNull() ?: return
        socket = server
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                val s = server.accept()
                thread(isDaemon = true) { runCatching { s.use {
                    it.soTimeout = 15000; it.tcpNoDelay = true
                    serve(c, it.getInputStream().reader(), it.getOutputStream().bufferedWriter())
                } } }
            }
        }
        startBluetooth(c, server)
        val info = NsdServiceInfo().apply { serviceName = "GlassLauncher"; serviceType = "_glassremote._tcp"; port = PORT }
        listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        runCatching { (c.getSystemService(Context.NSD_SERVICE) as NsdManager).registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun stop(c: Context) {
        runCatching { socket?.close() }
        socket = null
        runCatching { bt?.close() }
        bt = null
        listener?.let { runCatching { (c.getSystemService(Context.NSD_SERVICE) as NsdManager).unregisterService(it) } }
        listener = null
    }

    private val btId = java.util.UUID.fromString("7a1c6f2e-3b9d-4e57-9c3a-2f6b8d1e4a90")
    private var bt: android.bluetooth.BluetoothServerSocket? = null

    /** The same commands over Bluetooth, on a connection that stays open. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun startBluetooth(c: Context, mine: ServerSocket) {
        val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter ?: return
        thread(isDaemon = true) {
            if (android.os.Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0)
                runBlocking { AdbController.run(c, "pm grant ${c.packageName} android.permission.BLUETOOTH_CONNECT") }
            while (socket === mine) runCatching {
                val server = bt ?: adapter.listenUsingRfcommWithServiceRecord("GlassRemote", btId).also { bt = it }
                val s = server.accept()
                thread(isDaemon = true) { runCatching { s.use { serve(c, it.inputStream.reader(), it.outputStream.bufferedWriter()) } } }
            }.onFailure { runCatching { bt?.close() }; bt = null; Thread.sleep(5000) }
        }
    }

    /** One connection: a new nonce for every command, until the phone hangs up. */
    private fun serve(c: Context, input: java.io.Reader, out: java.io.Writer) {
        while (on) {
            val nonce = random()
            out.write("$nonce\n"); out.flush()
            // A size cap, so nobody can fill the memory with one endless line.
            val line = StringBuilder()
            while (line.length < 80_000) { val ch = input.read(); if (ch < 0) return; if (ch == '\n'.code) break; line.append(ch.toChar()) }
            val ask = JSONObject(line.toString())
            val cmd = ask.getString("c")
            val arg = ask.optString("a")
            val good = sign(token(c), "$nonce|$cmd|$arg")
            val reply = if (java.security.MessageDigest.isEqual(good.toByteArray(), ask.optString("m").toByteArray()))
                synchronized(keys) { handle(c, cmd, arg) } else result(false, "Not paired. Scan the QR code again.")
            out.write("$reply\n"); out.flush()
        }
    }

    private fun sign(key: String, text: String) = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        doFinal(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun result(ok: Boolean, msg: String) = JSONObject().put("ok", ok).put("msg", msg)

    private fun adb(c: Context, command: String): JSONObject {
        val r = runBlocking { AdbController.run(c, command) }
        return result(r.ok, if (r.ok) "" else "Set up the ADB connection on the TV first.")
    }

    private val keys = mapOf("up" to 19, "down" to 20, "left" to 21, "right" to 22, "ok" to 23, "back" to 4, "home" to 3, "play" to 85,
        "menu" to 82, "rewind" to 89, "forward" to 90, "chup" to 166, "chdown" to 167)

    private fun handle(c: Context, cmd: String, arg: String): JSONObject {
        val pm = c.packageManager
        val launchable = { listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName } }
        fun installed() = launchable().any { it.activityInfo.packageName == arg }
        return when (cmd) {
            "status" -> {
                val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                // What is playing, when the launcher has media access.
                val playing = runCatching {
                    (c.getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager)
                        .getActiveSessions(android.content.ComponentName(c, MediaListener::class.java))
                        .firstOrNull()?.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                }.getOrNull().orEmpty()
                result(true, "").put("title", playing).put("name", android.os.Build.MODEL)
                    .put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / maxOf(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)))
            }
            "key" -> keys[arg]?.let { press(c, it) } ?: result(false, "Unknown key")
            "feature" -> feature(c, arg)
            "mouse" -> mouse(c, arg)
            "volume" -> {
                val way = when (arg) { "up" -> AudioManager.ADJUST_RAISE; "down" -> AudioManager.ADJUST_LOWER; else -> AudioManager.ADJUST_TOGGLE_MUTE }
                (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, way, AudioManager.FLAG_SHOW_UI)
                result(true, "")
            }
            // The whole text goes through the TV's clipboard and is pasted at once: nothing is typed letter by
            // letter or touches the shell, so every character arrives as it was sent.
            "text" -> if (copy(c, arg)) adb(c, "input keyevent 279") else result(false, "The TV couldn't take that text.")
            "apps" -> result(true, "").put("apps", JSONArray(launchable().map {
                JSONObject().put("n", it.loadLabel(pm).toString()).put("p", it.activityInfo.packageName) }))
            "open" -> {
                val intent = pm.getLeanbackLaunchIntentForPackage(arg) ?: pm.getLaunchIntentForPackage(arg)
                if (!installed() || intent == null) result(false, "Not installed")
                else { c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); result(true, "") }
            }
            "stop" -> if (installed() && arg != c.packageName) adb(c, "am force-stop $arg") else result(false, "Can't stop that app")
            else -> result(false, "Unknown command")
        }
    }

    private var helper: java.io.OutputStream? = null

    private var hasMouse = false

    private fun tell(c: Context, line: String): Boolean {
        repeat(2) {
            runCatching {
                val out = helper ?: run {
                    check(runBlocking { AdbController.connect(c) }.ok)
                    val s = GlassAdb.get(c).openStream("shell:CLASSPATH=${c.applicationInfo.sourceDir} app_process /system/bin com.fares.glass.sys.KeyHelper")
                    val hello = s.openInputStream().bufferedReader().readLine()?.trim()
                    check(hello == "ready" || hello == "nomouse")
                    hasMouse = hello == "ready"
                    s.openOutputStream().also { helper = it }
                }
                out.write("$line\n".toByteArray()); out.flush()
                return true
            }
            helper = null
        }
        return false
    }

    private fun press(c: Context, code: Int) =
        if (tell(c, "$code")) result(true, "") else adb(c, "input keyevent $code")

    private fun mouse(c: Context, move: String) = when {
        !move.matches(Regex("\\d -?\\d+ -?\\d+ -?\\d+")) -> result(false, "Bad mouse move")
        !tell(c, "m $move") -> result(false, "Set up the ADB connection on the TV first.")
        !hasMouse -> result(false, "This TV doesn't allow a virtual mouse")
        else -> result(true, "")
    }

    private fun feature(c: Context, id: String): JSONObject {
        fun open(i: Intent): JSONObject { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return result(true, "") }
        fun onHome(code: Int): JSONObject {
            open(Intent(c, com.fares.glass.MainActivity::class.java).addCategory(Intent.CATEGORY_HOME))
            Thread.sleep(600)
            return press(c, code)
        }
        fun done(r: AdbController.Result) = result(r.ok, if (r.ok) "" else r.output)
        return when (id) {
            "cc" -> onHome(android.view.KeyEvent.KEYCODE_PROG_YELLOW)
            "weather" -> onHome(android.view.KeyEvent.KEYCODE_PROG_BLUE)
            "livetv" -> open(Intent(c, com.fares.glass.IptvActivity::class.java))
            "chat" -> open(Intent(c, com.fares.glass.FamilyConvoActivity::class.java))
            "shot" -> done(runBlocking { QuickActions.screenshot(c) })
            "sleep" -> done(runBlocking { QuickActions.sleep(c) })
            "dim" -> runBlocking(kotlinx.coroutines.Dispatchers.Main) { QuickActions.toggleDim(c) }.let { result(it == null, it.orEmpty()) }
            else -> result(false, "Update Glass on the TV")
        }
    }

    private fun copy(c: Context, text: String): Boolean {
        var done = false
        val wait = java.util.concurrent.CountDownLatch(1)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            done = runCatching {
                (c.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .setPrimaryClip(android.content.ClipData.newPlainText("remote", text))
            }.isSuccess
            wait.countDown()
        }
        return wait.await(2, java.util.concurrent.TimeUnit.SECONDS) && done
    }

    /** The QR code for Settings, or null while the TV has no network. Turns the remote on if needed. */
    fun pairingCode(c: Context): Bitmap? {
        if (!on) toggle(c)
        val host = AdbController.localIp() ?: return null
        return qr("glassremote://$host/${token(c)}")
    }

    /** The QR code a phone camera scans to download Glass Remote. */
    fun downloadCode(): Bitmap =
        qr("https://github.com/lwrnccena-ctrl/GlassLauncher/releases/download/remote/GlassRemote.apk")

    private fun qr(text: String): Bitmap {
        val size = 420
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val picture = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) for (y in 0 until size) picture.setPixel(x, y, if (m.get(x, y)) -0x1000000 else -1)
        return picture
    }
}
