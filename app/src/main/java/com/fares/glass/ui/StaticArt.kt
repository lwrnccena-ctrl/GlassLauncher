package com.fares.glass.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key as composeKey
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.roundToInt

/**
 * A drawing that never changes (an icon, a glyph, a dial, a record) painted ONCE into a bitmap
 * (like saving it as a PNG), after which every frame only copies that bitmap. The GPU no longer
 * re-runs all the circles, lines and gradients 60 times a second.
 *
 * The bitmap is made again only when the size changes or when [key] changes (put in it everything
 * that the drawing depends on, e.g. the weather scene or a color). Do NOT use it for drawings that
 * move or animate: rain, the weather scene, the sun arc, the clock hands, switches.
 */
@Composable
fun StaticCanvas(modifier: Modifier = Modifier, key: Any? = Unit, draw: DrawScope.() -> Unit) {
    composeKey(key) {
        Spacer(
            modifier.drawWithCache {
                val w = size.width.roundToInt().coerceAtLeast(1)
                val h = size.height.roundToInt().coerceAtLeast(1)
                val bitmap = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
                CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(w.toFloat(), h.toFloat())) { draw() }
                onDrawBehind { drawImage(bitmap, filterQuality = FilterQuality.Medium) }
            },
        )
    }
}
