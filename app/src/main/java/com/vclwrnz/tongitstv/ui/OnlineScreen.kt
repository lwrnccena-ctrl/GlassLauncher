package com.vclwrnz.tongitstv.ui


import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.view.WindowManager
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vclwrnz.tongitstv.audio.SoundFx
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.vclwrnz.tongitstv.game.GameSettings
import kotlinx.coroutines.delay

/** Asks for the 4-letter code of a friend's room. */
internal fun askRoomCode(ctx: Context, onCode: (String) -> Unit) {
    val input = EditText(ctx).apply {
        hint = "ABCD"
        setSingleLine(true)
        filters = arrayOf(InputFilter.LengthFilter(4), InputFilter.AllCaps())
    }
    val dialog = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("Room code")
        .setView(input)
        .setPositiveButton("Join") { _, _ -> input.text.toString().trim().takeIf { it.length == 4 }?.let(onCode) }
        .setNegativeButton("Cancel", null)
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
}

private val Ice = Color(0xFFBFE9FF)
private val Cyan = Color(0xFF3FC8FF)
private val Steel = Color(0xFF2E78C7)
private val Mist = Color(0xFF8FB8DC)
/**
 * The waiting room, laid out like a matchmaking radar: a deep navy stage with gold rings that pulse outward from you and a beam
 * that sweeps round (both stay still on LOW graphics). You are the big portrait in the middle; the other seats sit on the lower
 * left and right, each a portrait with a name or a dashed "searching" circle with a blinking gold ring. The mode is at the top
 * left, the room code at the top right, LEAVE at the bottom left and a gold START at the bottom right (host); the bar under the
 * status fills as seats are taken. The table opens by itself when the server deals.
 */
