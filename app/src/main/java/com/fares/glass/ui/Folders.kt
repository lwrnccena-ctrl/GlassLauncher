package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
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
            if (down) index = (index + d).coerceIn(0, (count - 1).coerceAtLeast(0))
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

    /** Draws each folder tile: frosted white with small icons of the apps inside. */
    @Composable
    fun Tiles(repo: AppRepository) {
        val icons = list.map { folder -> folder.id to folder.pkgs.mapNotNull { repo.visuals[it]?.tile }.take(6) }
        LaunchedEffect(icons) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            for ((id, minis) in icons) {
                val bmp = Bitmap.createBitmap(360, 216, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                paint.color = android.graphics.Color.argb(120, 255, 255, 255)
                c.drawRoundRect(RectF(0f, 0f, 360f, 216f), 44f, 44f, paint)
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
                p.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f), initialVelocity = 0f)
                close()
            } else {
                p.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 320f))
            }
        }
        val screen = LocalConfiguration.current
        val folder = list.firstOrNull { it.id == openId }
        backdrop.frosted?.let {
            Image(
                it, null,
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = p.value.coerceIn(0f, 1f)
                    scaleX = 1.18f - 0.18f * p.value
                    scaleY = 1.18f - 0.18f * p.value
                },
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f * p.value.coerceIn(0f, 1f))),
            contentAlignment = Alignment.Center,
        ) {
            val fade = Modifier.graphicsLayer { alpha = (p.value * 2f - 1f).coerceIn(0f, 1f) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(folder?.name ?: "Add to folder", fade, style = txt(Color.White, 30.sp, FontWeight.SemiBold))
                Spacer(Modifier.height(18.dp))
                Box {
                    Box(
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                val t = p.value
                                scaleX = 0.2f + 0.8f * t
                                scaleY = 0.2f + 0.8f * t
                                translationX = (fromX - screen.screenWidthDp / 2f).dp.toPx() * (1f - t)
                                translationY = (fromY - screen.screenHeightDp / 2f).dp.toPx() * (1f - t)
                                alpha = (t * 2f).coerceIn(0f, 1f)
                            }
                            .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(36.dp)),
                    )
                    Column(
                        Modifier.padding(24.dp).then(if (folder == null) fade else Modifier),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (folder == null) {
                            val names = list.map { it.name } + "New folder"
                            val start = (index / 6) * 6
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
                        } else {
                            // Nine apps to a page, three in a row.
                            val start = (index / 9) * 9
                            members(repo).drop(start).take(9).chunked(3).forEachIndexed { r, row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    row.forEachIndexed { i, app -> Cell(repo, app, index == start + r * 3 + i, r * 3 + i) { p.value } }
                                }
                            }
                        }
                    }
                }
                if (folder != null) {
                    Spacer(Modifier.height(12.dp))
                    BasicText("Hold OK to remove an app", fade, style = txt(Color.White.copy(alpha = 0.6f), 12.sp, FontWeight.Medium))
                }
            }
        }
    }

    /** One app: it flies from its mini place on the folder tile to its place in the grid. */
    @Composable
    private fun Cell(repo: AppRepository, app: AppEntry, on: Boolean, slot: Int, progress: () -> Float) {
        var center by remember { mutableStateOf<Offset?>(null) }
        val grow by animateFloatAsState(if (on) 1.14f else 1f, spring(dampingRatio = 0.65f, stiffness = 500f), label = "folderFocus")
        val shape = if (DockSettings.iconStyle < 3) Modifier.clip(TileShape) else Modifier
        // The first six have a mini icon on the folder tile; the rest come out of its middle.
        val miniX = if (slot < 6) (24f + (slot % 3) * 108f + 48f) / 360f - 0.5f else 0f
        val miniY = if (slot < 6) (36f + (slot / 3) * 80f + 29f) / 216f - 0.5f else 0f
        Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // This outer box never moves, so it measures where the icon ends up.
            Box(
                Modifier.width(132.dp).aspectRatio(5f / 3f).onGloballyPositioned {
                    val r = it.boundsInRoot()
                    center = r.center
                    if (on) selected = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val t = progress()
                        val end = center
                        val small = Metrics.TileW.toPx() * (96f / 360f) / 132.dp.toPx()
                        val size = small + (grow - small) * t
                        scaleX = size
                        scaleY = size
                        if (end != null) {
                            translationX = (fromX.dp.toPx() + miniX * Metrics.TileW.toPx() - end.x) * (1f - t)
                            translationY = (fromY.dp.toPx() + miniY * Metrics.TileH.toPx() - end.y) * (1f - t)
                        }
                        alpha = if (end == null) 0f else if (slot < 6) 1f else t.coerceIn(0f, 1f)
                    }.then(shape),
                ) {
                    repo.visuals[app.pkg]?.let { Image(it.tile, null, Modifier.fillMaxSize()) }
                }
            }
            Spacer(Modifier.height(10.dp))
            BasicText(
                app.label,
                Modifier.graphicsLayer { alpha = (progress() * 2f - 1f).coerceIn(0f, 1f) },
                style = txt(Color.White.copy(alpha = if (on) 1f else 0.7f), 13.sp, FontWeight.Medium),
                maxLines = 1,
            )
        }
        // Keep the launch position right when the selection moves.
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
