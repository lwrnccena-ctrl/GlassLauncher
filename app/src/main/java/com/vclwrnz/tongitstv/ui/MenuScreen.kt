package com.vclwrnz.tongitstv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.audio.Speech
import com.vclwrnz.tongitstv.game.Card
import com.vclwrnz.tongitstv.game.GameMode
import com.vclwrnz.tongitstv.game.GameSettings
import com.vclwrnz.tongitstv.game.Rank
import com.vclwrnz.tongitstv.game.Suit
import kotlinx.coroutines.delay

private val MenuGoldDk = Color(0xFF8A6418)
private val MenuGoldDk2 = Color(0xFF5A400C)
private val MenuCardBg = Color(0xFF1A0710)
private val MenuRail = Color(0xFF3A2012)

/** -1..1 wave. [clock] runs 0..1 over 16 s; [cycles] is how many times it repeats in that time. */
private fun wave(clock: Float, cycles: Int, phase: Float): Float =
    sin(2.0 * PI * (clock * cycles + phase)).toFloat()

/** A playing card that floats up and down and sways. It has a cast shadow and a visible edge. Moves only its layer, so it's cheap. */
@Composable
private fun FloatCard(
    clock: State<Float>, cycles: Int, phase: Float, baseRot: Float, sway: Float, bob: Float,
    modifier: Modifier, card: Card,
) {
    val corner = RoundedCornerShape(12.dp)
    // The card with its cast shadow and edge is one picture (assets/tiles/card_<rank>_<suit>.png); it only moves and tilts.
    val sprite = rememberTileArt("card_${card.rank.name.lowercase()}_${card.suit.name.lowercase()}")
    Box(
        modifier.size(110.dp, 154.dp).graphicsLayer {
            val w = wave(clock.value, cycles, phase)
            translationY = -(bob * (0.5f + 0.5f * w)).dp.toPx()
            rotationZ = baseRot + sway * w
        }
    ) {
        if (sprite != null) {
            androidx.compose.foundation.Image(
                sprite, null, at(0f, 0f, 120f, 168f),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
        } else {
            Box(Modifier.offset(6.dp, 10.dp).size(110.dp, 154.dp).clip(corner).background(Color.Black.copy(alpha = 0.35f)))
            Box(Modifier.offset(0.dp, 5.dp).size(110.dp, 154.dp).clip(corner).background(Color(0xFFCFC6AE)))
            CardFace(card, 110f, false, false)
        }
    }
}

/**
 * A card lying on the band at the same size as the cards on the tiles (110 x 154). It has a cast shadow and a visible edge, is
 * tilted, and fades in and out on its own rhythm ([cycles] times per 16 s, offset by [phase]). Only its layer changes, so it's cheap.
 */
@Composable
internal fun ScatterCard(clock: State<Float>, x: Float, y: Float, rot: Float, cycles: Int, phase: Float, card: Card) {
    val corner = RoundedCornerShape(12.dp)
    Box(
        at(x, y).size(110.dp, 154.dp).graphicsLayer {
            alpha = 0.08f + 0.92f * (0.5f + 0.5f * wave(clock.value, cycles, phase))
            rotationZ = rot
        }
    ) {
        Box(Modifier.offset(6.dp, 10.dp).size(110.dp, 154.dp).clip(corner).background(Color.Black.copy(alpha = 0.35f)))
        Box(Modifier.offset(0.dp, 5.dp).size(110.dp, 154.dp).clip(corner).background(Color(0xFFCFC6AE)))
        CardFace(card, 110f, false, false)
    }
}

/** How far the main page and the bet selection slide (design units). More than the half-width a wide phone adds on each side, so nothing peeks in. */
internal const val SLIDE_DIST = 2500f

/**
 * The main page's content: the two mode tiles, the speech button and the hint line. The table screen draws everything else
 * around it (bars, band, shield, your portrait and balance), so those stay put while this slides out to the left and the bet
 * selection slides in from the right. [slide] runs 0 (this page) -> 1 (bet selection). D-pad left/right moves between the
 * tiles, OK picks one. Only [active] while it is the page being shown.
 */
@Composable
internal fun ModePicker(
    active: Boolean, slide: () -> Float, focus: Int, settingsOpen: Boolean, onSettings: () -> Unit, onPick: (GameMode) -> Unit,
    coins: Int = 0, onSwap: () -> Unit = {}, trialBest: Int = 0, trialFastest: Int = 0, enter: () -> Float = { 1f },
) {
    val density = LocalDensity.current.density
    val classicFocus = remember { FocusRequester() }
    val jokerFocus = remember { FocusRequester() }
    val timeFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val hintAlpha by animateFloatAsState(if (settingsOpen) 0f else 1f, tween(200), label = "hintAlpha")
    val liveClock: State<Float> = rememberInfiniteTransition(label = "menu").animateFloat(
        0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "clock",
    )
    // Low graphics: this clock never starts, so the cards scattered over the band stand still.
    val clock: State<Float> = if (GameSettings.lowGraphics) remember { mutableStateOf(0f) } else liveClock
    // The tiles and their fan cards are pictures, so they move in low graphics too (moving a picture is cheap). Only if every picture is
    // there; otherwise they are drawn by code and follow the graphics setting like before.
    val picsReady = listOf("row_classic", "row_classic_f", "card_ace_spades", "card_king_hearts", "card_queen_clubs", "card_joker_spades", "card_joker_hearts")
        .map { rememberTileArt(it) != null }.all { it }
    val tileClock: State<Float> = if (picsReady) liveClock else clock
    LaunchedEffect(active) {
        if (active) {
            val target = when (focus) { 1 -> jokerFocus; 2 -> timeFocus; 3 -> settingsFocus; else -> classicFocus }
            repeat(10) { try { target.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
        }
    }
    Box(Modifier.fillMaxSize().focusProperties { canFocus = active }) {
      // The cards and the tiles slide out to the left.
      Box(Modifier.fillMaxSize().graphicsLayer { translationX = (-slide() + 1f - enter()) * SLIDE_DIST * density }) {
        // A few cards spread over the red band (never over the bars); each fades in and out on its own. The tiles lie on top.
        ScatterCard(clock, 55f, 285f, -14f, 2, 0.00f, Card(Rank.KING, Suit.DIAMONDS))
        ScatterCard(clock, 105f, 520f, 10f, 3, 0.35f, Card(Rank.SEVEN, Suit.CLUBS))
        ScatterCard(clock, 1745f, 290f, 13f, 2, 0.50f, Card(Rank.NINE, Suit.HEARTS))
        ScatterCard(clock, 1790f, 525f, -10f, 3, 0.85f, Card(Rank.ACE, Suit.CLUBS))
        ScatterCard(clock, 1735f, 760f, 9f, 2, 0.25f, Card(Rank.TEN, Suit.SPADES))
        ModeColumn(tileClock, classicFocus, jokerFocus, timeFocus, onPick, trialBest, trialFastest)
      }
      // The settings button and the hint stay where they are and just fade out.
      Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1f - slide()) * enter() }) {
        SettingsButton(settingsFocus, onSettings)
        SwapButton(coins > 0, onSwap)
        // The hint sits in your bar, like on the bet selection.
        Box(at(1000f, 1020f, 830f, 40f).graphicsLayer { alpha = hintAlpha }, contentAlignment = Alignment.CenterEnd) {
            Txt("D-pad or swipe: choose  ·  OK: play  ·  Back: home", 24f, Cream, FontWeight.Medium)
        }
      }
    }
}

