package com.fares.glass.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val MuteRed = Color(0xFFFF5A44)
private val FocusPurple = Color(0xFF7D5CF0)
private val FocusRing = Color(0xFFB9A2FF)

/** Remembers the first value, so nothing animates just because the Control Center opened. */
private class Seen(var value: Boolean)

/** The short dip of a button when its switch changes. */
@Composable
fun togglePress(on: Boolean): Float {
    val press = remember { Animatable(1f) }
    val seen = remember { Seen(on) }
    LaunchedEffect(on) {
        if (seen.value == on) return@LaunchedEffect
        seen.value = on
        press.animateTo(0.84f, tween(90))
        press.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
    }
    return press.value
}

/** Bell: turns red and a slash draws across it; the slash leaves and the bell swings when unmuted. */
@Composable
fun MuteIcon(muted: Boolean, focus: Float, ink: Color) {
    val base by animateColorAsState(if (muted) MuteRed else Color.White, tween(150), label = "bellColor")
    val color = lerp(base, if (muted) base else ink, focus.coerceIn(0f, 1f))
    val slash by animateFloatAsState(if (muted) 1f else 0f, tween(220), label = "bellSlash")
    val swing = remember { Animatable(0f) }
    val seen = remember { Seen(muted) }
    LaunchedEffect(muted) {
        if (seen.value == muted) return@LaunchedEffect
        seen.value = muted
        swing.snapTo(0f)
        if (!muted) swing.animateTo(0f, keyframes {
            durationMillis = 900
            22f at 135
            -18f at 290
            12f at 450
            -7f at 610
            3f at 760
        })
    }
    val bell = remember {
        Path().apply {
            moveTo(16f, 4f)
            cubicTo(11f, 4f, 8.5f, 8f, 8.5f, 13f)
            lineTo(8.5f, 18.5f)
            lineTo(6f, 22.5f)
            lineTo(6f, 24f)
            lineTo(26f, 24f)
            lineTo(26f, 22.5f)
            lineTo(23.5f, 18.5f)
            lineTo(23.5f, 13f)
            cubicTo(23.5f, 8f, 21f, 4f, 16f, 4f)
            close()
        }
    }
    Canvas(Modifier.size(30.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        scale(size.width / 32f, pivot = Offset.Zero) {
            rotate(swing.value, pivot = Offset(16f, 5f)) {
                drawPath(bell, color)
                drawArc(color, 0f, 180f, true, Offset(13f, 23f), Size(6f, 6f))
            }
            if (slash > 0.01f) {
                // A cut through the bell beside the slash, so the two stay apart.
                drawLine(Color.Black, Offset(7.5f, 3.5f), Offset(7.5f + 20.5f * slash, 3.5f + 20.5f * slash), 3f, blendMode = BlendMode.Clear)
                drawLine(color, Offset(5f, 5f), Offset(5f + 21.5f * slash, 5f + 21.5f * slash), 2.6f, StrokeCap.Round)
            }
        }
    }
}

/** Target: purple fills the button from the middle, the circle draws itself and the dot pops in. */
@Composable
fun FocusIcon(on: Boolean, focus: Float, ink: Color) {
    val fill by animateFloatAsState(if (on) 1f else 0f, tween(350, easing = FastOutSlowInEasing), label = "focusFill")
    val ring = remember { Animatable(1f) }
    val dot = remember { Animatable(1f) }
    val seen = remember { Seen(on) }
    LaunchedEffect(on) {
        if (seen.value == on) return@LaunchedEffect
        seen.value = on
        if (on) {
            ring.snapTo(0f)
            dot.snapTo(0f)
            launch { ring.animateTo(1f, tween(550)) }
            dot.animateTo(1f, keyframes {
                durationMillis = 450
                delayMillis = 350
                1.45f at 315
            })
        } else {
            ring.snapTo(1f)
            dot.snapTo(1f)
        }
    }
    val color = lerp(lerp(Color.White, ink, focus.coerceIn(0f, 1f)), Color.White, fill)
    Canvas(Modifier.fillMaxSize()) {
        // A white rim stays visible while the button is selected.
        drawCircle(FocusPurple, size.minDimension / 2f * fill * (1f - 0.12f * focus.coerceIn(0f, 1f)))
        val unit = 26.dp.toPx() / 24f
        val r = 9f * unit
        drawArc(
            color, -90f, 360f * ring.value, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2),
            style = Stroke(2f * unit, cap = StrokeCap.Round),
        )
        drawCircle(color, 4f * unit * dot.value, style = Stroke(2f * unit))
    }
}

/** The ring that spreads out from the Focus button when it is turned on. Drawn outside the button. */
@Composable
fun FocusRipple(on: Boolean, modifier: Modifier) {
    val wave = remember { Animatable(1f) }
    val seen = remember { Seen(on) }
    LaunchedEffect(on) {
        if (seen.value == on) return@LaunchedEffect
        seen.value = on
        if (on) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(700, delayMillis = 100))
        } else wave.snapTo(1f)
    }
    Canvas(modifier) {
        val w = wave.value
        if (w > 0f && w < 1f) {
            drawCircle(FocusRing.copy(alpha = 0.9f * (1f - w)), size.minDimension / 2f * (1f + 0.7f * w), style = Stroke(2.dp.toPx()))
        }
    }
}
