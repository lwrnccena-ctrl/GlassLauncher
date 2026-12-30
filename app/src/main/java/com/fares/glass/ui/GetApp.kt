package com.fares.glass.ui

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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Get app, shown inside Settings. The state lives here, so a download survives closing the page. */
object GetApp {
    enum class Step { Code, Link, Confirm, Looking, Downloading, Ready, Installed, Failed }

    var step by mutableStateOf(Step.Code); private set
    var code by mutableStateOf(""); private set
    var link by mutableStateOf("https://")
    var detail by mutableStateOf("Enter a download code"); private set
    var progress by mutableIntStateOf(0); private set
    /** Keys: 0..11 are the keypad and 12 the link row. On the other steps: the button number. */
    var focus by mutableIntStateOf(0)
    var typing by mutableStateOf(false)
    /** Closes Settings, so that Android's own screens are not hidden under it. */
    var leave: () -> Unit = {}

    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Clear", "0", "Go")
    val busy get() = step == Step.Looking || step == Step.Downloading

    @Volatile private var job = 0
    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context

    private val apk by lazy { File(File(app.cacheDir, "updates").apply { mkdirs() }, "get-app.apk") }
    private fun info() = app.packageManager.getPackageArchiveInfo(apk.path, 0)

    /** Called each time the page is opened. */
    fun open(c: Context) {
        app = c.applicationContext
        typing = false
        if (busy) return
        val new = if (apk.exists()) info() else null
        val old = new?.let { runCatching { app.packageManager.getPackageInfo(it.packageName, 0) }.getOrNull() }
        when {
            old != null && old.lastUpdateTime >= apk.lastModified() -> {
                apk.delete()
                go(Step.Installed, new?.packageName.orEmpty())
            }
            new != null -> ready()
            else -> enterCode()
        }
    }

    private fun go(next: Step, text: String) {
        step = next
        detail = text
        focus = 0
    }

    private fun enterCode() {
        apk.delete()
        typing = false
        go(Step.Code, "Enter a download code")
    }

    private fun enterLink() {
        go(Step.Link, "Type the address of an APK file")
        typing = true
    }

    fun submitLink() {
        typing = false
        val address = link.trim()
        if (address.startsWith("http://") || address.startsWith("https://")) confirm(address)
        else toast("Start the address with https://")
    }

    private fun confirm(address: String) {
        go(Step.Confirm, address + "\nOnly continue if you trust this source.")
        focus = 1
        link = address
    }

    private fun ready() {
        val pm = app.packageManager
        val found = info()
        val name = found?.applicationInfo?.let {
            it.sourceDir = apk.path
            it.publicSourceDir = apk.path
            it.loadLabel(pm).toString()
        }.orEmpty()
        go(Step.Ready, "$name\n${found?.versionName.orEmpty()}\nIf the installer didn\u2019t appear, press Install.")
    }

    /** The buttons under the text, for every step except the keypad. */
    fun buttons(): List<Pair<String, () -> Unit>> = when (step) {
        Step.Code -> emptyList()
        Step.Link -> listOf("Edit address" to { typing = true }, "Go" to { submitLink() }, "Use a code instead" to { enterCode() })
        Step.Confirm -> listOf("Download" to { download(link) }, "Cancel" to { enterCode() })
        Step.Looking, Step.Downloading -> listOf("Cancel" to { job++; enterCode() })
        Step.Ready -> listOf("Install" to { install() }, "Allow installs" to { allowInstalls() }, "Get another" to { enterCode() })
        Step.Installed -> listOf("Get another" to { enterCode() })
        Step.Failed -> listOf("Try again" to { enterCode() })
    }

    fun digit(d: String) {
        if (step == Step.Code) code = (code + d).take(10)
    }

    /** OK on the focused key or button. */
    fun press() {
        if (step != Step.Code) {
            buttons().getOrNull(focus)?.second?.invoke()
            return
        }
        when (val key = keys.getOrNull(focus)) {
            null -> enterLink()
            "Go" -> if (code.isNotEmpty()) find(code)
            "Clear" -> code = ""
            else -> digit(key)
        }
    }

