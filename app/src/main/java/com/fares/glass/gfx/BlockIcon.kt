package com.fares.glass.gfx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import kotlin.random.Random

/** Minecraft icon style: the app's own icon as pixel art on a grass block. No text. */
object BlockIcon {
    private const val COLS = 40
    private const val ROWS = 24
    private const val ART = 18

    fun draw(c: Canvas, icon: Drawable, w: Int, h: Int) {
        val paint = Paint()
        val cw = w / COLS.toFloat()
        val ch = h / ROWS.toFloat()
        fun cell(x: Int, y: Int, color: Int) {
            paint.color = color
            c.drawRect(x * cw, y * ch, (x + 1) * cw + 0.5f, (y + 1) * ch + 0.5f, paint)
        }
        fun shade(color: Int, k: Float) = Color.rgb(
            (Color.red(color) * k).toInt().coerceIn(0, 255),
            (Color.green(color) * k).toInt().coerceIn(0, 255),
            (Color.blue(color) * k).toInt().coerceIn(0, 255),
        )

        // The block: speckled dirt with a ragged grass top and a light and dark edge.
        val r = Random(7)
        val drop = IntArray(COLS) { 5 + r.nextInt(3) }
        for (y in 0 until ROWS) for (x in 0 until COLS) {
            var color = if (y < drop[x]) Color.rgb(95, 159, 53) else Color.rgb(134, 96, 67)
            var k = 0.82f + r.nextInt(4) * 0.1f
            if (x == 0 || y == 0) k *= 1.25f
            if (x == COLS - 1 || y == ROWS - 1) k *= 0.6f
            color = shade(color, k)
            cell(x, y, color)
        }

        // The icon, shrunk to a few big pixels with fewer colors, plus a hard shadow.
        var b = Bitmap.createBitmap(ART * 8, ART * 8, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, ART * 8, ART * 8)
        icon.draw(Canvas(b))
        while (b.width > ART) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        val left = (COLS - ART) / 2
        val top = (ROWS - ART) / 2
        for (shadow in listOf(true, false)) for (y in 0 until ART) for (x in 0 until ART) {
            val p = b.getPixel(x, y)
            if (Color.alpha(p) < 128) continue
            if (shadow) {
                cell(left + x + 1, top + y + 1, Color.argb(120, 0, 0, 0))
            } else {
                fun step(v: Int) = ((v + 24) / 48 * 48).coerceAtMost(255)
                cell(left + x, top + y, Color.rgb(step(Color.red(p)), step(Color.green(p)), step(Color.blue(p))))
            }
        }
    }
}
