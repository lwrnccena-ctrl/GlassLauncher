package com.fares.glass.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlin.math.abs

/**
 * Touch support for phones. Glass is built for a remote, so a finger does what the remote does:
 *  - a swipe moves the selection like the arrow keys (the finger drags the content: swipe up = Down key);
 *    a long drag keeps stepping, a short flick makes one step;
 *  - a tap that no button, tile or menu row took is "OK" ([onTap]).
 * Nothing here handles taps on tiles or buttons: those have their own tap handlers, which take the tap first.
 *
 * [onStep] gets the direction of the arrow key: dx -1 = Left, +1 = Right, dy -1 = Up, +1 = Down.
 * The two lambdas are read again for every gesture, so they may change between compositions.
 */
fun Modifier.touchDpad(
    stepXPx: Float,
    stepYPx: Float,
    onStep: (dx: Int, dy: Int) -> Unit,
    onTap: (Offset) -> Unit,
): Modifier = pointerInput(stepXPx, stepYPx) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var total = Offset.Zero
        var dragging = false
        var horizontal = true
        var carry = 0f
        var steps = 0
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (change.changedToUpIgnoreConsumed()) {
                if (dragging) {
                    // A short flick that never reached a full step still moves one.
                    if (steps == 0) {
                        val d = if (horizontal) total.x else total.y
                        val min = (if (horizontal) stepXPx else stepYPx) * 0.35f
                        if (abs(d) >= min) emit(horizontal, d, onStep)
                    }
                } else {
                    // Tap: only when no tile, button or menu row took it (they consume the release).
                    val after = awaitPointerEvent(PointerEventPass.Final)
                    val c = after.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.isConsumed) onTap(down.position)
                }
                return@awaitEachGesture
            }
            if (change.isConsumed && !dragging) return@awaitEachGesture // a child is handling it (e.g. a slider)
            val delta = change.positionChange()
            total += delta
            if (!dragging && total.getDistance() > slop) {
                dragging = true
                horizontal = abs(total.x) >= abs(total.y)
                carry = if (horizontal) total.x else total.y
            } else if (dragging) {
                carry += if (horizontal) delta.x else delta.y
            }
            if (dragging) {
                change.consume() // cancels a tap on the tile under the finger
                val step = if (horizontal) stepXPx else stepYPx
                while (abs(carry) >= step) {
                    val sign = if (carry > 0) 1f else -1f
                    emit(horizontal, sign, onStep)
                    carry -= sign * step
                    steps++
                }
            }
        }
    }
}

// The finger drags the content, so the selection moves the opposite way.
private fun emit(horizontal: Boolean, amount: Float, onStep: (Int, Int) -> Unit) {
    val s = if (amount > 0) -1 else 1
    if (horizontal) onStep(s, 0) else onStep(0, s)
}
