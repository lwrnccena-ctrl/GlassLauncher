package com.fares.glass

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager

/** Phones only: TVs and tablets behave exactly as before. */
fun Context.isPhone(): Boolean =
    !packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) &&
        resources.configuration.smallestScreenWidthDp < 600

/** For the View screens (Live TV, chat): 540 dp high on a phone, the same proportions as on a TV. */
fun Context.tvScaled(): Context {
    if (!isPhone()) return this
    val dm = resources.displayMetrics
    val config = Configuration()
    config.densityDpi = minOf(dm.widthPixels, dm.heightPixels) * 160 / 540
    return createConfigurationContext(config)
}

/** Hides the system bars and draws beside the camera cutout. */
@Suppress("DEPRECATION")
fun Window.phoneFullScreen() {
    if (!context.isPhone()) return
    if (Build.VERSION.SDK_INT >= 28) {
        attributes = attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
    if (Build.VERSION.SDK_INT >= 30) {
        insetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.systemBars())
        }
    } else {
        decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
