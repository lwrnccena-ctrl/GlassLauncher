package com.fares.glass

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import java.io.File
import java.util.Date
import kotlin.system.exitProcess

/**
 * Crash guard. When Glass crashes, the error is saved to crash.txt and Glass is opened again,
 * so the TV does not fall back to the stock launcher.
 */
class GlassApp : Application() {

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) = activity.window.phoneFullScreen()
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        com.fares.glass.ui.TempUnit.load(this)
        com.fares.glass.ui.Greeting.load(this)
        com.fares.glass.ui.FocusMode.load(this)
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val restarted = runCatching { saveAndRestart(error) }.getOrDefault(false)
            // Crashing again and again: let Android handle it, instead of restarting forever.
            if (!restarted) system?.uncaughtException(thread, error)
            else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    private fun saveAndRestart(error: Throwable): Boolean {
        Log.e("GlassCrash", "Glass crashed", error)
        runCatching {
            val file = File(getExternalFilesDir(null) ?: filesDir, "crash.txt")
            if (file.length() > 200_000) file.delete()
            file.appendText("---- ${Date()} ----\n${Log.getStackTraceString(error)}\n")
        }
        val prefs = getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val recent = prefs.getString("times", "").orEmpty().split(",")
            .mapNotNull { it.toLongOrNull() }.filter { now - it < 60_000L }
        if (recent.size >= 3) return false
        prefs.edit().putString("times", (recent + now).joinToString(",")).commit()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return true
    }
}
