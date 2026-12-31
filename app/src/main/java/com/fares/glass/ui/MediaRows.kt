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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wallpaper
import java.util.concurrent.Executors

/** Continue watching and Recommended: what other apps share with Android TV, plus Glass Live TV. */
object MediaRows {
    private const val TOP_MOVIES = "Top Movies"
    private const val TRENDING_ANIME = "Trending Anime"
    /** Rows with the full-screen hero, where the selection stays in the first column. */
    private fun heroRow(name: String) = name == TOP_MOVIES || name == TRENDING_ANIME

    class Card(val title: String, val source: String, val art: String?, val intent: String?, val progress: Float, val channel: String? = null, val movie: ForYou.Movie? = null, val refresh: Boolean = false, val wallpaper: String? = null) {
        val label get() = if (wallpaper != null && HeroWallpaper.row == wallpaper) "Stop wallpaper" else title
    }

    val apps = listOf("nuvio" to "Nuvio", "cloudstream" to "CloudStream", "youtube" to "YouTube", "tizentube" to "TizenTube", "iptv" to "Live TV")
    private const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    private val io = Executors.newSingleThreadExecutor()
    private val art = android.util.LruCache<String, ImageBitmap>(40)
    fun cardImage(path: String?): ImageBitmap? = path?.let { art.get(it) }

    var continueOn by mutableStateOf(false); private set
    var recommendOn by mutableStateOf(false); private set
    var count by mutableStateOf(10); private set
    var channelsOn by mutableStateOf(true); private set
    private var off = setOf<String>()
    private var playlist = emptyList<Card>()
    private var playlistStamp = 0L
    private var rows by mutableStateOf(listOf<Pair<String, List<Card>>>())
    var row by mutableStateOf(-1); private set
    val rowCount get() = rows.size
    val focusedCard: Card? get() = rows.getOrNull(row)?.second?.getOrNull(col)
    /** Where each row ends inside the panel, in pixels: used to hold the selected row at the bottom. */
    private val bottoms = mutableStateMapOf<Int, Float>()
    val selectedBottom: Float? get() = bottoms[row]
    val firstBottom: Float? get() = bottoms[0]
    private var col by mutableStateOf(0)
    /** One Left has been pressed on the first title; the next one shows "Set as wallpaper". */
    private var knocked = false
    /** The card last selected in each row, by row name. */
    private val places = HashMap<String, Int>()

    private fun keep(r: Int) { rows.getOrNull(r)?.let { places[it.first] = col } }

    private fun focus(r: Int) {
        val (name, cards) = rows.getOrNull(r) ?: return
        knocked = false
        col = (if (heroRow(name)) 1 else places[name] ?: 0).coerceIn(0, maxOf(0, cards.lastIndex))
        row = r
    }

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

    fun toggleChannels(c: Context) {
        val p = prefs(c)
        p.edit().putBoolean("channels", !p.getBoolean("channels", true)).apply()
        load(c)
    }

