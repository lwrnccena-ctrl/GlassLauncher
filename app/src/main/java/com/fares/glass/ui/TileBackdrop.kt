package com.fares.glass.ui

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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/** The blurred wallpaper the Control Center's tiles look through. */
internal val LocalTileBackdrop = compositionLocalOf<Backdrop?> { null }

/** Draws the part of the pre-blurred wallpaper that is under this tile, so nothing is blurred live. */
internal fun Modifier.tileBackdrop(focus: Float, shape: Shape): Modifier = composed {
    val backdrop = LocalTileBackdrop.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val frosted = TileGlass.frosted
        val image = (if (frosted) backdrop?.frosted else backdrop?.soft ?: backdrop?.frosted)
        // A moving video has no blurred picture, and a focused tile is solid white.
        val alpha = (1f - focus).coerceIn(0f, 1f)
        if (backdrop == null || image == null || alpha == 0f || VideoSettings.active) return@drawBehind
        clipPath(Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }) {
            // Liquid glass bends what is behind it: a slight magnification around the tile's middle.
            scale(if (frosted) 1f else 1.08f, pivot = center) {
                drawImage(image, dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                    dstSize = backdrop.screen, alpha = alpha, filterQuality = FilterQuality.Low)
            }
            val fill = TileGlass.fill(if (frosted) 0.12f else 0f)
            drawRect(fill, alpha = alpha)
            if (frosted) drawRect(Color.White, alpha = 0.08f * alpha)
        }
    }
}
