package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Where the parts of the home screen sit. Each part can be moved from its normal place (Control Center >
 * Personalization > Layout): the arrow keys (or a finger) move it, OK saves. The offsets are in dp and are saved.
 */
object LayoutSettings {
    const val COUNT = 4
    val Names = listOf("Clock", "Top bar", "Verse", "Music card")

    private val dxs = mutableStateListOf(0f, 0f, 0f, 0f)
    private val dys = mutableStateListOf(0f, 0f, 0f, 0f)

    /** The part that is being moved right now (-1 = none). */
    var editing by mutableIntStateOf(-1)
        private set

    /** Where each part is on the screen right now (px), so a finger can pick the part it touches. */
    private val bounds = arrayOfNulls<Rect>(COUNT)

    /** Drives the little wiggle of the parts that can be moved (like the icons on a phone). */
    var wiggle by mutableFloatStateOf(0f)

    fun setBounds(i: Int, r: Rect) {
        bounds[i] = r
    }

    private fun present(i: Int) = bounds[i]?.let { it.width > 8f && it.height > 8f } == true

    /** The part under [p] (px), or -1. */
    fun hit(p: Offset): Int {
        for (i in COUNT - 1 downTo 0) {
            val r = bounds[i] ?: continue
            if (present(i) && r.inflate(24f).contains(p)) return i
        }
        return -1
    }

    fun select(i: Int) {
        if (editing >= 0 && i in 0 until COUNT) editing = i
    }

    /** OK on the remote: the next part that is on the screen. */
    fun selectNext() {
        if (editing < 0) return
        for (k in 1..COUNT) {
            val j = (editing + k) % COUNT
            if (present(j)) {
                editing = j
                return
            }
        }
    }

    // ---- The icons of the top bar (0 Wi-Fi, 1 Bluetooth, 2 TV input; Settings (3) always stays) ----

    val IconNames = listOf("Wi-Fi", "Bluetooth", "TV input", "Settings")
    private val hiddenIcons = mutableStateListOf(false, false, false, false)

    fun isIconHidden(i: Int) = i in 0..2 && hiddenIcons[i]

    fun setIconHidden(i: Int, hidden: Boolean) {
        if (i !in 0..2) return
        hiddenIcons[i] = hidden
        save()
    }

    fun toggleIcon(i: Int) = setIconHidden(i, !isIconHidden(i))

    /** The first icon that is showing. */
    fun firstIcon(): Int = order().first { !isIconHidden(it) }

    /** Left to right as drawn. Ask AI (4) sits just before Settings (3). */
    private fun order() = if (AskAi.on) listOf(0, 1, 2, 4, 3) else listOf(0, 1, 2, 3)

    /** The next icon that is showing from [from] in direction [dir] (+1 / -1), or [from] when there is none. */
    fun nextIcon(from: Int, dir: Int): Int {
        val icons = order()
        var j = icons.indexOf(from) + dir
        while (j in icons.indices) {
            if (!isIconHidden(icons[j])) return icons[j]
            j += dir
        }
        return from
    }

    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_layout", Context.MODE_PRIVATE)
        prefs = p
        for (i in 0 until COUNT) {
            dxs[i] = p.getFloat("dx$i", 0f)
            dys[i] = p.getFloat("dy$i", 0f)
        }
        for (i in 0..2) hiddenIcons[i] = p.getBoolean("hide$i", false)
    }

    private fun save() {
        val e = prefs?.edit() ?: return
        for (i in 0 until COUNT) e.putFloat("dx$i", dxs[i]).putFloat("dy$i", dys[i])
        for (i in 0..2) e.putBoolean("hide$i", hiddenIcons[i])
        e.apply()
    }

    fun dx(i: Int) = dxs[i]
    fun dy(i: Int) = dys[i]

    fun begin(i: Int) {
        editing = i
    }

    fun move(ddx: Float, ddy: Float) {
        val i = editing
        if (i < 0) return
        dxs[i] = (dxs[i] + ddx).coerceIn(-900f, 900f)
        dys[i] = (dys[i] + ddy).coerceIn(-500f, 500f)
    }

    fun finish() {
        editing = -1
        save()
    }

    fun reset() {
        for (i in 0 until COUNT) {
            dxs[i] = 0f
            dys[i] = 0f
        }
        editing = -1
        save()
    }

    fun isMoved(i: Int) = dxs[i] != 0f || dys[i] != 0f

    fun summary(): String = if ((0 until COUNT).any { isMoved(it) }) "Custom" else "Default"
}

/**
 * Puts a part of the home screen where the layout settings say. While the layout is being edited every part that can
 * be moved wiggles and has a thin outline, and the selected one is still and has a bright outline.
 */
fun Modifier.layoutSlot(i: Int): Modifier =
    offset { IntOffset(LayoutSettings.dx(i).dp.roundToPx(), LayoutSettings.dy(i).dp.roundToPx()) }
        .onGloballyPositioned { LayoutSettings.setBounds(i, it.boundsInRoot()) }
        .graphicsLayer {
            val e = LayoutSettings.editing
            if (e >= 0 && e != i) rotationZ = kotlin.math.sin(LayoutSettings.wiggle + i * 1.7f) * 1.1f
        }
        .drawBehind {
            val e = LayoutSettings.editing
            if (e >= 0) {
                drawRoundRect(
                    color = Color.White.copy(alpha = if (e == i) 1f else 0.35f),
                    topLeft = Offset(-10.dp.toPx(), -6.dp.toPx()),
                    size = Size(size.width + 20.dp.toPx(), size.height + 12.dp.toPx()),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(if (e == i) 2.5.dp.toPx() else 1.5.dp.toPx()),
                )
            }
        }
