package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.data.AppEntry
import com.fares.glass.data.AppRepository
import com.fares.glass.gfx.AppVisual

data class Folder(val id: Long, val name: String, val pkgs: List<String>)

/** iOS style app folders in the dock and grid. */
object Folders {
    private const val PREFIX = "folder:"
    private var prefs: SharedPreferences? = null
    private var list by mutableStateOf<List<Folder>>(emptyList())

    private var openId by mutableStateOf<Long?>(null)
    private var choosing by mutableStateOf<String?>(null)
    var renaming by mutableStateOf<Long?>(null)
        private set
    private var closing by mutableStateOf(false)
    private var index by mutableIntStateOf(0)
    private var okDown = false
    private var nudge by mutableStateOf(Nudge(0, 0, 0))

    /** Where the opened folder tile is, in dp: the panel morphs out of it and back into it. */
    var fromX = 0f
        private set
    var fromY = 0f
        private set

    /** Where the selected app sits in the open folder, in pixels: it zooms open from there. */
    var selected = android.graphics.Rect()
        private set

    /** Closes the folder with its animation. */
    fun dismiss() {
        closing = true
    }

    /** The open folder's tile is not drawn: that tile is what became the panel. */
    fun hides(entry: AppEntry) = openId != null && entry.pkg == PREFIX + openId

