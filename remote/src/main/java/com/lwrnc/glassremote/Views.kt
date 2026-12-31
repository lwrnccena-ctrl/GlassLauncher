package com.lwrnc.glassremote

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Round D-pad: arrows at the edges, OK in the middle; the pressed part lights up. */
class Dial(c: Context, private val press: (String) -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lit: String? = null
    private var held: Runnable? = null

    init { contentDescription = "Direction pad with OK"; isClickable = true }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = min(x, y) * 0.96f
        paint.style = Paint.Style.FILL; paint.color = 0xFF1F2127.toInt()
        canvas.drawCircle(x, y, r, paint)
        val turn = listOf("right", "down", "left", "up").indexOf(lit)
        paint.color = 0x22FFFFFF
        if (turn >= 0) canvas.drawArc(x - r, y - r, x + r, y + r, turn * 90f - 45f, 90f, true, paint)
        paint.color = if (lit == "ok") 0xFF3A3D47.toInt() else 0xFF2A2C34.toInt()
        canvas.drawCircle(x, y, r * 0.42f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.022f; paint.strokeCap = Paint.Cap.ROUND; paint.color = 0xFFF1F0EC.toInt()
        for (i in 0 until 4) {
            canvas.save(); canvas.rotate(i * 90f, x, y)
            canvas.drawLine(x + r * .68f, y - r * .08f, x + r * .76f, y, paint)
            canvas.drawLine(x + r * .76f, y, x + r * .68f, y + r * .08f, paint)
            canvas.restore()
        }
        paint.style = Paint.Style.FILL; paint.color = 0xFFE9BC74.toInt(); paint.textAlign = Paint.Align.CENTER; paint.textSize = r * .16f
        canvas.drawText("OK", x, y + r * .058f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            removeCallbacks(held); lit = null; invalidate()
            animate().scaleX(1f).scaleY(1f).setDuration(220).start()
        }
        if (e.actionMasked != MotionEvent.ACTION_DOWN) return true
        val dx = e.x - width / 2f
        val dy = e.y - height / 2f
        val r = min(width, height) / 2f
        val far = hypot(dx, dy)
        if (far > r) return true
        val key = if (far < r * 0.42f) "ok" else if (abs(dx) > abs(dy)) { if (dx > 0) "right" else "left" } else { if (dy > 0) "down" else "up" }
        lit = key; invalidate()
        animate().scaleX(.97f).scaleY(.97f).setDuration(60).start()
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        press(key)
        if (key != "ok") {
            held = object : Runnable { override fun run() { press(key); postDelayed(this, 150) } }
            postDelayed(held, 400)
        }
        return true
    }
}

/** A trackpad: one finger moves the pointer, a tap clicks, two fingers scroll. */
class Pad(c: Context, private val move: (Float, Float, Float) -> Unit, private val click: () -> Unit) : View(c) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var lastX = 0f
    private var lastY = 0f
    private var startX = 0f
    private var startY = 0f
    private var tap = false
    private var resync = false
    private var touching = false

    init { contentDescription = "Mouse pad"; isClickable = true }

    override fun onDraw(canvas: Canvas) {
        paint.color = 0xFF1C1D23.toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 28 * d, 28 * d, paint)
        if (touching) { paint.color = 0x33E9BC74; canvas.drawCircle(lastX, lastY, 28 * d, paint) }
        paint.color = 0xFFA9ABB3.toInt(); paint.textSize = 13 * d
        canvas.drawText("Tap to click \u00b7 Two fingers scroll", width / 2f, height / 2f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                startX = e.x; startY = e.y; lastX = e.x; lastY = e.y; tap = true; resync = false
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> { tap = false; resync = true }
            MotionEvent.ACTION_MOVE -> {
                val dx = if (resync) 0f else e.x - lastX
                val dy = if (resync) 0f else e.y - lastY
                lastX = e.x; lastY = e.y; resync = false
                if (hypot(e.x - startX, e.y - startY) > 12 * d) tap = false
                if (e.pointerCount > 1) move(0f, 0f, dy / (30 * d)) else move(dx * 1.6f / d, dy * 1.6f / d, 0f)
            }
            MotionEvent.ACTION_UP -> if (tap && e.eventTime - e.downTime < 400) {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); click()
            }
        }
        touching = e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL
        invalidate()
        return true
    }
}
