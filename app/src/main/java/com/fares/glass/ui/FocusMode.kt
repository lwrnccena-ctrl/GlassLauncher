package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fares.glass.sys.Notices

/**
 * Focus mode: no family chat pop-ups or sounds, no notification cards, the moving wallpaper stands still,
 * no lyrics or big cover, and no For you / Recommended / Continue watching rows.
 * Your own settings are not changed, so everything comes back when it is turned off.
 */
object FocusMode {
    var on by mutableStateOf(false)
        private set
    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_focus", Context.MODE_PRIVATE)
        prefs = p
        on = p.getBoolean("on", false)
    }

    fun toggle(context: Context) {
        load(context)
        on = !on
        prefs?.edit()?.putBoolean("on", on)?.apply()
        Notices.focusChanged(on)
        MediaRows.load(context)
    }
}
