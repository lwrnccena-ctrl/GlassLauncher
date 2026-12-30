package com.fares.glass

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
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
import androidx.media3.common.C
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private class Channel(val name: String, val url: String, val group: String, val logo: String, val headers: Map<String, String>, val id: String, val props: Map<String, String>)
private class Show(val start: Long, val stop: Long, val title: String)

class IptvActivity : Activity(), Player.Listener {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase.tvScaled())
    }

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
    private var closing = false
    private val waiting = HashMap<String, MutableList<Pair<ImageView, TextView>>>()
    private val failed = HashMap<String, Long>()
    private var logoError = ""
    private var moved = false
    private var lit: String? = null
    private var unlit: String? = null
    @Volatile private var guide: Map<String, List<Show>> = emptyMap()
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
    private var typed = ""
    private var swallowOk = false
    private var jumpedAt = 0L
    private val jumper = Runnable { jump() }
    private var zapper: FrameLayout? = null
    private val zapHide = Runnable { zapper?.animate()?.alpha(0f)?.setDuration(250)?.start() }
    private var plate: View? = null
    private val plateHide = Runnable { hidePlate() }
    private val number by lazy {
        text("", 48f).apply {
            setShadowLayer(12f, 0f, 2f, Color.BLACK)
            addContentView(this, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
                .apply { topMargin = dp(70); rightMargin = dp(48) })
        }
    }
    private val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
    private lateinit var status: TextView
    private var loads = 0
    private lateinit var art: ImageView
    private lateinit var pop: TextView
    private val popHide = Runnable { pop.visibility = View.GONE }
    /** The same font as the rest of Glass: imported, then your Glass/fonts folder, then Inter. */
    private val face: android.graphics.Typeface by lazy {
        val own = com.fares.glass.ui.Typo.imported(this)
        val folder = File(android.os.Environment.getExternalStorageDirectory(), "Glass/fonts")
            .listFiles()?.firstOrNull { it.name.contains("Regular", true) }
        runCatching { android.graphics.Typeface.createFromFile(own.takeIf { it.exists() } ?: folder!!) }
            .getOrElse { android.graphics.Typeface.createFromAsset(assets, "fonts/Inter-400.ttf") }
    }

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
            clipToPadding = false // lets the zoomed channel row keep its edges
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x66000000, 0xB3101418.toInt(), 0xF20B0E12.toInt()))
        }
        val header = LinearLayout(this)
        header.addView(text("LIVE TV", 16f), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(android.widget.TextClock(this).apply { textSize = 15f; typeface = face; setTextColor(Color.WHITE) })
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
        art = ImageView(this).apply { visibility = View.GONE }
        addContentView(art, FrameLayout.LayoutParams(dp(220), dp(124), Gravity.CENTER))
        status = text("", 40f).apply {
            gravity = Gravity.CENTER; maxLines = 2; visibility = View.GONE
            setShadowLayer(12f, 0f, 2f, Color.BLACK)
        }
        addContentView(status, FrameLayout.LayoutParams(dp(520), -2, Gravity.CENTER))
        pop = text("", 18f).apply { visibility = View.GONE; setShadowLayer(10f, 0f, 2f, Color.BLACK) }
        addContentView(pop, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.setOnClickListener { toggleMenu() }
        show(emptyList())
        load()
    }

    override fun onStart() {
        super.onStart()
        // Go back up to HD soon after the internet recovers: judge speed on newer downloads
        // and need 4 s (not 10 s) of buffer, since live streams rarely hold much
        val quality = DefaultTrackSelector(this, AdaptiveTrackSelection.Factory(4000, 25000, 25000, 0.75f))
        val speed = DefaultBandwidthMeter.Builder(this).setSlidingWindowMaxWeight(800).build()
        player = ExoPlayer.Builder(this).setTrackSelector(quality).setBandwidthMeter(speed).setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http).setDrmSessionManagerProvider(drm())).build().also {
            it.setAudioAttributes(AudioAttributes.DEFAULT, true)
            applyQuality(it)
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
                val named = files.flatMap { f ->
                    val head = f.bufferedReader().use { it.readLine() }.orEmpty()
                    Regex("(?:url-tvg|x-tvg-url)=\"([^\"]*)\"").find(head)?.groupValues?.get(1)?.split(",").orEmpty()
                }
                prefs.edit().putString("epgNamed", named.joinToString("\n")).apply()
                parse(tmp).also { if (it.isNotEmpty() && id == loads) tmp.renameTo(cache) else tmp.delete() }
            }.getOrDefault(emptyList())
            runOnUiThread {
                if (id != loads || isDestroyed) return@runOnUiThread
                if (found.isEmpty()) toast("Couldn't load playlist")
                else if (found.map { it.url } != all.map { it.url }) show(found)
                loadGuide()
            }
        }
    }

    /** Reads the XMLTV guide: the link you typed, plus any the playlists name. */
    /** Countries come from ids like "CNN.us", plus the device's own country. The four most used are fetched. */
    private fun countryGuides(list: List<Channel>): List<String> {
        val found = list.mapNotNull {
            Regex("\\.([a-z]{2})$").find(it.id.substringBefore('@').lowercase())?.groupValues?.get(1)
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val home = java.util.Locale.getDefault().country.lowercase()
        return (listOf(home) + found).filter { it.length == 2 }
            .map { if (it == "uk") "GB" else it.uppercase() }.distinct().take(4)
            .map { "https://epg.pw/xmltv/epg_$it.xml.gz" }
    }

    private fun loadGuide() {
        val links = (prefs.getString("epg", "").orEmpty() + "\n" + prefs.getString("epgNamed", "").orEmpty())
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            // Free public guides for the countries in the playlist, after your own links
            .plus(countryGuides(all))
            .distinct()
        val list = all
        thread {
            val found = HashMap<String, MutableList<Show>>()
            for (link in links) {
              val mine = HashMap<String, MutableList<Show>>()
              runCatching {
                val file = File(filesDir, "epg_${link.hashCode()}.xml")
                if (System.currentTimeMillis() - file.lastModified() > 6 * 3600_000L) runCatching {
                    val tmp = File(filesDir, file.name + ".tmp")
                    val c = URL(link).openConnection() as HttpURLConnection
                    c.connectTimeout = 15000
                    c.readTimeout = 60000
                    c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    tmp.renameTo(file)
                }
                readGuide(file, list, mine)
              }
              // The first guide that knows a channel wins, so shows are not listed twice
              mine.forEach { (channel, shows) -> if (channel !in found) found[channel] = shows }
            }
            found.values.forEach { shows -> shows.sortBy { it.start } }
            runOnUiThread {
                guide = found
                if (!isDestroyed && panel.visibility == View.VISIBLE) render()
            }
        }
    }

    private fun readGuide(file: File, list: List<Channel>, out: HashMap<String, MutableList<Show>>) {
        val byId = list.filter { it.id.isNotEmpty() }.groupBy { it.id.lowercase() }
        // "Animax HD" and "animax" are the same channel
        fun plain(s: String) = s.lowercase().replace(Regex("[\\[(].*?[\\])]"), "")
            .replace(Regex("[^\\p{L}\\p{N}+]"), "").replace(Regex("(fhd|hd|sd)$"), "")
        val byName = list.filter { plain(it.name).isNotEmpty() }.groupBy { plain(it.name) }
        val wanted = HashMap<String, List<Channel>>()
        val now = System.currentTimeMillis()
        val format = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US)
        fun time(t: String?) = runCatching { format.parse(if (t!!.contains(' ')) t else "$t +0000")!!.time }.getOrDefault(0L)
        val raw = file.inputStream().buffered()
        raw.mark(2)
        val zipped = raw.read() == 0x1f && raw.read() == 0x8b
        raw.reset()
        (if (zipped) java.util.zip.GZIPInputStream(raw) else raw).use { input ->
            val x = android.util.Xml.newPullParser()
            x.setInput(input, null)
            var id = ""
            var start = 0L
            var stop = 0L
            while (x.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (x.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) continue
                when (x.name) {
                    "channel" -> {
                        id = x.getAttributeValue(null, "id").orEmpty()
                        byId[id.lowercase()]?.let { wanted[id] = it }
                    }
                    "display-name" -> {
                        val name = plain(x.nextText())
                        if (id !in wanted) byName[name]?.let { wanted[id] = it }
                    }
                    "programme" -> {
                        id = x.getAttributeValue(null, "channel").orEmpty()
                        start = time(x.getAttributeValue(null, "start"))
                        stop = time(x.getAttributeValue(null, "stop"))
                    }
                    "title" -> if (stop > now && start < now + 12 * 3600_000L) {
                        val title = x.nextText()
                        (wanted[id] ?: byId[id.lowercase()])?.forEach {
                            out.getOrPut(it.url) { ArrayList() }.add(Show(start, stop, title))
                        }
                        stop = 0L
                    }
                }
            }
        }
    }

    private fun clock(t: Long) = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(t))

    /** Downloads one playlist. If that fails, the last good copy of it is used. */
    private fun download(link: String): File? {
        // An imported file is already on the TV
        if (link.startsWith("/")) return File(link).takeIf { it.exists() }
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
        var id = ""
        val headers = HashMap<String, String>()
        val props = HashMap<String, String>()
        file.useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("#EXTINF")) {
                    group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                    id = Regex("tvg-id=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                    logo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                    name = line.substring(line.indexOf(',', line.lastIndexOf('"') + 1) + 1).trim()
                } else if (line.startsWith("#EXTVLCOPT:http-user-agent=")) {
                    headers["User-Agent"] = line.substringAfter('=')
                } else if (line.startsWith("#EXTVLCOPT:http-referrer=")) {
                    headers["Referer"] = line.substringAfter('=')
                } else if (line.startsWith("#KODIPROP:")) {
                    val prop = line.substringAfter(':')
                    props[prop.substringBefore('=').substringAfterLast('.').trim()] = prop.substringAfter('=', "").trim()
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    name?.let { out.add(Channel(it, line, group, logo, HashMap(headers), id, HashMap(props))); headers.clear(); props.clear() }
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
        text = s; textSize = size; typeface = face; setTextColor(Color.WHITE); maxLines = 1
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
        if (ch?.url != lit) { unlit = lit; lit = ch?.url } else unlit = null
        moved = unlit != null
        if (settings || ch == null) {
            val hint = if (settings || all.isEmpty()) "Press OK to manage playlists" else "Hold OK on a channel to add it here"
            val problem = if (settings && logoError.isNotEmpty()) "\nLast logo problem: $logoError" else ""
            cards.addView(text(hint + problem, 15f).apply { maxLines = 3 })
            return
        }
        badges.addView(pill("LIVE", 0xFFE5383B.toInt()), gap())
        if (ch.group.isNotEmpty()) badges.addView(pill(ch.group, 0x33FFFFFF), gap())
        if (ch.url == playing?.url && quality.isNotEmpty()) badges.addView(pill(quality, 0x33FFFFFF), gap())
        val time = System.currentTimeMillis()
        guide[ch.url]?.firstOrNull { time >= it.start && time < it.stop }?.let {
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            bar.progress = ((time - it.start) * 100 / (it.stop - it.start)).toInt()
            bar.progressTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            badges.addView(text("${it.title}  ${clock(it.start)} – ${clock(it.stop)}", 13f).apply { maxWidth = dp(360) }, gap())
            badges.addView(bar, LinearLayout.LayoutParams(dp(120), -2))
        }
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
        val box = FrameLayout(this)
        val initials = label(ch.name.take(3).uppercase()).apply { gravity = Gravity.CENTER }
        val img = ImageView(this)
        box.addView(initials, FrameLayout.LayoutParams(-1, -1))
        box.addView(img, FrameLayout.LayoutParams(-1, -1))
        logo(ch.logo, img, initials)
        line.addView(box, LinearLayout.LayoutParams(dp(56), dp(30)).apply { rightMargin = dp(16) })
        line.addView(label("${numbers[ch.url] ?: i + 1}"), LinearLayout.LayoutParams(dp(44), -2))
        line.addView(label(ch.name), LinearLayout.LayoutParams(dp(180), -2))
        val time = System.currentTimeMillis()
        val shows = guide[ch.url].orEmpty().filter { it.stop > time }.take(2)
        val first = shows.firstOrNull()
        line.addView(label(if (first == null) "No guide data" else if (first.start <= time) first.title else "${clock(first.start)}  ${first.title}"),
            LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(12) })
        line.addView(label(shows.getOrNull(1)?.let { "${clock(it.start)}  ${it.title}" }.orEmpty()).apply { alpha = 0.6f },
            LinearLayout.LayoutParams(0, -2, 1f))
        if (ch.url in favs) line.addView(label("★"))
        if (ch.url == playing?.url) line.addView(playMark(focus), LinearLayout.LayoutParams(dp(22), dp(22)).apply { leftMargin = dp(10) })
        line.setOnClickListener { pick = i; if (i != current || ch.url != playing?.url) play(i); hidePanel() }
        line.setOnLongClickListener { pick = i; favorite(); true }
        cards.addView(line, LinearLayout.LayoutParams(-1, dp(42)).apply { bottomMargin = dp(6) })
        // The highlight fades onto the new channel and off the one you left
        val left = moved && ch.url == unlit
        if (moved && (focus || left)) {
            val from = round(if (focus) 0x2EFFFFFF else Color.WHITE)
            val to = round(if (focus) Color.WHITE else 0x2EFFFFFF)
            line.background = android.graphics.drawable.TransitionDrawable(arrayOf(from, to))
                .apply { isCrossFadeEnabled = true; startTransition(220) }
        }
        if (focus) line.elevation = dp(10).toFloat()
        if (left) { line.scaleX = 1.02f; line.scaleY = 1.08f; line.animate().scaleX(1f).scaleY(1f).setDuration(220).start() }
        if (focus && moved) line.animate().scaleX(1.02f).scaleY(1.08f).setDuration(220).start()
        else if (focus) { line.scaleX = 1.02f; line.scaleY = 1.08f }
    }

    private fun type(digit: Int) {
        val longest = all.size.toString().length
        typed = (typed + digit).takeLast(longest)
        number.text = typed
        number.visibility = View.VISIBLE
        number.removeCallbacks(jumper)
        number.postDelayed(jumper, if (typed.length == longest) 600L else 2000L)
    }

    /** Switches to the channel with the number typed on the remote, as shown in the list. */
    private fun jump() {
        number.removeCallbacks(jumper)
        number.visibility = View.GONE
        val wanted = typed.toIntOrNull() ?: return
        typed = ""
        val ch = all.getOrNull(wanted - 1) ?: run { toast("No channel $wanted"); return }
        if (channels.none { it.url == ch.url }) selectGroup(1)
        val i = channels.indexOfFirst { it.url == ch.url }
        pick = i
        jumpedAt = android.os.SystemClock.elapsedRealtime()
        // A new channel shows its logo or name while it loads; the current one shows its name
        if (ch.url != playing?.url) play(i) else { current = i; toast(ch.name) }
        hidePanel()
    }

    private val qualities = arrayOf("Auto", "Highest", "Up to 1080p", "Up to 720p", "Up to 480p", "Up to 360p")

    /** Applies the saved choice. A stream with nothing that small still plays. */
    private fun applyQuality(p: ExoPlayer) {
        val choice = getSharedPreferences("iptv", MODE_PRIVATE).getInt("quality", 0)
        val height = intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE, 1080, 720, 480, 360).getOrElse(choice) { Int.MAX_VALUE }
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, height)
            .setForceHighestSupportedBitrate(choice == 1)
            .build()
    }

    private fun askQuality() {
        val prefs = getSharedPreferences("iptv", MODE_PRIVATE)
        AlertDialog.Builder(this).setTitle("Video quality")
            .setSingleChoiceItems(qualities, prefs.getInt("quality", 0)) { dialog, which ->
                prefs.edit().putInt("quality", which).apply()
                player?.let { applyQuality(it) }
                dialog.dismiss()
            }.show()
    }

    /** Up and Down: changes channel and rolls its number in between two lines at the middle right. */
    private fun step(by: Int) {
        hidePlate()
        play(current + by)
        val n = numbers[playing?.url] ?: return
        val box = zapper ?: FrameLayout(this).also { box ->
            for (edge in listOf(Gravity.TOP, Gravity.BOTTOM))
                box.addView(View(this).apply { setBackgroundColor(Color.WHITE) }, FrameLayout.LayoutParams(-1, dp(3), edge))
            addContentView(box, FrameLayout.LayoutParams(dp(130), dp(96), Gravity.CENTER_VERTICAL or Gravity.END)
                .apply { rightMargin = dp(48) })
            zapper = box
        }
        val old = (2 until box.childCount).map { box.getChildAt(it) }
        val travel = dp(60).toFloat() * by
        val next = text("$n", 46f).apply {
            gravity = Gravity.CENTER
            setShadowLayer(12f, 0f, 2f, Color.BLACK)
            translationY = travel
            alpha = 0f
        }
        box.addView(next, FrameLayout.LayoutParams(-1, -1))
        next.animate().translationY(0f).alpha(1f).setDuration(280).start()
        old.forEach { v -> v.animate().translationY(-travel).alpha(0f).setDuration(280).withEndAction { box.removeView(v) }.start() }
        box.animate().cancel()
        box.alpha = 1f
        box.removeCallbacks(zapHide)
        box.postDelayed(zapHide, 2000)
    }

    /** The nameplate along the bottom: what is being watched, and the time. */
    private fun showPlate() {
        val ch = playing ?: return
        hidePlate()
        zapper?.alpha = 0f
        val now = System.currentTimeMillis()
        val shows = guide[ch.url].orEmpty().filter { it.stop > now }.sortedBy { it.start }
        val on = shows.firstOrNull { it.start <= now }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(16))
            background = round(0xE6181A20.toInt())
        }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val mark = FrameLayout(this)
        val word = text(ch.name.take(3), 16f).apply { gravity = Gravity.CENTER }
        val image = ImageView(this)
        mark.addView(word, FrameLayout.LayoutParams(-1, -1))
        mark.addView(image, FrameLayout.LayoutParams(-1, -1))
        logo(ch.logo, image, word)
        head.addView(mark, LinearLayout.LayoutParams(dp(84), dp(48)).apply { rightMargin = dp(16) })
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        names.addView(text("${numbers[ch.url] ?: ""}  ${ch.name}", 24f))
        val tags = LinearLayout(this)
        tags.addView(pill("LIVE", 0xFFE5383B.toInt()), gap())
        if (ch.group.isNotEmpty()) tags.addView(pill(ch.group, 0x33FFFFFF), gap())
        if (quality.isNotEmpty()) tags.addView(pill(quality, 0x33FFFFFF), gap())
        names.addView(tags)
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(text(clock(now), 20f))
        card.addView(head)
        card.addView(text(on?.title ?: "No guide data", 16f).apply { setPadding(0, dp(8), 0, 0) })
        if (on != null) {
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            line.addView(text(clock(on.start), 13f), gap())
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            bar.progress = ((now - on.start) * 100 / maxOf(1L, on.stop - on.start)).toInt()
            bar.progressTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            line.addView(bar, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
            line.addView(text(clock(on.stop), 13f))
            card.addView(line)
        }
        shows.firstOrNull { it.start > now }?.let {
            card.addView(text("Next ${clock(it.start)}: ${it.title}", 13f).apply { alpha = 0.7f })
        }
        addContentView(card, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
            .apply { setMargins(dp(40), 0, dp(40), dp(24)) })
        card.alpha = 0f
        card.translationY = dp(40).toFloat()
        card.animate().alpha(1f).translationY(0f).setDuration(220).start()
        plate = card
        card.postDelayed(plateHide, 5000)
    }

    private fun hidePlate() {
        val v = plate ?: return
        plate = null
        v.removeCallbacks(plateHide)
        (v.parent as? android.view.ViewGroup)?.removeView(v)
    }

    private fun favorite() {
        val url = channels.getOrNull(pick)?.url ?: return
        favs = if (url in favs) favs - url else favs + url
        prefs.edit().putStringSet("favs", favs).apply()
        toast(if (url in favs) "Added to Favorites" else "Removed from Favorites")
        if (group == 0) selectGroup(0) else render()
    }

    private fun showPanel() {
        hidePlate()
        zapper?.alpha = 0f
        pick = maxOf(current, 0)
        val opening = !shown()
        closing = false
        panel.animate().cancel()
        if (panel.visibility != View.VISIBLE) panel.alpha = 0f
        panel.visibility = View.VISIBLE
        render()
        if (opening) panel.animate().alpha(1f).setDuration(250).start()
        wake()
    }

    private fun hidePanel() {
        if (group == groups.size || channels.isEmpty()) selectGroup(1)
        if (!shown()) return
        closing = true
        panel.animate().cancel()
        panel.animate().alpha(0f).setDuration(350)
            .withEndAction { if (closing) panel.visibility = View.GONE }.start()
    }

    private fun shown() = panel.visibility == View.VISIBLE && !closing

    /** The guide fades out of the way after a while without a key or touch. */
    private fun wake() {
        panel.removeCallbacks(hider)
        panel.postDelayed(hider, 8000)
    }

    private fun logo(url: String, img: ImageView, label: TextView) {
        img.tag = url
        if (url.isEmpty()) return
        logos.get(url)?.let { img.setImageBitmap(it); label.visibility = View.GONE; return }
        // A link that just failed is left alone for a minute
        if (System.currentTimeMillis() - (failed[url] ?: 0L) < 60_000) return
        waiting[url]?.let { it.add(img to label); return }
        waiting[url] = mutableListOf(img to label)
        pool.execute {
            val result = runCatching { fetchLogo(url) }
            runOnUiThread {
                val views = waiting.remove(url).orEmpty()
                result.onSuccess { bmp ->
                    logos.put(url, bmp)
                    views.forEach { (v, name) -> if (v.tag == url) { v.setImageBitmap(bmp); name.visibility = View.GONE } }
                }.onFailure { e ->
                    failed[url] = System.currentTimeMillis()
                    logoError = "${Uri.parse(url).host}: ${e.javaClass.simpleName} ${e.message.orEmpty().take(80)}"
                }
            }
        }
    }

    /** Downloads a logo once and keeps it on the TV. Follows redirects, also from http to https. */
    private fun fetchLogo(url: String): Bitmap {
        val saved = File(cacheDir, "logo_${url.hashCode()}")
        var bytes = if (saved.exists()) saved.readBytes() else null
        var link = url
        var hops = 0
        while (bytes == null) {
            val c = URL(link).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Glass")
            val code = c.responseCode
            if (code in 300..399 && hops++ < 5) link = URL(URL(link), c.getHeaderField("Location")).toString()
            else if (code == 200) bytes = c.inputStream.use { it.readBytes() }
            else error("server said $code")
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        o.inSampleSize = maxOf(1, o.outWidth / 320)
        o.inJustDecodeBounds = false
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: error("not a picture this TV can read")
        if (!saved.exists()) saved.writeBytes(bytes)
        return bmp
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
        list.addView(android.widget.Button(this).apply { text = "Video quality"; setOnClickListener { askQuality() } })
        val boxes = List(maxOf(5, old.size)) { i ->
            EditText(this).also {
                it.setSingleLine()
                it.hint = "Playlist ${i + 1}: http://…/playlist.m3u"
                it.setText(old.getOrNull(i).orEmpty())
                list.addView(it)
            }
        }
        val epg = EditText(this)
        epg.setSingleLine()
        epg.hint = "TV guide (XMLTV) link, optional"
        epg.setText(prefs.getString("epg", ""))
        list.addView(epg)
        val scroll = android.widget.ScrollView(this).apply { addView(list) }
        val dialog = AlertDialog.Builder(this).setTitle("M3U playlists (the first one wins)").setView(scroll)
            .setPositiveButton("Load") { _, _ ->
                val links = boxes.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
                prefs.edit().putString("epg", epg.text.toString().trim()).apply()
                usePlaylists(links)
            }
            .setNeutralButton("Import file") { _, _ ->
                // Keep what was typed before leaving the dialog
                val links = boxes.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
                prefs.edit().putString("url", links.joinToString("\n")).putString("epg", epg.text.toString().trim()).apply()
                pickFile()
            }
            .setNegativeButton("Cancel", null)
            .show()
        dialog.window?.decorView?.let { fontify(it) }
    }

    private fun usePlaylists(links: List<String>) {
        prefs.edit().putString("url", links.joinToString("\n")).remove("last").apply()
        cache.delete()
        current = -1
        playing = null
        player?.stop()
        player?.clearMediaItems()
        show(emptyList())
        load()
    }

    private fun pickFile() {
        val pick = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT)
            .setType("*/*").addCategory(android.content.Intent.CATEGORY_OPENABLE)
        runCatching { startActivityForResult(android.content.Intent.createChooser(pick, "Choose an M3U file"), 7) }
            .onFailure { pickFromFolders() }
    }

    /** For TVs without a file picker: M3U files in Download or Glass. */
    private fun pickFromFolders() {
        val home = android.os.Environment.getExternalStorageDirectory()
        val files = listOf("Download", "Glass").flatMap { File(home, it).listFiles().orEmpty().toList() }
            .filter { it.extension.lowercase() in setOf("m3u", "m3u8") }
        if (files.isEmpty()) { toast("No M3U file found. Install a file manager, then try again."); return }
        AlertDialog.Builder(this).setTitle("Choose an M3U file")
            .setItems(files.map { it.name }.toTypedArray()) { _, i -> importFile(files[i].name) { files[i].inputStream() } }
            .show()
    }

    private fun importFile(name: String, open: () -> java.io.InputStream) {
        val target = File(filesDir, "import_" + name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        val ok = runCatching {
            open().use { input -> target.outputStream().use { input.copyTo(it) } }
            parse(target).isNotEmpty()
        }.getOrDefault(false)
        if (!ok) { target.delete(); toast("That file has no channels"); return }
        val old = prefs.getString("url", "").orEmpty().split("\n").filter { it.isNotBlank() }
        usePlaylists((old + target.path).distinct())
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != 7 || resultCode != RESULT_OK || uri == null) return
        val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "playlist.m3u"
        importFile(name) { contentResolver.openInputStream(uri)!! }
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
        loading(ch)
        prefs.edit().putString("last", ch.url).apply()
        com.fares.glass.ui.MediaRows.watched(this, ch.name, ch.url)
        start(item(ch))
    }

    /** Builds what the player opens, with the DRM details the playlist gave for this channel. */
    private fun item(ch: Channel, mime: String? = null): MediaItem {
        val b = MediaItem.Builder().setUri(ch.url)
        val type = mime ?: if (ch.props["manifest_type"] == "mpd") MimeTypes.APPLICATION_MPD else null
        type?.let { b.setMimeType(it) }
        val kind = ch.props["license_type"].orEmpty().lowercase()
        val key = ch.props["license_key"].orEmpty()
        val uuid = when {
            "widevine" in kind -> C.WIDEVINE_UUID
            "clearkey" in kind -> C.CLEARKEY_UUID
            else -> return b.build()
        }
        if (key.startsWith("http")) {
            // Kodi style: link|Header=value&Header=value|...
            val extra = key.split('|').getOrNull(1).orEmpty().split('&').filter { '=' in it }
                .associate { it.substringBefore('=') to Uri.decode(it.substringAfter('=')) }
            b.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(uuid)
                .setLicenseUri(key.substringBefore('|')).setLicenseRequestHeaders(extra).build())
        } else if (uuid == C.CLEARKEY_UUID) {
            clearKeys(key)?.let { b.setTag(it) }
        }
        return b.build()
    }

    /** Turns the keys written in the playlist (kid:key pairs or JSON) into a ClearKey answer. */
    private fun clearKeys(text: String): String? = runCatching {
        if ("\"keys\"" in text) return@runCatching text
        fun b64(v: String): String {
            val hex = v.replace("-", "")
            if (!hex.matches(Regex("[0-9a-fA-F]{32}"))) return v
            val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            return android.util.Base64.encodeToString(bytes,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
        }
        val keys = text.trim().removeSurrounding("{", "}").split(',').map {
            val (kid, k) = it.replace("\"", "").split(':').map { part -> part.trim() }
            "{\"kty\":\"oct\",\"kid\":\"${b64(kid)}\",\"k\":\"${b64(k)}\"}"
        }
        "{\"keys\":[${keys.joinToString(",")}],\"type\":\"temporary\"}"
    }.getOrNull()

    private fun drm(): DrmSessionManagerProvider {
        val standard = DefaultDrmSessionManagerProvider()
        return DrmSessionManagerProvider { item ->
            val keys = item.localConfiguration?.tag as? String
            if (keys == null) standard.get(item)
            else DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .build(LocalMediaDrmCallback(keys.toByteArray()))
        }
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
            start(item(ch, MimeTypes.APPLICATION_M3U8))
        } else {
            if (retries++ < 2) start(item(ch))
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
        val hidden = !shown()
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val ok = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
        val up = key == KeyEvent.KEYCODE_DPAD_UP
        val dn = key == KeyEvent.KEYCODE_DPAD_DOWN
        val left = key == KeyEvent.KEYCODE_DPAD_LEFT
        val right = key == KeyEvent.KEYCODE_DPAD_RIGHT
        if (key == KeyEvent.KEYCODE_MENU) { if (down && event.repeatCount == 0) askQuality(); return true }
        val digit = when (key) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> key - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> key - KeyEvent.KEYCODE_NUMPAD_0
            else -> -1
        }
        if (digit >= 0 && all.isNotEmpty()) {
            if (down && event.repeatCount == 0) type(digit)
            return true
        }
        // OK goes to the typed number at once; its key release is swallowed too
        // An OK just after the number already switched must not open the channel list
        val late = down && hidden && android.os.SystemClock.elapsedRealtime() - jumpedAt < 3000
        if ((ok || key == KeyEvent.KEYCODE_NUMPAD_ENTER) && (typed.isNotEmpty() || swallowOk || late)) {
            if (down && (typed.isNotEmpty() || late)) { swallowOk = true; if (typed.isNotEmpty()) jump() }
            else if (!down) swallowOk = false
            return true
        }
        if (key == KeyEvent.KEYCODE_CHANNEL_UP || (hidden && up)) { if (down) step(1); return true }
        if (key == KeyEvent.KEYCODE_CHANNEL_DOWN || (hidden && dn)) { if (down) step(-1); return true }
        if (key == KeyEvent.KEYCODE_BACK && plate != null) { if (!down) hidePlate(); return true }
        if (hidden) {
            if (!ok && !left) return super.dispatchKeyEvent(event)
            // First OK shows what is on; a second OK (or Left) opens the channel list
            if (!down) { if (ok && plate == null && playing != null) showPlate() else showPanel() }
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
        pop.text = msg
        pop.setPadding(0, 0, 0, dp(6))
        pop.visibility = View.VISIBLE
        pop.removeCallbacks(popHide)
        pop.postDelayed(popHide, 2000)
    }

    private fun fontify(v: View) {
        if (v is TextView) v.typeface = face
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) fontify(v.getChildAt(i))
    }

    /** A small play mark: white triangle, on a dark dot so it shows on the white row. */
    private fun playMark(onWhite: Boolean) = object : View(this) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat()
            if (onWhite) { paint.color = 0xFF15181D.toInt(); canvas.drawCircle(w / 2, w / 2, w / 2, paint) }
            paint.color = Color.WHITE
            val tri = android.graphics.Path()
            tri.moveTo(w * 0.38f, w * 0.29f); tri.lineTo(w * 0.73f, w * 0.5f); tri.lineTo(w * 0.38f, w * 0.71f); tri.close()
            canvas.drawPath(tri, paint)
        }
    }

    private fun toggleMenu() {
        if (!shown()) showPanel()
        else if (playing != null) hidePanel()
    }

    private var downX = 0f
    private var downY = 0f

    // Swipe up or down through channels, left or right through categories
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.action == android.view.MotionEvent.ACTION_DOWN) { downX = ev.x; downY = ev.y; wake() }
        val dx = ev.x - downX
        val dy = ev.y - downY
        if (ev.action == android.view.MotionEvent.ACTION_UP && shown() &&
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

    /** While a channel loads: its logo, or its name in big letters if there is no logo. */
    private fun loading(ch: Channel) {
        place()
        art.tag = null
        art.setImageDrawable(null)
        art.visibility = View.VISIBLE
        status.textSize = 40f
        status.text = ch.name
        status.visibility = View.VISIBLE
        logo(ch.logo, art, status)
    }

    /** Keeps the loading logo clear of the channel list while the menu is open. */
    private fun place() {
        for (v in listOf<View>(art, status)) {
            v.translationX = if (shown()) dp(200).toFloat() else 0f
            v.translationY = if (shown()) -dp(110).toFloat() else 0f
        }
    }

    private fun say(msg: String?) {
        place()
        art.tag = null
        art.visibility = View.GONE
        status.textSize = 24f
        status.text = msg
        status.visibility = if (msg == null) View.GONE else View.VISIBLE
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) { say(null); wake() }
        if (playbackState == Player.STATE_BUFFERING && status.visibility != View.VISIBLE && art.visibility != View.VISIBLE) playing?.let { loading(it) }
        if (playbackState == Player.STATE_ENDED && retries++ < 2) {
            player?.seekToDefaultPosition()
            player?.prepare()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (shown() && playing != null) { hidePanel(); return }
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
