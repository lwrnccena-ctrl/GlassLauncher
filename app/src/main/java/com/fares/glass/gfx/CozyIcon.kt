package com.fares.glass.gfx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.min

/** Cozy Block icon style: rug-like stepped corners, cream trim, wooden base and warm lamp light. */
object CozyIcon {
    private const val COLS = 40
    private const val ROWS = 24

    fun draw(c: Canvas, icon: Drawable, w: Int, h: Int) {
        val cell = w / COLS.toFloat()

        fun stepped(inset: Int, drop: Int): Path {
            val path = Path()
            val rows = ROWS - 2 - 2 * inset
            val steps = intArrayOf(3, 1, 1)
            for (r in 0 until rows) {
                val e = min(r, rows - 1 - r)
                val x = (inset + if (e < 3) steps[e] else 0) * cell
                val y = (inset + r + drop) * cell
                path.addRect(x, y, w - x, y + cell + 0.5f, Path.Direction.CW)
            }
            return path
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = Color.rgb(112, 66, 38)
        c.drawPath(stepped(0, 2), paint)
        paint.color = Color.rgb(246, 234, 208)
        c.drawPath(stepped(0, 0), paint)

        // The logo and the block color.
        var art = icon
        var background: Int? = null
        var scale = 0.68f
        if (Build.VERSION.SDK_INT >= 26 && icon is AdaptiveIconDrawable) {
            val bg = icon.background?.let { flatColor(it) }
            val fg = icon.foreground
            if (bg != null && fg != null) {
                art = fg
                background = bg
                scale = 1.05f
            }
        }
        val size = (h * scale).toInt()
        val logo = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        art.setBounds(0, 0, size, size)
        art.draw(Canvas(logo))
        val color = background ?: mainColor(logo)

        c.save()
        c.clipPath(stepped(1, 0))
        paint.color = Color.BLACK
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), shade(color, 1.12f), shade(color, 0.82f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        paint.color = Color.argb(14, 255, 255, 255)
        var x = 0f
        while (x < w) {
            c.drawRect(x, 0f, x + cell, h.toFloat(), paint)
            x += 2 * cell
        }
        paint.color = Color.BLACK
        paint.shader = RadialGradient(w * 0.9f, 0f, h * 0.8f, Color.argb(110, 255, 214, 140), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val left = (w - size) / 2f
        val top = (h - 2 * cell - size) / 2f
        paint.color = Color.argb(80, 40, 16, 8)
        val shadow = logo.extractAlpha()
        c.drawBitmap(shadow, left, top + cell, paint)
        paint.color = Color.BLACK
        c.drawBitmap(logo, left, top, paint)
        c.restore()
    }

    private fun shade(color: Int, k: Float) = Color.rgb(
        (Color.red(color) * k).toInt().coerceAtMost(255),
        (Color.green(color) * k).toInt().coerceAtMost(255),
        (Color.blue(color) * k).toInt().coerceAtMost(255),
    )

    /** The color of a flat icon background, or null when it has a picture or a gradient. */
    private fun flatColor(d: Drawable): Int? {
        val b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 16, 16)
        d.draw(Canvas(b))
        val ref = b.getPixel(8, 8)
        for (y in 0 until 16) for (x in 0 until 16) {
            val p = b.getPixel(x, y)
            if (Color.alpha(p) < 230 || far(p, ref)) return null
        }
        return ref
    }

    private fun far(a: Int, b: Int) = kotlin.math.abs(Color.red(a) - Color.red(b)) > 14 ||
        kotlin.math.abs(Color.green(a) - Color.green(b)) > 14 ||
        kotlin.math.abs(Color.blue(a) - Color.blue(b)) > 14

    /** The logo's strongest color, made a bit darker so the logo stands out. Warm grey if it has none. */
    private fun mainColor(logo: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(logo, 32, 32, true)
        val weight = FloatArray(12)
        val sums = Array(12) { FloatArray(3) }
        val hsv = FloatArray(3)
        for (y in 0 until 32) for (x in 0 until 32) {
            val p = small.getPixel(x, y)
            if (Color.alpha(p) < 200) continue
            Color.colorToHSV(p, hsv)
            if (hsv[1] < 0.3f || hsv[2] < 0.25f) continue
            val i = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            val k = hsv[1] * hsv[2]
            weight[i] += k
            for (n in 0 until 3) sums[i][n] += hsv[n] * k
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: 0
        if (weight[best] <= 0f) return Color.rgb(104, 92, 88)
        return Color.HSVToColor(
            floatArrayOf(sums[best][0] / weight[best], min(sums[best][1] / weight[best], 0.7f), 0.62f),
        )
    }
}
