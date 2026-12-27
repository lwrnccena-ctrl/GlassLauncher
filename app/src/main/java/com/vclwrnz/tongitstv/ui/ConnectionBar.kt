package com.vclwrnz.tongitstv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

/** Stays on screen at the top while an online game has lost its connection and is trying to get back in. */
@Composable
internal fun ConnectionBar(link: OnlineLink?) {
    val l = link ?: return
    if (!l.started || !l.reconnecting) return
    var dots by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(450); dots = (dots + 1) % 4 } }
    val waiting = !Net.online
    val head = "RECONNECTING" + ".".repeat(dots)
    val sub = if (waiting) "Waiting for the internet to come back" else "Try ${l.attempts.coerceAtLeast(1)} of ${l.maxTries}  ·  your seat is kept"
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.zIndex(700f).offset(560.dp, 24.dp).width(800.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.clip(shape).frosted(shape, Color(0xF0200608)).border(4.dp, Color(0xFFF09595), shape).padding(horizontal = 36.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(head, 42f, Color(0xFFF09595), FontWeight.Black, spacing = 6f, center = true)
                Txt(sub, 26f, Cream, FontWeight.Medium, center = true)
            }
        }
    }
}

/** A short notice at the bottom (about 3 s) each time [tick] goes up, e.g. no internet or the server can't be reached. */
@Composable
internal fun Notice(text: String, tick: Int) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { if (tick > 0) { shown = true; delay(3200); shown = false } }
    if (!shown) return
    val shape = RoundedCornerShape(36.dp)
    Box(Modifier.zIndex(800f).offset(310.dp, 905.dp).width(1300.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.clip(shape).frosted(shape, Color(0xF0200608)).border(3.dp, Color(0xFFF09595), shape).padding(horizontal = 32.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Txt(text, 30f, Color(0xFFF09595), FontWeight.Black, center = true) }
    }
}

/**
 * PLAY ONLINE was pressed: a full-screen CONNECTING screen in the same look as the opening loading screen (solid black over the
 * whole screen, wordmark, gold bar, four aces), shown while the game connects to its server. Back cancels.
 */
@Composable
internal fun ConnectingOverlay(show: Boolean) {
    if (!show) return
    var dots by remember { mutableStateOf(0) }
    var shown by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        // No real percentage while connecting, so the bar and the aces run round and round until the server answers.
        var t = 0L
        while (true) { shown = (t % 1800L) / 1800f; t += 16; delay(16) }
    }
    LaunchedEffect(Unit) { while (true) { delay(450); dots = (dots + 1) % 4 } }
    LoadingLook(
        shown = shown, status = "Connecting to server" + ".".repeat(dots), right = "",
        modifier = Modifier.zIndex(750f).fillMaxSize().pointerInput(Unit) { detectTapGestures { } },
        footer = "Back: cancel",
    )
}
