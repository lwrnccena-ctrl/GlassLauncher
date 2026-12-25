package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fares.glass.sys.Screenshots

/** The apps opened from Glass, newest first (saved), and the state of the recent apps screen. */
object Recents {
    private const val MAX = 8

    private var showing by mutableStateOf(false)

    /** The app whose card is flying away (Up was pressed), or null. */
    var closing by mutableStateOf<String?>(null)

    /** True right after an app was opened from a card: the switcher is dropped at once, with no animation. */
    var hidden by mutableStateOf(false)
        private set

    private var launching = false
    private var ticket = 0

    /** True while the recent apps screen is on screen. */
    var open: Boolean
        get() = showing
        set(value) {
            if (value) {
                hidden = false
                closing = null
                launching = false
            }
            RecentsMotion.opening = null
            showing = value
        }

    var list by mutableStateOf<List<String>>(emptyList())
        private set

    private var prefs: SharedPreferences? = null

    /** An app is about to be started from its card. */
    fun beginLaunch(): Int {
        launching = true
        return ++ticket
    }

    /** The app now covers the screen: Back or Home from it lands on the home screen. */
    fun closeAfterLaunch() {
        if (!launching) return
        launching = false
        hidden = true
        showing = false
        RecentsMotion.opening = null
    }

    /** The app never came to the front: don't stay stuck on its card. */
    fun giveUp(started: Int) {
        if (started == ticket) closeAfterLaunch()
    }

    fun settle() {
        hidden = false
    }

    /** Reads the saved list (only the first call does anything). */
    fun load(context: Context) {
        if (prefs != null) return
        Screenshots.init(context)
        val p = context.applicationContext.getSharedPreferences("glass_recents", Context.MODE_PRIVATE)
        prefs = p
        list = p.getString("apps", "").orEmpty().split(",").filter { it.isNotBlank() }
    }

    /** An app was opened: it goes to the front. */
    fun push(pkg: String) {
        if (pkg.isBlank()) return
        val dropped = list.filter { it != pkg }.drop(MAX - 1)
        list = (listOf(pkg) + list.filter { it != pkg }).take(MAX)
        dropped.forEach(Screenshots::remove)
        save()
    }

    fun remove(pkg: String) {
        list = list.filter { it != pkg }
        Screenshots.remove(pkg)
        save()
    }

    private fun save() {
        prefs?.edit()?.putString("apps", list.joinToString(","))?.apply()
    }
}
