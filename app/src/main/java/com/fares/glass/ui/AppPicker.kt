package com.fares.glass.ui

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/** The tiles that rise from behind a "For you" card: Overview and the installed streaming apps. */
object AppPicker {
    class Service(val name: String, val pkg: String, val icon: ImageBitmap?)

    /** Part of a package name (or of the app's label) of each known streaming app, in list order. */
    private val known = listOf(
        "stremio", "netflix", "amazonvideo", "com.amazon.firebat", "prime video", "nuvio", "cloudstream", "lagradost",
        "brodytv", "brody tv", "youtube", "tizentube", "disney", "hbo", "wbd.stream", "hulu", "paramount", "peacock",
        "apple.atve", "crunchyroll", "plexapp", "kodi", "tubitv", "plutotv", "viu", "iwant", "syncler", "weyd",
    )

    private var services by mutableStateOf(listOf<Service>())
    private var card by mutableStateOf<MediaRows.Card?>(null)
    private var index by mutableIntStateOf(0)
    var open by mutableStateOf(false); private set
    private var details by mutableStateOf(false)
    /** Overview: the home hero shows everything, and the picker and card row are out of the way. */
    val expanded: Boolean get() = open && details

    /** Where the selected card is on screen, set by the card row. */
    var anchor: (() -> Rect?)? = null
    private var from by mutableStateOf(Rect.Zero)

    private fun prefs(c: Context) = c.getSharedPreferences("app_picker", Context.MODE_PRIVATE)

