package com.fares.glass.gfx

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Simple mode (depth wallpaper) switch. [reload] changes whenever the pictures should be read again. */
object DepthSettings {
    private const val PREFS = "glass_depth"
    private const val KEY_ON = "on"

    var on by mutableStateOf(false)
        private set

    var reload by mutableIntStateOf(0)
        private set

    var sunArc by mutableStateOf(true)
        private set
    /** 0 small, 1 medium, 2 large. */
    var size by mutableIntStateOf(1)
        private set
    /** The same glass styles as the dock and Control Center (index in [GLASS_NAMES]); used by the Classic digits. */
    var glass by mutableIntStateOf(1)
        private set
    /** A ClockStyle number, or -1 to follow Settings > Clock. */
    var style by mutableIntStateOf(-1)
        private set

    /** How far the clock was moved from its usual place, in dp. */
    var clockX by mutableFloatStateOf(0f)
        private set
    var clockY by mutableFloatStateOf(0f)
        private set
    /** True while the arrows are moving the clock on the home screen. */
    var moving by mutableStateOf(false)
        private set
    private var before = 0f to 0f

    fun beginMove() {
        before = clockX to clockY
        moving = true
    }

    fun move(dx: Float, dy: Float) {
        clockX = (clockX + dx).coerceIn(-340f, 340f)
        clockY = (clockY + dy).coerceIn(-30f, 330f)
    }

    fun resetPosition() {
        clockX = 0f
        clockY = 0f
    }

    /** [keep] = false puts the clock back where it was. */
    fun endMove(context: Context, keep: Boolean) {
        if (!keep) {
            clockX = before.first
            clockY = before.second
        }
        moving = false
        edit(context).putFloat("clockX", clockX).putFloat("clockY", clockY).apply()
    }

    val SIZE_NAMES = listOf("Small", "Medium", "Large")
    val GLASS_NAMES = listOf("Liquid", "Frosted", "Lite", "Clear")

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        on = p.getBoolean(KEY_ON, false)
        sunArc = p.getBoolean("sunArc", true)
        size = p.getInt("size", 1).coerceIn(0, SIZE_NAMES.lastIndex)
        glass = p.getInt("glassStyle", 1).coerceIn(0, GLASS_NAMES.lastIndex)
        style = p.getInt("style", -1)
        clockX = p.getFloat("clockX", 0f)
        clockY = p.getFloat("clockY", 0f)
    }

    private fun edit(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()

    fun toggleSunArc(context: Context) {
        sunArc = !sunArc
        edit(context).putBoolean("sunArc", sunArc).apply()
    }

    fun stepSize(context: Context, by: Int) {
        size = (size + by).mod(SIZE_NAMES.size)
        edit(context).putInt("size", size).apply()
    }

    fun stepGlass(context: Context, by: Int) {
        glass = (glass + by).mod(GLASS_NAMES.size)
        edit(context).putInt("glassStyle", glass).apply()
    }

    /** [count] is the number of clock styles; -1 (same as Clock) is one more choice. */
    fun stepStyle(context: Context, by: Int, count: Int) {
        style = (style + 1 + by).mod(count + 1) - 1
        edit(context).putInt("style", style).apply()
    }

    fun set(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, value).apply()
        on = value
        // Turning it on re-reads the pictures, so a photo that was just replaced shows up.
        if (value) reload++
    }

    /** Call after the pictures in Glass/depth/ have changed. */
    fun requestReload() {
        reload++
    }
}