/** Beside your coin count on the main page: swaps 1 coin for 100,000 chips (D-pad down from the tiles, OK). Dimmed with no coins. */
@Composable
private fun SwapButton(hasCoins: Boolean, onSwap: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(30.dp)
    Box(
        at(700f, 1004f, 112f, 70f)
            .clip(shape).background(if (hasCoins) Gold else Color(0xFF6B5A3A))
            .border(if (focused) 5.dp else 2.dp, if (focused) Color.White else Gold, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { SoundFx.click(); onSwap() },
        contentAlignment = Alignment.Center,
    ) { Txt("SWAP", 26f, Ink, FontWeight.Black, center = true) }
}

/** Top-right button on the main page: opens the settings page. */
@Composable
private fun SettingsButton(focusRequester: FocusRequester, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(at(1450f, 34f, 410f, 80f)) {
        Box(at(0f, 8f, 410f, 72f).clip(shape).background(MenuGoldDk))   // the button's edge
        Box(
            Modifier.size(410.dp, 72.dp)
                .clip(shape).background(Gold)
                .border(if (focused) 6.dp else 3.dp, if (focused) Color.White else Gold, shape)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .clickable { SoundFx.click(); onOpen() },
            contentAlignment = Alignment.Center,
        ) {
            Box(at(20f, 6f, 370f, 8f).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.35f)))
            Txt("SETTINGS", 32f, Ink, FontWeight.Black, spacing = 3f, center = true)
        }
    }
}

