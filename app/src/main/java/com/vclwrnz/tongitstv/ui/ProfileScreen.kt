package com.vclwrnz.tongitstv.ui

import android.app.AlertDialog
import android.content.Context
import android.os.SystemClock
import android.text.InputFilter
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.OnlineAccount
import com.vclwrnz.tongitstv.game.Profile
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Felt = Color(0xFF4A0E18)
private val Band = Color(0xFF120609)
private val Edge = Color(0xFF5A400C)
private val TileBg = Color(0xFF260C18)
private val Soft = Color(0xFFE8D9B0)
private val Track = Color(0xFF2A0F1A)
private val LossRed = Color(0xFFA32D2D)

/** The portrait in your bottom bar on the main page and the bet selection: press it (OK or touch) to open the profile. */
@Composable
internal fun ProfileButton(onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        at(90f, 982f, 94f, 94f)
            .then(if (focused) Modifier.border(6.dp, Color.White) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable { SoundFx.click(); onOpen() },
    )
}

private fun askName(ctx: Context) {
    val input = EditText(ctx).apply {
        setText(Profile.username)
        setSingleLine(true)
        filters = arrayOf(InputFilter.LengthFilter(Profile.MAX_NAME))
        setSelection(text.length)
    }
    val dialog = AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("Your name")
        .setView(input)
        .setPositiveButton("Save") { _, _ -> Profile.setName(input.text.toString()) }
        .setNegativeButton("Cancel", null)
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
}

/** Everything drawn rather than laid out: the slim top and bottom bars and the dark panel behind the big picture. Design units (1920 x 1080). */
@Composable
private fun ProfileDecor() {
    Canvas(Modifier.fillMaxSize()) {
        val k = size.width / 1920f
        withTransform({ scale(k, k, Offset.Zero) }) {
            // the hero panel behind the picture
            drawRect(Color(0xFF2E0A14), Offset(0f, 104f), Size(660f, 896f))
            drawRect(Edge, Offset(660f, 104f), Size(6f, 896f))
            // top bar, bottom bar and their gold edges
            drawRect(Band, Offset(0f, 0f), Size(1920f, 96f))
            drawRect(Edge, Offset(0f, 96f), Size(1920f, 8f))
            drawRect(Edge, Offset(0f, 992f), Size(1920f, 8f))
            drawRect(Band, Offset(0f, 1000f), Size(1920f, 80f))
        }
    }
}

/**
 * The full-screen profile page (avatar-first layout). The big framed picture on the left and the name on the right are the two
 * things you can press: the picture opens the photo picker, the name opens a box to type a new one. Beside them: rank and
 * progress, then four tiles: win rate (with the wins and losses bar), games played, best streak, time played.
 */
