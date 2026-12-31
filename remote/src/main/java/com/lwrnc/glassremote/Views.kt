package com.lwrnc.glassremote

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Line icons drawn on a 24 x 24 grid. */
class Icon(c: Context, private val kind: String) : View(c) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1C1C1E.toInt(); strokeWidth = 1.7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        val s = min(min(width, height).toFloat(), 30 * resources.displayMetrics.density) / 24f
        canvas.translate(width / 2f - 12 * s, height / 2f - 12 * s)
        canvas.scale(s, s)
        fun line(vararg p: Float) {
            pen.style = Paint.Style.STROKE
            canvas.drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }, pen)
        }
        fun solid(vararg p: Float) {
            pen.style = Paint.Style.FILL
            canvas.drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }, pen)
        }
        fun box(l: Float, t: Float, r: Float, b: Float) { pen.style = Paint.Style.STROKE; canvas.drawRoundRect(l, t, r, b, 2f, 2f, pen) }
        when (kind) {
            "back" -> { line(9f, 5f, 4f, 10f, 9f, 15f); line(4f, 10f, 16f, 10f, 20f, 13f, 20f, 16f, 17f, 19f, 12f, 19f) }
            "home" -> { line(3f, 11f, 12f, 3f, 21f, 11f); line(5f, 10f, 5f, 20f, 19f, 20f, 19f, 10f); line(10f, 20f, 10f, 14f, 14f, 14f, 14f, 20f) }
            "menu" -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            "mute" -> { solid(4f, 9f, 8f, 9f, 13f, 4f, 13f, 20f, 8f, 15f, 4f, 15f); line(3f, 3f, 21f, 21f) }
            "play" -> solid(8f, 5f, 19f, 12f, 8f, 19f)
            "playpause" -> { solid(4f, 6f, 13f, 12f, 4f, 18f); line(16f, 7f, 16f, 17f); line(20f, 7f, 20f, 17f) }
            "rewind" -> { solid(12f, 6f, 3f, 12f, 12f, 18f); solid(21f, 6f, 12f, 12f, 21f, 18f) }
            "forward" -> { solid(3f, 6f, 12f, 12f, 3f, 18f); solid(12f, 6f, 21f, 12f, 12f, 18f) }
            "remote" -> { box(8f, 2f, 16f, 22f); box(10f, 5f, 14f, 9f); line(12f, 14f, 12f, 14.1f) }
            "apps" -> { box(4f, 4f, 10f, 10f); box(14f, 4f, 20f, 10f); box(4f, 14f, 10f, 20f); box(14f, 14f, 20f, 20f) }
            "keyboard" -> { box(2f, 6f, 22f, 18f); line(6f, 10f, 6.1f, 10f); line(12f, 10f, 12.1f, 10f); line(18f, 10f, 18.1f, 10f); line(7f, 14f, 17f, 14f) }
            else -> { box(2f, 5f, 17f, 16f); box(15f, 10f, 22f, 21f) }
        }
    }
}

/** The brushed metal wheel: the four edges are arrows, the middle is OK. */
class Dial(c: Context, private val press: (String) -> Unit) : View(c) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init { contentDescription = "Direction pad with OK"; isClickable = true }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = min(x, y) * 0.95f
        fun disc(radius: Float) {
            paint.style = Paint.Style.FILL
            paint.shader = SweepGradient(x, y, intArrayOf(0xFFE9E5DD.toInt(), 0xFFB9B3A8.toInt(), 0xFFEDEAE3.toInt(),
                0xFFBDB7AC.toInt(), 0xFFE9E5DD.toInt()), null)
            canvas.drawCircle(x, y, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = r * 0.012f; paint.color = 0xFF9D978C.toInt()
            canvas.drawCircle(x, y, radius, paint)
        }
        disc(r)
        disc(r * 0.36f)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF6F6A61.toInt()
        for (turn in 0 until 4) {
            canvas.save()
            canvas.rotate(turn * 90f, x, y)
            canvas.drawPath(Path().apply {
                moveTo(x, y - r * 0.8f); lineTo(x - r * 0.06f, y - r * 0.7f); lineTo(x + r * 0.06f, y - r * 0.7f); close()
            }, paint)
            canvas.restore()
        }
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = r * 0.16f
        canvas.drawText("OK", x, y + r * 0.055f, paint)
    }

    private var held: Runnable? = null

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) removeCallbacks(held)
        if (e.action != MotionEvent.ACTION_DOWN) return true
        val dx = e.x - width / 2f
        val dy = e.y - height / 2f
        val far = hypot(dx, dy)
        val r = min(width, height) / 2f
        if (far > r) return true
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        parent.requestDisallowInterceptTouchEvent(true)
        val key = if (far < r * 0.38f) "ok" else if (abs(dx) > abs(dy)) { if (dx > 0) "right" else "left" } else { if (dy > 0) "down" else "up" }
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

    init { contentDescription = "Mouse pad"; isClickable = true }

    override fun onDraw(canvas: Canvas) {
        paint.color = 0xFFE9E5DD.toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 28 * d, 28 * d, paint)
        paint.color = 0xFF6F6A61.toInt(); paint.textSize = 13 * d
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
        return true
    }
}