/** Under SETTINGS on the main page: opens the HOW TO PLAY tutorial. */
@Composable
private fun HowToButton(focusRequester: FocusRequester, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(at(1450f, 134f, 410f, 80f)) {
        Box(at(0f, 8f, 410f, 72f).clip(shape).background(MenuGoldDk))   // the button's edge
        Box(
            Modifier.size(410.dp, 72.dp)
                .clip(shape).background(Gold)
                .border(if (focused) 6.dp else 3.dp, if (focused) Color.White else Gold, shape)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .clickable { SoundFx.click(); onOpen() },
            contentAlignment = Alignment.Center,
        ) {
            Box(at(20f, 6f, 370f, 8f).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.35f)))
            Txt("HOW TO PLAY", 32f, Ink, FontWeight.Black, spacing = 3f, center = true)
        }
    }
}

/** A raised slab: cast shadow, a visible edge, a glossy top and an inner bevel. The focused one lifts, hovers and glows. */
@Composable
private fun ModeCard(
    x: Float, y: Float, mode: GameMode, tagline: String, lines: List<String>,
    clock: State<Float>, focusRequester: FocusRequester?, onPick: (GameMode) -> Unit,
    scale: Float = 1f, streak: Int = -1, fastest: Int = -1, art: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    // The whole tile (slab, shadow, border and all its text) is a picture, one for the normal and one for the focused look
    // (assets/tiles/tile_classic.png, tile_classic_f.png, tile_joker.png, tile_joker_f.png). The old drawn tile is only the fallback.
    val tileName = when (mode) { GameMode.CLASSIC -> "tile_classic"; GameMode.JOKER_SAGA -> "tile_joker"; GameMode.TIME_TRIAL -> "tile_time" }
    val pic = rememberTileArt(tileName)
    val picFocus = rememberTileArt(tileName + "_f")
    val lift = animateFloatAsState(if (focused) 1f else 0f, tween(180, easing = FastOutSlowInEasing), label = "lift")
    val shape = RoundedCornerShape(22.dp)
    Box(
        at(x, y, 680f, 520f).graphicsLayer {
            val l = lift.value
            val hover = 10f * (0.5f + 0.5f * wave(clock.value, 4, 0f)) * l
            translationY = -(14f * l + hover).dp.toPx()
            scaleX = scale * (1f + 0.05f * l); scaleY = scale * (1f + 0.05f * l)
        }
    ) {
        // Gold glow that pulses while focused.
        Box(
            at(-14f, -14f, 708f, 548f).graphicsLayer { alpha = lift.value * (0.14f + 0.20f * (0.5f + 0.5f * wave(clock.value, 4, 0f))) }
                .clip(RoundedCornerShape(34.dp)).background(Gold)
        )
        if (pic != null && picFocus != null) {
            androidx.compose.foundation.Image(
                if (focused) picFocus else pic, null, at(0f, 0f, 700f, 560f),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
            Box(at(0f, 20f, 680f, 200f)) { art() }   // the fan: pictures of cards that float and sway
            if (streak >= 0) {   // Time Trial: the two record numbers are digit pictures placed after the labels that are in the tile picture
                NumPics(streak.toString(), 312f, 438f)
                NumPics(if (fastest > 0) "${fastest}s" else "-", 557f, 438f)
            }
            Box(   // the tile's touch and focus area; everything you see is in the pictures
                Modifier.size(680.dp, 520.dp).clip(shape)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { SoundFx.click(); onPick(mode) },
            )
            return@Box
        }
        // Fallback (a picture is missing): the tile drawn by code.
        // Cast shadow on the felt.
        Box(at(14f, 34f, 680f, 520f).graphicsLayer { alpha = 0.45f - 0.15f * lift.value }.clip(shape).background(Color.Black))
        // The slab's edge.
        Box(at(0f, 16f, 680f, 520f).clip(shape).background(if (focused) MenuGoldDk else MenuGoldDk2))
        // The face.
        Box(
            Modifier.size(680.dp, 520.dp)
                .clip(shape).background(MenuCardBg)
                .border(if (focused) 8.dp else 4.dp, if (focused) Color.White else Gold, shape)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable { SoundFx.click(); onPick(mode) },
        ) {
            Box(Modifier.size(680.dp, 170.dp).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent))))
            Box(Modifier.size(680.dp, 520.dp).padding(14.dp).border(2.dp, Gold.copy(alpha = 0.3f), RoundedCornerShape(14.dp)))
            Box(at(0f, 20f, 680f, 200f)) { art() }
            Txt(mode.title, 64f, MenuGoldDk2, FontWeight.Black, spacing = 4f, center = true, modifier = at(3f, 253f, 680f))
            Txt(mode.title, 64f, Gold, FontWeight.Black, spacing = 4f, center = true, modifier = at(0f, 250f, 680f))
            Txt(tagline, 26f, Cream, FontWeight.Bold, spacing = 3f, center = true, modifier = at(0f, 336f, 680f))
            lines.forEachIndexed { i, l ->
                Txt(l, 27f, Cream, FontWeight.Medium, center = true, modifier = at(30f, 398f + i * 44f, 620f))
            }
            if (streak >= 0) Txt("BEST STREAK $streak  ·  FASTEST WIN " + (if (fastest > 0) "${fastest}s" else "-"), 27f, Gold, FontWeight.Black, center = true, modifier = at(30f, 442f, 620f))
        }
    }
}

