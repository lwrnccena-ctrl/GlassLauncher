package com.fares.glass.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.fares.glass.sys.NowPlaying

/** The soft black-and-colour mesh shadow behind the clock. Nothing moves, so it is drawn only when it changes. */
object ClockMesh {
    private val Default = listOf(Color(0xFFFF5FA2), Color(0xFF7B61FF), Color(0xFF22C7E8))
    var colors by mutableStateOf(Default)
        private set

    /** Takes the colours from the album art while music plays, otherwise from the wallpaper. */
    @Composable
    fun Follow(backdrop: Backdrop) {
        val picture = NowPlaying.art?.takeIf { NowPlaying.playing } ?: backdrop.soft
        LaunchedEffect(picture) {
            colors = picture?.let { image ->
                runCatching {
                    val b = image.asAndroidBitmap()
                    listOf(0.2f to 0.3f, 0.7f to 0.45f, 0.4f to 0.75f).map { (x, y) ->
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(b.getPixel((b.width * x).toInt(), (b.height * y).toInt()), hsv)
                        // Stronger and brighter than the picture, or the glow would look muddy.
                        hsv[1] = (hsv[1] * 1.6f).coerceAtMost(1f)
                        hsv[2] = hsv[2].coerceAtLeast(0.6f)
                        Color(android.graphics.Color.HSVToColor(hsv))
                    }
                }.getOrNull()
            } ?: Default
        }
    }

    /** [strength] is the clock's "Shadow strength" setting, 1 to 4. */
    fun DrawScope.drawMesh(strength: Int) {
        val room = 30.dp.toPx()
        val k = strength / 2f
        fun blob(fx: Float, fy: Float, color: Color, alpha: Float) {
            val center = Offset(size.width * fx, size.height * fy)
            // Each glow ends inside the clock's drawing area, so it never shows a hard edge.
            val rx = minOf(center.x, size.width - center.x) + room
            val ry = minOf(center.y, size.height - center.y) + room
            val r = maxOf(rx, ry)
            scale(rx / r, ry / r, center) {
                drawCircle(
                    Brush.radialGradient(
                        0f to color.copy(alpha = (alpha * k).coerceAtMost(1f)),
                        0.5f to color.copy(alpha = (alpha * k * 0.55f).coerceAtMost(1f)),
                        1f to Color.Transparent,
                        center = center, radius = r,
                    ),
                    radius = r, center = center,
                )
            }
        }
        blob(0.5f, 0.55f, Color.Black, 0.45f)
        blob(0.25f, 0.3f, colors[0], 0.34f)
        blob(0.7f, 0.45f, colors[1], 0.34f)
        blob(0.4f, 0.75f, colors[2], 0.30f)
        blob(0.75f, 0.8f, Color.Black, 0.35f)
    }
}
