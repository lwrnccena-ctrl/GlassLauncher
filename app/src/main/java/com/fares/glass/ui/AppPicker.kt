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

/** The panel that rises from behind a "For you" card and lists the installed streaming apps. */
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

    fun show(c: Context, picked: MediaRows.Card) {
        val at = anchor?.invoke() ?: return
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
        val search = when {
            "stremio" in service.pkg -> Intent(Intent.ACTION_VIEW, Uri.parse("stremio:///search?search=$query"))
            "youtube" in service.pkg || "tizentube" in service.pkg ->
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query"))
            // The standard Android search request. Apps that don't take it are simply opened.
            else -> Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, title)
        }.setPackage(service.pkg)
        fun start(intent: Intent?) = intent != null &&
            runCatching { c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        val pm = c.packageManager
        if (!start(search) && !start(pm.getLeanbackLaunchIntentForPackage(service.pkg) ?: pm.getLaunchIntentForPackage(service.pkg))) {
            android.widget.Toast.makeText(c, "Can\u2019t open ${service.name}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private val PanelW get() = Metrics.TileW * 1.18f
    private val RowH = 48.dp
    private val Pad = 8.dp
    private const val SHOWN = 3
    /** Length of the Overview opening, and its curve: a quick start and a soft stop. */
    private const val OPENING = 840
    private val Curve = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    /** A quarter of the row height, so the names keep their proportion to the panel. */
    private val NameSize = (RowH.value / 4).toInt()

    @Composable
    fun Layer(backdrop: Backdrop) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(open) {
            if (open) progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 320f, visibilityThreshold = 0.001f))
            else {
                progress.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                card = null
            }
        }
        val picked = card ?: return
        val context = androidx.compose.ui.platform.LocalContext.current
        var origin by remember { mutableStateOf(Offset.Zero) }
        val list = services
        val rows = list.size.coerceIn(1, SHOWN)
        // Overview row, divider, then the apps.
        val height = RowH * (rows + 1) + 9.dp + Pad * 2
        // The selector stays on the middle row while the list scrolls; only at the two ends does it move off it.
        val first = (index - 2).coerceIn(0, maxOf(0, list.size - SHOWN))
        val motion = spring<Float>(dampingRatio = 1f, stiffness = 380f)
        val at = animateFloatAsState(index.toFloat(), motion, label = "pick")
        val top = animateFloatAsState(first.toFloat(), motion, label = "scroll")

        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * 0.4f }.background(Color.Black))

            // Where the panel comes to rest, so its glass lines up with the wallpaper.
            val rest = with(androidx.compose.ui.platform.LocalDensity.current) {
                Offset(
                    origin.x + (from.center.x - origin.x - PanelW.toPx() / 2)
                        .coerceIn(16.dp.toPx(), 960.dp.toPx() - PanelW.toPx() - 16.dp.toPx()),
                    from.top - height.toPx() - 14.dp.toPx(),
                )
            }
            // A light solid panel when glass is off, because the names are dark.
            val solid = TileGlass.reduce || VideoSettings.active

            Box(
                Modifier
                    .offset {
                        val x = (from.center.x - origin.x - PanelW.toPx() / 2)
                            .coerceIn(16.dp.toPx(), 960.dp.toPx() - PanelW.toPx() - 16.dp.toPx())
                        val y = from.top - origin.y - height.toPx() - 14.dp.toPx()
                        IntOffset(x.toInt(), y.toInt())
                    }
                    .size(PanelW, height)
                    .graphicsLayer {
                        // Starts squeezed to the card's size behind the card, then rises and grows into place.
                        val p = progress.value
                        val hidden = 1f - p
                        val restY = from.top - 14.dp.toPx() - size.height / 2
                        translationY = (from.center.y - restY) * hidden
                        scaleX = 0.5f + 0.5f * p
                        scaleY = 0.3f + 0.7f * p
                        alpha = (p * 3f).coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (solid) Color(0xF2F2F4F8) else Color.Transparent),
            ) {
                // Milky enough for the dark names to stay readable on any wallpaper.
                if (!solid) Glass(backdrop, Modifier.matchParentSize(), RoundedCornerShape(22.dp),
                    tint = Color.White.copy(alpha = 0.62f), fixedOrigin = rest)
                Box(Modifier.fillMaxSize().padding(Pad)) {
                // One selector for Overview and the apps, gliding the same way through both.
                Box(
                    Modifier.fillMaxWidth().height(RowH)
                        .graphicsLayer {
                            val a = at.value
                            val gap = 9.dp.toPx()
                            translationY = if (a < 1f) a * (RowH.toPx() + gap)
                                else RowH.toPx() + gap + (a - 1f - top.value).coerceAtLeast(0f) * RowH.toPx()
                        }
                        .clip(RoundedCornerShape(14.dp)).background(Color.White),
                )
                Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().height(RowH).clip(RoundedCornerShape(14.dp))
                        .pointerInput(Unit) { detectTapGestures(onTap = { details = true }) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                Box(Modifier.padding(horizontal = 10.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color(0x33000000)))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                if (list.isEmpty()) {
                    BasicText("No apps chosen", Modifier.align(Alignment.Center), style = style(14))
                } else Box(Modifier.fillMaxSize().clipToBounds()) {
                    list.forEachIndexed { i, service ->
                        Row(
                            Modifier.fillMaxWidth().height(RowH)
                                .graphicsLayer { translationY = (i - top.value) * RowH.toPx() }
                                .pointerInput(service.pkg) { detectTapGestures(onTap = { choose(context, i) }) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            service.icon?.let { Image(it, null, Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))) }
                            BasicText(service.name, Modifier.padding(start = 8.dp),
                                style = style(NameSize).copy(lineHeight = (NameSize * 1.15f).sp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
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

            picked.movie?.let { if (details && open) Details(it) }
        }
    }

    /** The full screen hero with everything about the title. Its blocks rise in one after another. */
    @Composable
    private fun Details(movie: ForYou.Movie) {
        fun white(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(Color.White, size.sp, weight, fontFamily = Typo.family)
        val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
        suspend fun <T> read(block: () -> T) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { block() }
        val art by produceState<ImageBitmap?>(HeroPictures.memory.get(movie.art), movie.art) {
            if (value == null) value = read { HeroPictures.load(context, movie.art) }?.also { HeroPictures.memory.put(movie.art, it) }
        }
        val logo by produceState<ImageBitmap?>(null, movie.logo) {
            value = if (movie.logo.isEmpty()) null else read { loadLogo(movie.logo) }
        }
        val studio by produceState<ImageBitmap?>(null, movie.studio) {
            value = if (movie.studio.isEmpty()) null else read { loadLogo(movie.studio) }
        }

        // One clock for the whole opening; every block eases over its own slice of it.
        val clock = remember { Animatable(0f) }
        LaunchedEffect(Unit) { clock.animateTo(OPENING.toFloat(), tween(OPENING, easing = androidx.compose.animation.core.LinearEasing)) }
        fun eased(delay: Int, length: Int) = Curve.transform(((clock.value - delay) / length).coerceIn(0f, 1f))
        fun rise(delay: Int) = Modifier.graphicsLayer {
            val t = eased(delay, 500)
            alpha = t
            translationY = (1f - t) * 20.dp.toPx()
        }

        val shade = Color(0xFF0D0706)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = eased(0, 300) }.background(shade).clipToBounds()) {
            art?.let {
                Image(it, null, Modifier.fillMaxSize().graphicsLayer {
                    val t = eased(0, 700)
                    alpha = t
                    scaleX = 1.07f - 0.07f * t
                    scaleY = scaleX
                }, contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                0.1f to shade.copy(alpha = 0.96f), 0.5f to shade.copy(alpha = 0.85f), 1f to shade.copy(alpha = 0.15f))))

            Column(Modifier.padding(start = 48.dp, top = 24.dp).width(640.dp)) {
                Box(rise(80).height(80.dp), contentAlignment = Alignment.BottomStart) {
                    val image = logo
                    if (image != null) Image(image, movie.title, Modifier.width(340.dp).height(80.dp),
                        contentScale = ContentScale.Fit, alignment = Alignment.BottomStart)
                    else BasicText(movie.title, style = white(32, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(rise(140).padding(top = 10.dp).height(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val chip = RoundedCornerShape(5.dp)
                    @Composable fun badge(words: String, fill: Color, ink: Color = Color.White) {
                        if (words.isNotEmpty()) BasicText(words, Modifier.background(fill, chip).padding(horizontal = 8.dp, vertical = 2.dp),
                            style = white(13, FontWeight.Bold).copy(color = ink))
                    }
                    if (movie.rating.isNotEmpty()) badge("TMDB " + movie.rating, Color(0xFF0D253F), Color(0xFF90CEA1))
                    badge(movie.age, Color(0x66000000))
                    badge(movie.kind, Color(0x33FFFFFF))
                    badge(movie.status, Color(0xFFB3261E))
                    // On white, because many studio logos are black.
                    studio?.let {
                        Image(it, null, Modifier.width(64.dp).height(24.dp).background(Color.White, chip).padding(horizontal = 6.dp, vertical = 3.dp),
                            contentScale = ContentScale.Fit)
                    }
                }
                BasicText(listOf(movie.date, movie.length, movie.genres).filter { it.isNotEmpty() }.joinToString("  \u00b7  "),
                    rise(190).padding(top = 8.dp), style = white(14, FontWeight.SemiBold))
                BasicText(movie.overview, rise(240).padding(top = 8.dp).width(600.dp), style = white(13).copy(lineHeight = 18.sp),
                    maxLines = 6, overflow = TextOverflow.Ellipsis)
                if (movie.director.isNotEmpty()) BasicText("Directed by " + movie.director, rise(290).padding(top = 8.dp),
                    style = white(13, FontWeight.SemiBold))
                val cast = movie.cast.split("\n").filter { it.isNotEmpty() }
                if (cast.isNotEmpty()) Column(rise(340)) {
                    BasicText("Cast", Modifier.padding(top = 12.dp, bottom = 2.dp), style = white(16, FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        cast.chunked(4).forEach { column ->
                            Column(Modifier.width(300.dp)) {
                                column.forEach { Person(it, white(13)) }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Person(line: String, look: TextStyle) {
        val path = line.substringAfter('\t', "")
        val photo by produceState<ImageBitmap?>(null, path) {
            value = if (path.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(Uri.parse(path).path)?.asImageBitmap() }.getOrNull()
            }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // A plain circle stands in when TMDB has no photo.
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x33FFFFFF))) {
                photo?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            BasicText(line.substringBefore('\t'), Modifier.padding(start = 12.dp), style = look, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    private fun style(size: Int) = TextStyle(Color(0xFF15171C), size.sp, FontWeight.Medium, fontFamily = Typo.family)
}