private val tileArt = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()

/** A number written with pictures (assets/tiles/num_0..9.png, num_dash.png, num_s.png), each 18 x 34, starting at (x, y) of the tile. */
@Composable
private fun NumPics(text: String, x: Float, y: Float) {
    val ctx = LocalContext.current
    text.forEachIndexed { i, ch ->
        val name = when (ch) { '-' -> "num_dash"; 's' -> "num_s"; else -> "num_$ch" }
        val pic = tileArt[name] ?: try { ctx.assets.open("tiles/$name.png").use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() } catch (_: Exception) { null }
        if (pic != null) {
            tileArt[name] = pic
            androidx.compose.foundation.Image(
                pic, null, at(x + i * 18f, y, 18f, 34f),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
        } else Txt(ch.toString(), 24f, Gold, FontWeight.Black, center = true, modifier = at(x + i * 18f, y, 18f))
    }
}

/** A picture of the main page (assets/tiles/NAME.png), decoded once and kept; null if the file is missing. */
@Composable
internal fun rememberTileArt(name: String): androidx.compose.ui.graphics.ImageBitmap? {
    val ctx = LocalContext.current
    return remember(name) {
        var bmp = tileArt[name]
        if (bmp == null) {
            bmp = try { ctx.assets.open("tiles/$name.png").use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() } catch (_: Exception) { null }
            if (bmp != null) tileArt[name] = bmp
        }
        bmp
    }
}

/** The place each bet is played at, with its photo (app/src/main/assets/spots/<file>.jpg). */
internal data class Spot(val country: String, val place: String, val file: String)

internal val SPOTS = mapOf(
    100 to Spot("LAS VEGAS", "The Strip", "vegas"),
    200 to Spot("JAPAN", "Mount Fuji", "japan"),
    1000 to Spot("SINGAPORE", "Marina Bay Sands", "singapore"),
    5000 to Spot("PARIS", "Eiffel Tower", "paris"),
    10000 to Spot("DUBAI", "Burj Khalifa", "dubai"),
    100000 to Spot("ITALY", "Colosseum", "italy"),
    500000 to Spot("CHINA", "Great Wall of China", "china"),
    1000000 to Spot("PHILIPPINES", "Monte Maria", "philippines"),
    50000000 to Spot("KOREA", "Seoul Tower", "korea"),
)

private val spotCache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()

private fun decodeSpot(ctx: android.content.Context, file: String): androidx.compose.ui.graphics.ImageBitmap? =
    try { ctx.assets.open("spots/$file.jpg").use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() } catch (_: Exception) { null }

/** Decodes one bet photo ahead of time (the loading screen does this for all of them). */
internal fun preloadSpot(ctx: android.content.Context, file: String) { spotCache.getOrPut(file) { decodeSpot(ctx, file) } }

/** The photo of a bet's place. */
@Composable
internal fun SpotPhoto(file: String, modifier: Modifier, radius: Float = 14f) {
    val ctx = LocalContext.current
    val bmp = remember(file) { spotCache.getOrPut(file) { decodeSpot(ctx, file) } }
    Box(modifier.clip(RoundedCornerShape(radius.dp)).background(Color(0xFF0B1B3A))) {
        if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
}


private fun betMoney(n: Int): String = String.format(java.util.Locale.US, "%,d", n)



// ---------------------------------------------------------------- the stacked tiles (right side of the menu pages)

private const val ROW_X = 840f   // the tiles stand in a column on the right; Elisabeth has the left half of the page
private const val ROW_W = 1040f

/** The cards that float at the left end of a row tile: three in a fan, or two. */
@Composable
private fun RowArt(clock: State<Float>, cards: List<Card>, h: Float) {
    val yc = (h - 154f) / 2f
    if (cards.size >= 3) {
        cards.forEachIndexed { i, c ->
            FloatCard(
                clock, cycles = 5, phase = i * 0.33f, baseRot = (i - 1) * 9f, sway = 3f, bob = 10f,
                modifier = Modifier.offset((35 + i * 100).dp, (yc + (if (i == 1) -8 else 4)).dp), card = c,
            )
        }
    } else {
        cards.forEachIndexed { i, c ->
            FloatCard(
                clock, cycles = 4, phase = i * 0.5f, baseRot = if (i == 0) -8f else 8f, sway = if (i == 0) 3f else -3f, bob = 11f,
                modifier = Modifier.offset((75 + i * 120).dp, (yc + (if (i == 0) 5 else -7)).dp), card = c,
            )
        }
    }
}

/**
 * A wide raised tile: one picture per tile (assets/tiles/row_<name>.png and row_<name>_f.png for the focused look) that holds the slab AND
 * the tile's name, with the cards floating at its left end. The focused one lifts, hovers and glows. [h] 330 is the big one (two tiles on
 * the home page), 214 the small one (three).
 */
@Composable
private fun RowTile(
    y: Float, h: Float, name: String, title: String, clock: State<Float>,
    focusRequester: FocusRequester?, onPick: () -> Unit, cards: List<Card>,
) {
    var focused by remember { mutableStateOf(false) }
    val lift = animateFloatAsState(if (focused) 1f else 0f, tween(180, easing = FastOutSlowInEasing), label = "rowLift")
    val big = h > 300f
    val pic = rememberTileArt("row_$name")
    val picF = rememberTileArt("row_${name}_f")
    val shape = RoundedCornerShape(22.dp)
    Box(
        at(ROW_X, y, ROW_W, h).graphicsLayer {
            val l = lift.value
            val hover = 8f * (0.5f + 0.5f * wave(clock.value, 4, 0f)) * l
            translationY = -(10f * l + hover).dp.toPx()
            scaleX = 1f + 0.03f * l; scaleY = 1f + 0.03f * l
        }
    ) {
        // Gold glow that pulses while focused.
        Box(
            at(-14f, -14f, ROW_W + 28f, h + 28f).graphicsLayer { alpha = lift.value * (0.14f + 0.20f * (0.5f + 0.5f * wave(clock.value, 4, 0f))) }
                .clip(RoundedCornerShape(34.dp)).background(Gold)
        )
        if (pic != null && picF != null) {
            androidx.compose.foundation.Image(
                if (focused) picF else pic, null, at(0f, 0f, ROW_W + 20f, h + 40f),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
        } else {   // the picture is missing: a plain slab with the name drawn by the game
            Box(at(14f, 34f, ROW_W, h).graphicsLayer { alpha = 0.45f - 0.15f * lift.value }.clip(shape).background(Color.Black))
            Box(at(0f, 16f, ROW_W, h).clip(shape).background(if (focused) MenuGoldDk else MenuGoldDk2))
            Box(
                Modifier.size(ROW_W.dp, h.dp).clip(shape).background(MenuCardBg)
                    .border(if (focused) 8.dp else 4.dp, if (focused) Color.White else Gold, shape)
            )
            Txt(title, if (big) 72f else 60f, Gold, FontWeight.Black, spacing = 4f, modifier = at(if (big) 450f else 440f, h / 2f - (if (big) 44f else 36f), 560f))
        }
        // The floating cards, a bit bigger on the big tile.
        Box(at(30f, 0f, 380f, h)) {
            Box(Modifier.fillMaxSize().graphicsLayer { val k = if (big) 1.2f else 1f; scaleX = k; scaleY = k }) { RowArt(clock, cards, h) }
        }
        Box(   // the tile's touch and focus area
            Modifier.size(ROW_W.dp, h.dp).clip(shape)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable { SoundFx.click(); MascotCue.pick(); onPick() },
        )
    }
}

private val FAN_CLASSIC = listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.KING, Suit.HEARTS), Card(Rank.QUEEN, Suit.CLUBS))
private val DUO_JOKERS = listOf(Card(Rank.JOKER, Suit.SPADES), Card(Rank.JOKER, Suit.HEARTS))
private val DUO_TIME = listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.KING, Suit.HEARTS))

