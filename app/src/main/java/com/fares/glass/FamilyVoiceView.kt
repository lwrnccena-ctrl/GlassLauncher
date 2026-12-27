package com.fares.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/** A voice message drawn like a phone chat: round play button, loudness bars, length and time. */
class FamilyVoiceView(context: Context, private val voice: FamilyChat.Voice) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = Path()

    init {
        runCatching {
            com.fares.glass.ui.Typo.imported(context).takeIf { it.exists() }
                ?.let { paint.typeface = android.graphics.Typeface.createFromFile(it) }
        }
    }
    private val time =
        if (voice.sentAt > 0) DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(voice.sentAt)) else ""
    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 100)
        }
    }

    init {
        isFocusable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize((260 * d).toInt(), widthMeasureSpec), (72 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(50, 52, 58)
        canvas.drawRoundRect(0f, 0f, w, h, 18 * d, 18 * d, paint)
        if (isFocused) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * d
            paint.color = Color.WHITE
            canvas.drawRoundRect(d, d, w - d, h - d, 17 * d, 17 * d, paint)
            paint.style = Paint.Style.FILL
        }

        // Play, or stop while it is playing.
        paint.color = Color.rgb(17, 19, 24)
        canvas.drawCircle(34 * d, h / 2, 23 * d, paint)
        paint.color = Color.rgb(150, 156, 168)
        if (FamilyVoice.isPlaying(voice.url)) {
            canvas.drawRect(27 * d, h / 2 - 7 * d, 41 * d, h / 2 + 7 * d, paint)
        } else {
            icon.rewind()
            icon.moveTo(29 * d, h / 2 - 9 * d)
            icon.lineTo(44 * d, h / 2)
            icon.lineTo(29 * d, h / 2 + 9 * d)
            icon.close()
            canvas.drawPath(icon, paint)
        }

        val left = 68 * d
        val right = w - 12 * d
        val step = 4.5f * d
        val count = ((right - left) / step).toInt()
        val played = FamilyVoice.progress(voice.url) * count
        val wave = voice.wave
        for (i in 0 until count) {
            // Without bars from the phone, a fixed pattern made from the address.
            val level = if (wave != null && wave.isNotEmpty()) wave[i * wave.size / count] / 1024f
            else abs((voice.url.hashCode() + i * 7919) % 97) / 97f
            val half = (3 + 15 * level.coerceIn(0f, 1f)) * d
            paint.color = if (i < played) Color.WHITE else Color.rgb(96, 99, 108)
            val x = left + i * step
            canvas.drawRoundRect(x, 28 * d - half, x + 2.5f * d, 28 * d + half, 2 * d, 2 * d, paint)
        }

        paint.color = Color.rgb(150, 156, 168)
        paint.textSize = 12 * d
        val seconds = (voice.durationMs + 500) / 1000
        canvas.drawText("%d:%02d".format(seconds / 60, seconds % 60), left, h - 8 * d, paint)
        canvas.drawText(time, right - paint.measureText(time), h - 8 * d, paint)
    }
}
