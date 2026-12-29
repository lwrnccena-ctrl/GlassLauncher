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

    /** Where the selected card is on screen, set by the card row. */
    var anchor: (() -> Rect?)? = null
    private var from by mutableStateOf(Rect.Zero)

    /** Finds the installed apps and their icons. Call it off the main thread. */
    fun refresh(c: Context) {
        val pm = c.packageManager
        val found = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                if (pkg == c.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString()
                val rank = known.indexOfFirst { pkg.lowercase().contains(it) || label.lowercase() == it }
                if (rank < 0) return@mapNotNull null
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
            .sortedBy { it.first }.map { it.second }
        Handler(Looper.getMainLooper()).post { services = found }
    }

    fun show(c: Context, picked: MediaRows.Card) {
        val at = anchor?.invoke() ?: return
        from = at
        card = picked
        index = 0
        open = true
        // Apps installed since the last look are picked up for next time.
        val app = c.applicationContext
        Thread { runCatching { refresh(app) } }.start()
    }

    fun close() { open = false }

    fun onKey(c: Context, e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) index = (index - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) index = (index + 1).coerceAtMost(maxOf(0, services.lastIndex))
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Unit
            KeyEvent.KEYCODE_BACK -> if (!down) close()
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A -> if (!down) choose(c, index)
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

    private val PanelW = 240.dp
    private val RowH = 48.dp
    private val Pad = 8.dp
    private const val SHOWN = 3

    @Composable
    fun Layer() {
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
        val height = RowH * rows + Pad * 2
        // The selector stays on the middle row while the list scrolls; only at the two ends does it move off it.
        val first = (index - 1).coerceIn(0, maxOf(0, list.size - SHOWN))
        val motion = spring<Float>(dampingRatio = 1f, stiffness = 380f)
        val at = animateFloatAsState(index.toFloat(), motion, label = "pick")
        val top = animateFloatAsState(first.toFloat(), motion, label = "scroll")

        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * 0.4f }.background(Color.Black))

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
                    .background(Color(0xF2F2F4F8))
                    .padding(Pad),
            ) {
                if (list.isEmpty()) {
                    BasicText("No streaming apps found", Modifier.align(Alignment.Center), style = style(14))
                } else Box(Modifier.fillMaxSize().clipToBounds()) {
                    Box(
                        Modifier.fillMaxWidth().height(RowH)
                            .graphicsLayer { translationY = (at.value - top.value) * RowH.toPx() }
                            .clip(RoundedCornerShape(14.dp)).background(Color.White),
                    )
                    list.forEachIndexed { i, service ->
                        Row(
                            Modifier.fillMaxWidth().height(RowH)
                                .graphicsLayer { translationY = (i - top.value) * RowH.toPx() }
                                .pointerInput(service.pkg) { detectTapGestures(onTap = { choose(context, i) }) }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            service.icon?.let { Image(it, null, Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))) }
                            BasicText(service.name, Modifier.padding(start = 12.dp), style = style(15),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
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

    private fun style(size: Int) = TextStyle(Color(0xFF15171C), size.sp, FontWeight.Medium, fontFamily = Typo.family)
}
