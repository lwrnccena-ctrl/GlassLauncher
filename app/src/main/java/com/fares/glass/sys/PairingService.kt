package com.fares.glass.sys

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import kotlinx.coroutines.*

/**
 * Reads the pairing code and port from the Settings pairing box, so nothing has to be typed.
 * It only acts for 3 minutes after "Pair automatically" is pressed, and only on Settings screens.
 */
class PairingService : AccessibilityService() {
    companion object {
        @Volatile private var until = 0L
        fun arm() { until = SystemClock.elapsedRealtime() + 180_000 }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var busy = false

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (busy || SystemClock.elapsedRealtime() > until) return
        val texts = ArrayList<String>()
        read(rootInActiveWindow ?: return, texts)
        val code = texts.map { it.trim() }.firstOrNull { it.matches(Regex("\\d{6}")) } ?: return
        val port = texts.firstNotNullOfOrNull {
            Regex("""\d{1,3}(?:\.\d{1,3}){3}\s*:\s*(\d{4,5})""").find(it)?.groupValues?.get(1)?.toIntOrNull()
        } ?: return
        busy = true
        toast("Pairing\u2026")
        scope.launch {
            val r = AdbController.pair(this@PairingService, port, code)
            if (r.ok) {
                until = 0
                listOf(
                    AdbController.CMD_WRITE_SECURE, AdbController.CMD_MEDIA_LISTENER,
                    AdbController.CMD_LOCATION, AdbController.CMD_WRITE_SETTINGS,
                ).forEach { AdbController.run(this@PairingService, it) }
                toast("Paired. Go back to Glass.")
            } else {
                toast(r.output)
                delay(5000)
            }
            busy = false
        }
    }

    private fun read(node: AccessibilityNodeInfo, into: MutableList<String>) {
        node.text?.let { into.add(it.toString()) }
        for (i in 0 until node.childCount) node.getChild(i)?.let { read(it, into) }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    override fun onInterrupt() {}

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
