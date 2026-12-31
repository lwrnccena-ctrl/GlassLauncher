package com.fares.glass.ui

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** What sits behind the glass: the pre-blurred wallpaper and the screen size. */
class Backdrop {
    private var wallFrosted by mutableStateOf<ImageBitmap?>(null)
    private var wallSoft by mutableStateOf<ImageBitmap?>(null)
    /** The "My photos" picture on screen (light blur to heavy blur). While set, it replaces the wallpaper's. */
    var photo by mutableStateOf<Pair<ImageBitmap, ImageBitmap>?>(null)
    var frosted: ImageBitmap?
        get() = photo?.second ?: wallFrosted
        set(value) { wallFrosted = value }
    /** A lighter blur of the same picture, for the Glass icon tiles. */
    var soft: ImageBitmap?
        get() = photo?.first ?: wallSoft
        set(value) { wallSoft = value }
    var screen by mutableStateOf(IntSize.Zero)
}

/**
 * "Liquid Glass" material. The background is static, so instead of blurring in real time (impossible
 * before Android 12) it draws the exact part of the pre-blurred background under the panel, then a
 * tint, a specular highlight at the top, an inner glow and a bright rim.
 *
 * While the VIDEO wallpaper is showing there is no pre-blurred picture of it (a moving video cannot be
 * blurred cheaply on a TV), so the glass is drawn with a light see-through fill instead: a soft highlight
 * on the top, a little shade at the bottom (keeps white text readable) and a bright rim. Every other
 * wallpaper looks exactly as before.
 */
@Composable
fun Glass(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(30.dp),
    tint: Color = Color.White.copy(alpha = 0.07f),
    /** Blurred image to sample when it isn't the wallpaper (Top Shelf ambience). */
    source: ImageBitmap? = null,
    /**
     * Where the top-left corner of this glass finally sits on the screen. Pass it when the glass is
     * scaled or moved by a graphicsLayer animation (the Control Center opening), so the frosted
     * background stays lined up. Null = measure the position from the layout, as before.
     */
    fixedOrigin: Offset? = null,
    /** False = draw nothing behind the content (no panel, no rim). The content is still shown. */
    showPanel: Boolean = true,
    /** False = always frosted, whatever "Tile glass style" says. */
    followStyle: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val fixed = rememberUpdatedState(fixedOrigin)
    val lens = remember { Lens() }
    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawWithCache {
                val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
                val rim = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.65f),
                    0.35f to Color.White.copy(alpha = 0.10f),
                    0.7f to Color.White.copy(alpha = 0.06f),
                    1f to Color.White.copy(alpha = 0.35f),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                )
                val specular = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f),
                    0.4f to Color.White.copy(alpha = 0.03f),
                    1f to Color.Transparent,
                )
                val innerGlow = Brush.radialGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.06f)),
                    center = Offset(size.width / 2, size.height / 2),
                    radius = maxOf(size.width, size.height) * 0.75f,
                )
                // Video wallpaper or the Clear style: light glass without any blur (cheap on a TV).
                val videoSheen = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.22f),
                    0.45f to Color.White.copy(alpha = 0.03f),
                    1f to Color.Black.copy(alpha = 0.14f),
                )
                val videoRim = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.90f),
                    0.5f to Color.White.copy(alpha = 0.12f),
                    1f to Color.White.copy(alpha = 0.55f),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                )
                val rimWidth = 1.2.dp.toPx()
                onDrawBehind {
                    if (!showPanel) return@onDrawBehind
                    val o = fixed.value ?: origin
                    // Read while drawing, so the look switches by itself when the wallpaper changes.
                    val video = source == null && (VideoSettings.active || HeroWallpaper.on || (followStyle && TileGlass.clear))
                    if (TileGlass.reduce) {
                        drawPath(path, Color(0xF22C2C2E))
                        drawPath(path, Color.White.copy(alpha = 0.18f), style = Stroke(rimWidth))
                        return@onDrawBehind
                    }
                    clipPath(path) {
                        if (video) {
                            // The caller's tint only sets how strong the glass is (the dock's "Dock glass" setting
                            // still works); its colour is ignored so the glass stays neutral and light.
                            drawRect(Color.White.copy(alpha = 0.10f + tint.alpha * 0.6f))
                            drawRect(videoSheen)
                        } else {
                            val clear = if (followStyle && source == null && !TileGlass.frosted) backdrop.soft else null
                            if (clear != null) {
                                // Liquid: the clearer picture, bent at the rim, shaded so text stays readable.
                                refract(lens, clear.asAndroidBitmap(), o, backdrop.screen, TileGlass.strength / 100f, 1f)
                                drawRect(Color.Black.copy(alpha = 0.12f))
                            } else (source ?: backdrop.frosted)?.let { img ->
                                drawImage(
                                    img,
                                    dstOffset = IntOffset(-o.x.roundToInt(), -o.y.roundToInt()),
                                    dstSize = backdrop.screen,
                                    filterQuality = FilterQuality.Low,
                                )
                            }
                            drawRect(tint)
                            // Lite leaves out the glow, one full-size layer less to paint.
                            if (!(followStyle && TileGlass.lite)) drawRect(innerGlow)
                            drawRect(specular)
                        }
                    }
                    drawPath(path, if (video) videoRim else rim, style = Stroke(rimWidth))
                }
            },
        content = content,
    )
}
