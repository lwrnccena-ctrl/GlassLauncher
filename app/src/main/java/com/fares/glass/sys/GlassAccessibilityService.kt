package com.fares.glass.sys

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.annotation.RequiresApi
import com.fares.glass.GlassOverlayService
import com.fares.glass.MainActivity
import com.fares.glass.ui.Recents
import java.util.concurrent.Executors

/**
 * Takes a picture of an app at the moment it is left (Home or Back), so the recent apps screen
 * shows what it really looked like. Nothing is captured in a loop, so videos don't stutter.
 */
class GlassAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile private var instance: GlassAccessibilityService? = null

        /** Home or Back was just pressed: keep a picture of the app as it looks right now. */
        fun captureNow() {
            val service = instance ?: return
            service.capture(service.current ?: return)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var current: String? = null
    private var keyboards: Set<String> = emptySet()

    // Windows drawn over an app: they don't change which app is in front.
    private val overApps = setOf(
        "android", "com.android.systemui", "com.google.android.gms", "com.google.android.katniss",
        "com.google.android.permissioncontroller", "com.android.permissioncontroller",
        "com.google.android.packageinstaller", "com.android.packageinstaller",
    )

    // One early picture, for apps that are left some other way than Home or Back.
    private val firstShot = Runnable { current?.let { capture(it) } }

    override fun onServiceConnected() {
        Recents.load(this)
        val input = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboards = input.inputMethodList.map { it.packageName }.toSet()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacks(firstShot)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in overApps || pkg in keyboards) return
        if (pkg == packageName) {
            // Only a Glass screen replaces the app; the Control Center overlay does not.
            if (event.className?.endsWith("Activity") == true) {
                current = null
                handler.removeCallbacks(firstShot)
            }
            return
        }
        if (pkg == current) return
        current = pkg
        handler.removeCallbacks(firstShot)
        handler.postDelayed(firstShot, 3000L)
    }

    private fun capture(pkg: String) {
        if (Build.VERSION.SDK_INT < 30) return
        if (pkg !in Recents.list || MainActivity.isForeground || GlassOverlayService.isShowing) return
        shoot(pkg)
    }

    @RequiresApi(30)
    private fun shoot(pkg: String) {
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val buffer = result.hardwareBuffer
                    try {
                        val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return
                        val soft = hardware.copy(Bitmap.Config.ARGB_8888, false)
                        hardware.recycle()
                        if (soft != null && !mostlyBlack(soft)) Screenshots.save(pkg, soft)
                    } catch (e: Exception) {
                        Log.w("Glass", "Screenshot failed", e)
                    } finally {
                        buffer.close()
                    }
                }

                override fun onFailure(errorCode: Int) {
                    Log.w("Glass", "Screenshot refused: $errorCode")
                }
            })
        } catch (e: Exception) {
            Log.w("Glass", "Can't take a screenshot", e)
        }
    }

    /** Apps that block screenshots (DRM video) give a black picture: keep the old one instead. */
    private fun mostlyBlack(bmp: Bitmap): Boolean {
        for (ix in 0 until 12) {
            for (iy in 0 until 8) {
                val p = bmp.getPixel((bmp.width - 1) * ix / 11, (bmp.height - 1) * iy / 7)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r + g + b > 24) return false
            }
        }
        return true
    }

    override fun onInterrupt() {}
}