    /** Every channel in Live TV's saved playlist, in playlist order. Read again only when the file changes. */
    private fun channels(c: Context): List<Card> = runCatching {
        val file = java.io.File(c.filesDir, "iptv.m3u")
        if (!file.exists()) return emptyList()
        if (file.lastModified() != playlistStamp) {
            val found = ArrayList<Card>()
            var name: String? = null
            var group = ""
            var logo = ""
            file.useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.startsWith("#EXTINF")) {
                        group = Regex("group-title=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                        logo = Regex("tvg-logo=\"([^\"]*)\"").find(line)?.groupValues?.get(1).orEmpty()
                        name = line.substring(line.indexOf(',', line.lastIndexOf('"') + 1) + 1).trim()
                    } else if (line.isNotEmpty() && !line.startsWith("#")) {
                        name?.let { found.add(Card(it, group.ifEmpty { "Live TV" }, logo.ifEmpty { null }, null, 0f, line)) }
                        name = null
                    }
                }
            }
            playlist = found
            playlistStamp = file.lastModified()
        }
        playlist
    }.getOrDefault(emptyList())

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
        channelsOn = p.getBoolean("channels", true)
        val wantChannels = channelsOn && app.getSharedPreferences("iptv", Context.MODE_PRIVATE).getString("url", "").orEmpty().isNotEmpty()
        val wantContinue = continueOn && !FocusMode.on
        val wantRecommend = recommendOn && !FocusMode.on
        val max = count
        val skipped = off
        val wantForYou = !FocusMode.on && app.getSharedPreferences("for_you", Context.MODE_PRIVATE).getString("key", "").orEmpty().isNotEmpty()
        if (!wantContinue && !wantRecommend && !wantChannels && !wantForYou) { rows = emptyList(); row = -1; return }
        io.execute {
            if (wantForYou) runCatching { AppPicker.refresh(app) }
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
            if (wantChannels && "iptv" !in skipped) {
                val cards = channels(app)
                if (cards.isNotEmpty()) result.add("Live TV channels" to cards)
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val seeds = result.firstOrNull { it.first == "Continue watching" }?.second.orEmpty()
                    .filter { it.channel == null && !it.source.endsWith("Last played") }.map { it.title }
                fun show() {
                    val picks = listOf(TOP_MOVIES to ForYou.movies, TRENDING_ANIME to ForYou.anime)
                        .map { (name, list) -> name to list.take(max).map { Card(it.title, "TMDB", it.art, null, 0f, movie = it) } }
                        .filter { wantForYou && it.second.isNotEmpty() }
                        .map { (name, cards) -> name to listOf(Card("Set as wallpaper", name, cards.first().art, null, 0f, wallpaper = name)) + cards + Card("Refresh", "New titles", null, null, 0f, refresh = true) }
                    val all = picks + result
                    // A row may arrive while cards are selected: stay on the same one.
                    val selected = rows.getOrNull(row)?.first
                    rows = all
                    if (selected != null) row = all.indexOfFirst { it.first == selected }
                    all.getOrNull(row)?.let { col = col.coerceIn(0, it.second.lastIndex) }
                }
                show()
                ForYou.load(app, seeds, max) { load(app) }
            }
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
            if (card.channel != null) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { android.widget.Toast.makeText(c, "Can\u2019t open this", android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** The media rows sit between the two favorite app rows and "More apps". */
    /** Back to the home screen, keeping the place in the row. */
    fun leave() { if (row >= 0) { keep(row); row = -1 } }

    fun onKey(c: Context, e: KeyEvent, state: HomeState, count: Int): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        if (row < 0) {
            if (rows.isEmpty() || count == 0) return false
            val lastFavorite = minOf(1, (count - 1) / Metrics.COLS)
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && state.row == lastFavorite) {
                if (down) { load(c); focus(0) }
                return true
            }
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP && state.row == 2) {
                if (down) { state.focus -= Metrics.COLS; focus(rows.lastIndex) }
                return true
            }
            return false
        }
        val cards = rows.getOrNull(row)?.second ?: run { row = -1; return false }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) {
                if (col == 1 && heroRow(rows[row].first)) {
                    // Holding Left stops here: it takes two separate presses.
                    if (e.repeatCount == 0) {
                        if (knocked) col = 0
                        knocked = !knocked
                    }
                } else {
                    col = (col - 1).coerceAtLeast(0)
                    knocked = false
                }
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) {
                col = (col + 1).coerceAtMost(cards.lastIndex)
                knocked = false
            }
            KeyEvent.KEYCODE_DPAD_UP -> if (down) {
                keep(row)
                if (row == 0) row = -1 else focus(row - 1)
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down && row < rows.lastIndex) { keep(row); focus(row + 1) }
                else if (down && count > Metrics.COLS * 2) {
                    keep(row)
                    row = -1
                    state.focus = minOf(count - 1, Metrics.COLS * 2 + state.focus % Metrics.COLS)
                }
            }
            KeyEvent.KEYCODE_BACK -> if (!down) { keep(row); row = -1 }
            // Holding OK on a movie or anime card offers it as the wallpaper.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down) {
                val held = cards.getOrNull(col)
                if (e.repeatCount == 1 && held?.movie != null && heroRow(rows[row].first)) AppPicker.showWallpaper(c, held)
            } else cards.getOrNull(col)?.let {
                // A "For you" title asks which app to use; the other cards open where they came from.
                val wall = it.wallpaper
                if (wall != null) {
                    if (HeroWallpaper.row == wall) HeroWallpaper.off(c) else HeroWallpaper.set(c, wall)
                    row = -1 // back to the home screen, to see it
                } else if (it.refresh) refresh(c) else if (it.movie != null) AppPicker.show(c, it) else { keep(row); row = -1; open(c, it) }
            }
        }
        return true
    }

    private fun refresh(c: Context) {
        val app = c.applicationContext
        ForYou.refresh(app) { ok ->
            // Back to the first of the new titles, if the person is still on the Refresh card.
            if (ok) {
                if (focusedCard?.refresh == true) col = 1
                load(app)
            } else android.widget.Toast.makeText(app, "Couldn\u2019t refresh. Check the connection.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    /** White with a soft shadow, readable straight on the wallpaper. */
    private fun label(size: Int) = TextStyle(Color.White, size.sp, fontFamily = Typo.family,
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 6f))

    @Composable
    fun Panel(modifier: Modifier) {
        val c = androidx.compose.ui.platform.LocalContext.current
        // Room at both ends of a row, so the enlarged card isn't cut off.
        val edge = 8.dp
        val step = with(androidx.compose.ui.platform.LocalDensity.current) { (Metrics.TileW + Metrics.Gap).toPx() }
        Column(modifier.fillMaxWidth().padding(start = Metrics.RowStart - edge)) {
            rows.forEachIndexed { r, (name, cards) -> key(name) {
                // While a row is selected, the other rows stay out of the way of the big picture.
                val shown = animateFloatAsState(if (row < 0 || row == r) 1f else 0f, androidx.compose.animation.core.tween(280), label = "row")
                Column(Modifier
                    .onPlaced { bottoms[r] = it.positionInParent().y + it.size.height }
                    .graphicsLayer { alpha = shown.value }) {
                BasicText(name, Modifier.padding(start = edge), style = label(22).copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                val pinned = heroRow(name)
                // For you rows start on the first title, with "Set as wallpaper" hidden to its left.
                val start = if (pinned) 1 else 0
                val scroll = rememberLazyListState(initialFirstVisibleItemIndex = start)
                var first by remember { mutableIntStateOf(start) }
                // Scrolls one card early, so the next one is already in view.
                LaunchedEffect(row, col, cards.size) {
                    if (row != r) {
                        if (pinned && first == 0) { first = 1; scroll.animateScrollToItem(1) }
                        return@LaunchedEffect
                    }
                    if (pinned) {
                        // "For you": the selection stays in the first column and the cards slide under it.
                        first = col
                    } else {
                        if (col > first + Metrics.COLS - 2) first = col - Metrics.COLS + 2
                        if (col < first + 1) first = col - 1
                        first = first.coerceIn(0, maxOf(0, cards.size - Metrics.COLS))
                    }
                    val now = scroll.firstVisibleItemIndex * step + scroll.firstVisibleItemScrollOffset
                    scroll.animateScrollBy(first * step - now, spring(dampingRatio = 1f, stiffness = 220f))
                }
                LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(Metrics.Gap),
                    // Extra room after the last "For you" card, so that it can reach the first column too.
                    contentPadding = PaddingValues(start = edge,
                        end = if (pinned) edge + (Metrics.TileW + Metrics.Gap) * (Metrics.COLS - 1) else edge),
                    // Exactly as wide as the app grid: first column to last column.
                    modifier = Modifier.padding(vertical = 8.dp).width(Metrics.TileW * Metrics.COLS + Metrics.Gap * (Metrics.COLS - 1) + edge * 2)) {
                    itemsIndexed(cards) { i, card -> Tile(c, card, r == row && i == col) }
                }
                }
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
        val lift by animateFloatAsState(if (focused) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 400f), label = "lift")
        // Where this card is, so the app picker can come out from behind it.
        val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
        val tile = with(androidx.compose.ui.platform.LocalDensity.current) {
            androidx.compose.ui.geometry.Size(Metrics.TileW.toPx(), Metrics.TileH.toPx())
        }
        SideEffect {
            if (focused) AppPicker.anchor = {
                place[0]?.takeIf { it.isAttached }?.let { androidx.compose.ui.geometry.Rect(it.positionInRoot(), tile) }
            }
        }
        // Each card keeps its own drawing commands; scrolling only moves the layer.
        Column(Modifier.width(Metrics.TileW).onGloballyPositioned { place[0] = it }.graphicsLayer {}) {
            Box(Modifier.size(Metrics.TileW, Metrics.TileH).graphicsLayer {
                scaleX = 1f + 0.08f * lift
                scaleY = 1f + 0.08f * lift
                shadowElevation = (16.dp.toPx() * lift).coerceAtLeast(0f)
                this.shape = shape
            }.clip(shape).background(Color(0xFF2E3035)).border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)) {
                image?.let {
                    // Channel logos are shown whole; posters fill the card.
                    val logo = card.channel != null
                    Image(it, null, Modifier.fillMaxSize().padding(if (logo) 8.dp else 0.dp), contentScale = if (logo) ContentScale.Fit else ContentScale.Crop)
                }
                if (card.refresh) BasicText(if (ForYou.refreshing) "\u2026" else "\u21BB",
                    Modifier.align(androidx.compose.ui.Alignment.Center), style = label(34))
                if (card.wallpaper != null) androidx.compose.foundation.Image(
                    androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Rounded.Wallpaper), null,
                    Modifier.align(androidx.compose.ui.Alignment.Center).size(34.dp),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
                )
                if (card.progress > 0f) Box(Modifier.align(androidx.compose.ui.Alignment.BottomStart).fillMaxWidth(card.progress).height(4.dp).background(Color.White))
            }
            BasicText(card.label, Modifier.graphicsLayer { translationY = 4.dp.toPx() * lift }, style = label(13), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(card.source, Modifier.graphicsLayer { translationY = 4.dp.toPx() * lift }, style = label(11))
        }
    }
}
