package com.fares.glass.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** On/off switches of the home screen. They are saved, so they stay as you set them after a restart. */
object Features {
    private var verseSaved by mutableStateOf(true)
    val verse get() = verseSaved && !HeroWallpaper.on
    private var musicSaved by mutableStateOf(true)
    val music get() = musicSaved && !HeroWallpaper.on
    private var lyricsSaved by mutableStateOf(true)
    val lyrics get() = lyricsSaved && !HeroWallpaper.on
    var weather by mutableStateOf(true)
        private set
    /** Notifications and the update message on the TV of the living-room wallpaper (when no lyrics are shown). */
    private var tvNoticesSaved by mutableStateOf(true)
    val tvNotices get() = tvNoticesSaved && !HeroWallpaper.on
    /** The time and date under the greeting (the greeting itself always stays). */
    private var clockSaved by mutableStateOf(true)
    val clock get() = clockSaved && !HeroWallpaper.on

    private var prefs: SharedPreferences? = null

    /** Reads the saved values (only the first call does anything). */
    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("glass_features", Context.MODE_PRIVATE)
        prefs = p
        HeroWallpaper.load(context.applicationContext)
        verseSaved = p.getBoolean("verse", true)
        musicSaved = p.getBoolean("music", true)
        lyricsSaved = p.getBoolean("lyrics", true)
        weather = p.getBoolean("weather", true)
        clockSaved = p.getBoolean("clock", true)
        tvNoticesSaved = p.getBoolean("tvNotices", true)
    }

    fun toggleVerse() {
        verseSaved = !verseSaved
        prefs?.edit()?.putBoolean("verse", verseSaved)?.apply()
    }

    fun toggleMusic() {
        musicSaved = !musicSaved
        prefs?.edit()?.putBoolean("music", musicSaved)?.apply()
    }

    fun toggleLyrics() {
        lyricsSaved = !lyricsSaved
        prefs?.edit()?.putBoolean("lyrics", lyricsSaved)?.apply()
    }

    fun toggleWeather() {
        weather = !weather
        prefs?.edit()?.putBoolean("weather", weather)?.apply()
    }

    fun toggleTvNotices() {
        tvNoticesSaved = !tvNoticesSaved
        prefs?.edit()?.putBoolean("tvNotices", tvNoticesSaved)?.apply()
    }

    fun toggleClock() {
        clockSaved = !clockSaved
        prefs?.edit()?.putBoolean("clock", clockSaved)?.apply()
    }
}
