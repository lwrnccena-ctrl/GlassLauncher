package com.fares.glass.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** Celsius or Fahrenheit, everywhere the weather is shown. The forecast itself is always in Celsius. */
object TempUnit {
    var fahrenheit by mutableStateOf(false)
        private set

    fun load(context: Context) {
        fahrenheit = context.getSharedPreferences("glass_temp", Context.MODE_PRIVATE).getBoolean("f", false)
    }

    fun toggle(context: Context) {
        fahrenheit = !fahrenheit
        context.getSharedPreferences("glass_temp", Context.MODE_PRIVATE).edit().putBoolean("f", fahrenheit).apply()
    }

    fun value(celsius: Number): Int =
        if (fahrenheit) (celsius.toDouble() * 9 / 5 + 32).roundToInt() else celsius.toDouble().roundToInt()

    val symbol: String get() = if (fahrenheit) "\u00B0F" else "\u00B0C"
}
