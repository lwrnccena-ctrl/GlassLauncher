package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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

    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_layout", Context.MODE_PRIVATE)
        prefs = p
        for (i in 0 until COUNT) {
            dxs[i] = p.getFloat("dx$i", 0f)
            dys[i] = p.getFloat("dy$i", 0f)
        }
    }

    private fun save() {
        val e = prefs?.edit() ?: return
        for (i in 0 until COUNT) e.putFloat("dx$i", dxs[i]).putFloat("dy$i", dys[i])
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

/** Puts a part of the home screen where the layout settings say, and outlines it while it is being moved. */
fun Modifier.layoutSlot(i: Int): Modifier =
    offset { IntOffset(LayoutSettings.dx(i).dp.roundToPx(), LayoutSettings.dy(i).dp.roundToPx()) }
        .then(
            if (LayoutSettings.editing != i) Modifier else Modifier.drawBehind {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(-10.dp.toPx(), -6.dp.toPx()),
                    size = Size(size.width + 20.dp.toPx(), size.height + 12.dp.toPx()),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(2.dp.toPx()),
                )
            },
        )
