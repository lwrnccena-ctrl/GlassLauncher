package com.fares.glass

import android.app.Activity
import android.view.View
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.content.pm.ActivityInfo
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Get app: a download code or link, a check of where it goes, the download, then Android's installer. */
class GetAppActivity : Activity() {
    /** Raised to drop whatever is still running in the background. */
    @Volatile private var job = 0
    private var code = ""
    private var busy = false
    private lateinit var box: LinearLayout
    private lateinit var heading: TextView
    private lateinit var about: TextView

    private val apk by lazy { File(File(cacheDir, "updates").apply { mkdirs() }, "get-app.apk") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A TV launcher: this screen is always landscape.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        setContentView(settingsLayout())
        // A finished download is still there if Android restarted the screen.
        if (apk.exists() && info() != null) ready() else enterCode()
    }

    override fun onDestroy() {
        job++
        if (isFinishing) apk.delete()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // Back from the installer: once the app is in, the file is no longer needed.
        val new = if (apk.exists()) info() else null
        val old = new?.let { runCatching { packageManager.getPackageInfo(it.packageName, 0) }.getOrNull() }
        if (old != null && old.lastUpdateTime >= apk.lastModified()) {
            apk.delete()
            screen("Installed", new?.packageName.orEmpty())
            button("Get another") { enterCode() }.requestFocus()
            button("Close") { finish() }
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (busy) { job++; busy = false; enterCode() } else finish()
    }

    // ---- Screens ----

    private fun enterCode() {
        apk.delete()
        screen("Get app", "Enter a download code")
        val shown = text(code.ifEmpty { "\u2013" }, 28)
        val pad = GridLayout(this).apply { columnCount = 3; clipChildren = false; clipToPadding = false }
        var first: Button? = null
        for (key in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Clear", "0", "Go")) {
            val b = pill(key) {
                if (key == "Go") {
                    if (code.isNotEmpty()) find(code)
                } else {
                    code = if (key == "Clear") "" else (code + key).take(10)
                    shown.text = code.ifEmpty { "\u2013" }
                }
            }
            b.gravity = Gravity.CENTER
            pad.addView(b, GridLayout.LayoutParams().apply { width = dp(104); height = dp(46); setMargins(dp(4), dp(4), dp(4), dp(4)) })
            if (first == null) first = b
        }
        box.addView(pad, wrap())
        button("Type a link instead") { enterLink() }
        first?.requestFocus()
    }

    private fun enterLink() {
        screen("Get app", "Type the address of an APK file")
        val input = EditText(this).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setTextColor(Color.WHITE)
            setText("https://")
            setSelection(text.length)
        }
        input.background = fill(0x14FFFFFF)
        input.setPadding(dp(16), dp(12), dp(16), dp(12))
        box.addView(input, row())
        button("Go") {
            val link = input.text.toString().trim()
            if (link.startsWith("http://") || link.startsWith("https://")) confirm(link)
            else toast("Start the address with https://")
        }
        button("Use a code instead") { enterCode() }
        input.requestFocus()
    }

    private fun confirm(link: String) {
        screen("Check before downloading", link)
        text("Only continue if you trust this source.", 14)
        button("Download") { download(link) }
        button("Cancel") { enterCode() }.requestFocus()
    }

    private fun ready(message: String = "If the installer didn\u2019t appear, press Install.") {
        busy = false
        val found = info()
        val name = found?.applicationInfo?.let {
            it.sourceDir = apk.path
            it.publicSourceDir = apk.path
            it.loadLabel(packageManager).toString()
        }.orEmpty()
        screen("Ready to install", "$name\n${found?.packageName.orEmpty()}  ${found?.versionName.orEmpty()}")
        text(message, 14)
        button("Install") { install() }.requestFocus()
        button("Allow installs") { allowInstalls() }
        button("Close") { finish() }
    }

    private fun failed(why: String) {
        busy = false
        screen("Couldn\u2019t get the app", why)
        button("Try again") { enterCode() }.requestFocus()
        button("Close") { finish() }
    }

    // ---- Work ----