    /** Arrows. False means Left was pressed at the edge, so the page should close. */
    fun move(dx: Int, dy: Int): Boolean {
        if (step != Step.Code) {
            if (dx < 0) return false
            focus = (focus + dy).coerceIn(0, maxOf(0, buttons().lastIndex))
            return true
        }
        if (dx < 0 && (focus == 12 || focus % 3 == 0)) return false
        focus = when {
            focus == 12 -> if (dy < 0) 10 else 12
            dy > 0 && focus >= 9 -> 12
            dy != 0 -> (focus + dy * 3).coerceAtLeast(focus % 3)
            dx > 0 && focus % 3 == 2 -> focus
            else -> focus + dx
        }
        return true
    }

    /** Back. False means the page should close. */
    fun back(): Boolean {
        if (busy) job++
        else if (step != Step.Link && step != Step.Confirm) return false
        enterCode()
        return true
    }

    /** Looks up where a code goes, on the code's public information page. */
    private fun find(number: String) {
        val mine = ++job
        go(Step.Looking, "Looking up $number on aftv.news")
        thread {
            val found = runCatching {
                val c = open("https://aftv.news/$number+")
                val page = c.inputStream.bufferedReader().use { it.readText() }
                val after = page.substring(page.indexOf("Destination URL").also { check(it >= 0) })
                Regex("""https?://[^"'<>\s]+""").findAll(after).map { it.value.replace("&amp;", "&") }
                    .first { !(Uri.parse(it).host.orEmpty()).let { h -> h.endsWith("aftv.news") || h.endsWith("aftvnews.com") } }
            }.getOrNull()
            main.post {
                if (mine != job) return@post
                if (found == null) go(Step.Failed, "Code $number wasn\u2019t found. Check it, or type the full link.")
                else confirm(found)
            }
        }
    }

    /** Follows redirects itself, because Android won't follow one from http to https. */
    private fun open(address: String): HttpURLConnection {
        var url = URL(address)
        repeat(8) {
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "GlassLauncher")
            val status = c.responseCode
            if (status in 300..399) {
                url = URL(url, c.getHeaderField("Location"))
                c.disconnect()
            } else {
                check(status == 200) { "The server answered $status" }
                return c
            }
        }
        error("Too many redirects")
    }

    private fun download(address: String) {
        val mine = ++job
        progress = 0
        go(Step.Downloading, "Starting\u2026")
        thread {
            // One part file per try, so a cancelled download can't write into the next one.
            val part = File(apk.path + ".$mine.part")
            val result = runCatching {
                val c = open(address)
                val total = c.contentLength.toLong()
                var done = 0L
                var told = 0L
                c.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (mine == job) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - told > 200) {
                                told = now
                                val percent = if (total > 0) (done * 100 / total).toInt() else 0
                                val size = "${done / 1_000_000} MB" + if (total > 0) " of ${total / 1_000_000} MB" else ""
                                main.post { if (mine == job) { progress = percent; detail = size } }
                            }
                        }
                    }
                }
                check(mine == job)
                check(total <= 0 || done == total) { "The download stopped early" }
                check(part.renameTo(apk)) { "Couldn\u2019t save the file" }
            }
            part.delete()
            main.post {
                if (mine != job) return@post
                when {
                    result.isFailure -> go(Step.Failed, result.exceptionOrNull()?.message ?: "Check the connection")
                    info() == null -> { apk.delete(); go(Step.Failed, "That link isn\u2019t an APK file.") }
                    else -> { ready(); install() }
                }
            }
        }
    }

    private fun allowInstalls() {
        if (Build.VERSION.SDK_INT < 26) return
        leave()
        runCatching {
            app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast("Open Android settings and allow Glass to install apps") }
    }

    private fun install() {
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            focus = 1
            toast("Press Allow installs first, then Install")
            return
        }
        leave()
        runCatching {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
            app.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast("Android\u2019s installer didn\u2019t open") }
    }

    private fun toast(message: String) = Toast.makeText(app, message, Toast.LENGTH_LONG).show()
}