    /** Every app that can be opened, except Glass itself. */
    private fun launchable(c: Context) = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != c.packageName }

    private fun rankOf(pkg: String, label: String) =
        known.indexOfFirst { pkg.lowercase().contains(it) || label.lowercase() == it }

    /** Finds the installed apps and their icons. Call it off the main thread. */
    fun refresh(c: Context) {
        val pm = c.packageManager
        val added = prefs(c).getStringSet("added", emptySet()).orEmpty()
        val removed = prefs(c).getStringSet("removed", emptySet()).orEmpty()
        val found = launchable(c)
            .mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                val label = info.loadLabel(pm).toString()
                var rank = rankOf(pkg, label)
                if (pkg in removed || (rank < 0 && pkg !in added)) return@mapNotNull null
                // Apps the user added come after the streaming apps.
                if (rank < 0) rank = known.size
                val icon = runCatching {
                    val drawable = info.loadIcon(pm)
                    val bitmap = android.graphics.Bitmap.createBitmap(72, 72, android.graphics.Bitmap.Config.ARGB_8888)
                    drawable.setBounds(0, 0, 72, 72)
                    drawable.draw(android.graphics.Canvas(bitmap))
                    bitmap.prepareToDraw()
                    bitmap.asImageBitmap()
                }.getOrNull()
                rank to Service(label, pkg, icon)
            }
            .sortedWith(compareBy({ it.first }, { it.second.name.lowercase() })).map { it.second }
        Handler(Looper.getMainLooper()).post { services = found }
    }

    /** The settings dialog: tick the apps the picker should list. */
    fun chooseApps(c: Context) {
        val app = c.applicationContext
        Thread {
            val pm = app.packageManager
            val all = launchable(app)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .sortedBy { it.second.lowercase() }
            Handler(Looper.getMainLooper()).post { showChooser(c, all) }
        }.start()
    }

    private fun showChooser(c: Context, all: List<Pair<String, String>>) {
        val added = prefs(c).getStringSet("added", emptySet()).orEmpty()
        val removed = prefs(c).getStringSet("removed", emptySet()).orEmpty()
        val streaming = all.map { rankOf(it.first, it.second) >= 0 }
        val on = BooleanArray(all.size) { all[it].first !in removed && (streaming[it] || all[it].first in added) }
        android.app.AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("App picker apps")
            .setMultiChoiceItems(all.map { it.second }.toTypedArray(), on) { _, i, value -> on[i] = value }
            .setPositiveButton("Save") { _, _ ->
                prefs(c).edit()
                    .putStringSet("added", all.indices.filter { on[it] && !streaming[it] }.map { all[it].first }.toSet())
                    .putStringSet("removed", all.indices.filter { !on[it] && streaming[it] }.map { all[it].first }.toSet())
                    .apply()
                val app = c.applicationContext
                Thread { runCatching { refresh(app) } }.start()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Only the "Set as wallpaper" tile, after a long press. Same motion as the app picker. */
    private var wallpaperOnly by mutableStateOf(false)
    private var armed = false

    fun showWallpaper(c: Context, picked: MediaRows.Card) {
        show(c, picked)
        wallpaperOnly = true
        armed = false
    }

    private fun setWallpaper(c: Context) {
        val art = card?.movie?.art
        close()
        if (art == null) return
        val app = c.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread {
            val picture = HeroPictures.load(app, art)
            val saved = picture != null && HeroWallpaper.saveStill(app, picture)
            main.post {
                if (saved) {
                    HeroWallpaper.showStill(app, picture!!)
                    MediaRows.leave()
                } else android.widget.Toast.makeText(app, "Couldn\u2019t load that picture", android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    fun show(c: Context, picked: MediaRows.Card) {
        val at = anchor?.invoke() ?: return
        wallpaperOnly = false
        from = at
        card = picked
        index = 0
        details = false
        open = true
        // Apps installed since the last look are picked up for next time.
        val app = c.applicationContext
        Thread { runCatching { refresh(app) } }.start()
    }

    fun close() { open = false }

    fun onKey(c: Context, e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        if (wallpaperOnly) return when (e.keyCode) {
            KeyEvent.KEYCODE_BACK -> { if (!down) close(); true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                // The long press that opened this is still held: only a fresh press chooses.
                if (down) { if (e.repeatCount == 0) armed = true } else if (armed) setWallpaper(c)
                true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
            else -> false
        }
        // On the details page only Back does something; volume and the like still pass through.
        if (details) return when (e.keyCode) {
            KeyEvent.KEYCODE_BACK -> { if (!down) details = false; true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> true
            else -> false
        }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) index = (index - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) index = (index + 1).coerceAtMost(services.size)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Unit
            KeyEvent.KEYCODE_BACK -> if (!down) close()
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A -> if (!down) { if (index == 0) details = true else choose(c, index - 1) }
            // Volume and the like keep working.
            else -> return false
        }
        return true
    }

    private fun choose(c: Context, i: Int) {
        val service = services.getOrNull(i)
        val title = card?.title
        close()
        if (service == null || title == null) return
        val query = Uri.encode(title)
        fun start(intent: Intent?) = intent != null &&
            runCatching { c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        val link = when {
            "stremio" in service.pkg -> "stremio:///search?search=$query"
            "youtube" in service.pkg || "tizentube" in service.pkg -> "https://www.youtube.com/results?search_query=$query"
            "netflix" in service.pkg -> "https://www.netflix.com/search?q=$query"
            else -> null
        }
        if (link != null && start(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(service.pkg))) return
        if (searchInside(c, service.pkg, title)) return
        // No way in from outside: the title is copied, ready to paste into the app's own search.
        val pm = c.packageManager
        runCatching {
            c.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("title", title))
        }
        val opened = start(pm.getLeanbackLaunchIntentForPackage(service.pkg) ?: pm.getLaunchIntentForPackage(service.pkg))
        val message = if (opened) "${service.name} can\u2019t be searched from here. Title copied: $title"
            else "Can\u2019t open ${service.name}"
        android.widget.Toast.makeText(c, message, android.widget.Toast.LENGTH_LONG).show()
    }

    /** Tries each standard way of asking an app to search for [title]. */
    private fun searchInside(c: Context, pkg: String, title: String): Boolean {
        val actions = listOf(
            Intent.ACTION_SEARCH,
            "com.google.android.gms.actions.SEARCH_ACTION",
            "android.media.action.MEDIA_SEARCH",
        )
        return actions.any { action ->
            val intent = Intent(action).setPackage(pkg)
                .putExtra(SearchManager.QUERY, title)
                .putExtra(SearchManager.USER_QUERY, title)
            // Naming the screen also reaches apps whose filter lacks the default category.
            val screens = c.packageManager.queryIntentActivities(intent, 0).filter { it.activityInfo.exported }
            val tries = screens.map { Intent(intent).setClassName(pkg, it.activityInfo.name) } + intent
            tries.any { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        }
    }

    private val PanelW get() = Metrics.TileW * 1.18f
    private val RowH = 48.dp
    private val Gap = 8.dp
    private const val SHOWN = 3
    /** A quarter of the row height, so the names keep their proportion to the panel. */
    private val NameSize = (RowH.value / 4).toInt()

    @Composable
    fun Layer(backdrop: Backdrop) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(open, details) {
            if (open && !details) progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 320f, visibilityThreshold = 0.001f))
            else {
                progress.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                if (!open) card = null
            }
        }
        val picked = card ?: return
        val context = androidx.compose.ui.platform.LocalContext.current
        var origin by remember { mutableStateOf(Offset.Zero) }
        val list = services
        val rows = if (wallpaperOnly) 0 else list.size.coerceIn(1, SHOWN)
        // The Overview tile, then the app tiles, each on its own.
        val height = RowH * (rows + 1) + Gap * rows
        // The selected tile stays on the middle row while the list scrolls; only at the two ends does it move off it.
        val first = (index - 2).coerceIn(0, maxOf(0, list.size - SHOWN))
        val motion = spring<Float>(dampingRatio = 1f, stiffness = 380f)
        val at = animateFloatAsState(index.toFloat(), motion, label = "pick")
        val top = animateFloatAsState(first.toFloat(), motion, label = "scroll")

        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * 0.4f }.background(Color.Black))

            if (wallpaperOnly) {
                Tile(backdrop, origin, height, row = 0, order = 0, shift = { 0f }, selected = { 1f },
                    onTap = { setWallpaper(context) }) {
                    BasicText("Set as wallpaper", Modifier.weight(1f), style = style(NameSize))
                }
            } else {
            Tile(backdrop, origin, height, row = 0, order = 0, shift = { 0f },
                selected = { 1f - at.value }, onTap = { details = true },
                covered = { top.value.coerceIn(0f, 1f) }) {
                androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
                    val ink = Color(0xFF15171C)
                    val w = 1.6.dp.toPx()
                    drawCircle(ink, size.minDimension / 2 - w, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    drawLine(ink, Offset(center.x, size.height * 0.46f), Offset(center.x, size.height * 0.70f), w, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(ink, w * 0.7f, Offset(center.x, size.height * 0.30f))
                }
                BasicText("Overview", Modifier.padding(start = 8.dp).weight(1f), style = style(NameSize))
                BasicText("\u203A", style = style(20))
            }

            if (list.isEmpty()) {
                Tile(backdrop, origin, height, row = 1, order = 1, shift = { 0f }, selected = { 0f }, onTap = {}) {
                    BasicText("No apps chosen", style = style(14))
                }
            }
            list.forEachIndexed { i, service ->
                // The shown tiles, two tucked under Overview, and one waiting below.
                if (i < first - 2 || i > first + SHOWN) return@forEachIndexed
                androidx.compose.runtime.key(service.pkg) {
                    val shown = i >= first && i < first + SHOWN
                    Tile(backdrop, origin, height, row = i - first + 1, order = i - first + 1,
                        shift = { first - top.value },
                        selected = { 1f - kotlin.math.abs(at.value - (i + 1)) },
                        app = true,
                        // Tiles that join while scrolling are already in place; they don't fly out of the card.
                        settled = { progress.value > 0.95f },
                        onTap = { if (shown) choose(context, i) }) {
                        service.icon?.let { Image(it, null, Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))) }
                        BasicText(service.name, Modifier.padding(start = 8.dp),
                            style = style(NameSize).copy(lineHeight = (NameSize * 1.15f).sp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            }

            // A copy of the card on top, so the panel comes out from behind it.
            Box(
                Modifier
                    .offset { IntOffset((from.left - origin.x).toInt(), (from.top - origin.y).toInt()) }
                    .size(Metrics.TileW, Metrics.TileH)
                    .graphicsLayer {
                        val s = 1.08f + 0.1f * progress.value
                        scaleX = s
                        scaleY = s
                        alpha = (progress.value * 6f).coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF2E3035)),
            ) {
                MediaRows.cardImage(picked.art)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }

        }
    }

    /**
     * One rounded tile. It flies out of the card, Overview ([order] 0) first and the apps after it.
     * [row] is its resting place, and [shift] how many rows it is from there while the list scrolls.
     */
    @Composable
    private fun Tile(
        backdrop: Backdrop,
        origin: Offset,
        height: androidx.compose.ui.unit.Dp,
        row: Int,
        order: Int,
        shift: () -> Float,
        selected: () -> Float,
        onTap: () -> Unit,
        app: Boolean = false,
        settled: () -> Boolean = { false },
        /** How much of an app tile is tucked under this one. */
        covered: () -> Float = { 0f },
        content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    ) {
        val enter = remember {
            val there = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { settled() }
            Animatable(if (there) 1f else 0f)
        }
        val showing = open && !details
        LaunchedEffect(showing) {
            if (showing) {
                if (order > 0 && enter.value < 1f) kotlinx.coroutines.delay(40L + 70L * order.coerceAtMost(SHOWN))
                enter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 320f, visibilityThreshold = 0.001f))
            } else enter.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
        val tap by androidx.compose.runtime.rememberUpdatedState(onTap)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val rest = with(density) {
            Offset(
                (from.center.x - origin.x - PanelW.toPx() / 2)
                    .coerceIn(16.dp.toPx(), Metrics.ScreenW.toPx() - PanelW.toPx() - 16.dp.toPx()),
                from.top - origin.y - height.toPx() - 14.dp.toPx() + row * (RowH + Gap).toPx(),
            )
        }
        val shape = RoundedCornerShape(16.dp)
        // A light solid tile when glass is off, because the names are dark.
        val solid = TileGlass.reduce || VideoSettings.active

        Box(
            Modifier
                .offset { IntOffset(rest.x.toInt(), rest.y.toInt()) }
                .size(PanelW, RowH)
                // Overview is the front layer: the apps pass underneath it.
                .zIndex(if (app) 0f else 1f)
                .graphicsLayer {
                    val p = enter.value
                    val moved = shift()
                    val slot = row + moved
                    // 0 in the list, 1 fully tucked under Overview.
                    val under = if (app) (1f - slot).coerceAtLeast(0f) else 0f
                    val depth = under.coerceAtMost(1f)
                    val step = (RowH + Gap).toPx()
                    // A tucked tile stops just above Overview, so its edge peeks out behind it.
                    translationY = (moved + under) * step - depth * (step + 9.dp.toPx()) +
                        (from.center.y - origin.y - rest.y - size.height / 2) * (1f - p)
                    val grow = (1f + 0.07f * selected().coerceIn(0f, 1f)) * (1f - 0.12f * depth)
                    scaleX = (0.5f + 0.5f * p) * grow
                    scaleY = (0.3f + 0.7f * p) * grow
                    val below = if (app) (slot - SHOWN).coerceAtLeast(0f) else 0f
                    val gone = maxOf((under - 1f) * 1.5f, below * 2f).coerceIn(0f, 1f)
                    alpha = (p * 3f).coerceIn(0f, 1f) * (1f - gone)
                    // The front tile casts a shadow on what is under it.
                    this.shape = shape
                    shadowElevation = 14.dp.toPx() * covered()
                }
                .clip(shape)
                .background(if (solid) Color(0xF2F2F4F8) else Color.Transparent)
                .pointerInput(Unit) { detectTapGestures(onTap = { tap() }) },
        ) {
            if (!solid) Glass(backdrop, Modifier.matchParentSize(), shape,
                tint = Color.White.copy(alpha = 0.62f), fixedOrigin = rest + origin)
            // Keeps a tucked tile from showing through the front one, on see-through glass too.
            Box(Modifier.matchParentSize().graphicsLayer { alpha = covered() * 0.7f }.background(Color.White))
            Box(Modifier.matchParentSize().graphicsLayer { alpha = selected().coerceIn(0f, 1f) }.background(Color.White))
            Row(
                Modifier.fillMaxSize()
                    // The name and icon fade as the tile sinks, and it falls into shade.
                    .graphicsLayer { alpha = if (app) (1f - (1f - row - shift()) * 1.2f).coerceIn(0f, 1f) else 1f }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            if (app) Box(Modifier.matchParentSize()
                .graphicsLayer { alpha = (1f - row - shift()).coerceIn(0f, 1f) * 0.3f }.background(Color.Black))
        }
    }

    private fun style(size: Int) = TextStyle(Color(0xFF15171C), size.sp, FontWeight.Medium, fontFamily = Typo.family)
}
