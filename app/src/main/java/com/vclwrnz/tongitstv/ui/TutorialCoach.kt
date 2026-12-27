package com.vclwrnz.tongitstv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.Meld
import com.vclwrnz.tongitstv.game.Phase
import com.vclwrnz.tongitstv.game.meldCandidates
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------------------------------------------------
// HOW TO PLAY. Two parts:
//  1. TutorialIntro: three full-screen pages on top of the main page (the screens, the game modes, the controls). The last OK
//     calls vm.startTutorial(), which opens a practice table.
//  2. TutorialCoach: a panel at the top of that table. It reads the live game (whose turn, which phase, which cards you picked)
//     and says what to do next, so it works with any deal; nothing is scripted.
// ---------------------------------------------------------------------------------------------------------------------

/** Title and text for the coach panel, from the state of the table right now. */
internal fun coachText(s: TableState): Pair<String, String> {
    val me = s.human
    val mine = s.handOf(me).map { it.card }
    val myTurn = s.turn == me && s.result == null && s.challenge == null && s.revealed
    val sel = s.selected.toList()
    val fitsTable: (com.vclwrnz.tongitstv.game.Card) -> Boolean = { c -> s.melds.any { ml -> ml.any { m -> Meld.isValid(m.cards + c) } } }
    return when {
        s.result != null ->
            "ROUND OVER" to "The winner takes the bet. VIEW lets you look at every hand. NEXT ROUND deals again. Practice rounds never use your chips."
        s.dealingNow || !s.revealed ->
            "DEALING" to "The dealer gets 13 cards and plays first. Everyone else gets 12. Your hand turns face up when the dealing is done."
        !myTurn ->
            "${s.names.getOrNull(s.turn) ?: "Opponent"}'S TURN" to "Watch what they take, lay down and throw away. The cards they discard pile up in the middle, and you may TAKE the top one if it helps."
        s.phase == Phase.DRAW -> {
            val fight = if (s.melds[me].isNotEmpty()) " You have a meld down, so you may also FIGHT: hold OK to end the round on points." else ""
            "YOUR TURN: DRAW" to "Press DRAW (2) or select the deck for a new card. TAKE (3) grabs the top discard, but only if it makes a meld with your cards (they light up blue).$fight"
        }
        sel.isEmpty() -> when {
            meldCandidates(mine).any { m -> m.none { it.isJoker } } ->
                "YOU CAN MELD" to "A meld is 3 or 4 of a kind, or 3 or more in a row of one suit. Select the cards with OK, then press MELD (4). MELD with nothing selected lists your options."
            mine.any(fitsTable) ->
                "YOU CAN SAPAW" to "A card in your hand fits a meld on the table. Select it, then press SAPAW (5) to add it."
            else ->
                "NO MELD YET" to "Every turn ends with a DISCARD. Select the card you need least and press DISCARD (6). HAND'S VALUE on the right counts the cards outside combos: lowest wins a fight."
        }
        sel.size >= 3 && Meld.isValid(sel) -> "READY TO MELD" to "Those cards make a meld. Press MELD (4) to lay them on the table."
        sel.size == 1 && fitsTable(sel[0]) -> "SAPAW" to "That card fits a meld on the table. Press SAPAW (5) to add it there."
        sel.size == 1 -> "DISCARD" to "Press DISCARD (6) to throw that card away and end your turn. Select a different card to change your mind."
        else -> "NOT A MELD YET" to "Those cards don't make a set or a run. Select a card again to unselect it."
    }
}

/** The coach panel, top centre of the practice table. */
@Composable
internal fun TutorialCoach(vm: TableViewModel) {
    val s = vm.state
    if (!s.tutorial || vm.mode == null) return
    val (title, body) = coachText(s)
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.zIndex(250f).offset(430.dp, 10.dp).width(960.dp)
            .clip(shape).frosted(shape, Color(0xE60B0409)).border(3.dp, Gold, shape)
            .padding(horizontal = 26.dp, vertical = 12.dp),
    ) {
        Column {
            Txt(title, 30f, Gold, FontWeight.Black, spacing = 2f)
            Txt(body, 22f, Cream, FontWeight.Medium)
            Txt("HOW TO PLAY  ·  practice table, no chips are won or lost  ·  Back: leave", 17f, Color(0xFFE0A030), FontWeight.Medium)
        }
    }
}

