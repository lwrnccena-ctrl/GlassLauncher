package com.fares.glass.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** How strong and what colour the Control Center's glass tiles are. The overlay behind them is not touched. */
object TileGlass {
    private val tints = listOf(
        "None" to Color.White, "Blue" to Color(0xFF0A84FF), "Purple" to Color(0xFFBF5AF2),
        "Pink" to Color(0xFFFF375F), "Green" to Color(0xFF30D158), "Orange" to Color(0xFFFF9F0A),
    )
    /** 0 to 100 in steps of 10. 50 is the look from before this setting. */
    var strength by mutableIntStateOf(50); private set
    private var tint by mutableIntStateOf(0)
    val tintName get() = tints[tint].first
    val color get() = tints[tint].second

    /** Scales the highlights and the rim: 1 at the default. */
    val shine get() = 0.4f + strength * 0.012f

    fun fill(normal: Float): Color {
        val alpha = 0.04f + strength * 0.0024f + normal * 0.5f + if (tint == 0) 0f else 0.10f
        return androidx.compose.ui.graphics.lerp(Color.White, color, 0.7f).takeIf { tint != 0 }?.copy(alpha = alpha)
            ?: Color.White.copy(alpha = alpha)
    }

    /**
     * Liquid: a clearer wallpaper, bent at the rim. Frosted: a heavy, milky blur.
     * Lite, for weak TVs: the blurred picture with a tint and a rim, and fewer layers on top.
     * Clear: no picture or blur, the wallpaper shows straight through, as over a video wallpaper.
     */
    private var style by mutableIntStateOf(0)
    private val styles = listOf("Liquid", "Frosted", "Lite", "Clear")
    /** True for every style that draws the heavy blur without bending it. */
    val frosted get() = style == 1 || style == 2
    val lite get() = style == 2
    val clear get() = style == 3
    val styleName get() = styles[style]

    /** Solid panels instead of glass, for devices that can't keep up with it. */
    var reduce by mutableStateOf(false); private set

    /** Blur the wallpaper behind the Control Center and the long-press menu. Browsing apps and cards always blurs. */
    var wallpaperBlur by mutableStateOf(true); private set

    fun toggleWallpaperBlur(c: Context) {
        wallpaperBlur = !wallpaperBlur
        prefs(c).edit().putBoolean("wallpaperBlur", wallpaperBlur).apply()
    }

    fun toggleReduce(c: Context) {
        reduce = !reduce
        prefs(c).edit().putBoolean("reduce", reduce).apply()
    }

    fun toggleStyle(c: Context, step: Int = 1) {
        style = (style + step).mod(styles.size)
        prefs(c).edit().putInt("style", style).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("tile_glass", Context.MODE_PRIVATE)

    fun load(c: Context) {
        strength = prefs(c).getInt("strength", 50).coerceIn(0, 100)
        tint = prefs(c).getInt("tint", 0).coerceIn(0, tints.lastIndex)
        // Before there were three styles this was an on/off "frosted" setting.
        style = prefs(c).getInt("style", if (prefs(c).getBoolean("frosted", false)) 1 else 0).coerceIn(0, styles.lastIndex)
        reduce = prefs(c).getBoolean("reduce", false)
        wallpaperBlur = prefs(c).getBoolean("wallpaperBlur", true)
    }

    fun adjust(c: Context, dx: Int) {
        strength = (strength + dx * 10).coerceIn(0, 100)
        prefs(c).edit().putInt("strength", strength).apply()
    }

    fun nextTint(c: Context, step: Int = 1) {
        tint = (tint + step).mod(tints.size)
        prefs(c).edit().putInt("tint", tint).apply()
    }
}
