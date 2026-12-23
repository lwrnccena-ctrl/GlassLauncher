package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * How the home-screen clock looks (Control Center > Personalization > Clock): size, color, font, weight,
 * date, seconds and 12/24 hour. The STYLE itself (classic, analog, flip...) is saved by AppRepository.
 * Everything here is saved, so it stays as you set it after a restart.
 */
object ClockSettings {
    /** Number of rows under the style tiles (see [cycle] and [rows]). */
    const val ROWS = 12

    /** Clock size: 0 small, 1 medium, 2 large, 3 extra large. */
    var size by mutableIntStateOf(1)
        private set

    /** Index in the color list below. */
    var color by mutableIntStateOf(0)
        private set

    /** 0 = the Glass font (Inter), 1 = serif, 2 = monospace, 3 = your imported font. */
    var font by mutableIntStateOf(0)
        private set

    /** 0 regular, 1 medium, 2 bold. */
    var weight by mutableIntStateOf(2)
        private set

    var showDate by mutableStateOf(true)
        private set

    var seconds by mutableStateOf(false)
        private set

    /** 0 = follow the TV's setting, 1 = 12-hour, 2 = 24-hour. */
    var hours by mutableIntStateOf(0)
        private set

    /** What the clock block does when the app drawer opens: 0 = sinks back (smaller) under the apps and grows back, 1 = only fades. */
    var drawerAnim by mutableIntStateOf(0)
        private set

    /** Shadow behind the clock: 0 off, 1 light, 2 normal, 3 strong, 4 extra strong. */
    var shadow by mutableIntStateOf(2)
        private set

    /** How bright the clock is: 0 = 100%, 1 = 80%, 2 = 60%, 3 = 40%. */
    var luminance by mutableIntStateOf(0)
        private set

    val brightness: Float get() = listOf(1f, 0.8f, 0.6f, 0.4f)[luminance]

    /** A thin dark outline around every part of the clock. */
    var outline by mutableStateOf(false)
        private set

    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_clock", Context.MODE_PRIVATE)
        prefs = p
        size = p.getInt("size", 1).coerceIn(0, 3)
        color = p.getInt("color", 0).coerceIn(0, ColorNames.lastIndex)
        font = p.getInt("font", 0).coerceIn(0, 3)
        weight = p.getInt("weight", 2).coerceIn(0, 2)
        showDate = p.getBoolean("showDate", true)
        seconds = p.getBoolean("seconds", false)
        hours = p.getInt("hours", 0).coerceIn(0, 2)
        drawerAnim = p.getInt("drawerAnim", 0).coerceIn(0, 1)
        shadow = p.getInt("shadow", 2).coerceIn(0, 4)
        luminance = p.getInt("luminance", 0).coerceIn(0, 3)
        outline = p.getBoolean("outline", false)
    }

    private fun save() {
        prefs?.edit()
            ?.putInt("size", size)?.putInt("color", color)?.putInt("font", font)?.putInt("weight", weight)
            ?.putBoolean("showDate", showDate)?.putBoolean("seconds", seconds)?.putInt("hours", hours)?.putInt("drawerAnim", drawerAnim)
            ?.putInt("shadow", shadow)?.putInt("luminance", luminance)?.putBoolean("outline", outline)
            ?.apply()
    }

    /** How much bigger or smaller than normal the clock is drawn. */
    val scale: Float get() = when (size) { 0 -> 0.8f; 2 -> 1.3f; 3 -> 1.6f; else -> 1f }

    fun use24(context: Context): Boolean = when (hours) {
        1 -> false
        2 -> true
        else -> android.text.format.DateFormat.is24HourFormat(context)
    }

    // ---- Colors: the main color of the digits, and a second color for the minutes, hands, rings, glow ----

    val ColorNames = listOf("White", "Sky", "Mint", "Peach", "Rose", "Gold", "Aurora", "Light glass", "Frosted glass", "Blend")

    private val Inks = listOf(
        Color.White, Color(0xFFBFE3FF), Color(0xFFCFF7E4), Color(0xFFFFDCC8), Color(0xFFFFD0E4), Color(0xFFFFF0B8), Color(0xFFE9DEFF),
        Color.White, Color.White, Color.White,
    )
    private val Accents = listOf(
        Color(0xFFD9C8FF), Color(0xFF6CB8FF), Color(0xFF5FE0A8), Color(0xFFFF9A6B), Color(0xFFFF6FAE), Color(0xFFFFC93D), Color(0xFFB59CFF),
        Color(0xFFD9C8FF), Color(0xFFFFFFFF), Color(0xFFD9C8FF),
    )

    fun ink(i: Int = color): Color = Inks[i.coerceIn(0, Inks.lastIndex)]
    fun accent(i: Int = color): Color = Accents[i.coerceIn(0, Accents.lastIndex)]

    /** The last color is a gradient (Aurora) instead of one flat color. */
    val isAurora: Boolean get() = color == 6

    /** 0 = a normal color, 1 = light glass, 2 = frosted glass, 3 = blend (the digits mix with the wallpaper behind them). */
    val material: Int get() = when (color) { 7 -> 1; 8 -> 2; 9 -> 3; else -> 0 }

    // ---- The settings rows ----

    /** OK on row [index] of the settings under the style tiles. */
    fun cycle(index: Int) {
        when (index) {
            0 -> size = (size + 1) % 4
            1 -> color = (color + 1) % ColorNames.size
            2 -> font = (font + 1) % 4
            3 -> weight = (weight + 1) % 3
            4 -> showDate = !showDate
            5 -> seconds = !seconds
            6 -> hours = (hours + 1) % 3
            7 -> drawerAnim = (drawerAnim + 1) % 2
            8 -> shadow = (shadow + 1) % 5
            9 -> luminance = (luminance + 1) % 4
            10 -> outline = !outline
            else -> {
                size = 1; color = 0; font = 0; weight = 2; showDate = true; seconds = false; hours = 0; drawerAnim = 0
                shadow = 2; luminance = 0; outline = false
            }
        }
        save()
    }

    /** Title and value of every row, in the order of [cycle]. */
    fun rows(): List<Pair<String, String>> = listOf(
        "Size" to listOf("Small", "Medium", "Large", "Extra large")[size],
        "Color" to ColorNames[color],
        "Font" to listOf("Glass", "Serif", "Mono", if (Typo.importedFamily != null) "Imported" else "Imported (none yet)")[font],
        "Weight" to listOf("Regular", "Medium", "Bold")[weight],
        "Date" to if (showDate) "On" else "Off",
        "Seconds" to if (seconds) "On" else "Off",
        "Time format" to listOf("System", "12-hour", "24-hour")[hours],
        "Drawer animation" to listOf("Stack under", "Fade only")[drawerAnim],
        "Shadow strength" to listOf("Off", "Light", "Normal", "Strong", "Extra strong")[shadow],
        "Luminance" to listOf("100%", "80%", "60%", "40%")[luminance],
        "Outline" to if (outline) "On" else "Off",
        "Reset clock" to "OK",
    )
}