/** The three introduction pages. [open] is true while they are showing; OK goes on, Back goes back (and closes on the first page). */
@Composable
internal fun TutorialIntro(open: Boolean, onClose: () -> Unit, onStart: () -> Unit) {
    var page by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    val offline = rememberTileArt("tile_offline")
    val online = rememberTileArt("tile_online")
    val classic = rememberTileArt("tile_classic")
    val joker = rememberTileArt("tile_joker")
    val time = rememberTileArt("tile_time")
    LaunchedEffect(open) { if (open) page = 0 }
    val pulse = rememberInfiniteTransition(label = "tapHint").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "tapHintA")
    LaunchedEffect(open, page) {
        if (open) repeat(10) { try { focus.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
    }
    if (!open) return
    BackHandler(enabled = true) { if (page > 0) page-- else onClose() }
    @Composable
    fun pic(bmp: androidx.compose.ui.graphics.ImageBitmap?, x: Float, y: Float, w: Float, h: Float) {
        if (bmp != null) Image(bmp, null, Modifier.offset(x.dp, y.dp).size(w.dp, h.dp), contentScale = ContentScale.Fit)
    }
    Box(Modifier.zIndex(300f).fillMaxSize()) {
        // The dark cover runs past both sides of the 1920 design, so no strip of the page behind it shows on wide phones.
        Box(
            at(-1400f, 0f, 4720f, 1080f).background(Color(0xF20B0409))
                .focusRequester(focus)
                .clickable { SoundFx.click(); if (page < 2) page++ else onStart() },
        )
        Txt("HOW TO PLAY", 28f, Color(0xFFE0A030), FontWeight.Bold, spacing = 6f, center = true, modifier = at(0f, 54f, 1920f))
        when (page) {
            0 -> {
                Txt("TWO WAYS TO PLAY", 64f, Gold, FontWeight.Black, spacing = 3f, center = true, modifier = at(0f, 110f, 1920f))
                pic(offline, 250f, 250f, 560f, 447f)
                pic(online, 1110f, 250f, 560f, 447f)
                Txt("PLAY OFFLINE: against two computer players", 30f, Cream, FontWeight.Bold, center = true, modifier = at(190f, 720f, 680f))
                Txt("PLAY ONLINE: real players, by quick match or a room code", 30f, Cream, FontWeight.Bold, center = true, modifier = at(1050f, 720f, 680f))
                Txt("SETTINGS is at the top right. Your chips, coins and SWAP are at the bottom. Select your portrait for your profile.", 26f, Cream, FontWeight.Medium, center = true, modifier = at(260f, 840f, 1400f))
            }
            1 -> {
                Txt("CHOOSE YOUR GAME", 64f, Gold, FontWeight.Black, spacing = 3f, center = true, modifier = at(0f, 110f, 1920f))
                pic(classic, 170f, 270f, 460f, 367f)
                pic(joker, 730f, 270f, 460f, 367f)
                pic(time, 1290f, 270f, 460f, 367f)
                Txt("CLASSIC: 52 cards, no jokers", 28f, Cream, FontWeight.Bold, center = true, modifier = at(150f, 660f, 500f))
                Txt("JOKER SAGA: jokers join the deck", 28f, Cream, FontWeight.Bold, center = true, modifier = at(710f, 660f, 500f))
                Txt("TIME TRIAL: a clock on every turn", 28f, Cream, FontWeight.Bold, center = true, modifier = at(1270f, 660f, 500f))
                Txt("Then pick your bet. Every player puts it in each round and the winner takes it. Higher bets unlock new places.", 26f, Cream, FontWeight.Medium, center = true, modifier = at(260f, 800f, 1400f))
            }
            else -> {
                Txt("THE CONTROLS", 64f, Gold, FontWeight.Black, spacing = 3f, center = true, modifier = at(0f, 110f, 1920f))
                Txt("D-pad or swipe: move   ·   OK or tap: select", 36f, Cream, FontWeight.Bold, center = true, modifier = at(0f, 290f, 1920f))
                Txt("2 DRAW   ·   3 TAKE   ·   4 MELD   ·   5 SAPAW   ·   6 DISCARD   ·   1 SORT", 36f, Cream, FontWeight.Bold, center = true, modifier = at(0f, 370f, 1920f))
                Txt("Hold OK: call FIGHT (you need a meld on the table)", 36f, Cream, FontWeight.Bold, center = true, modifier = at(0f, 450f, 1920f))
                Txt("Back: leave the table", 36f, Cream, FontWeight.Bold, center = true, modifier = at(0f, 530f, 1920f))
                Txt("Next is a practice round on a real table. A coach tells you what to do at every step, and no chips are won or lost.", 28f, Gold, FontWeight.Medium, center = true, modifier = at(260f, 700f, 1400f))
            }
        }
        Txt(
            if (page < 2) "TAP ANYWHERE  or  press OK  ▶" else "TAP  or  press OK  ▶  START PRACTICE",
            34f, Gold, FontWeight.Black, center = true, modifier = at(0f, 905f, 1920f).alpha(pulse.value),
        )
        Txt(
            "${page + 1} / 3   ·   " + (if (page < 2) "OK: next" else "OK: START PRACTICE") + "   ·   Back: " + (if (page > 0) "previous" else "close"),
            26f, Cream, FontWeight.Medium, center = true, modifier = at(0f, 990f, 1920f),
        )
    }
}

/** Points at the button to press next: a pulsing ring around it and a label above it, worked out from the same table state as the coach text. */
@Composable
internal fun TutorialPointer(vm: TableViewModel) {
    val s = vm.state
    val pulse = rememberInfiniteTransition(label = "pointer").animateFloat(0f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pointerA")
    if (!s.tutorial || vm.mode == null) return
    val me = s.human
    val myTurn = s.turn == me && s.result == null && s.challenge == null && s.revealed
    if (!myTurn) return
    val mine = s.handOf(me).map { it.card }
    val sel = s.selected.toList()
    val fitsTable: (com.vclwrnz.tongitstv.game.Card) -> Boolean = { c -> s.melds.any { ml -> ml.any { m -> Meld.isValid(m.cards + c) } } }
    val pick: Triple<Float, String, String>? = when {
        s.phase == Phase.DRAW -> Triple(820f, "2", "DRAW")
        sel.isEmpty() -> when {
            meldCandidates(mine).any { m -> m.none { it.isJoker } } -> Triple(1230f, "4", "MELD")
            mine.any(fitsTable) -> Triple(1435f, "5", "SAPAW")
            else -> Triple(1640f, "6", "DISCARD")
        }
        sel.size >= 3 && Meld.isValid(sel) -> Triple(1230f, "4", "MELD")
        sel.size == 1 && fitsTable(sel[0]) -> Triple(1435f, "5", "SAPAW")
        sel.size == 1 -> Triple(1640f, "6", "DISCARD")
        else -> null
    }
    val (bx, num, name) = pick ?: return
    val first = sel.isEmpty() && s.phase != Phase.DRAW
    val text = (if (first) "SELECT CARDS, THEN PRESS " else "PRESS ") + "$num · $name"
    val w = 640f
    val left = minOf(bx + 95f - w / 2f, 1920f - w - 10f)
    val shape = RoundedCornerShape(30.dp)
    val p = pulse.value
    Box(at(bx - 10f, 1000f, 210f, 80f).zIndex(255f).border((3f + 4f * p).dp, Gold.copy(alpha = 0.5f + 0.5f * p), shape))
    Box(at(left, 925f, w, 46f).zIndex(255f).clip(shape).background(Color(0xEE0B0409)).border(2.dp, Gold, shape))
    Txt(text, 26f, Gold, FontWeight.Black, center = true, modifier = at(left, 932f, w).zIndex(256f))
    Txt("▼", 34f, Gold, FontWeight.Black, center = true, modifier = at(bx + 55f, 968f + 8f * p, 80f).zIndex(256f))
}
