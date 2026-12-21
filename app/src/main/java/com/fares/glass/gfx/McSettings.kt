package com.fares.glass.gfx

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Remembers whether the "Auto" slot shows the Ambient Minecraft (true) instead of the living room with the TV.
 * Like the Desk wallpaper it follows the time of day and the rain. See DeskSettings for the same idea.
 */
object McSettings {
    var valley by mutableStateOf(false)
        private set

    /** The Ambient Minecraft picture now on screen, so the lake is only animated on that one. */
    var shown by mutableStateOf<Any?>(null)

    var raining by mutableStateOf(false)

    private fun prefs(context: Context) = context.getSharedPreferences("glass_wallpaper", Context.MODE_PRIVATE)

    fun load(context: Context) {
        valley = prefs(context).getBoolean("valley", false)
    }

    fun set(context: Context, value: Boolean) {
        valley = value
        prefs(context).edit().putBoolean("valley", value).apply()
    }
}
