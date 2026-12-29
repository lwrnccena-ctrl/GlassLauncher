package com.fares.glass.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fares.glass.data.Weather

/** Shares the home screen's weather with the Control Center. */
object CcBridge {
    var weather by mutableStateOf<Weather?>(null)
    var openWeather by mutableStateOf(false)
}
