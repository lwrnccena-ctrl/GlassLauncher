package com.fares.glass

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * The state behind the Software Update page in Settings. There is no pop-up: nothing shows unless
 * that page is open. The "What's new" list is the description of the GitHub release, one "- " line each.
 */
object UpdateChecker {
    private const val API =
        "https://api.github.com/repos/lwrnccena-ctrl/GlassLauncher/releases/latest"

    class Release(val version: String, val apkUrl: String, val apkSize: Long, val notes: List<String>)

    private val main = Handler(Looper.getMainLooper())

    var checking by mutableStateOf(false)
        private set
    /** A newer release, or null. */
    var release by mutableStateOf<Release?>(null)
        private set
    var message by mutableStateOf("")
        private set
    /** Download percent, or -1 when nothing is downloading. */
    var progress by mutableIntStateOf(-1)
        private set
    var file by mutableStateOf<File?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    private var watching = false

    /** Looks for a new version now and then, and shows one card for each new one. */
    fun watch(context: Context) {
        if (watching) return
        watching = true
        val app = context.applicationContext
        val again = object : Runnable {
            override fun run() {
                check(app, announce = true)
                main.postDelayed(this, 3 * 60 * 60 * 1000L)
            }
        }
        main.postDelayed(again, 30_000L)
    }

    private fun announce(app: Context, version: String) {
        val prefs = app.getSharedPreferences("update", Context.MODE_PRIVATE)
        if (prefs.getString("announced", null) == version) return
        val open = Intent(app, MainActivity::class.java)
            .putExtra("openUpdate", true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        FamilyBanner.show(
            app, "Glass update", "Version $version is ready",
            action = open, hintText = "Press the red button to update",
            // Only counts once the card was really on screen.
            onShown = { prefs.edit().putString("announced", version).apply() },
        )
    }

    fun check(context: Context, announce: Boolean = false) {
        if (checking || progress >= 0) return
        checking = true
        message = "Checking GitHub\u2026"
        val app = context.applicationContext
        thread {
            val result = runCatching {
                val conn = URL(API).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val latest = json.getString("tag_name").removePrefix("v")
                val current = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0"
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") }
                val found = if (apk != null && isNewer(latest, current)) {
                    Release(latest, apk.getString("browser_download_url"), apk.optLong("size", 0L), fullNotes(json.getString("tag_name")) ?: parseNotes(json.optString("body", "")))
                } else null
                current to found
            }
            main.post {
                checking = false
                result.onSuccess { (current, found) ->
                    if (found?.version != release?.version) file = null
                    release = found
                    failed = false
                    message = if (found != null) "You have $current" else "Glass is up to date ($current)"
                    if (announce && found != null) announce(app, found.version)
                }.onFailure { message = "Could not check for updates" }
            }
        }
    }

    /** OK on the page's button: download, then install, or check again. */
    fun action(context: Context) {
        val app = context.applicationContext
        val ready = file
        val r = release
        when {
            progress >= 0 || checking -> Unit
            ready != null -> install(app, ready)
            r != null -> {
                progress = 0
                failed = false
                download(
                    app, r.apkUrl, r.apkSize,
                    onProgress = { p -> main.post { progress = p } },
                    onDone = { done ->
                        main.post {
                            progress = -1
                            file = done
                            install(app, done)
                        }
                    },
                    onError = {
                        main.post {
                            progress = -1
                            failed = true
                        }
                    },
                )
            }
            else -> check(app)
        }
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val a = latest.split(".").map { it.toIntOrNull() ?: 0 }
        val b = current.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Every changelog entry as of [tag]. The release description only has the newest ones. */
    private fun fullNotes(tag: String): List<String>? = runCatching {
        val link = API.replace("https://api.github.com/repos/", "https://raw.githubusercontent.com/")
            .substringBefore("/releases") + "/$tag/app/src/main/assets/RELEASE_NOTES.md"
        val conn = URL(link).openConnection()
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        parseNotes(conn.getInputStream().bufferedReader().use { it.readText() }).takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** The release description as a list of short lines (the lines that start with "-", "*" or a bullet). */
    fun parseNotes(body: String): List<String> {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // "## " lines are kept as section titles.
        if (lines.any { it.startsWith("## ") }) {
            return lines.filter { !it.startsWith("# ") }
                .map { if (it.startsWith("## ")) it else it.trimStart('-', '*', '\u2022', ' ').replace("**", "").replace("`", "") }
        }
        val bullets = lines.filter { it.startsWith("-") || it.startsWith("*") || it.startsWith("\u2022") }
        val source = if (bullets.isNotEmpty()) bullets else lines.filter { !it.startsWith("#") }
        return source
            .map { it.trimStart('-', '*', '\u2022', ' ').replace("**", "").replace("`", "").trim() }
            .filter { it.isNotEmpty() }
    }

    // ---- Download and install ----

    private fun download(
        context: Context,
        url: String,
        expected: Long,
        onProgress: (Int) -> Unit,
        onDone: (File) -> Unit,
        onError: () -> Unit,
    ) {
        thread {
            try {
                val dir = File(context.cacheDir, "updates")
                dir.mkdirs()
                val file = File(dir, "Glass-update.apk")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                val total = if (expected > 0) expected else conn.contentLengthLong
                conn.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var done = 0L
                        var last = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) {
                                val p = (done * 100 / total).toInt().coerceIn(0, 100)
                                if (p != last) {
                                    last = p
                                    onProgress(p)
                                }
                            }
                        }
                    }
                }
                onDone(file)
            } catch (e: Exception) {
                onError()
            }
        }
    }

    private fun install(activity: Context, file: File) {
        try {
            if (Build.VERSION.SDK_INT >= 26 &&
                !activity.packageManager.canRequestPackageInstalls()
            ) {
                toast(activity, "Allow Glass to install apps, then press Install again")
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            }
            val uri = FileProvider.getUriForFile(
                activity, "${activity.packageName}.fileprovider", file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            toast(activity, "Could not start the install")
        }
    }

    private fun toast(context: Context, text: String) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
}
