package com.fares.glass.ui

import androidx.compose.ui.graphics.drawOutline
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/** The blurred wallpaper the Control Center's tiles look through. */
internal val LocalTileBackdrop = compositionLocalOf<Backdrop?> { null }

/** Draws the part of the pre-blurred wallpaper that is under this tile, so nothing is blurred live. */
internal fun Modifier.tileBackdrop(focus: Float, shape: Shape, source: Backdrop? = null): Modifier = composed {
    val backdrop = source ?: LocalTileBackdrop.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val lens = remember { Lens() }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val frosted = TileGlass.frosted
        val image = (if (frosted) backdrop?.frosted else backdrop?.soft ?: backdrop?.frosted)
        if (TileGlass.reduce) {
            drawOutline(shape.createOutline(size, layoutDirection, this), Color(0xFF3A3A3C), alpha = (1f - focus).coerceIn(0f, 1f))
            return@drawBehind
        }
        // A moving video has no blurred picture, and a focused tile is solid white.
        val alpha = (1f - focus).coerceIn(0f, 1f)
        if (backdrop == null || image == null || alpha == 0f || VideoSettings.active || TileGlass.clear) return@drawBehind
        clipPath(Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }) {
            if (frosted) drawImage(image, dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                dstSize = backdrop.screen, alpha = alpha, filterQuality = FilterQuality.Low)
            // Liquid glass bends what is behind it at the rim; stronger glass bends more.
            else refract(lens, image.asAndroidBitmap(), origin, backdrop.screen, TileGlass.strength / 100f, alpha)
            val fill = TileGlass.fill(if (frosted) 0.12f else 0f)
            drawRect(fill, alpha = alpha)
            if (frosted && !TileGlass.lite) drawRect(Color.White, alpha = 0.08f * alpha)
        }
    }
}

private const val CELLS = 24

/** The piece of wallpaper around one tile, kept until the tile moves. */
internal class Lens {
    var source: android.graphics.Bitmap? = null
    val area = android.graphics.Rect()
    var piece: android.graphics.Bitmap? = null
    val points = FloatArray((CELLS + 1) * (CELLS + 1) * 2)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
}

/**
 * Edge refraction without a shader (so it works before Android 13): the wallpaper is drawn as a mesh.
 * The middle stays true; near the rim, a little of what lies outside the tile is squeezed into it.
 */
internal fun DrawScope.refract(lens: Lens, image: android.graphics.Bitmap, origin: Offset, screen: IntSize, power: Float, alpha: Float) {
    if (screen.width <= 0 || screen.height <= 0 || size.minDimension <= 0f) return
    val band = minOf(22.dp.toPx(), size.minDimension / 2f)
    val reach = band * (0.25f + 0.9f * power)
    val sx = image.width.toFloat() / screen.width
    val sy = image.height.toFloat() / screen.height
    val left = floor((origin.x - reach) * sx).toInt().coerceIn(0, image.width - 1)
    val top = floor((origin.y - reach) * sy).toInt().coerceIn(0, image.height - 1)
    val right = ceil((origin.x + size.width + reach) * sx).toInt().coerceIn(left + 1, image.width)
    val bottom = ceil((origin.y + size.height + reach) * sy).toInt().coerceIn(top + 1, image.height)
    val old = lens.area
    if (lens.source !== image || old.left != left || old.top != top || old.right != right || old.bottom != bottom) {
        lens.source = image
        old.set(left, top, right, bottom)
        lens.piece = android.graphics.Bitmap.createBitmap(image, left, top, right - left, bottom - top)
    }
    // Where a point of the wallpaper (measured from the tile's edge) lands on the tile.
    fun bend(at: Float, length: Float): Float {
        fun rim(d: Float) = band * ((d + reach) / (band + reach)).coerceAtLeast(0f).pow((band + reach) / band)
        return when {
            at < band -> rim(at)
            at > length - band -> length - rim(length - at)
            else -> at
        }
    }
    var n = 0
    for (row in 0..CELLS) {
        val y = bend((top + (bottom - top) * row / CELLS.toFloat()) / sy - origin.y, size.height)
        for (col in 0..CELLS) {
            lens.points[n++] = bend((left + (right - left) * col / CELLS.toFloat()) / sx - origin.x, size.width)
            lens.points[n++] = y
        }
    }
    lens.paint.alpha = (alpha * 255).toInt()
    lens.piece?.let { piece -> drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(piece, CELLS, CELLS, lens.points, 0, null, 0, lens.paint) } }
}
