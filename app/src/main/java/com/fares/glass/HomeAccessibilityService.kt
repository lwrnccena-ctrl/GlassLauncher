package com.fares.glass

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.fares.glass.sys.GlassAccessibilityService

/** Set to true to bring the idle screensaver back. */
private const val ENABLE_IDLE_SAVER = false

/** How long with no remote press before the screensaver starts over another app (5 minutes). */
private const val IDLE_MS = 5 * 60_000L

/** The service counts as "just booted" when it starts this soon after power on. */
private const val BOOT_WINDOW_MS = 5 * 60_000L

class HomeAccessibilityService : AccessibilityService() {

    private val stockLaunchers = setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.amazon.tv.launcher",
        "com.amazon.firelauncher",
        "com.android.tv.launcher"
    )

    // While one of these is on screen, ignore stock launcher refreshes
    private val settingsPackages = setOf(
        "com.android.tv.settings",
        "com.android.settings",
        "com.google.android.tvsettings",
        "com.android.captiveportallogin",
        "com.google.android.captiveportallogin",
        "com.android.networkstack"
    )

    private val musicApps = setOf(
        "com.spotify.tv.android",
        "com.google.android.youtube.tvmusic",
        "com.apple.android.music"
    )

    // System windows (warnings, dialogs, panels). They are never "the app in front".
    private val ignoredPackages = setOf(
        "com.android.systemui", "android", "com.google.android.gms", "com.google.android.tvrecommendations",
        "com.google.android.katniss", "com.google.android.packageinstaller", "com.android.packageinstaller",
        "com.google.android.permissioncontroller", "com.android.permissioncontroller",
    )

    // A window of the stock launcher with one of these words in its class name is a popup, a side panel
    // or a dialog (notifications, "No internet connection", "Storage space running out", the input
    // picker...), not the Home screen.
    private val popupWords = listOf(
        "dialog", "popup", "panel", "notification", "toast", "alert", "overlay", "sidepanel", "banner",
        "snackbar", "menu", "search", "voice", "assist", "input", "settings", "network", "storage", "wifi",
    )

    // How long after a system window (warning, dialog...) we ignore stock launcher windows.
    private val SYSTEM_QUIET_MS = 4_000L
    private var lastSystemWindow = 0L

    // The real Home activities of the TV (stock launchers), found once from the system.
    private var homeClasses: Set<String>? = null

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunch = 0L
    private var lastInput = SystemClock.elapsedRealtime()
    private var foregroundPkg = ""
    private var saverStarted = false

    private val idleCheck = object : Runnable {
        override fun run() {
            checkIdle()
            handler.postDelayed(this, 5_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        FamilyChat.start(this)
        UpdateChecker.watch(this)
        lastInput = SystemClock.elapsedRealtime()
        handler.removeCallbacks(idleCheck)
        if (ENABLE_IDLE_SAVER) handler.postDelayed(idleCheck, 5_000L)
        openAfterBoot()
    }

    /**
     * After a full power off, the stock launcher can be on screen before this service starts, so no window
     * event arrives for it. Right after a boot, Glass is opened a few times, unless an app is already in front.
     */
    private fun openAfterBoot() {
        if (SystemClock.elapsedRealtime() > BOOT_WINDOW_MS) return
        for (delay in longArrayOf(500L, 4_000L, 10_000L, 20_000L)) {
            handler.postDelayed({
                if (foregroundPkg.isEmpty() || foregroundPkg == packageName) launchGlass(screensaver = false)
            }, delay)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        lastInput = SystemClock.elapsedRealtime()
        saverStarted = false

        if (FamilyBanner.onKey(this, event)) return true
        // Keep a picture of the app exactly as it looks when it is left.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            (event.keyCode == KeyEvent.KEYCODE_HOME || event.keyCode == KeyEvent.KEYCODE_BACK)
        ) {
            GlassAccessibilityService.captureNow()
        }
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_UP && event.eventTime - event.downTime < 500) {
            launchGlass(screensaver = false)
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        Log.d("GlassHome", "window: $pkg (foreground=$foregroundPkg)")

        if (pkg in ignoredPackages) {
            // A warning or dialog from the system (no internet, storage space running out...). When it closes,
            // the stock launcher can send a window event too: that must not throw the open app back to Home.
            lastSystemWindow = SystemClock.elapsedRealtime()
            return
        }

        if (pkg in stockLaunchers) {
            // Ignore launcher refreshes (e.g. after joining Wi-Fi) while in Settings
            if (foregroundPkg in settingsPackages) return
            if (!isRealHome(pkg, event.className?.toString())) return
            // Right after a system warning the launcher only repaints itself: stay in the app.
            if (SystemClock.elapsedRealtime() - lastSystemWindow < SYSTEM_QUIET_MS && foregroundPkg.isNotEmpty() && foregroundPkg != packageName) return
            launchGlass(screensaver = false)
            return
        }
        if (pkg !in ignoredPackages) foregroundPkg = pkg
    }

    /** True only for the Home screen itself, not for a popup or panel that the stock launcher shows. */
    private fun isRealHome(pkg: String, cls: String?): Boolean {
        if (cls.isNullOrEmpty()) return false
        val lower = cls.lowercase()
        if (popupWords.any { it in lower }) return false
        val known = homeClasses ?: findHomeClasses().also { homeClasses = it }
        // A Home activity the system lists, or any other screen (class name ends in "Activity").
        return cls in known || lower.endsWith("activity")
    }

    private fun findHomeClasses(): Set<String> = try {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.queryIntentActivities(home, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { it.activityInfo.name }
            .toSet()
    } catch (e: Exception) {
        emptySet()
    }

    private fun checkIdle() {
        if (saverStarted) return
        if (foregroundPkg.isEmpty() || foregroundPkg == packageName) return
        if (SystemClock.elapsedRealtime() - lastInput < IDLE_MS) return

        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.isMusicActive && foregroundPkg !in musicApps) return

        saverStarted = true
        launchGlass(screensaver = true)
    }

    private fun launchGlass(screensaver: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < 600) return
        lastLaunch = now

        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra("screensaver", screensaver)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
        )
    }

    override fun onInterrupt() {}
}
