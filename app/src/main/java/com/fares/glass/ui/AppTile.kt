package com.fares.glass.ui

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.data.AppEntry
import com.fares.glass.gfx.AppVisual
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Corners of the app icons (Dock & icons > Icon shape): round, rounded or square. */
val TileShape: RoundedCornerShape
    get() = when (DockSettings.corner) {
        0 -> RoundedCornerShape(percent = 50)
        2 -> RoundedCornerShape(4.dp)
        else -> RoundedCornerShape(14.dp)
    }

private val labelStyle get() = TextStyle(
    fontFamily = Typo.family,
    color = Color.White,
    fontSize = 15.sp,
    fontWeight = FontWeight.Medium,
    textAlign = TextAlign.Center,
    shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f),
)

/**
 * tvOS-style app icon: when focused it springs larger, lifts (shadow), tilts in 3D toward the move
 * direction and wobbles back, while a sheen slides across its surface.
 * How it moves follows Dock & icons > Motion style (off / smooth / bouncy) and Focus zoom.
 */
@Composable
fun AppTile(
    entry: AppEntry,
    visual: AppVisual?,
    focused: Boolean,
    pressed: Boolean,
    jiggling: Boolean,
    /** Name under the icon when focused; not in the dock (first row) unless [labelAlways]. */
    showLabel: Boolean,
    nudge: Nudge,
    modifier: Modifier,
    /** The name stays visible under the icon even when it is not selected. */
    labelAlways: Boolean = false,
    /** Shows a small lock on the icon (the app asks for the PIN). */
    locked: Boolean = false,
    /** Blurred wallpaper, drawn behind the tile in the Glass icon style. */
    backdrop: Backdrop? = null,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val anim = DockSettings.anim
    val scaleSpec: AnimationSpec<Float> = when (anim) {
        0 -> snap()
        1 -> spring(dampingRatio = 1f, stiffness = if (pressed) 1400f else 380f)
        else -> spring(dampingRatio = 0.62f, stiffness = if (pressed) 1400f else 380f)
    }
    // "3D focus" option; it stays off when Motion style is Off.
    val deep = DockSettings.focus3d && anim != 0
    val scale by animateFloatAsState(
        when {
            pressed -> 1.04f
            focused -> Metrics.FOCUS_SCALE * (if (deep) 1.06f else 1f)
            else -> 1f
        },
        scaleSpec, label = "scale",
    )
    val liftSpec: AnimationSpec<Float> = if (anim == 0) snap() else tween(220)
    val lift by animateFloatAsState(if (focused) 1f else 0f, liftSpec, label = "lift")
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    LaunchedEffect(focused, nudge.tick, anim, deep) {
        if (!focused || anim == 0) return@LaunchedEffect
        val damping = if (deep) 0.45f else if (anim == 2) 0.28f else 0.75f
        val angle = if (deep) 18f else 8f
        launch {
            tiltY.snapTo(nudge.dx * angle)
            tiltY.animateTo(0f, spring(dampingRatio = damping, stiffness = 130f))
        }
        launch {
            tiltX.snapTo(-nudge.dy * angle)
            tiltX.animateTo(0f, spring(dampingRatio = damping, stiffness = 130f))
        }
    }
    val wiggle = if (jiggling) {
        rememberInfiniteTransition(label = "jiggle").animateFloat(
            -1.6f, 1.6f, infiniteRepeatable(tween(130), RepeatMode.Reverse), label = "wiggle",
        ).value
    } else 0f

    Box(modifier.size(Metrics.TileW, Metrics.TileH).onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(
            Modifier
                .size(Metrics.TileW, Metrics.TileH)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationX = tiltX.value
                    rotationY = tiltY.value
                    rotationZ = wiggle
                    cameraDistance = (if (deep) 8f else 14f) * density
                    // Glass tiles keep a small shadow at rest, so they sit above the wallpaper.
                    val rest = if (DockSettings.iconStyle == 1 && !VideoSettings.active) 6.dp.toPx() else 0f
                    shadowElevation = rest + lift * ((if (deep) 40.dp else 24.dp).toPx() - rest)
                    shape = TileShape
                    // Cozy Block and Logo only have their own outline, so nothing is clipped or shadowed.
                    val cozy = DockSettings.iconStyle >= 3
                    clip = !cozy
                    if (cozy) shadowElevation = 0f
                }
                .drawWithCache {
                    val rim = Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.55f), 0.5f to Color.White.copy(alpha = 0.08f),
                        1f to Color.White.copy(alpha = 0.22f),
                        start = Offset.Zero, end = Offset(size.width, size.height),
                    )
                    val topGloss = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.20f), 0.42f to Color.Transparent,
                    )
                    val corner = TileShape.topStart.toPx(size, this)
                    val dst = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    val glass = DockSettings.iconStyle == 1
                    // 3D edge: stacked strokes, wide and faint to narrow and bright, so the bevel fades in smoothly.
                    // Light comes from the top left, the bottom right falls into shade.
                    val bevel = Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.30f), 0.35f to Color.White.copy(alpha = 0.08f),
                        0.65f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.22f),
                        start = Offset.Zero, end = Offset(size.width, size.height),
                    )
                    val bevelWidths = floatArrayOf(10.dp.toPx(), 7.dp.toPx(), 4.5.dp.toPx(), 2.5.dp.toPx())
                    val radius = androidx.compose.ui.geometry.CornerRadius(corner)
                    onDrawBehind {
                        // Glass style: the piece of blurred wallpaper that lies under this tile.
                        val behind = if (glass && !VideoSettings.active) (backdrop?.soft ?: backdrop?.frosted) else null
                        if (behind != null && backdrop != null) {
                            drawImage(
                                behind,
                                dstOffset = IntOffset(-origin.x.roundToInt(), -origin.y.roundToInt()),
                                dstSize = backdrop.screen,
                                filterQuality = FilterQuality.Low,
                            )
                        }
                        if (visual != null) {
                            drawImage(visual.tile, dstSize = dst, filterQuality = FilterQuality.Medium)
                        } else {
                            drawRect(Color.White.copy(alpha = 0.12f))
                        }
                        if (DockSettings.iconStyle >= 3) {
                            // The focused block lights up like it is under the lamp.
                            if (lift > 0f && visual != null) {
                                drawImage(visual.tile, dstSize = dst, alpha = 0.18f * lift, blendMode = BlendMode.Plus)
                            }
                            if (DockSettings.iconStyle == 4 && lift > 0f) {
                                drawCircle(
                                    Brush.radialGradient(listOf(Color(0xFFFFD78C).copy(alpha = 0.28f * lift), Color.Transparent)),
                                )
                            }
                            return@onDrawBehind
                        }
                        if (lift > 0f) {
                            // The sheen follows the tilt, like light on a tvOS icon.
                            val shift = tiltY.value / (if (deep) 24f else 16f)
                            val sheen = Brush.linearGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.22f * lift),
                                1f to Color.Transparent,
                                start = Offset(size.width * (-0.25f + shift), 0f),
                                end = Offset(size.width * (0.55f + shift), size.height),
                            )
                            drawRect(sheen)
                            drawRect(topGloss, alpha = lift)
                        }
                        if (glass) {
                            for (w in bevelWidths) drawRoundRect(bevel, cornerRadius = radius, style = Stroke(w))
                        }
                        drawRoundRect(
                            rim, cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner),
                            style = Stroke(1.dp.toPx()), alpha = if (glass) 1f else 0.35f + 0.65f * lift,
                        )
                    }
                },
        ) {
            if (visual == null) {
                BasicText(entry.label, Modifier.align(Alignment.Center), style = labelStyle, maxLines = 1)
            }
        }
        if (locked) {
            // A small lock in the corner: this app asks for the PIN before it opens.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    rememberVectorPainter(Icons.Rounded.Lock), null, Modifier.size(12.dp),
                    colorFilter = ColorFilter.tint(Color.White),
                )
            }
        }
        if (showLabel) BasicText(
            entry.label,
            Modifier
                .align(Alignment.TopCenter)
                .requiredWidth(Metrics.TileW + 90.dp)
                .offset(y = Metrics.TileH + 10.dp + Metrics.TileH * (Metrics.FOCUS_SCALE - 1f) / 2)
                .graphicsLayer { alpha = if (labelAlways) 1f else lift },
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
