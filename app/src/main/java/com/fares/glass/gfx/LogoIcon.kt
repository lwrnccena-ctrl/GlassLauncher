package com.fares.glass.gfx

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.abs
import kotlin.math.min

/** Logo only icon style: the app's own logo, unchanged, with the background behind it cut away. */
object LogoIcon {
    private const val SIZE = 256

    fun draw(c: Canvas, icon: Drawable, w: Int, h: Int) {
        val art = cutOut(icon)
        val box = bounds(art) ?: return
        val scale = min(w * 0.8f / box.width(), h * 0.78f / box.height())
        val bw = (box.width() * scale).toInt().coerceAtLeast(1)
        val bh = (box.height() * scale).toInt().coerceAtLeast(1)
        val cropped = Bitmap.createBitmap(art, box.left, box.top, box.width(), box.height())
        val logo = Bitmap.createScaledBitmap(cropped, bw, bh, true)
        val left = (w - bw) / 2f
        val top = (h - bh) / 2f

        // Soft shadow, so white and black logos still show on the wallpaper.
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
        shadow.maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
        shadow.color = Color.argb(170, 0, 0, 0)
        c.drawBitmap(logo.extractAlpha(), left, top + 6f, shadow)
        c.drawBitmap(logo, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun cutOut(icon: Drawable): Bitmap {
        // Newer apps keep the logo on its own layer, so only that layer is drawn.
        if (Build.VERSION.SDK_INT >= 26 && icon is AdaptiveIconDrawable) {
            val front = icon.foreground
            if (front != null) {
                // The layer is 1.5 times the visible icon.
                val layer = render(front, -SIZE / 4, SIZE + SIZE / 4)
                if (coverage(layer) in 0.02f..0.7f) return layer
            }
        }
        val full = render(icon, 0, SIZE)
        return removePlate(full) ?: rounded(full)
    }

    private fun render(d: Drawable, from: Int, to: Int): Bitmap {
        val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        d.setBounds(from, from, to, to)
        d.draw(Canvas(b))
        return b
    }

    private fun coverage(b: Bitmap): Float {
        val px = IntArray(SIZE * SIZE)
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return px.count { Color.alpha(it) > 128 } / px.size.toFloat()
    }

    private fun near(a: Int, b: Int) =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)) < 48

    /**
     * Erases a one-color plate behind a logo, starting from its outer edge. The same color inside the logo
     * stays. Returns the bitmap as it is when there is no plate, and null when it can't be cut cleanly.
     */
    private fun removePlate(b: Bitmap): Bitmap? {
        val box = bounds(b) ?: return b
        val px = IntArray(SIZE * SIZE)
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val solid = px.count { Color.alpha(it) > 200 }
        // Already a free shape: nothing to cut.
        if (solid < box.width() * box.height() * 0.72f) return b

        fun clear(i: Int) = Color.alpha(px[i]) <= 200
        val edge = ArrayList<Int>()
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val i = y * SIZE + x
            if (clear(i)) continue
            if (x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1 ||
                clear(i - 1) || clear(i + 1) || clear(i - SIZE) || clear(i + SIZE)
            ) edge.add(i)
        }
        if (edge.isEmpty()) return null
        val plate = px[edge[edge.size / 2]]
        if (edge.count { near(px[it], plate) } < edge.size * 0.7f) return null

        val gone = BooleanArray(px.size)
        val queue = IntArray(px.size)
        var tail = 0
        fun visit(i: Int) {
            if (!gone[i] && (clear(i) || near(px[i], plate))) {
                gone[i] = true
                queue[tail++] = i
            }
        }
        for (i in edge) visit(i)
        var head = 0
        while (head < tail) {
            val i = queue[head++]
            val x = i % SIZE
            if (x > 0) visit(i - 1)
            if (x < SIZE - 1) visit(i + 1)
            if (i >= SIZE) visit(i - SIZE)
            if (i < px.size - SIZE) visit(i + SIZE)
        }
        for (i in px.indices) if (gone[i]) px[i] = 0
        // Almost nothing left means the logo was the same color as its plate.
        if (px.count { Color.alpha(it) > 200 } < SIZE * SIZE * 0.03f) return null
        return Bitmap.createBitmap(px, SIZE, SIZE, Bitmap.Config.ARGB_8888)
    }

    /** The original icon with rounded corners, for pictures that can't be cut out. */
    private fun rounded(b: Bitmap): Bitmap {
        val box = bounds(b) ?: return b
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val path = Path()
        path.addRoundRect(RectF(box), box.width() * 0.22f, box.height() * 0.22f, Path.Direction.CW)
        c.clipPath(path)
        c.drawBitmap(b, 0f, 0f, null)
        return out
    }

    private fun bounds(b: Bitmap): android.graphics.Rect? {
        val px = IntArray(SIZE * SIZE)
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        var l = SIZE
        var t = SIZE
        var r = -1
        var bottom = -1
        for (i in px.indices) {
            if (Color.alpha(px[i]) <= 24) continue
            val x = i % SIZE
            val y = i / SIZE
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > bottom) bottom = y
        }
        return if (r < 0) null else android.graphics.Rect(l, t, r + 1, bottom + 1)
    }
}
