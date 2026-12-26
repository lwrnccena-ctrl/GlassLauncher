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
    private var onTabs = false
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
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(48), dp(24), 0, dp(24)) }
        tabs = LinearLayout(this)
        cards = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        title = text("", 36f).apply { setShadowLayer(8f, 0f, 2f, Color.BLACK) }
        panel.addView(tabs)
        panel.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(title)
        panel.addView(cards, LinearLayout.LayoutParams(-1, dp(150)))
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
        if (current >= 0) play(current)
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
        val playing = channels.getOrNull(current)?.url ?: prefs.getString("last", null)
        all = found
        groups = listOf("All") + found.map { it.group }.filter { it.isNotEmpty() }.distinct()
        group = 0
        channels = found
        current = found.indexOfFirst { it.url == playing }
        pick = maxOf(current, 0)
        onTabs = found.isEmpty()
        render()
        if (current >= 0 && player?.currentMediaItem == null) play(current)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; setTextColor(Color.WHITE); maxLines = 1
    }

    private fun round(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(14).toFloat() }

    private fun render() {
        val names = groups + "⚙ Playlists"
        if (onTabs && all.isEmpty()) group = names.size - 1
        tabs.removeAllViews()
        for (i in maxOf(0, group - 2) until minOf(names.size, maxOf(0, group - 2) + 5)) {
            val v = text(names[i], 16f)
            v.setPadding(dp(18), dp(8), dp(18), dp(8))
            v.maxWidth = dp(180)
            val focus = onTabs && i == group
            v.setTextColor(if (focus) Color.BLACK else Color.WHITE)
            v.background = round(if (focus) Color.WHITE else if (i == group) 0x66FFFFFF else 0x33000000)
            v.setOnClickListener { if (i == groups.size) askUrl() else { onTabs = false; selectGroup(i) } }
            tabs.addView(v, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })
        }
        title.text = channels.getOrNull(pick)?.name ?: "Add your playlist"
        cards.removeAllViews()
        for (i in maxOf(0, pick - 1) until minOf(channels.size, maxOf(0, pick - 1) + 6)) {
            val ch = channels[i]
            val focus = !onTabs && i == pick
            val box = FrameLayout(this)
            box.background = round(if (focus) Color.WHITE else 0xCC222A38.toInt())
            val label = text(ch.name, 14f)
            label.gravity = Gravity.CENTER
            if (focus) label.setTextColor(Color.BLACK)
            box.addView(label, FrameLayout.LayoutParams(-1, -1))
            val img = ImageView(this)
            img.setPadding(dp(12), dp(12), dp(12), dp(12))
            box.addView(img, FrameLayout.LayoutParams(-1, -1))
            logo(ch.logo, img, label)
            val w = if (focus) 184 else 160
            box.setOnClickListener { pick = i; onTabs = false; panel.visibility = View.GONE; if (i != current) play(i) }
            cards.addView(box, LinearLayout.LayoutParams(dp(w), dp(w * 9 / 16 + 8)).apply { rightMargin = dp(16) })
        }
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
        val url = channels.getOrNull(current)?.url
        group = i.coerceIn(0, groups.size)
        if (group < groups.size) {
            channels = if (group == 0) all else all.filter { it.group == groups[group] }
            current = channels.indexOfFirst { it.url == url }
            pick = maxOf(current, 0)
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
        triedHls = false
        retries = 0
        val ch = channels[current]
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
        val ch = channels.getOrNull(current) ?: return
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
            if (!ok && !left && key != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
            if (!down) { pick = maxOf(current, 0); onTabs = false; panel.visibility = View.VISIBLE; render() }
            return true
        }
        if (!(ok || up || dn || left || right)) return super.dispatchKeyEvent(event)
        if (ok) {
            if (!down) {
                if (onTabs && group == groups.size) askUrl()
                else if (channels.isNotEmpty()) {
                    panel.visibility = View.GONE
                    if (pick != current) play(pick)
                }
            }
            return true
        }
        if (down) {
            val step = if (right) 1 else if (left) -1 else 0
            if (up) onTabs = true
            if (dn && channels.isNotEmpty() && group < groups.size) onTabs = false
            if (onTabs) selectGroup(group + step)
            else { pick = (pick + step).coerceIn(0, maxOf(0, channels.size - 1)); render() }
        }
        return true
    }

    private fun toast(msg: String) {
        note?.cancel()
        note = Toast.makeText(this, msg, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun toggleMenu() {
        if (panel.visibility == View.VISIBLE) {
            if (current >= 0) panel.visibility = View.GONE
        } else {
            pick = maxOf(current, 0)
            onTabs = false
            panel.visibility = View.VISIBLE
            render()
        }
    }

    private var downX = 0f

    // Swipe left or right to move through the channels
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.action == android.view.MotionEvent.ACTION_DOWN) downX = ev.x
        val dx = ev.x - downX
        if (ev.action == android.view.MotionEvent.ACTION_UP && panel.visibility == View.VISIBLE &&
            kotlin.math.abs(dx) > dp(60) && channels.isNotEmpty()) {
            ev.action = android.view.MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(ev)
            val step = maxOf(1, (kotlin.math.abs(dx) / dp(120)).toInt())
            pick = (pick + if (dx < 0) step else -step).coerceIn(0, channels.size - 1)
            onTabs = false
            render()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun say(msg: String?) {
        status.text = msg
        status.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) say(null)
        if (playbackState == Player.STATE_BUFFERING && status.visibility != View.VISIBLE) say("Loading…")
        if (playbackState == Player.STATE_ENDED && retries++ < 2) {
            player?.seekToDefaultPosition()
            player?.prepare()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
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