@Composable
internal fun OnlineScreen(open: Boolean, link: OnlineLink?, onStart: () -> Unit, onCancel: () -> Unit) {
    val fade by animateFloatAsState(if (open) 1f else 0f, tween(220), label = "onlineFade")
    if (fade <= 0f && !open) return
    val first = remember { FocusRequester() }
    LaunchedEffect(open) {
        if (open) repeat(10) { try { first.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
    }
    // Low graphics: the rings, the beam and the blinking all stay still. Every value is only READ while drawing, so nothing recomposes per frame.
    val low = GameSettings.lowGraphics
    val pulseS: State<Float> = if (low) remember { mutableStateOf(0.7f) } else rememberInfiniteTransition(label = "lobbyPulse").animateFloat(
        0.15f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lobbyPulseT",
    )
    val spinS: State<Float> = if (low) remember { mutableStateOf(0f) } else rememberInfiniteTransition(label = "lobbySpin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "lobbySpinT",
    )
    val ringS: State<Float> = if (low) remember { mutableStateOf(0f) } else rememberInfiniteTransition(label = "radarRings").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "radarRingsT",
    )
    val sweepS: State<Float> = if (low) remember { mutableStateOf(0f) } else rememberInfiniteTransition(label = "radarSweep").animateFloat(
        0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "radarSweepT",
    )
    val code = link?.code
    val host = link != null && link.you == 0 && code != null && link.error == null
    val seats = link?.seats ?: emptyList()
    val n = if (seats.isEmpty()) 3 else seats.size
    val here = seats.count { it.name != "(empty)" }
    val youIdx = link?.you ?: -1
    val mine = if (youIdx in 0 until n) youIdx else 0
    val others = (0 until n).filter { it != mine }
    val title = if (code == null) "CREATING ROOM..." else if (here >= n) "ALL PLAYERS HERE" else "FINDING PLAYERS"
    val youName = seats.getOrNull(mine)?.name?.takeIf { it != "(empty)" } ?: "YOU"
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade }
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        RadarStage(low, ringS, sweepS)
        // ---- top: the mode on the left, the title in the middle, the room code on the right
        Txt("ONLINE", 22f, Color(0xFF7FD4FF), FontWeight.Bold, spacing = 10f, modifier = at(96f, 36f))
        Txt(onlineModeTitle(link?.mode), 58f, Color.White, FontWeight.Black, spacing = 4f, modifier = at(96f, 62f))
        Box(at(96f, 134f, 200f, 5f).background(Gold))
        Txt(title, 56f, Gold, FontWeight.Black, serif = true, spacing = 8f, center = true, modifier = at(480f, 52f, 960f))
        Box(at(1380f, 34f, 440f, 84f).clip(RoundedCornerShape(20.dp)).background(Color(0xCC081327))) {
            Canvas(Modifier.fillMaxSize()) { drawRoundRect(Gold.copy(alpha = 0.65f), cornerRadius = CornerRadius(20.dp.toPx()), style = Stroke(3.dp.toPx())) }
            if (code != null) {
                Txt("ROOM CODE", 20f, Ice, FontWeight.Medium, spacing = 8f, center = true, modifier = at(0f, 8f, 440f).padding(start = 8.dp))
                Txt(code, 44f, Gold, FontWeight.Black, spacing = 14f, center = true, modifier = at(0f, 32f, 440f).padding(start = 14.dp))
            } else {
                Txt("CREATING ROOM...", 30f, Ice, FontWeight.Black, center = true, modifier = at(0f, 26f, 440f))
            }
        }

        // ---- the other seats on the lower left and right of the ring (more than two spread out along the bottom arc)
        val m = others.size
        val angles: List<Float> = when (m) { 0 -> emptyList(); 1 -> listOf(90f); 2 -> listOf(150f, 30f); else -> List(m) { 160f - it * (140f / (m - 1)) } }
        for (k in others.indices) {
            val a = Math.toRadians(angles[k].toDouble())
            val cx = 960f + 285f * Math.cos(a).toFloat()
            val cy = 540f + 285f * Math.sin(a).toFloat()
            RadarSeat(cx, cy, 75f, others[k], seats.getOrNull(others[k]), code != null, pulseS, spinS)
        }

        // ---- you, in the middle of the radar
        val ry = 100f
        Box(at(960f - ry, 540f - ry, 2f * ry, 2f * ry).clip(CircleShape).background(Color(0xFF0B3B28))) { Portrait(YOU, Modifier.fillMaxSize()) }
        Canvas(at(960f - ry, 540f - ry, 2f * ry, 2f * ry)) {
            drawCircle(Gold.copy(alpha = 0.55f + 0.45f * pulseS.value), size.minDimension / 2f - 3.dp.toPx(), style = Stroke(6.dp.toPx()))
        }
        Txt(youName, 36f, Gold, FontWeight.Black, center = true, modifier = at(960f - 140f, 540f + ry + 14f, 280f))
        Txt(if (youIdx == 0) "YOU  ·  HOST" else "YOU", 22f, Ice, FontWeight.Bold, spacing = 2f, center = true, modifier = at(960f - 140f, 540f + ry + 60f, 280f))

        // ---- bottom: LEAVE, the status, how many seats are taken, START (host)
        OnlineButton("LEAVE", at(96f, 888f, 300f, 96f), first, false, onCancel)
        Txt(link?.error ?: link?.status ?: "", 30f, if (link?.error != null) Color(0xFFF09595) else Color.White, FontWeight.Bold, center = true, modifier = at(560f, 880f, 800f))
        Txt(if (host) "$here / $n players" else "$here / $n players  ·  the game starts by itself", 24f, Cyan, FontWeight.Medium, center = true, modifier = at(460f, 928f, 1000f))
        Box(at(660f, 984f, 600f, 10f).clip(RoundedCornerShape(5.dp)).background(Color(0x26FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(if (n > 0) (here.toFloat() / n).coerceIn(0f, 1f) else 0f).background(Gold))
        }
        if (host) OnlineButton("START", at(1360f, 860f, 464f, 132f), null, true, onStart, sub = "fills empty seats with bots")
        else Box(at(1360f, 884f, 464f, 100f).clip(RoundedCornerShape(50)).background(Color(0x990B1E3F))) {
            Canvas(Modifier.fillMaxSize()) { drawRoundRect(Gold.copy(alpha = 0.5f), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(3.dp.toPx())) }
            Txt("WAITING FOR HOST", 32f, Ice, FontWeight.Black, spacing = 3f, center = true, modifier = at(0f, 32f, 464f))
        }
    }
}

