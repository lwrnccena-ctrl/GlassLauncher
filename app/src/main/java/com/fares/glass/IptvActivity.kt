package com.fares.glass

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.LruCache
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private class Channel(val name: String, val url: String, val group: String, val logo: String, val headers: Map<String, String>)

class IptvActivity : Activity(), Player.Listener {
    private val prefs by lazy { getSharedPreferences("iptv", Context.MODE_PRIVATE) }
    private val cache by lazy { File(filesDir, "iptv.m3u") }
    private lateinit var root: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var panel: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var cards: LinearLayout
    private lateinit var title: TextView
    private var all: List<Channel> = emptyList()
    private var groups = listOf("All")
    private var group = 0
    private var pick = 0
    private var playing: Channel? = null
    private var favs: Set<String> = emptySet()
    private var numbers: Map<String, Int> = emptyMap()
    private var quality = ""
    private var longUsed = false
    private lateinit var badges: LinearLayout
    private val hider = Runnable { if (playing != null && player?.isPlaying == true) hidePanel() }
    private val logos = LruCache<String, Bitmap>(60)
    private val pool = Executors.newFixedThreadPool(3)
    private var channels: List<Channel> = emptyList()
    private var current = -1
    private var player: ExoPlayer? = null
    private var triedHls = false
    private var retries = 0
    private var lastBack = 0L
    private val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
    private lateinit var status: TextView
    private var loads = 0
    private var note: Toast? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reportCrashes()
        surface = SurfaceView(this)
        surface.keepScreenOn = true
        favs = prefs.getStringSet("favs", emptySet()).orEmpty().toSet()
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(22), dp(48), dp(18))
            clipChildren = false
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x66000000, 0xB3101418.toInt(), 0xF20B0E12.toInt()))
        }
        val header = LinearLayout(this)
        header.addView(text("LIVE TV", 16f), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(android.widget.TextClock(this).apply { textSize = 15f; setTextColor(Color.WHITE) })
        title = text("", 32f).apply { setShadowLayer(8f, 0f, 2f, Color.BLACK) }
        badges = LinearLayout(this)
        tabs = LinearLayout(this)
        cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        panel.addView(header)
        panel.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(title)
        panel.addView(badges, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        panel.addView(tabs, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16); bottomMargin = dp(12) })
        panel.addView(cards, LinearLayout.LayoutParams(-1, dp(240)))
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        status = text("", 18f)
        status.setPadding(dp(20), dp(10), dp(20), dp(10))
        status.background = round(0xCC000000.toInt())
        status.visibility = View.GONE
        addContentView(status, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        root.setOnClickListener { toggleMenu() }
        show(emptyList())
        load()
    }

    override fun onStart() {
        super.onStart()
        player = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http)).build().also {
            it.setAudioAttributes(AudioAttributes.DEFAULT, true)
            it.addListener(this)
            it.setVideoSurfaceView(surface)
        }
        playing?.let { tune(it) }
    }

    override fun onStop() {
        player?.release()
        player = null
        super.onStop()
    }

    private fun load() {
        val url = prefs.getString("url", "").orEmpty()
        if (url.isEmpty()) { askUrl(); return }
        val id = ++loads
        thread {
            if (cache.exists()) {
                val old = runCatching { parse(cache) }.getOrDefault(emptyList())
                runOnUiThread { if (id == loads) show(old) }
            }
            val found = runCatching {
                val files = url.split("\n").filter { it.isNotBlank() }.mapNotNull { download(it.trim()) }
                val tmp = File(filesDir, "iptv$id.tmp")
                merge(files, tmp)
                parse(tmp).also { if (it.isNotEmpty() && id == loads) tmp.renameTo(cache) else tmp.delete() }
            }.getOrDefault(emptyList())
            runOnUiThread {
                if (id != loads || isDestroyed) return@runOnUiThread
                if (found.isEmpty()) toast("Couldn't load playlist")
                else if (found.map { it.url } != all.map { it.url }) show(found)
            }
        }
    }

    /** Downloads one playlist. If that fails, the last good copy of it is used. */
    private fun download(link: String): File? {
        val saved = File(filesDir, "list_${link.hashCode()}.m3u")
        runCatching {
            val tmp = File(filesDir, saved.name + ".tmp")
            val c = URL(link).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (parse(tmp).isNotEmpty()) tmp.renameTo(saved) else tmp.delete()
        }
        return saved.takeIf { it.exists() }
    }

    /** Joins the playlists in order, leaving out channels whose name an earlier playlist already has. */
    private fun merge(files: List<File>, out: File) {
        val earlier = HashSet<String>()
        out.bufferedWriter().use { w ->
            w.appendLine("#EXTM3U")
            for (file in files) {
                val mine = HashSet<String>()
                val block = ArrayList<String>()
                var name: String? = null
                file.useLines { lines ->
                    for (raw in lines) {
                        val line = raw.trim()
                        if (line.isEmpty() || line.startsWith("#EXTM3U")) continue
                        block.add(line)
                        if (line.startsWith("#EXTINF")) {
                            name = line.substring(line.indexOf(',', line.lastIndexOf('"') + 1) + 1)
                                .trim().lowercase().replace(Regex("\\s+"), " ")
                        } else if (!line.startsWith("#")) {
                            val n = name
                            if (n != null && n !in earlier) {
                                block.forEach { w.appendLine(it) }
                                mine.add(n)
                            }
                            block.clear()
                            name = null
                        }
                    }
                }
                earlier.addAll(mine)
            }
        }
    }

    private fun parse(file: File): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var group = ""
        var logo = ""
        val headers = HashMap<String, String>()
        file.useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("#EXTINF")) {
                    group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                    logo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                    name = line.substring(line.indexOf(',', line.lastIndexOf('"') + 1) + 1).trim()
                } else if (line.startsWith("#EXTVLCOPT:http-user-agent=")) {
                    headers["User-Agent"] = line.substringAfter('=')
                } else if (line.startsWith("#EXTVLCOPT:http-referrer=")) {
                    headers["Referer"] = line.substringAfter('=')
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    name?.let { out.add(Channel(it, line, group, logo, HashMap(headers))); headers.clear() }
                    name = null
                }
            }
        }
        return out
    }

    private fun show(found: List<Channel>) {
        val last = playing?.url ?: prefs.getString("last", null)
        all = found
        numbers = found.withIndex().associate { it.value.url to it.index + 1 }
        groups = listOf("★ Favorites", "All channels") + found.map { it.group }.filter { it.isNotEmpty() }.distinct()
        group = 1
        channels = found
        current = found.indexOfFirst { it.url == last }
        pick = maxOf(current, 0)
        render()
        if (current >= 0 && player?.currentMediaItem == null) play(current)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.WHITE); maxLines = 1
    }

    private fun round(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(14).toFloat() }

    private fun pill(s: String, fill: Int, color: Int = Color.WHITE) = text(s, 13f).apply {
        setTextColor(color)
        setPadding(dp(14), dp(5), dp(14), dp(5))
        background = round(fill)
    }

    private fun gap() = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) }

    private fun render() {
        val names = groups + "⚙ Playlists"
        tabs.removeAllViews()
        val from = maxOf(0, minOf(group - 2, names.size - 5))
        for (i in from until minOf(names.size, from + 5)) {
            val on = i == group
            val v = pill(names[i], if (on) Color.WHITE else 0x33FFFFFF, if (on) Color.BLACK else Color.WHITE)
            v.maxWidth = dp(180)
            v.setOnClickListener { if (i == groups.size) askUrl() else selectGroup(i); wake() }
            tabs.addView(v, gap())
        }
        val ch = channels.getOrNull(pick)
        val settings = group == groups.size
        title.text = when {
            settings -> "Playlists"
            ch != null -> ch.name
            all.isEmpty() -> "Add your playlist"
            else -> "No favorites yet"
        }
        badges.removeAllViews()
        cards.removeAllViews()
        if (settings || ch == null) {
            val hint = if (settings || all.isEmpty()) "Press OK to manage playlists" else "Hold OK on a channel to add it here"
            cards.addView(text(hint, 15f))
            return
        }
        badges.addView(pill("LIVE", 0xFFE5383B.toInt()), gap())
        if (ch.group.isNotEmpty()) badges.addView(pill(ch.group, 0x33FFFFFF), gap())
        if (ch.url == playing?.url && quality.isNotEmpty()) badges.addView(pill(quality, 0x33FFFFFF), gap())
        val top = maxOf(0, minOf(pick - 2, channels.size - 5))
        for (i in top until minOf(channels.size, top + 5)) row(i)
    }

    private fun row(i: Int) {
        val ch = channels[i]
        val focus = i == pick
        val ink = if (focus) Color.BLACK else Color.WHITE
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            background = round(if (focus) Color.WHITE else 0x2EFFFFFF)
        }
        fun label(s: String) = text(s, 15f).apply { setTextColor(ink) }
        line.addView(label("${numbers[ch.url] ?: i + 1}"), LinearLayout.LayoutParams(dp(48), -2))
        val box = FrameLayout(this)
        val initials = label(ch.name.take(3).uppercase()).apply { gravity = Gravity.CENTER }
        val img = ImageView(this)
        box.addView(initials, FrameLayout.LayoutParams(-1, -1))
        box.addView(img, FrameLayout.LayoutParams(-1, -1))
        logo(ch.logo, img, initials)
        line.addView(box, LinearLayout.LayoutParams(dp(56), dp(30)).apply { rightMargin = dp(16) })
        line.addView(label(ch.name), LinearLayout.LayoutParams(0, -2, 1f))
        if (ch.url in favs) line.addView(label("★"))
        if (ch.url == playing?.url) line.addView(label("  ▶ Now"))
        line.setOnClickListener { pick = i; if (i != current || ch.url != playing?.url) play(i); hidePanel() }
        line.setOnLongClickListener { pick = i; favorite(); true }
        cards.addView(line, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(6) })
        if (focus) {
            line.elevation = dp(10).toFloat()
            line.animate().scaleX(1.02f).scaleY(1.08f).setDuration(180)
                .setInterpolator(android.view.animation.OvershootInterpolator()).start()
        }
    }

    private fun favorite() {
        val url = channels.getOrNull(pick)?.url ?: return
        favs = if (url in favs) favs - url else favs + url
        prefs.edit().putStringSet("favs", favs).apply()
        toast(if (url in favs) "Added to Favorites" else "Removed from Favorites")
        if (group == 0) selectGroup(0) else render()
    }

    private fun showPanel() {
        pick = maxOf(current, 0)
        panel.visibility = View.VISIBLE
        render()
        wake()
    }

    private fun hidePanel() {
        if (group == groups.size || channels.isEmpty()) selectGroup(1)
        panel.visibility = View.GONE
    }

    /** The guide fades out of the way after a while without a key or touch. */
    private fun wake() {
        panel.removeCallbacks(hider)
        panel.postDelayed(hider, 8000)
    }

    private fun logo(url: String, img: ImageView, label: TextView) {
        if (url.isEmpty()) return
        logos.get(url)?.let { img.setImageBitmap(it); label.visibility = View.GONE; return }
        img.tag = url
        pool.execute {
            val bmp = runCatching {
                val bytes = URL(url).openStream().use { it.readBytes() }
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                o.inSampleSize = maxOf(1, o.outWidth / 320)
                o.inJustDecodeBounds = false
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            }.getOrNull() ?: return@execute
            logos.put(url, bmp)
            runOnUiThread { if (img.tag == url) { img.setImageBitmap(bmp); label.visibility = View.GONE } }
        }
    }

    private fun selectGroup(i: Int) {
        group = i.coerceIn(0, groups.size)
        if (group < groups.size) {
            channels = when (group) {
                0 -> all.filter { it.url in favs }
                1 -> all
                else -> all.filter { it.group == groups[group] }
            }
            current = channels.indexOfFirst { it.url == playing?.url }
            pick = if (current >= 0) current else pick.coerceIn(0, maxOf(0, channels.size - 1))
        }
        render()
    }

    private fun askUrl() {
        val old = prefs.getString("url", "").orEmpty().split("\n").filter { it.isNotBlank() }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
        val boxes = List(maxOf(5, old.size)) { i ->
            EditText(this).also {
                it.setSingleLine()
                it.hint = "Playlist ${i + 1}: http://…/playlist.m3u"
                it.setText(old.getOrNull(i).orEmpty())
                list.addView(it)
            }
        }
        val scroll = android.widget.ScrollView(this).apply { addView(list) }
        AlertDialog.Builder(this).setTitle("M3U playlists (the first one wins)").setView(scroll)
            .setPositiveButton("Load") { _, _ ->
                val links = boxes.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
                prefs.edit().putString("url", links.joinToString("\n")).remove("last").apply()
                cache.delete()
                current = -1
                playing = null
                player?.stop()
                player?.clearMediaItems()
                show(emptyList())
                load()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun play(i: Int) {
        if (channels.isEmpty()) return
        current = i.mod(channels.size)
        tune(channels[current])
    }

    private fun tune(ch: Channel) {
        playing = ch
        quality = ""
        triedHls = false
        retries = 0
        http.setDefaultRequestProperties(ch.headers)
        say("Loading ${ch.name}…")
        prefs.edit().putString("last", ch.url).apply()
        com.fares.glass.ui.MediaRows.watched(this, ch.name, ch.url)
        start(MediaItem.fromUri(ch.url))
        toast(ch.name)
    }

    private fun start(item: MediaItem) {
        val p = player ?: return
        try { p.setMediaItem(item) } catch (e: RuntimeException) {
            p.stop()
            p.clearMediaItems()
            say("This channel's format is not supported")
            return
        }
        p.prepare()
        p.playWhenReady = true
    }

    override fun onPlayerError(error: PlaybackException) {
        val ch = playing ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player?.seekToDefaultPosition()
            player?.prepare()
        } else if (!triedHls) {
            // Some links are HLS without ending in .m3u8
            triedHls = true
            start(MediaItem.Builder().setUri(ch.url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
        } else {
            if (retries++ < 2) start(MediaItem.fromUri(ch.url))
            else say("${ch.name} isn't available right now")
        }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width == 0 || videoSize.height == 0) return
        val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        var w = root.width
        var h = (w / ratio).toInt()
        if (h > root.height) { h = root.height; w = (h * ratio).toInt() }
        surface.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
        quality = if (videoSize.height >= 2160) "4K" else if (videoSize.height >= 720) "HD" else "SD"
        if (panel.visibility == View.VISIBLE) render()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val hidden = panel.visibility != View.VISIBLE
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val ok = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
        val up = key == KeyEvent.KEYCODE_DPAD_UP
        val dn = key == KeyEvent.KEYCODE_DPAD_DOWN
        val left = key == KeyEvent.KEYCODE_DPAD_LEFT
        val right = key == KeyEvent.KEYCODE_DPAD_RIGHT
        if (key == KeyEvent.KEYCODE_CHANNEL_UP || (hidden && up)) { if (down) play(current + 1); return true }
        if (key == KeyEvent.KEYCODE_CHANNEL_DOWN || (hidden && dn)) { if (down) play(current - 1); return true }
        if (hidden) {
            if (!ok && !left) return super.dispatchKeyEvent(event)
            if (!down) showPanel()
            return true
        }
        if (!(ok || up || dn || left || right)) return super.dispatchKeyEvent(event)
        wake()
        if (ok) {
            if (down) {
                if (event.repeatCount == 0) longUsed = false
                else if (!longUsed && group < groups.size) { longUsed = true; favorite() }
            } else if (!longUsed) {
                if (group == groups.size || all.isEmpty()) askUrl()
                else if (channels.isNotEmpty()) {
                    if (channels[pick].url != playing?.url) play(pick)
                    hidePanel()
                }
            }
            return true
        }
        if (down) {
            if (left || right) selectGroup(group + if (right) 1 else -1)
            else { pick = (pick + if (dn) 1 else -1).coerceIn(0, maxOf(0, channels.size - 1)); render() }
        }
        return true
    }

    private fun toast(msg: String) {
        note?.cancel()
        note = Toast.makeText(this, msg, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun toggleMenu() {
        if (panel.visibility != View.VISIBLE) showPanel()
        else if (playing != null) hidePanel()
    }

    private var downX = 0f
    private var downY = 0f

    // Swipe up or down through channels, left or right through categories
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.action == android.view.MotionEvent.ACTION_DOWN) { downX = ev.x; downY = ev.y; wake() }
        val dx = ev.x - downX
        val dy = ev.y - downY
        if (ev.action == android.view.MotionEvent.ACTION_UP && panel.visibility == View.VISIBLE &&
            maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) > dp(60)) {
            ev.action = android.view.MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(ev)
            if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) selectGroup(group + if (dx < 0) 1 else -1)
            else {
                val step = maxOf(1, (kotlin.math.abs(dy) / dp(48)).toInt())
                pick = (pick + if (dy < 0) step else -step).coerceIn(0, maxOf(0, channels.size - 1))
                render()
            }
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun say(msg: String?) {
        status.text = msg
        status.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) { say(null); wake() }
        if (playbackState == Player.STATE_BUFFERING && status.visibility != View.VISIBLE) say("Loading…")
        if (playbackState == Player.STATE_ENDED && retries++ < 2) {
            player?.seekToDefaultPosition()
            player?.prepare()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (panel.visibility == View.VISIBLE && playing != null) { hidePanel(); return }
        val now = System.currentTimeMillis()
        if (now - lastBack < 2000) finish() else toast("Back again to exit")
        lastBack = now
    }

    private fun reportCrashes() {
        val log = File(applicationContext.filesDir, "iptv_crash.txt")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { log.writeText(e.stackTraceToString().take(2500)) }
            before?.uncaughtException(thread, e)
        }
        var report = if (log.exists()) log.readText() else ""
        log.delete()
        // Crashes outside Kotlin/Java leave no stack trace: ask Android why the app last stopped
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val am = getSystemService(android.app.ActivityManager::class.java)
            val last = am.getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
            if (last != null && last.reason in 2..6 && last.timestamp != prefs.getLong("seenExit", 0L)) {
                prefs.edit().putLong("seenExit", last.timestamp).apply()
                report = "Exit reason ${last.reason}: ${last.description}\n\n$report"
            }
        }
        if (report.isEmpty()) return
        window.decorView.post {
            AlertDialog.Builder(this).setTitle("Last crash (screenshot this)")
                .setMessage(report).setPositiveButton("OK", null).show()
        }
    }
}
