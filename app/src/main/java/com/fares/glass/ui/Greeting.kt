package com.fares.glass.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The "Good evening, ..." line above the home screen clock. On unless switched off in Settings. */
object Greeting {
    var on by mutableStateOf(true)
        private set

    fun load(context: Context) {
        on = context.getSharedPreferences("glass_greeting", Context.MODE_PRIVATE).getBoolean("on", true)
    }

    fun toggle(context: Context) {
        on = !on
        context.getSharedPreferences("glass_greeting", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }
}