// Rows of the three-tile pages (Choose Mode, the online page, the online mode pick) and of the two-tile home page.
private const val ROW3_Y0 = 266f
private const val ROW3_STEP = 242f
private const val ROW2_Y0 = 268f
private const val ROW2_STEP = 366f

/** The three game modes as a column of tiles: [pick] gets the mode that was chosen. */
@Composable
private fun ModeColumn(
    clock: State<Float>, f0: FocusRequester?, f1: FocusRequester?, f2: FocusRequester?, onPick: (GameMode) -> Unit,
    trialBest: Int = -1, trialFastest: Int = -1,
) {
    RowTile(ROW3_Y0, 214f, "classic", GameMode.CLASSIC.title, clock, f0, { onPick(GameMode.CLASSIC) }, cards = FAN_CLASSIC)
    RowTile(ROW3_Y0 + ROW3_STEP, 214f, "joker_saga", GameMode.JOKER_SAGA.title, clock, f1, { onPick(GameMode.JOKER_SAGA) }, cards = DUO_JOKERS)
    RowTile(ROW3_Y0 + 2 * ROW3_STEP, 214f, "time_trial", GameMode.TIME_TRIAL.title, clock, f2, { onPick(GameMode.TIME_TRIAL) }, cards = DUO_TIME)
}