@Composable
internal fun ProfileScreen(open: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val fade by animateFloatAsState(if (open) 1f else 0f, tween(220), label = "profileFade")
    if (fade <= 0f && !open) return
    val first = remember { FocusRequester() }
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(open) {
        if (open) repeat(10) { try { first.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
    }
    LaunchedEffect(open) {
        while (open) { now = SystemClock.elapsedRealtime(); delay(1000) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !Profile.setPicture(ctx, uri)) Toast.makeText(ctx, "Couldn't use that picture", Toast.LENGTH_SHORT).show()
    }
    val pickPhoto: () -> Unit = {
        try { picker.launch("image/*") } catch (_: Exception) { Toast.makeText(ctx, "No photo picker on this device", Toast.LENGTH_SHORT).show() }
    }
    var avFocus by remember { mutableStateOf(false) }
    var nameFocus by remember { mutableStateOf(false) }
    var backFocus by remember { mutableStateOf(false) }
    val avShape = RoundedCornerShape(24.dp)
    val nameShape = RoundedCornerShape(20.dp)
    val tileShape = RoundedCornerShape(30.dp)
    val ace = rememberTileArt("card_ace_spades")
    val king = rememberTileArt("card_king_hearts")
    var showOnline by remember { mutableStateOf(false) }   // which stats the page shows: offline or online
    var modeFocus by remember { mutableStateOf(false) }
    val gGames = if (showOnline) OnlineAccount.games else Profile.games
    val gWins = if (showOnline) OnlineAccount.wins else Profile.wins
    val gLosses = gGames - gWins
    val gRate = if (gGames == 0) 0 else Math.round(gWins * 100f / gGames)
    val gBest = if (showOnline) OnlineAccount.bestStreak else Profile.bestStreak
    val gRank = if (showOnline) OnlineAccount.rank else Profile.rank
    val gNext = if (showOnline) OnlineAccount.nextRank else Profile.nextRank
    val gProgress = if (showOnline) OnlineAccount.rankProgress else Profile.rankProgress
    val rate = if (gGames == 0) 0f else gWins.toFloat() / gGames
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade }.background(Felt)
            .pointerInput(Unit) { detectTapGestures { } }   // taps don't reach the page behind
    ) {
        ProfileDecor()
        Txt("LWRNZ CASINO", 34f, Gold, FontWeight.Bold, serif = true, spacing = 5f, modifier = at(40f, 24f, 420f))
        Txt("PROFILE", 34f, Cream, FontWeight.Black, spacing = 8f, modifier = at(480f, 24f, 300f))

        // Back (top right)
        val backShape = RoundedCornerShape(14.dp)
        Box(
            at(1680f, 19f, 200f, 58f).clip(backShape)
                .border(if (backFocus) 5.dp else 2.dp, if (backFocus) Color.White else Gold.copy(alpha = 0.6f), backShape)
                .onFocusChanged { backFocus = it.isFocused }
                .clickable { SoundFx.click(); onClose() },
            contentAlignment = Alignment.Center,
        ) { Txt("< BACK", 28f, Gold, FontWeight.Black, center = true) }

        // Switch between the offline and the online stats
        val tgShape = RoundedCornerShape(14.dp)
        Box(
            at(1100f, 19f, 560f, 58f).clip(tgShape)
                .border(if (modeFocus) 5.dp else 2.dp, if (modeFocus) Color.White else Gold.copy(alpha = 0.6f), tgShape)
                .onFocusChanged { modeFocus = it.isFocused }
                .clickable { SoundFx.click(); showOnline = !showOnline },
            contentAlignment = Alignment.Center,
        ) { Txt(if (showOnline) "ONLINE STATS  ·  OK: offline" else "OFFLINE STATS  ·  OK: online", 26f, Gold, FontWeight.Black, center = true) }

        // Two cards peek out from behind the picture frame
        if (ace != null) Image(ace, null, at(50f, 290f, 220f, 308f).graphicsLayer { rotationZ = -14f }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Low)
        if (king != null) Image(king, null, at(390f, 290f, 220f, 308f).graphicsLayer { rotationZ = 13f }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Low)

        // The big framed picture (press to change it)
        Box(
            at(120f, 180f, 420f, 560f).clip(avShape).background(Color(0xFF3A2F6B))
                .border(if (avFocus) 14.dp else 10.dp, if (avFocus) Color.White else Gold, avShape)
                .focusRequester(first)
                .onFocusChanged { avFocus = it.isFocused }
                .clickable { SoundFx.click(); pickPhoto() },
        ) { Portrait(YOU, Modifier.fillMaxSize()) }
        Box(at(96f, 160f, 80f, 80f).clip(RoundedCornerShape(40.dp)).background(Gold).border(6.dp, Band, RoundedCornerShape(40.dp)), contentAlignment = Alignment.Center) {
            Txt("+", 58f, Ink, FontWeight.Black, center = true)
        }
        Box(at(470f, 690f, 100f, 100f).clip(RoundedCornerShape(50.dp)).background(Gold).border(8.dp, Band, RoundedCornerShape(50.dp)), contentAlignment = Alignment.Center) {
            Txt("★", 52f, Ink, FontWeight.Black, center = true)
        }
        Txt("OK: change picture", 28f, Soft, FontWeight.Medium, center = true, modifier = at(0f, 850f, 660f))

        // The name (press to type a new one)
        Box(
            at(720f, 130f, 1140f, 120f).clip(nameShape).background(TileBg)
                .border(if (nameFocus) 6.dp else 3.dp, if (nameFocus) Color.White else Gold.copy(alpha = 0.7f), nameShape)
                .onFocusChanged { nameFocus = it.isFocused }
                .clickable { SoundFx.click(); askName(ctx) },
        ) {
            FitTxt(Profile.username, 84f, Cream, FontWeight.Black, modifier = at(40f, 12f, 780f))
            Txt("EDIT NAME", 28f, Gold, FontWeight.Black, spacing = 3f, modifier = at(880f, 42f, 220f))
        }

        // Rank and the way to the next one
        val pill = RoundedCornerShape(35.dp)
        Box(at(720f, 285f, 280f, 70f).clip(pill).background(Gold), contentAlignment = Alignment.Center) {
            Txt(gRank.title, 34f, Ink, FontWeight.Black, spacing = 3f, center = true)
        }
        Box(at(1030f, 310f, 460f, 24f).clip(RoundedCornerShape(12.dp)).background(Track)) {
            Box(Modifier.fillMaxHeight().width((460f * gProgress).dp).background(Gold))
        }
        val next = gNext
        Txt(
            if (next != null) "${next.minWins - gWins} wins to ${next.title}" else "TOP RANK",
            28f, Soft, FontWeight.Medium, modifier = at(1520f, 304f, 340f),
        )

        // Win rate, with the wins and losses bar
        Box(at(720f, 390f, 560f, 280f).clip(tileShape).background(TileBg).border(4.dp, Gold.copy(alpha = 0.5f), tileShape)) {
            Txt("WIN RATE", 30f, Soft, FontWeight.Medium, spacing = 3f, modifier = at(40f, 28f, 480f))
            FitTxt(if (gGames == 0) "-" else "${gRate}%", 110f, Gold, FontWeight.Black, modifier = at(40f, 70f, 480f))
            Box(at(40f, 196f, 480f, 26f).clip(RoundedCornerShape(13.dp)).background(if (gGames == 0) Track else LossRed)) {
                Box(Modifier.fillMaxHeight().width((480f * rate).dp).background(Gold))
            }
            Txt("${gWins} wins", 28f, Gold, FontWeight.Bold, modifier = at(40f, 232f, 240f))
            Box(at(280f, 232f, 240f, 40f), contentAlignment = Alignment.CenterEnd) {
                Txt("${gLosses} losses", 28f, Color(0xFFF09595), FontWeight.Bold)
            }
        }

        // Games played
        Box(at(1300f, 390f, 560f, 280f).clip(tileShape).background(TileBg).border(4.dp, Gold.copy(alpha = 0.5f), tileShape)) {
            Txt("GAMES PLAYED", 30f, Soft, FontWeight.Medium, spacing = 3f, modifier = at(40f, 28f, 480f))
            FitTxt(gGames.toString(), 140f, Gold, FontWeight.Black, modifier = at(40f, 90f, 480f))
        }

        // Best streak
        Box(at(720f, 700f, 560f, 280f).clip(tileShape).background(TileBg).border(4.dp, Gold.copy(alpha = 0.5f), tileShape)) {
            Txt("BEST STREAK", 30f, Soft, FontWeight.Medium, spacing = 3f, modifier = at(40f, 28f, 480f))
            Txt(gBest.toString(), 140f, Gold, FontWeight.Black, modifier = at(40f, 90f, 200f))
            Txt("wins in a row", 30f, Soft, FontWeight.Medium, modifier = at(40f + 80f * gBest.toString().length + 24f, 172f, 300f))
        }

        // Time played
        Box(at(1300f, 700f, 560f, 280f).clip(tileShape).background(TileBg).border(4.dp, Gold.copy(alpha = 0.5f), tileShape)) {
            Txt(if (showOnline) "ONLINE CHIPS" else "TIME PLAYED", 30f, Soft, FontWeight.Medium, spacing = 3f, modifier = at(40f, 28f, 480f))
            FitTxt(if (showOnline) String.format(java.util.Locale.US, "%,d", OnlineAccount.chips) else Profile.formatTime(Profile.totalMs(now)), 84f, Gold, FontWeight.Black, modifier = at(40f, 110f, 480f))
        }

        Box(at(900f, 1021f, 930f, 40f), contentAlignment = Alignment.CenterEnd) {
            Txt("D-pad: move  ·  OK: change picture or name  ·  Back: close", 24f, Cream, FontWeight.Medium)
        }
    }
}
