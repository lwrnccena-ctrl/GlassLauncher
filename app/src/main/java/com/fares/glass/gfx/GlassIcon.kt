package com.fares.glass.gfx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.abs
import kotlin.math.min

/** Redraws an app's own icon as a white logo on a see-through tile, without any text. */
object GlassIcon {
    private const val S = 192

    fun draw(c: Canvas, icon: Drawable, w: Int, h: Int) {
        c.drawColor(Color.argb(38, 255, 255, 255))
        val glyph = runCatching { glyph(icon) }.getOrNull()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (glyph != null) {
            val (bmp, box) = glyph
            val k = min(w * 0.62f / box.width(), h * 0.6f / box.height())
            val dw = (box.width() * k).toInt()
            val dh = (box.height() * k).toInt()
            c.drawBitmap(bmp, box, Rect((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), paint)
        } else {
            // Too detailed to simplify: the real icon, in color.
            val size = (h * 0.66f).toInt()
            icon.setBounds((w - size) / 2, (h - size) / 2, (w + size) / 2, (h + size) / 2)
            icon.draw(c)
        }
    }

    private fun render(d: Drawable): IntArray {
        val b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, S, S)
        d.draw(Canvas(b))
        return IntArray(S * S).also { b.getPixels(it, 0, S, 0, 0, S, S) }
    }

    private fun glyph(icon: Drawable): Pair<Bitmap, Rect>? {
        var source = icon
        if (Build.VERSION.SDK_INT >= 26 && icon is AdaptiveIconDrawable) {
            // Android 13+ apps may ship a ready single-color logo: use it as it is.
            val mono = if (Build.VERSION.SDK_INT >= 33) icon.monochrome else null
            if (mono != null) return finish(IntArray(S * S).also { out -> render(mono).forEachIndexed { i, p -> out[i] = Color.alpha(p) } })
            source = icon.foreground ?: icon
        }
        var px = render(source)
        var solid = px.count { Color.alpha(it) > 128 }
        if (solid < S * S / 50) { px = render(icon); solid = px.count { Color.alpha(it) > 128 } }
        if (solid == 0) return null
        var left = S; var top = S; var right = 0; var bottom = 0
        for (i in px.indices) if (Color.alpha(px[i]) > 128) {
            left = min(left, i % S); right = maxOf(right, i % S); top = min(top, i / S); bottom = maxOf(bottom, i / S)
        }
        // A filled plate (circle or square): the logo is whatever differs from the plate's main color.
        val plate = solid > (right - left + 1) * (bottom - top + 1) * 0.62f
        var base = 0
        if (plate) {
            val common = px.filter { Color.alpha(it) > 200 }.groupingBy { it and 0x00E0E0E0 }.eachCount().maxByOrNull { it.value }
            base = common?.key ?: return null
        }
        val alpha = IntArray(S * S) { i ->
            val p = px[i]
            if (!plate) Color.alpha(p) else {
                val diff = abs(Color.red(p) - Color.red(base)) + abs(Color.green(p) - Color.green(base)) + abs(Color.blue(p) - Color.blue(base))
                ((diff - 60) * 3).coerceIn(0, Color.alpha(p))
            }
        }
        return finish(alpha)
    }

    /** White bitmap from a mask, cut to the logo. Null when nothing readable is left. */
    private fun finish(alpha: IntArray): Pair<Bitmap, Rect>? {
        var left = S; var top = S; var right = 0; var bottom = 0; var ink = 0
        for (i in alpha.indices) if (alpha[i] > 80) {
            ink++
            left = min(left, i % S); right = maxOf(right, i % S); top = min(top, i / S); bottom = maxOf(bottom, i / S)
        }
        if (ink < S * S / 60) return null
        val box = Rect(left, top, right + 1, bottom + 1)
        if (ink > box.width() * box.height() * 0.9f) return null
        val out = IntArray(S * S) { (alpha[it] shl 24) or 0xFFFFFF }
        return Bitmap.createBitmap(out, S, S, Bitmap.Config.ARGB_8888) to box
    }
}