// ---------------------------------------------------------------- the new home page and the online page

/** A raised slab drawn by code (no pictures needed): used by the home page and the online page. */
@Composable
private fun PageTile(
    x: Float, y: Float, title: String, tagline: String, lines: List<String>, scale: Float,
    clock: State<Float>, focusRequester: FocusRequester?, onPick: () -> Unit, tileName: String = "", art: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val lift = animateFloatAsState(if (focused) 1f else 0f, tween(180, easing = FastOutSlowInEasing), label = "pageLift")
    // The whole tile is a picture (assets/tiles/<tileName>.png and <tileName>_f.png for the focused look), like the mode cards.
    val tPic = if (tileName.isNotEmpty()) rememberTileArt(tileName) else null
    val tPicF = if (tileName.isNotEmpty()) rememberTileArt(tileName + "_f") else null
    val shape = RoundedCornerShape(22.dp)
    Box(
        at(x, y, 680f, 520f).graphicsLayer {
            val l = lift.value
            val hover = 10f * (0.5f + 0.5f * wave(clock.value, 4, 0f)) * l
            translationY = -(14f * l + hover).dp.toPx()
            scaleX = scale * (1f + 0.05f * l); scaleY = scale * (1f + 0.05f * l)
        }
    ) {
        Box(
            at(-14f, -14f, 708f, 548f).graphicsLayer { alpha = lift.value * (0.14f + 0.20f * (0.5f + 0.5f * wave(clock.value, 4, 0f))) }
                .clip(RoundedCornerShape(34.dp)).background(Gold)
        )
        if (tPic != null && tPicF != null) {
            androidx.compose.foundation.Image(
                if (focused) tPicF else tPic, null, at(0f, 0f, 700f, 560f),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
            Box(at(0f, 20f, 680f, 200f)) { art() }   // the floating cards
            Box(   // the tile's touch and focus area; everything you see is in the pictures
                Modifier.size(680.dp, 520.dp).clip(shape)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { SoundFx.click(); onPick() },
            )
            return@Box
        }
        // Fallback (a picture is missing): the tile drawn by code.
        Box(at(14f, 34f, 680f, 520f).graphicsLayer { alpha = 0.45f - 0.15f * lift.value }.clip(shape).background(Color.Black))
        Box(at(0f, 16f, 680f, 520f).clip(shape).background(if (focused) MenuGoldDk else MenuGoldDk2))
        Box(
            Modifier.size(680.dp, 520.dp)
                .clip(shape).background(MenuCardBg)
                .border(if (focused) 8.dp else 4.dp, if (focused) Color.White else Gold, shape)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable { SoundFx.click(); onPick() },
        ) {
            Box(Modifier.size(680.dp, 170.dp).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent))))
            Box(Modifier.size(680.dp, 520.dp).padding(14.dp).border(2.dp, Gold.copy(alpha = 0.3f), RoundedCornerShape(14.dp)))
            Box(at(0f, 20f, 680f, 200f)) { art() }
            Txt(title, 64f, MenuGoldDk2, FontWeight.Black, spacing = 4f, center = true, modifier = at(3f, 253f, 680f))
            Txt(title, 64f, Gold, FontWeight.Black, spacing = 4f, center = true, modifier = at(0f, 250f, 680f))
            Txt(tagline, 26f, Cream, FontWeight.Bold, spacing = 3f, center = true, modifier = at(0f, 336f, 680f))
            lines.forEachIndexed { i, l ->
                Txt(l, 27f, Cream, FontWeight.Medium, center = true, modifier = at(30f, 398f + i * 44f, 620f))
            }
        }
    }
}