    /** Looks up where a code goes, on the code's public information page. */
    private fun find(number: String) {
        val mine = ++job
        busy = true
        screen("Looking up $number", "aftv.news")
        thread {
            val link = runCatching {
                val c = open("https://aftv.news/$number+")
                val page = c.inputStream.bufferedReader().use { it.readText() }
                val after = page.substring(page.indexOf("Destination URL").also { check(it >= 0) })
                Regex("""https?://[^"'<>\s]+""").findAll(after).map { it.value.replace("&amp;", "&") }
                    .first { !(Uri.parse(it).host.orEmpty()).let { h -> h.endsWith("aftv.news") || h.endsWith("aftvnews.com") } }
            }.getOrNull()
            runOnUiThread {
                if (mine != job) return@runOnUiThread
                busy = false
                if (link == null) failed("Code $number wasn\u2019t found. Check it, or type the full link.") else confirm(link)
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

    private fun download(link: String) {
        val mine = ++job
        busy = true
        screen("Downloading", link)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        bar.progressTintList = ColorStateList.valueOf(Color.WHITE)
        box.addView(bar, row())
        val status = text("Starting\u2026", 14)
        button("Cancel") { job++; busy = false; enterCode() }.requestFocus()
        thread {
            // One part file per try, so a cancelled download can't write into the next one.
            val part = File(apk.path + ".$mine.part")
            val result = runCatching {
                val c = open(link)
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
                                runOnUiThread { if (mine == job) { bar.progress = percent; status.text = size } }
                            }
                        }
                    }
                }
                check(mine == job)
                check(total <= 0 || done == total) { "The download stopped early" }
                check(part.renameTo(apk)) { "Couldn\u2019t save the file" }
            }
            part.delete()
            runOnUiThread {
                if (mine != job) return@runOnUiThread
                when {
                    result.isFailure -> failed(result.exceptionOrNull()?.message ?: "Check the connection")
                    info() == null -> { apk.delete(); failed("That link isn\u2019t an APK file.") }
                    else -> { ready(); install() }
                }
            }
        }
    }

    private fun info() = packageManager.getPackageArchiveInfo(apk.path, 0)

    private fun canInstall() = Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls()

    private fun allowInstalls() {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        }.onFailure { toast("Open Android settings and allow Glass to install apps") }
    }

    private fun install() {
        if (!canInstall()) { toast("Press Allow installs first, then Install"); return }
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { toast("Android\u2019s installer didn\u2019t open") }
    }

    // ---- Small helpers ----

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun wrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    /** The same arrangement as Settings: title on top, picture and explanation left, rows on the right. */
    private fun settingsLayout(): View {
        heading = label(28, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        about = label(14, 0xA6FFFFFF.toInt(), false).apply { gravity = Gravity.CENTER; maxWidth = dp(280); maxLines = 8 }
        val icon = label(84, Color.WHITE, true).apply {
            text = "\u2193"
            gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF0A84FF.toInt(), 0xFF5E5CE6.toInt()))
                .apply { cornerRadius = dp(36).toFloat() }
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(icon, LinearLayout.LayoutParams(dp(150), dp(150)))
            addView(about, wrap().apply { topMargin = dp(16) })
        }
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        val right = ScrollView(this).apply { isFillViewport = true; addView(box) }
        val columns = LinearLayout(this).apply {
            addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(32) })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF2C2C2E.toInt(), 0xFF161618.toInt()))
            setPadding(dp(40), dp(20), dp(40), dp(20))
            addView(heading, row())
            addView(columns, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(16) })
        }
    }

    private fun screen(title: String, detail: String) {
        box.removeAllViews()
        heading.text = title
        about.text = detail
    }

    private fun label(size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun text(value: String, size: Int) = label(size, Color.WHITE, false).apply {
        text = value
        gravity = Gravity.CENTER
        setPadding(0, dp(6), 0, dp(6))
    }.also { box.addView(it, row()) }

    private fun fill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(12).toFloat() }

    /** A Settings row: faint glass, turning white with dark text and growing a little when focused. */
    private fun pill(title: String, run: () -> Unit) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 14f
        setTypeface(typeface, Typeface.BOLD)
        stateListAnimator = null
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), fill(0xF2FFFFFF.toInt()))
            addState(intArrayOf(android.R.attr.state_pressed), fill(0xF2FFFFFF.toInt()))
            addState(intArrayOf(), fill(0x14FFFFFF))
        }
        setTextColor(ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_pressed), intArrayOf()),
            intArrayOf(0xFF111114.toInt(), 0xFF111114.toInt(), Color.WHITE),
        ))
        setOnFocusChangeListener { v, on ->
            v.animate().scaleX(if (on) 1.03f else 1f).scaleY(if (on) 1.03f else 1f).setDuration(150).start()
        }
        setOnClickListener { run() }
    }

    private fun button(title: String, run: () -> Unit) = pill("$title  \u203A", run).also {
        it.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        it.setPadding(dp(16), 0, dp(16), 0)
        box.addView(it, row().apply { height = dp(46); topMargin = dp(8) })
    }

    private fun row() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
