package com.fares.glass.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.tv.TvContract
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.Executors

/** Continue watching and Recommended: what other apps share with Android TV, plus Glass Live TV. */
object MediaRows {
    class Card(val title: String, val source: String, val art: String?, val intent: String?, val progress: Float, val channel: String? = null)

    val apps = listOf("nuvio" to "Nuvio", "cloudstream" to "CloudStream", "youtube" to "YouTube", "tizentube" to "TizenTube", "iptv" to "Live TV")
    private const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    private val io = Executors.newSingleThreadExecutor()
    private val art = android.util.LruCache<String, ImageBitmap>(40)

    var continueOn by mutableStateOf(false); private set
    var recommendOn by mutableStateOf(false); private set
    var count by mutableStateOf(10); private set
    private var off = setOf<String>()
    private var rows by mutableStateOf(listOf<Pair<String, List<Card>>>())
    var row by mutableStateOf(-1); private set
    private var col by mutableStateOf(0)

    private fun prefs(c: Context) = c.getSharedPreferences("media_rows", Context.MODE_PRIVATE)

    fun toggle(c: Context, recommended: Boolean) {
        val p = prefs(c)
        val key = if (recommended) "recommend" else "continue"
        val on = !p.getBoolean(key, false)
        p.edit().putBoolean(key, on).apply()
        if (on && c.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            (c as? Activity)?.requestPermissions(arrayOf(PERMISSION), 71)
        }
        load(c)
    }

    fun nextCount(c: Context) {
        prefs(c).edit().putInt("count", if (count >= 15) 5 else count + 5).apply()
        load(c)
    }

    /** Per app: entries it shares, and how many of those it marks hidden. Null if the list can't be read. */
    private fun counts(c: Context, uri: Uri): Map<String, Pair<Int, Int>>? = runCatching {
        val found = HashMap<String, Pair<Int, Int>>()
        c.contentResolver.query(uri, null, null, null, null)!!.use { q ->
            val pkg = q.getColumnIndex("package_name")
            val shown = q.getColumnIndex("browsable")
            while (q.moveToNext()) {
                val key = keyOf(q.getString(pkg).orEmpty().lowercase()) ?: continue
                val old = found[key] ?: (0 to 0)
                val hidden = if (shown >= 0 && q.getString(shown) == "0") 1 else 0
                found[key] = (old.first + 1) to (old.second + hidden)
            }
        }
        found
    }.getOrNull()

    fun chooseApps(c: Context) {
        val app = c.applicationContext
        io.execute {
            val watch = counts(app, TvContract.WatchNextPrograms.CONTENT_URI)
            val picks = if (Build.VERSION.SDK_INT >= 26) counts(app, TvContract.PreviewPrograms.CONTENT_URI) else null
            val allowed = app.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
            android.os.Handler(android.os.Looper.getMainLooper()).post { showApps(c, watch, picks, allowed) }
        }
    }

