package com.vclwrnz.tongitstv.game

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How much the game draws. HIGH: every shadow, glow and moving decoration. LOW: lighter shadows and a still menu, smoother on a weak TV. */
enum class GraphicsLevel { LOW, HIGH }

/** House rules you can switch on or off in the settings page (saved between launches). Everything is on by default. */
object GameSettings {
    private var prefs: SharedPreferences? = null

    /** On: you can't discard a card that fits a meld on the table (it has to be sapawed). Off: you can. */
    var mandatorySapaw by mutableStateOf(true)
        private set
    /** On: the opponents react during play (short lines in a bubble, and out loud if Speech is on). Off: they stay quiet. */
    var interaction by mutableStateOf(true)
        private set
    /** On: every ace you keep is paid by each opponent. */
    var aceBonus by mutableStateOf(true)
        private set
    /** On: every king you keep is paid by each opponent. */
    var kingBonus by mutableStateOf(true)
        private set
    /** On: every four of a kind kept in hand is paid by each opponent. */
    var quadBonus by mutableStateOf(true)
        private set
    /** The graphics level (HIGH by default). */
    var graphics by mutableStateOf(GraphicsLevel.HIGH)
        private set
    /** Master volume 0..1: the menu music, the opponents' voices and the sound effects all follow it. */
    var masterVolume by mutableStateOf(1f)
        private set
    /** Sound effects volume 0..1 (the card sounds, win and lose clips), on top of the master volume. */
    var sfxVolume by mutableStateOf(1f)
        private set
    /** Which mascot stands on the menu pages: "elisabeth" or "rose" (Settings > Display). */
    var mascot by mutableStateOf("elisabeth")
        private set
    /** True on LOW. Read it anywhere in the UI: it updates the screen when the level changes. */
    val lowGraphics: Boolean get() = graphics == GraphicsLevel.LOW

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("tongits", Context.MODE_PRIVATE)
        prefs = p
        interaction = p.getBoolean("set_interaction", true)
        mandatorySapaw = p.getBoolean("set_sapaw", true)
        aceBonus = p.getBoolean("set_ace", true)
        kingBonus = p.getBoolean("set_king", true)
        quadBonus = p.getBoolean("set_quad", true)
        graphics = if (p.getBoolean("set_low_gfx", false)) GraphicsLevel.LOW else GraphicsLevel.HIGH
        masterVolume = p.getFloat("set_volume", 1f).coerceIn(0f, 1f)
        sfxVolume = p.getFloat("set_sfx", 1f).coerceIn(0f, 1f)
        mascot = p.getString("set_mascot", "elisabeth") ?: "elisabeth"
    }

    fun updateInteraction(v: Boolean) { interaction = v; prefs?.edit()?.putBoolean("set_interaction", v)?.apply() }
    fun updateMandatorySapaw(v: Boolean) { mandatorySapaw = v; prefs?.edit()?.putBoolean("set_sapaw", v)?.apply() }
    fun updateAceBonus(v: Boolean) { aceBonus = v; prefs?.edit()?.putBoolean("set_ace", v)?.apply() }
    fun updateKingBonus(v: Boolean) { kingBonus = v; prefs?.edit()?.putBoolean("set_king", v)?.apply() }
    fun updateQuadBonus(v: Boolean) { quadBonus = v; prefs?.edit()?.putBoolean("set_quad", v)?.apply() }
    fun updateVolume(v: Float) { masterVolume = v.coerceIn(0f, 1f); prefs?.edit()?.putFloat("set_volume", masterVolume)?.apply() }
    fun updateSfx(v: Float) { sfxVolume = v.coerceIn(0f, 1f); prefs?.edit()?.putFloat("set_sfx", sfxVolume)?.apply() }
    fun updateMascot(v: String) { mascot = v; prefs?.edit()?.putString("set_mascot", v)?.apply() }
    fun updateGraphics(v: GraphicsLevel) { graphics = v; prefs?.edit()?.putBoolean("set_low_gfx", v == GraphicsLevel.LOW)?.apply() }
}
