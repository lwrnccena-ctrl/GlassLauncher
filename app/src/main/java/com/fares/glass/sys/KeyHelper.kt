package com.fares.glass.sys

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent

/** Started once over ADB; presses each keycode it reads, without starting a new program per press. */
object KeyHelper {
    @JvmStatic
    fun main(args: Array<String>) {
        val cls = runCatching { Class.forName("android.hardware.input.InputManagerGlobal") }
            .getOrElse { Class.forName("android.hardware.input.InputManager") }
        val manager = cls.getMethod("getInstance").invoke(null)
        val inject = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val mouse = runCatching { Mouse() }.getOrNull()
        println(if (mouse != null) "ready" else "nomouse"); System.out.flush()
        while (true) {
            val line = readLine() ?: break
            if (line.startsWith("m ")) {
                val (b, x, y, w) = line.drop(2).split(" ").map { it.toInt() }
                mouse?.report(b, x, y, w)
                if (b != 0) mouse?.report(0, 0, 0, 0)
                continue
            }
            val code = line.toIntOrNull() ?: continue
            val t = SystemClock.uptimeMillis()
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP))
                inject.invoke(manager, KeyEvent(t, t, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), 0)
        }
    }
}

private class Mouse {
    private val fd = android.system.Os.open("/dev/uhid", android.system.OsConstants.O_RDWR, 0)

    init {
        // Three buttons, then X, Y and wheel as relative bytes.
        val d = "05010902a1010901a1000509190129031500250195037501810295017505810105010930093109381581257f750895038106c0c0"
            .replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val e = buffer(280 + d.size)
        e.putInt(11) // UHID_CREATE2
        e.put("Glass Mouse".toByteArray())
        e.position(260)
        e.putShort(d.size.toShort()).putShort(3).putInt(0x18d1).putInt(1).putInt(0).putInt(0).put(d)
        send(e)
    }

    private fun buffer(size: Int) = java.nio.ByteBuffer.allocate(size).order(java.nio.ByteOrder.nativeOrder())
    private fun send(e: java.nio.ByteBuffer) { android.system.Os.write(fd, e.array(), 0, e.capacity()) }

    fun report(b: Int, x: Int, y: Int, w: Int) {
        val e = buffer(10)
        e.putInt(12).putShort(4) // UHID_INPUT2
        e.put(byteArrayOf(b.toByte(), x.toByte(), y.toByte(), w.toByte()))
        send(e)
    }
}