/**
 * The first page: PLAY OFFLINE and PLAY ONLINE. [slide] runs 0 (this page) -> 1 (gone): the tiles slide out to the left, like the
 * mode selection does when a bet is chosen, while the page that was picked slides in from the right.
 */
@Composable
internal fun HomePicker(
    active: Boolean, slide: () -> Float, focus: Int, settingsOpen: Boolean, onSettings: () -> Unit,
    onOffline: () -> Unit, onOnline: () -> Unit, coins: Int = 0, onSwap: () -> Unit = {}, onTutorial: () -> Unit = {},
) {
    val density = LocalDensity.current.density
    val offlineFocus = remember { FocusRequester() }
    val onlineFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val howFocus = remember { FocusRequester() }
    val hintAlpha by animateFloatAsState(if (settingsOpen) 0f else 1f, tween(200), label = "homeHint")
    val clock: State<Float> = rememberInfiniteTransition(label = "home").animateFloat(
        0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "homeClock",
    )
    LaunchedEffect(active) {
        if (active) {
            val target = when (focus) { 1 -> onlineFocus; 3 -> settingsFocus; 4 -> howFocus; else -> offlineFocus }
            repeat(10) { try { target.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
        }
    }
    Box(Modifier.fillMaxSize().focusProperties { canFocus = active }) {
      Box(Modifier.fillMaxSize().graphicsLayer { translationX = -slide() * SLIDE_DIST * density }) {
        ScatterCard(clock, 55f, 285f, -14f, 2, 0.00f, Card(Rank.KING, Suit.DIAMONDS))
        ScatterCard(clock, 1745f, 290f, 13f, 2, 0.50f, Card(Rank.NINE, Suit.HEARTS))
        ScatterCard(clock, 1735f, 760f, 9f, 2, 0.25f, Card(Rank.TEN, Suit.SPADES))
        RowTile(ROW2_Y0, 330f, "play_offline", "PLAY OFFLINE", clock, offlineFocus, onOffline, cards = FAN_CLASSIC)
        RowTile(
            ROW2_Y0 + ROW2_STEP, 330f, "play_online", "PLAY ONLINE", clock, onlineFocus, onOnline,
            cards = listOf(Card(Rank.ACE, Suit.HEARTS), Card(Rank.KING, Suit.SPADES)),
        )
      }
      Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - slide() }) {
        SettingsButton(settingsFocus, onSettings)
        HowToButton(howFocus, onTutorial)
        SwapButton(coins > 0, onSwap)
        Box(at(1000f, 1020f, 830f, 40f).graphicsLayer { alpha = hintAlpha }, contentAlignment = Alignment.CenterEnd) {
            Txt("D-pad or swipe: choose  ·  OK: select  ·  Back: exit", 24f, Cream, FontWeight.Medium)
        }
      }
    }
}

