package com.fares.glass.ui

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.gfx.DepthSettings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Your photo, filling the screen. Until a photo is found in Glass/depth/ it draws a built-in default
 * wallpaper (a soft dusk gradient with a warm glow), so first-time setup never shows a black screen.
 */
@Composable
fun DepthBackground(image: ImageBitmap?, modifier: Modifier = Modifier) {
    if (image != null) {
        Image(image, null, modifier, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
    } else {
        Box(
            modifier.background(
                Brush.verticalGradient(
                    listOf(Color(0xFF16213E), Color(0xFF2F3E6B), Color(0xFF7A5C8A), Color(0xFFD99A7C)),
                ),
            ),
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(Color(0x55FFD9A8), Color.Transparent), radius = 900f),
                ),
            )
        }
    }
}

/** Size of the Classic clock digits. Lower these to make the clock smaller (the arc keeps its size). */
private val ClockSizeWithArc: TextUnit = 64.sp
private val ClockSizeNoArc: TextUnit = 110.sp

/** Where the clock sits in the Simple mode picture, and the blurred copies of that picture. */
private class ClockGlass(val soft: ImageBitmap?, val frosted: ImageBitmap?, val scene: () -> LayoutCoordinates?)

/**
 * Clock digits in the system font (bold), made of the same glass as the dock and Control Center:
 * Liquid (a clearer picture, slightly magnified), Frosted (heavy blur), Lite (heavy blur, fewer layers)
 * or Clear (see-through). Tile glass tint, strength and Reduce transparency apply here too.
 */
@Composable
private fun GlassClockText(text: String, size: TextUnit, glass: ClockGlass) {
    val base = TextStyle(
        fontSize = size,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Default,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
    )
    val style = DepthSettings.glass
    val liquid = style == 0
    val lite = style == 2
    val picture = when (style) {
        0 -> glass.soft
        1, 2 -> glass.frosted
        else -> null
    }
    var own by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box {
        // The glass itself: the digits are a mask, and the picture and tint are painted inside them.
        BasicText(
            text,
            Modifier
                .onGloballyPositioned { own = it }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Read so that the glass is painted again when the clock is moved.
                    DepthSettings.clockX
                    DepthSettings.clockY
                    val scene = glass.scene()
                    val me = own
                    if (TileGlass.reduce) {
                        drawRect(Color(0xFFE5E5EA), blendMode = BlendMode.SrcIn)
                        return@drawWithContent
                    }
                    if (picture != null && scene != null && me != null && scene.isAttached && me.isAttached) {
                        val at = scene.localPositionOf(me, Offset.Zero)
                        val zoom = if (liquid) 1.08f else 1f
                        val w = scene.size.width * zoom
                        val h = scene.size.height * zoom
                        val x = -at.x - (w - scene.size.width) / 2f
                        val y = -at.y - (h - scene.size.height) / 2f
                        drawImage(
                            picture, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                            dstSize = IntSize(w.roundToInt(), h.roundToInt()), blendMode = BlendMode.SrcIn,
                        )
                        // Lifts the digits off the picture they are cut from.
                        drawRect(Color.White.copy(alpha = 0.18f), blendMode = BlendMode.SrcAtop)
                    }
                    drawRect(TileGlass.fill(0.1f), blendMode = BlendMode.SrcAtop)
                    if (!lite) {
                        drawRect(
                            Brush.verticalGradient(0f to Color.White.copy(alpha = 0.35f), 0.5f to Color.Transparent),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                },
            style = base.copy(color = Color.White.copy(alpha = if (style == 3) 0.20f else if (picture != null) 1f else 0.60f)),
        )
        // The bright rim.
        BasicText(
            text,
            style = base.copy(
                color = Color.White.copy(alpha = (0.65f * TileGlass.shine).coerceAtMost(1f)),
                drawStyle = Stroke(width = 2f),
                shadow = if (lite) null else Shadow(Color.Black.copy(alpha = 0.25f), Offset(0f, 4f), 14f),
            ),
        )
    }
}

/** Draws its content [scale] times bigger and takes the bigger space in the layout. */
@Composable
private fun ScaleUp(scale: Float, content: @Composable () -> Unit) {
    Layout(content = content) { measurables, _ ->
        val p = measurables.firstOrNull()?.measure(Constraints())
        if (p == null) {
            layout(0, 0) {}
        } else {
            layout((p.width * scale).roundToInt(), (p.height * scale).roundToInt()) {
                p.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

/**
 * The clock of Simple mode, with the weather under it when given. It is drawn between the photo and
 * the foreground cutout, so the cutout can cover it.
 * [style] is the style chosen in Control Center > Clock: Classic gives the big frosted digits (with the
 * date above); the other styles (Stacked, Analog, Pill, Flip) are drawn bigger, as on the normal home screen.
 * [sun] = (sunrise, sunset) in milliseconds adds the sun arc around the clock.
 */
@Composable
fun DepthClock(
    modifier: Modifier = Modifier,
    style: Int = ClockStyle.CLASSIC,
    sun: Pair<Long, Long>? = null,
    weather: (@Composable () -> Unit)? = null,
    soft: ImageBitmap? = null,
    frosted: ImageBitmap? = null,
) {
    var scene by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val arc = sun?.takeIf { DepthSettings.sunArc }
    val grow = listOf(0.75f, 1f, 1.25f)[DepthSettings.size]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(style) {
        // The Classic clock shows no seconds, so it only needs to redraw once a minute.
        val step = if (style == ClockStyle.CLASSIC) 60_000L else 1000L
        while (true) {
            now = System.currentTimeMillis()
            delay(step - now % step)
        }
    }
    val time = remember(now / 60_000L) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
    val date = remember(now / 3_600_000L) { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)) }
    val ink = Color(0xFFF2F6F7)
    val classic = style == ClockStyle.CLASSIC
    Box(modifier.onGloballyPositioned { scene = it }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.offset(DepthSettings.clockX.dp, DepthSettings.clockY.dp).padding(top = 36.dp).fillMaxWidth(0.74f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (classic) {
                BasicText(
                    date,
                    style = TextStyle(
                        color = ink.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Default, textAlign = TextAlign.Center,
                    ),
                )
                Spacer(Modifier.height(6.dp))
            }
            val clock: @Composable () -> Unit = {
                if (classic) {
                    GlassClockText(time, (if (arc != null) ClockSizeWithArc else ClockSizeNoArc) * grow, ClockGlass(soft, frosted) { scene })
                } else {
                    ScaleUp(1.5f * grow) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ClockBody(style, now, time, date, scale = 1f, align = Alignment.CenterHorizontally)
                        }
                    }
                }
            }
            if (arc != null) SunArcClock(arc.first, arc.second, now, clock) else clock()
            if (weather != null) {
                Box(Modifier.padding(top = 10.dp)) { weather() }
            }
        }
    }
}