    private fun showApps(c: Context, watch: Map<String, Pair<Int, Int>>?, picks: Map<String, Pair<Int, Int>>?, allowed: Boolean) {
        fun show(map: Map<String, Pair<Int, Int>>?, key: String): String {
            val (total, hidden) = if (map == null) return "?" else map[key] ?: (0 to 0)
            return if (hidden > 0) "$total ($hidden hidden)" else "$total"
        }
        val labels = apps.map { (key, name) ->
            if (key == "iptv") name else "$name\nContinue: ${show(watch, key)}  \u00b7  Recommended: ${show(picks, key)}"
        }
        val on = BooleanArray(apps.size) { apps[it].first !in off }
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (allowed) "Watch apps" else "Watch apps (TV listings access is off)")
            .setMultiChoiceItems(labels.toTypedArray(), on) { _, i, value -> on[i] = value }
            .setPositiveButton("Save") { _, _ ->
                prefs(c).edit().putStringSet("off", apps.indices.filter { !on[it] }.map { apps[it].first }.toSet()).apply()
                load(c)
            }
            .show()
    }

    /** Called by Live TV: remembers the channel only while a row is on. */
    fun watched(c: Context, name: String, url: String) {
        val p = prefs(c)
        if (!p.getBoolean("continue", false) && !p.getBoolean("recommend", false)) return
        val line = name.replace("\t", " ").replace("\n", " ") + "\t" + url
        val old = p.getString("tv", "").orEmpty().split("\n").filter { it.isNotEmpty() && !it.endsWith("\t" + url) }
        p.edit().putString("tv", (listOf(line) + old).take(15).joinToString("\n")).apply()
    }

    fun load(c: Context) {
        val app = c.applicationContext
        val p = prefs(app)
        continueOn = p.getBoolean("continue", false)
        recommendOn = p.getBoolean("recommend", false)
        count = p.getInt("count", 10)
        off = p.getStringSet("off", emptySet()).orEmpty().toSet()
        val wantContinue = continueOn
        val wantRecommend = recommendOn
        val max = count
        val skipped = off
        if (!wantContinue && !wantRecommend) { rows = emptyList(); row = -1; return }
        io.execute {
            val live = if ("iptv" in skipped) emptyList() else p.getString("tv", "").orEmpty().split("\n")
                .filter { '\t' in it }.map { Card(it.substringBefore('\t'), "Live TV", null, null, 0f, it.substringAfter('\t')) }
            val result = ArrayList<Pair<String, List<Card>>>()
            if (wantContinue) {
                val shared = query(app, TvContract.WatchNextPrograms.CONTENT_URI, skipped)
                val cards = mix(shared + lastPlayed(app, skipped, shared.map { it.source }.toSet()) + live).take(max)
                if (cards.isNotEmpty()) result.add("Continue watching" to cards)
            }
            if (wantRecommend && Build.VERSION.SDK_INT >= 26) {
                val cards = mix(query(app, TvContract.PreviewPrograms.CONTENT_URI, skipped)).take(max)
                if (cards.isNotEmpty()) result.add("Recommended" to cards)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { rows = result; if (row >= result.size) row = -1 }
        }
    }

    /** No selection or sort: the TV provider refuses them from third-party apps. */
    private fun query(c: Context, uri: Uri, skipped: Set<String>): List<Card> = runCatching {
        val found = ArrayList<Pair<Long, Card>>()
        c.contentResolver.query(uri, null, null, null, null)?.use { q ->
            fun text(name: String) = q.getColumnIndex(name).let { if (it < 0 || q.isNull(it)) null else q.getString(it) }
            while (q.moveToNext() && found.size < 2000) {
                val pkg = text("package_name").orEmpty().lowercase()
                val key = keyOf(pkg) ?: continue
                if (key in skipped || text("browsable") == "0") continue
                val length = text("duration_millis")?.toFloatOrNull() ?: 0f
                val at = text("last_playback_position_millis")?.toFloatOrNull() ?: 0f
                found.add((text("last_engagement_time_utc_millis")?.toLongOrNull() ?: 0L) to Card(
                    text("title").orEmpty(), apps.first { it.first == key }.second, text("poster_art_uri"), text("intent_uri"),
                    if (length > 0f) (at / length).coerceIn(0f, 1f) else 0f,
                ))
            }
        }
        found.sortedByDescending { it.first }.map { it.second }
    }.getOrDefault(emptyList())

    /** Takes one card from each app in turn, so one busy app can't push the others off the row. */
    private fun mix(cards: List<Card>): List<Card> = cards.groupBy { it.source.substringBefore(" \u00b7") }.values
        .flatMap { group -> group.mapIndexed { i, card -> i to card } }
        .sortedBy { it.first }.map { it.second }

    private fun keyOf(pkg: String) = when {
        "nuvio" in pkg -> "nuvio"
        "cloudstream" in pkg || "lagradost" in pkg -> "cloudstream"
        "tizentube" in pkg -> "tizentube"
        "youtube" in pkg -> "youtube"
        else -> null
    }

    /** For apps that share nothing: the last title their player reported, else just the app. Opens the app. */
    private fun lastPlayed(c: Context, skipped: Set<String>, have: Set<String>): List<Card> {
        val p = prefs(c)
        runCatching {
            val manager = c.getSystemService(android.media.session.MediaSessionManager::class.java)
            val listener = android.content.ComponentName(c, com.fares.glass.sys.MediaListener::class.java)
            for (session in manager.getActiveSessions(listener)) {
                val title = session.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: continue
                if (keyOf(session.packageName.lowercase()) != null) p.edit().putString("title_" + session.packageName, title).apply()
            }
        }
        return runCatching {
            val usage = c.getSystemService(android.app.usage.UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            usage.queryAndAggregateUsageStats(now - 7L * 86_400_000, now).values
                .filter { it.totalTimeInForeground > 60_000 }
                .sortedByDescending { it.lastTimeUsed }
                .mapNotNull { stat ->
                    val key = keyOf(stat.packageName.lowercase()) ?: return@mapNotNull null
                    val name = apps.first { it.first == key }.second
                    if (key in skipped || name in have) return@mapNotNull null
                    val launch = c.packageManager.getLeanbackLaunchIntentForPackage(stat.packageName)
                        ?: c.packageManager.getLaunchIntentForPackage(stat.packageName) ?: return@mapNotNull null
                    Card(p.getString("title_" + stat.packageName, null) ?: name, "$name \u00b7 Last played", null,
                        launch.toUri(Intent.URI_INTENT_SCHEME), 0f)
                }
        }.getOrDefault(emptyList())
    }

    private fun open(c: Context, card: Card) {
        runCatching {
            val intent = if (card.channel != null) {
                c.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("last", card.channel).apply()
                Intent(c, com.fares.glass.IptvActivity::class.java)
            } else Intent.parseUri(card.intent, Intent.URI_INTENT_SCHEME).apply { selector = null; component?.let { setPackage(it.packageName) } }
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { android.widget.Toast.makeText(c, "Can\u2019t open this", android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** Down from the dock opens the panel; Down past the last row carries on to the apps. */
    fun onKey(c: Context, e: KeyEvent, onDock: Boolean): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        if (row < 0) {
            if (!onDock || rows.isEmpty() || e.keyCode != KeyEvent.KEYCODE_DPAD_DOWN) return false
            if (down) { row = 0; col = 0 }
            return true
        }
        val cards = rows.getOrNull(row)?.second ?: run { row = -1; return false }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) col = (col - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) col = (col + 1).coerceAtMost(cards.lastIndex)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) { row--; col = 0 }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down && row < rows.lastIndex) { row++; col = 0 }
            }
            KeyEvent.KEYCODE_BACK -> if (!down) row = -1
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (!down) cards.getOrNull(col)?.let { row = -1; open(c, it) }
        }
        return true
    }

    /** White with a soft shadow, readable straight on the wallpaper. */
    private fun label(size: Int) = TextStyle(Color.White, size.sp, fontFamily = Typo.family,
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f))

    @Composable
    fun Panel(modifier: Modifier) {
        val c = androidx.compose.ui.platform.LocalContext.current
        Column(modifier.fillMaxWidth().padding(start = Metrics.RowStart)) {
            rows.forEachIndexed { r, (name, cards) ->
                BasicText(name, style = label(22).copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                val scroll = rememberLazyListState()
                LaunchedEffect(row, col) { if (row == r) scroll.animateScrollToItem((col - Metrics.COLS + 1).coerceAtLeast(0)) }
                LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(Metrics.Gap),
                    // Exactly as wide as the app grid: first column to last column.
                    modifier = Modifier.padding(vertical = 8.dp).width(Metrics.TileW * Metrics.COLS + Metrics.Gap * (Metrics.COLS - 1))) {
                    itemsIndexed(cards) { i, card -> Tile(c, card, r == row && i == col) }
                }
            }
        }
    }

    /** Decodes a poster at card size (not its full size) and sends it to the GPU before it is first drawn. */
    private fun small(bytes: ByteArray, w: Int, h: Int): ImageBitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = maxOf(w.toFloat() / full.width, h.toFloat() / full.height).coerceAtMost(1f)
        val fit = android.graphics.Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true)
        fit.prepareToDraw()
        return fit.asImageBitmap()
    }

    @Composable
    private fun Tile(c: Context, card: Card, focused: Boolean) {
        val shape = RoundedCornerShape(12.dp)
        val density = c.resources.displayMetrics.density
        val widthPx = (Metrics.TileW.value * density).toInt()
        val heightPx = (Metrics.TileH.value * density).toInt()
        val image by produceState(card.art?.let { art.get(it) }, card.art) {
            val path = card.art ?: return@produceState
            if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(path)
                    val stream = if (uri.scheme?.startsWith("http") == true) java.net.URL(path).openStream() else c.contentResolver.openInputStream(uri)
                    stream?.use { small(it.readBytes(), widthPx, heightPx) }
                }.getOrNull()?.also { art.put(path, it) }
            }
        }
        // Each card keeps its own drawing commands; scrolling only moves the layer.
        Column(Modifier.width(Metrics.TileW).graphicsLayer {}) {
            Box(Modifier.size(Metrics.TileW, Metrics.TileH).clip(shape).background(Color(0xFF2E3035)).border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)) {
                image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (card.progress > 0f) Box(Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth(card.progress).height(4.dp).background(Color.White))
            }
            BasicText(card.title, style = label(13), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(card.source, style = label(11))
        }
    }
}
