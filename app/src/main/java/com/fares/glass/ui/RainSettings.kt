package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * The rain that falls on the glass of the dock and the apps when it rains (Control Center > Personalization >
 * Animations): off, or three strengths. Saved. (The rain is only a picture, there is no sound.)
 */
object RainSettings {
    val Labels = listOf("Off", "Light", "Medium", "Full")

    /** 0 = off, 1 = light, 2 = medium, 3 = full (the way it was before). */
    var level by mutableIntStateOf(3)
        private set

    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_rain", Context.MODE_PRIVATE)
        prefs = p
        level = p.getInt("level", 3).coerceIn(0, 3)
    }

    fun cycle() {
        level = (level + 1) % 4
        prefs?.edit()?.putInt("level", level)?.apply()
    }

    /** The on/off switch in Toggle features. On brings back the full rain. */
    fun toggle() {
        level = if (level == 0) 3 else 0
        prefs?.edit()?.putInt("level", level)?.apply()
    }

    val strength: Float get() = when (level) { 1 -> 0.3f; 2 -> 0.6f; else -> 1f }

    fun label(): String = Labels[level]
}