/** The stage: a deep navy fade, gold rings that pulse outward from the middle and a beam that sweeps round. Drawn past both sides of the 1920-wide design so wide phones show no bars. */
@Composable
private fun RadarStage(low: Boolean, ringS: State<Float>, sweepS: State<Float>) {
    Canvas(Modifier.fillMaxSize()) {
        val k = 1.dp.toPx()
        val w = size.width
        val h = size.height
        val ext = 1400.dp.toPx()
        drawRect(
            Brush.radialGradient(listOf(Color(0xFF0F3550), Color(0xFF05121C)), center = Offset(w / 2f, h * 0.52f), radius = w * 0.62f),
            topLeft = Offset(-ext, 0f), size = Size(w + 2f * ext, h),
        )
        val c = Offset(960f * k, 540f * k)
        val rMax = 390f * k
        if (low) {
            drawCircle(Gold.copy(alpha = 0.28f), rMax * 0.5f, c, style = Stroke(2f * k))
            drawCircle(Gold.copy(alpha = 0.16f), rMax * 0.75f, c, style = Stroke(2f * k))
        } else {
            for (j in 0 until 3) {
                val p = (ringS.value + j / 3f) % 1f
                drawCircle(Gold.copy(alpha = 0.7f * (1f - p)), rMax * (0.34f + 0.66f * p), c, style = Stroke(3f * k))
            }
            rotate(sweepS.value, c) {
                drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.78f to Color.Transparent, 1f to Gold.copy(alpha = 0.38f), center = c), rMax, c)
            }
        }
    }
}

/** Someone who has no picture in the game yet (an online player) gets a drawn face made from their name, so it is always the same one. */
private fun lobbyPersona(name: String, you: Boolean): Persona {
    if (you) return YOU
    (ROSTER + VIPS).firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it }
    val h = name.hashCode() and 0x7fffffff
    val bgs = longArrayOf(0xFF3A2F6B, 0xFF1F3A6B, 0xFF1E4D3A, 0xFF5E2A4A, 0xFF5E3A2A, 0xFF1F5E5E)
    val skins = longArrayOf(0xFFE0AC69, 0xFFC68642, 0xFFF1C27D, 0xFFFFDBAC, 0xFF8D5524)
    val shirts = longArrayOf(0xFFF2C14E, 0xFF3B82F6, 0xFFE8639A, 0xFF2E9B5F, 0xFF8E5CD6, 0xFFEF8A2E)
    return Persona(name, bgs[h % bgs.size], skins[(h / 7) % skins.size], 0xFF2B1B10, shirts[(h / 13) % shirts.size], (h / 3) % 6)
}

/**
 * One of the other seats: a round portrait with a cyan outline, a green tick, the name and the role under it; an empty seat is a
 * dashed circle with a searching arc, a blinking gold ring and "SEARCHING" under it.
 */
