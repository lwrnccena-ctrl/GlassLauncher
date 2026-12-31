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
                server.accept().use { s ->
                    s.soTimeout = 4000
                    val out = s.getOutputStream().bufferedWriter()
                    val nonce = random()
                    out.write("$nonce\n"); out.flush()
                    // A size cap, so nobody can fill the memory with one endless line.
                    val line = StringBuilder()
                    val input = s.getInputStream().reader()
                    while (line.length < 4096) { val ch = input.read(); if (ch < 0 || ch == '\n'.code) break; line.append(ch.toChar()) }
                    val ask = JSONObject(line.toString())
                    val cmd = ask.getString("c")
                    val arg = ask.optString("a")
                    val good = sign(token(c), "$nonce|$cmd|$arg")
                    val reply = if (java.security.MessageDigest.isEqual(good.toByteArray(), ask.optString("m").toByteArray()))
                        handle(c, cmd, arg) else result(false, "Not paired. Scan the QR code again.")
                    out.write("$reply\n"); out.flush()
                }
            }
        }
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
        listener?.let { runCatching { (c.getSystemService(Context.NSD_SERVICE) as NsdManager).unregisterService(it) } }
        listener = null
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

    private val keys = mapOf("up" to 19, "down" to 20, "left" to 21, "right" to 22, "ok" to 23, "back" to 4, "home" to 3, "play" to 85)

    private fun handle(c: Context, cmd: String, arg: String): JSONObject {
        val pm = c.packageManager
        val launchable = { listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName } }
        fun installed() = launchable().any { it.activityInfo.packageName == arg }
        return when (cmd) {
            "key" -> keys[arg]?.let { adb(c, "input keyevent $it") } ?: result(false, "Unknown key")
            "volume" -> {
                val way = when (arg) { "up" -> AudioManager.ADJUST_RAISE; "down" -> AudioManager.ADJUST_LOWER; else -> AudioManager.ADJUST_TOGGLE_MUTE }
                (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, way, AudioManager.FLAG_SHOW_UI)
                result(true, "")
            }
            // Only letters, numbers, spaces and plain punctuation reach the shell, inside quotes.
            "text" -> adb(c, "input text '" + arg.filter { it.isLetterOrDigit() && it.code < 128 || it in " .,?!-_@:" }.replace(" ", "%s") + "'")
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

    fun showPairing(c: Context) {
        if (!on) toggle(c)
        val host = AdbController.localIp()
        if (host == null) { android.widget.Toast.makeText(c, "Connect the TV to Wi-Fi first", android.widget.Toast.LENGTH_LONG).show(); return }
        val size = 420
        val m = QRCodeWriter().encode("glassremote://$host/${token(c)}", BarcodeFormat.QR_CODE, size, size)
        val picture = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) for (y in 0 until size) picture.setPixel(x, y, if (m.get(x, y)) -0x1000000 else -1)
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Scan with Glass Remote")
            .setView(android.widget.ImageView(c).apply { setImageBitmap(picture); setPadding(24, 24, 24, 24); adjustViewBounds = true })
            .setPositiveButton("Done", null)
            .setNeutralButton("Unpair all") { _, _ -> forget(c) }
            .show()
    }
}