    val busy get() = openId != null || choosing != null

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences("glass_folders", Context.MODE_PRIVATE)
        prefs = p
        list = p.getString("folders", "").orEmpty().split('\n').mapNotNull { line ->
            val part = line.split('\t')
            val id = part.getOrNull(0)?.toLongOrNull()
            if (part.size != 3 || id == null) null else Folder(id, part[1], part[2].split(',').filter { it.isNotEmpty() })
        }
    }

    private fun save(new: List<Folder>) {
        list = new.filter { it.pkgs.isNotEmpty() }
        prefs?.edit()?.putString("folders", list.joinToString("\n") { "${it.id}\t${it.name}\t${it.pkgs.joinToString(",")}" })?.apply()
    }

    fun isFolder(entry: AppEntry?) = entry?.pkg?.startsWith(PREFIX) == true
    private fun find(entry: AppEntry) = list.firstOrNull { PREFIX + it.id == entry.pkg }

    /** The packages behind a tile: one app, or everything in a folder. */
    fun keys(entry: AppEntry?): List<String> = when {
        entry == null -> emptyList()
        isFolder(entry) -> find(entry)?.pkgs.orEmpty()
        else -> listOf(entry.pkg)
    }

    fun collapse(apps: List<AppEntry>): List<AppEntry> {
        val done = HashSet<Long>()
        return apps.mapNotNull { app ->
            val folder = list.firstOrNull { app.pkg in it.pkgs }
            when {
                folder == null -> app
                done.add(folder.id) -> AppEntry(PREFIX + folder.id, "", folder.name, true)
                else -> null
            }
        }
    }

    fun open(entry: AppEntry, x: Float, y: Float) {
        val folder = find(entry) ?: return
        fromX = x
        fromY = y
        index = 0
        closing = false
        openId = folder.id
    }

    fun close() {
        openId = null
        choosing = null
        closing = false
    }

    fun choose(pkg: String) {
        index = 0
        choosing = pkg
    }

    fun rename(entry: AppEntry) {
        renaming = find(entry)?.id
    }

    fun delete(entry: AppEntry) {
        val folder = find(entry) ?: return
        save(list - folder)
    }

    fun cancel() {
        renaming = null
    }

    private fun members(repo: AppRepository): List<AppEntry> {
        val folder = list.firstOrNull { it.id == openId } ?: return emptyList()
        return repo.apps.filter { it.pkg in folder.pkgs }
    }

    private fun addChosen(row: Int) {
        val pkg = choosing ?: return
        val without = list.map { it.copy(pkgs = it.pkgs - pkg) }
        val target = list.getOrNull(row)
        save(
            if (target == null) without + Folder(System.currentTimeMillis(), "Folder", listOf(pkg))
            else without.map { if (it.id == target.id) it.copy(pkgs = it.pkgs + pkg) else it },
        )
        choosing = null
    }

    fun onKey(e: KeyEvent, repo: AppRepository, launch: (AppEntry) -> Unit): Boolean {
        if (closing) return true
        val down = e.action == KeyEvent.ACTION_DOWN
        val first = down && e.repeatCount == 0
        val count = if (choosing != null) list.size + 1 else members(repo).size
        fun step(d: Int) {
            if (!down) return
            val next = (index + d).coerceIn(0, (count - 1).coerceAtLeast(0))
            if (next != index && openId != null) {
                val dx = if (d == 1 || d == -1) d else 0
                nudge = Nudge(dx, if (dx == 0) d.coerceIn(-1, 1) else 0, nudge.tick + 1)
            }
            index = next
        }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (openId != null) step(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (openId != null) step(1)
            KeyEvent.KEYCODE_DPAD_UP -> step(if (openId != null) -3 else -1)
            KeyEvent.KEYCODE_DPAD_DOWN -> step(if (openId != null) 3 else 1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> when {
                first -> okDown = true
                // Held OK inside a folder takes the app out of it.
                down && okDown && openId != null -> {
                    okDown = false
                    val app = members(repo).getOrNull(index)
                    if (app != null) save(list.map { if (it.id == openId) it.copy(pkgs = it.pkgs - app.pkg) else it })
                    index = 0
                    if (members(repo).isEmpty()) close()
                }
                !down && okDown -> {
                    okDown = false
                    if (choosing != null) addChosen(index) else members(repo).getOrNull(index)?.let(launch)
                }
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU -> if (first) {
                if (choosing != null) choosing = null else closing = true
            }
        }
        return true
    }

    /** The folder's background in the chosen icon style (Logo only has none). */
    private fun plate(c: Canvas, paint: Paint, style: Int) {
        fun fill(color: Long, l: Float, t: Float, r: Float, b: Float, round: Float) {
            paint.color = color.toInt()
            c.drawRoundRect(RectF(l, t, r, b), round, round, paint)
        }
        // Rug-like stepped corners, like Cozy Block.
        fun stepped(color: Long, inset: Int, drop: Int) {
            paint.color = color.toInt()
            val rows = 22 - 2 * inset
            val steps = intArrayOf(3, 1, 1)
            for (row in 0 until rows) {
                val e = minOf(row, rows - 1 - row)
                val x = (inset + if (e < 3) steps[e] else 0) * 9f
                val y = (inset + row + drop) * 9f
                c.drawRect(x, y, 360f - x, y + 9.5f, paint)
            }
        }
        when (style) {
            1 -> {
                fill(0x99FFFFFF, 0f, 0f, 360f, 216f, 44f)
                fill(0x55FFFFFF, 6f, 6f, 354f, 210f, 40f)
            }
            2 -> {
                fill(0xFF222222, 0f, 0f, 360f, 216f, 0f)
                fill(0xFF8A8A8A, 9f, 9f, 351f, 207f, 0f)
                fill(0xFF5E5E5E, 18f, 18f, 351f, 207f, 0f)
            }
            3 -> {
                stepped(0xFF704226, 0, 2)
                stepped(0xFFF6EAD0, 0, 0)
                stepped(0xFF7A4E34, 1, 0)
            }
            4 -> {}
            else -> fill(0x78FFFFFF, 0f, 0f, 360f, 216f, 44f)
        }
    }

    /** Draws each folder tile: frosted white with small icons of the apps inside. */
    @Composable
    fun Tiles(repo: AppRepository) {
        val icons = list.map { folder -> folder.id to folder.pkgs.mapNotNull { repo.visuals[it]?.tile }.take(6) }
        val style = DockSettings.iconStyle
        LaunchedEffect(icons, style) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for ((id, minis) in icons) {
                val bmp = Bitmap.createBitmap(360, 216, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                plate(c, paint, style)
                paint.color = android.graphics.Color.BLACK
                minis.forEachIndexed { i, mini ->
                    val x = 24f + (i % 3) * 108f
                    val y = 36f + (i / 3) * 80f
                    c.drawBitmap(mini.asAndroidBitmap(), null, RectF(x, y, x + 96f, y + 58f), paint)
                }
                val small = Bitmap.createScaledBitmap(bmp, 64, 38, true)
                repo.visuals[PREFIX + id] = AppVisual(bmp.asImageBitmap(), small.asImageBitmap())
            }
        }
    }

    @Composable
    fun Overlay(backdrop: Backdrop, repo: AppRepository) {
        if (busy) Panel(backdrop, repo)
        renaming?.let { RenameBox(backdrop, it) }
    }

    @Composable
    private fun Panel(backdrop: Backdrop, repo: AppRepository) {
        val p = remember { Animatable(0f) }
        LaunchedEffect(closing) {
            if (closing) {
                p.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.001f))
                close()
            } else {
                p.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.001f))
            }
        }
        val screen = LocalConfiguration.current
        val folder = list.firstOrNull { it.id == openId }
        backdrop.frosted?.let {
            Image(
                it, null,
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = p.value.coerceIn(0f, 1f)
                    scaleX = 1.05f - 0.05f * p.value
                    scaleY = 1.05f - 0.05f * p.value
                },
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.35f * p.value.coerceIn(0f, 1f)) },
            contentAlignment = Alignment.Center,
        ) {
            val fade = Modifier.graphicsLayer { alpha = (p.value * 2f - 1f).coerceIn(0f, 1f) }
            val style = DockSettings.iconStyle
            val shape = RoundedCornerShape(if (style == 2) 4.dp else if (style == 3) 22.dp else 36.dp)
            val fill = when (style) {
                1 -> Color.White.copy(alpha = 0.12f)
                2 -> Color(0xDD3A3A3A)
                3 -> Color(0xEE5A3A28)
                4 -> Color.Black.copy(alpha = 0.22f)
                else -> Color.White.copy(alpha = 0.18f)
            }
            val edge = when (style) {
                1 -> Modifier.border(1.dp, Color.White.copy(alpha = 0.55f), shape)
                2 -> Modifier.border(4.dp, Color(0xFF151515), shape)
                3 -> Modifier.border(4.dp, Color(0xFFF6EAD0), shape)
                else -> Modifier
            }
            // Always room for three rows of three, however few apps there are.
            val width = Metrics.TileW * 3 + 40.dp * 2 + 56.dp
            val rowHeight = Metrics.TileH + 42.dp
            val height = rowHeight * 3 + 44.dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    folder?.name ?: "Add to folder",
                    Modifier.graphicsLayer {
                        val t = p.value
                        if (folder != null) {
                            scaleX = 0.35f + 0.65f * t
                            scaleY = 0.35f + 0.65f * t
                            translationX = (fromX - screen.screenWidthDp / 2f).dp.toPx() * (1f - t)
                            translationY = (fromY - screen.screenHeightDp * 0.14f).dp.toPx() * (1f - t)
                        }
                        alpha = (t * 1.6f).coerceIn(0f, 1f)
                    },
                    style = txt(Color.White, 30.sp, FontWeight.SemiBold))
                Spacer(Modifier.height(14.dp))
                Box(Modifier.width(width).height(height)) {
                    var panel by remember { mutableStateOf<Offset?>(null) }
                    // Measures where the panel ends up (this box is never moved).
                    Box(Modifier.matchParentSize().onGloballyPositioned { panel = it.boundsInRoot().center })
                    Box(
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                val t = p.value
                                val end = panel
                                if (folder == null) {
                                    alpha = t.coerceIn(0f, 1f)
                                } else if (end == null) {
                                    alpha = 0f
                                } else {
                                    val w = Metrics.TileW.toPx() * Metrics.FOCUS_SCALE / size.width
                                    val h = Metrics.TileH.toPx() * Metrics.FOCUS_SCALE / size.height
                                    scaleX = w + (1f - w) * t
                                    scaleY = h + (1f - h) * t
                                    translationX = (fromX.dp.toPx() - end.x) * (1f - t)
                                    translationY = (fromY.dp.toPx() - end.y) * (1f - t)
                                }
                            }
                            .background(fill, shape)
                            .then(edge),
                    )
                    if (folder == null) {
                        val names = list.map { it.name } + "New folder"
                        val start = (index / 6) * 6
                        Column(
                            Modifier.fillMaxSize().padding(28.dp).then(fade),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            names.drop(start).take(6).forEachIndexed { i, name ->
                                val on = index == start + i
                                BasicText(
                                    name,
                                    Modifier.width(300.dp)
                                        .background(if (on) Color.White else Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                                        .padding(horizontal = 18.dp, vertical = 12.dp),
                                    style = txt(if (on) Color.Black else Color.White, 17.sp, FontWeight.SemiBold),
                                )
                            }
                        }
                    } else {
                        val apps = members(repo)
                        AnimatedContent(
                            index / 9,
                            Modifier.fillMaxSize(),
                            transitionSpec = {
                                val way = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(320)) { way * it } + fadeIn(tween(320))) togetherWith
                                    (slideOutHorizontally(tween(320)) { -way * it } + fadeOut(tween(320)))
                            },
                            label = "folderPage",
                        ) { page ->
                            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
                                apps.drop(page * 9).take(9).chunked(3).forEachIndexed { r, row ->
                                    Row(Modifier.height(rowHeight), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                                        row.forEachIndexed { i, app ->
                                            val slot = r * 3 + i
                                            Cell(repo, app, index == page * 9 + slot, slot, backdrop) { p.value }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // Page dots, and a hint.
                val pages = if (folder == null) 1 else (members(repo).size + 8) / 9
                Row(fade.height(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pages > 1) repeat(pages) {
                        Box(Modifier.width(8.dp).height(8.dp).background(Color.White.copy(alpha = if (it == index / 9) 1f else 0.35f), CircleShape))
                    }
                }
                if (folder != null) {
                    BasicText("Hold OK to remove an app", fade, style = txt(Color.White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium))
                }
            }
        }
    }

    /** One app: it flies out of the folder tile, then moves and springs exactly like a home screen app. */
    @Composable
    private fun Cell(
        repo: AppRepository, app: AppEntry, on: Boolean, slot: Int, backdrop: Backdrop, progress: () -> Float,
    ) {
        var center by remember { mutableStateOf<Offset?>(null) }
        // Changes only once, so the tile is not recomposed on every frame of the animation.
        val arrived by remember { derivedStateOf { progress() > 0.85f } }
        // The first six have a mini icon on the folder tile; the rest come out of its middle.
        val miniX = if (slot < 6) (24f + (slot % 3) * 108f + 48f) / 360f - 0.5f else 0f
        val miniY = if (slot < 6) (36f + (slot / 3) * 80f + 29f) / 216f - 0.5f else 0f
        // This outer box never moves, so it measures where the icon ends up.
        Box(
            Modifier.width(Metrics.TileW).height(Metrics.TileH).zIndex(if (on) 1f else 0f)
                .onGloballyPositioned { center = it.boundsInRoot().center },
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val t = progress()
                    val end = center
                    val small = 96f / 360f * Metrics.FOCUS_SCALE
                    scaleX = small + (1f - small) * t
                    scaleY = small + (1f - small) * t
                    if (end != null) {
                        translationX = (fromX.dp.toPx() + miniX * Metrics.TileW.toPx() * Metrics.FOCUS_SCALE - end.x) * (1f - t)
                        translationY = (fromY.dp.toPx() + miniY * Metrics.TileH.toPx() * Metrics.FOCUS_SCALE - end.y) * (1f - t)
                    }
                    alpha = if (end == null) 0f else if (slot < 6) 1f else t.coerceIn(0f, 1f)
                },
            ) {
                AppTile(
                    entry = app,
                    visual = repo.visuals[app.pkg],
                    focused = on,
                    pressed = false,
                    jiggling = false,
                    showLabel = arrived && DockSettings.label != 0,
                    labelAlways = DockSettings.label == 2,
                    locked = DockSettings.isLocked(app.pkg),
                    nudge = nudge,
                    backdrop = backdrop,
                    modifier = Modifier,
                )
            }
        }
        LaunchedEffect(on, center) {
            val c = center
            if (on && c != null) {
                selected = android.graphics.Rect(c.x.toInt() - 120, c.y.toInt() - 72, c.x.toInt() + 120, c.y.toInt() + 72)
            }
        }
    }

    @Composable
    private fun RenameBox(backdrop: Backdrop, id: Long) {
        var name by remember(id) { mutableStateOf(list.firstOrNull { it.id == id }?.name.orEmpty()) }
        val field = remember { FocusRequester() }
        LaunchedEffect(id) { field.requestFocus() }
        fun done() {
            val clean = name.replace('\t', ' ').replace('\n', ' ').trim()
            if (clean.isNotEmpty()) save(list.map { if (it.id == id) it.copy(name = clean) else it })
            renaming = null
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.TopCenter) {
            BasicTextField(
                value = name,
                onValueChange = { if (it.length <= 20) name = it },
                singleLine = true,
                textStyle = txt(Color.Black, 20.sp, FontWeight.Medium),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                modifier = Modifier.padding(top = 80.dp).width(340.dp).focusRequester(field)
                    .background(Color.White, RoundedCornerShape(16.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            )
        }
    }
}