@Composable
private fun RadarSeat(cx: Float, cy: Float, r: Float, i: Int, seat: SeatInfo?, hasCode: Boolean, pulseS: State<Float>, spinS: State<Float>) {
    val empty = seat == null || seat.name == "(empty)"
    if (empty) {
        val box = 2f * (r + 20f)
        Canvas(at(cx - box / 2f, cy - box / 2f, box, box)) {
            val k = 1.dp.toPx()
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Gold.copy(alpha = 0.15f + 0.85f * pulseS.value), (r + 12f) * k, c, style = Stroke(2f * k))
            drawCircle(Color(0x59000000), r * k, c)
            drawCircle(Ice.copy(alpha = 0.7f), r * k, c, style = Stroke(3f * k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * k, 10f * k))))
            drawArc(Cyan, spinS.value, 80f, false, Offset(c.x - r * k, c.y - r * k), Size(2f * r * k, 2f * r * k), style = Stroke(5f * k, cap = StrokeCap.Round))
        }
        Txt("...", 54f, Ice, FontWeight.Black, center = true, modifier = at(cx - r, cy - 38f, 2f * r))
        Txt("SEARCHING", 24f, Ice, FontWeight.Bold, spacing = 4f, center = true, modifier = at(cx - 150f, cy + r + 30f, 300f))
        if (hasCode) Txt("Share the room code", 20f, Mist, FontWeight.Medium, center = true, modifier = at(cx - 150f, cy + r + 62f, 300f))
    } else {
        Box(at(cx - r, cy - r, 2f * r, 2f * r).clip(CircleShape).background(Color(0xFF0B3B28))) {
            val pic = seat!!.pic   // the player's own profile picture, sent by the server
            if (pic != null) Image(pic, seat.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
            else Portrait(lobbyPersona(seat.name, false), Modifier.fillMaxSize())
        }
        Box(at(cx - r, cy - r, 2f * r, 2f * r).border(4.dp, Cyan, CircleShape))
        Canvas(at(cx + r * 0.62f, cy + r * 0.62f, 40f, 40f)) {
            drawCircle(Color(0xFF4ADE80))
            drawLine(Color(0xFF052E16), Offset(size.width * 0.27f, size.height * 0.52f), Offset(size.width * 0.44f, size.height * 0.68f), 5.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFF052E16), Offset(size.width * 0.44f, size.height * 0.68f), Offset(size.width * 0.74f, size.height * 0.34f), 5.dp.toPx(), StrokeCap.Round)
        }
        Txt(seat!!.name, 32f, Color.White, FontWeight.Black, center = true, modifier = at(cx - 150f, cy + r + 14f, 300f))
        val tags = buildList { if (i == 0) add("HOST"); if (seat.bot) add("BOT") }.joinToString("  ·  ").ifEmpty { "PLAYER" }
        Txt(tags, 20f, Ice, FontWeight.Bold, spacing = 2f, center = true, modifier = at(cx - 150f, cy + r + 54f, 300f))
    }
}

@Composable
private fun OnlineButton(text: String, modifier: Modifier, requester: FocusRequester?, primary: Boolean, onClick: () -> Unit, sub: String? = null) {
    var focused by remember { mutableStateOf(false) }
    val fill = if (primary) Brush.verticalGradient(listOf(Color(0xFFF3D98A), Color(0xFFC99A2E)))
    else Brush.verticalGradient(listOf(Color(0x990B1E3F), Color(0x99091A38)))
    val edge = if (focused) Color.White else Gold
    val line = if (focused) 8.dp else 3.dp
    Box(
        modifier.clip(RoundedCornerShape(50)).background(fill)
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable { SoundFx.click(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { drawRoundRect(edge, cornerRadius = CornerRadius(size.height / 2f), style = Stroke(line.toPx())) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(text, if (primary) 58f else 38f, if (primary) Color(0xFF2A1A05) else Gold, FontWeight.Black, spacing = 3f, center = true)
            if (sub != null) Txt(sub, 20f, Color(0xFF4A3205), FontWeight.Bold, center = true)
        }
    }
}
private val OnlineSoft = androidx.compose.ui.graphics.Color(0xFFE8D9B0)

internal fun onlineModeTitle(m: String?): String = when (m) { "joker" -> "JOKER SAGA"; "time" -> "TIME TRIAL"; else -> "CLASSIC" }

/** Asks which mode to play online (Quick match and Create room). */
internal fun askOnlineMode(ctx: Context, onMode: (String) -> Unit) {
    val modes = listOf("classic", "joker", "time")
    val labels = arrayOf("Classic", "Joker Saga  (2 wild jokers)", "Time Trial  (15 second turns)")
    val dialog = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("Online mode")
        .setItems(labels) { _, which -> onMode(modes[which]) }
        .setNegativeButton("Cancel", null)
        .create()
    dialog.show()
}