/** The page after PLAY ONLINE: quick match, create a room, or join one with its code. Slides in from the right as [enter] goes 0 -> 1. */
@Composable
internal fun OnlinePicker(active: Boolean, enter: () -> Float, settingsOpen: Boolean, onPick: (String, String) -> Unit) {
    val density = LocalDensity.current.density
    val quickFocus = remember { FocusRequester() }
    val modeFocus = remember { FocusRequester() }
    // Quick match / Create room first ask which mode: [pending] holds "quick" or "create" while the three mode cards are showing.
    var pending by remember { mutableStateOf<String?>(null) }
    fun pickMode(m: GameMode) {
        val kind = pending ?: return
        pending = null
        onPick(kind, when (m) { GameMode.JOKER_SAGA -> "joker"; GameMode.TIME_TRIAL -> "time"; else -> "classic" })
    }
    BackHandler(enabled = active && pending != null) { pending = null }
    LaunchedEffect(active) { if (!active) pending = null }
    val hintAlpha by animateFloatAsState(if (settingsOpen) 0f else 1f, tween(200), label = "onlineHint")
    val clock: State<Float> = rememberInfiniteTransition(label = "onlinePage").animateFloat(
        0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "onlineClock",
    )
    LaunchedEffect(active, pending) {
        if (active) {
            val target = if (pending == null) quickFocus else modeFocus
            repeat(10) { try { target.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
        }
    }
    Box(Modifier.fillMaxSize().focusProperties { canFocus = active }) {
      Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - enter()) * SLIDE_DIST * density }) {
        ScatterCard(clock, 55f, 285f, -14f, 2, 0.00f, Card(Rank.KING, Suit.DIAMONDS))
        ScatterCard(clock, 1745f, 290f, 13f, 2, 0.50f, Card(Rank.NINE, Suit.HEARTS))
        ScatterCard(clock, 1735f, 760f, 9f, 2, 0.25f, Card(Rank.TEN, Suit.SPADES))
        if (pending == null) {
            RowTile(ROW3_Y0, 214f, "quick_match", "QUICK MATCH", clock, quickFocus, { pending = "quick" }, cards = DUO_TIME)
            RowTile(
                ROW3_Y0 + ROW3_STEP, 214f, "create_room", "CREATE ROOM", clock, null, { pending = "create" },
                cards = listOf(Card(Rank.QUEEN, Suit.CLUBS), Card(Rank.JACK, Suit.DIAMONDS)),
            )
            RowTile(
                ROW3_Y0 + 2 * ROW3_STEP, 214f, "join_room", "JOIN ROOM", clock, null, { onPick("join", "classic") },
                cards = listOf(Card(Rank.TEN, Suit.HEARTS), Card(Rank.NINE, Suit.SPADES)),
            )
        } else {
            // ONLINE MODE PICK: the same three tiles as the offline Choose Mode page
            ModeColumn(clock, modeFocus, null, null, { pickMode(it) })
        }
      }
      Box(Modifier.fillMaxSize().graphicsLayer { alpha = enter() }) {
        Box(at(1000f, 1020f, 830f, 40f).graphicsLayer { alpha = hintAlpha }, contentAlignment = Alignment.CenterEnd) {
            Txt(if (pending == null) "D-pad or swipe: choose  ·  OK: select  ·  Back: home" else "D-pad or swipe: choose  ·  OK: play  ·  Back: online", 24f, Cream, FontWeight.Medium)
        }
      }
    }
}
