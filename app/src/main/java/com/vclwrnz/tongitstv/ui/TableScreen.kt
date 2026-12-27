package com.vclwrnz.tongitstv.ui

import androidx.compose.ui.draw.drawWithContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.vclwrnz.tongitstv.game.GameSettings
import kotlin.math.sin

internal val Gold = Color(0xFFF2C14E)
internal val Cream = Color(0xFFF6EBCB)
internal val Ink = Color(0xFF1B1B1B)

/** Everything is laid out in a 1920x1080 design space and scaled to fit the TV. */
@Composable
fun TableScreen(vm: TableViewModel = viewModel(), onQuit: () -> Unit = {}) {
    CompositionLocalProvider(
        LocalStake provides vm.state.stake,
        LocalSlotPad provides slotPadFor(vm.state),
    ) {
        TableScreenBody(vm, onQuit)
    }
}

/** The pad under the deck and the dump takes the table's middle colour, so it changes with the bet. */
private fun slotPadFor(s: TableState): Color = betPalette(s.stake).mid

private val LocalStake = compositionLocalOf { 100 }

private val LocalSlotPad = compositionLocalOf { Color(0xFF3A0810) }

@Composable
private fun TableScreenBody(vm: TableViewModel, onQuit: () -> Unit) {
    val s = vm.state
    // Bet selection: while a mode is pending this screen IS the bet selection. PLAY starts the table and `reveal` runs 0 -> 1:
    // the selection cross-fades out, the felt rises and the table's parts fade in one group after another.
    val betting = vm.pendingMode != null
    // The main page (pick a mode) is drawn by this same screen: the bars, band, shield and your portrait stay put while its tiles
    // slide out to the left and the bet selection slides in from the right (`slide` runs 0 -> 1).
    val atMenu = vm.mode == null && vm.pendingMode == null
    var chosen by remember { mutableStateOf(100) }   // opens on Las Vegas
    var menuFocus by remember { mutableStateOf(0) }   // where D-pad focus lands on the main page: 0 Classic, 1 Joker Saga, 2 Time Trial, 3 Settings
    var settingsOpen by remember { mutableStateOf(false) }
    var profileOpen by remember { mutableStateOf(false) }   // the full-screen profile (press your portrait in the bottom bar)
    var onlineOpen by remember { mutableStateOf(false) }    // the online waiting room
    var tutorialOpen by remember { mutableStateOf(false) }  // the HOW TO PLAY introduction pages (on top of the main page)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val onlineLink = Online.link
    var connecting by remember { mutableStateOf(false) }   // PLAY ONLINE pressed: the game is connecting to its server
    var noticeText by remember { mutableStateOf("") }
    var noticeTick by remember { mutableStateOf(0) }
    fun notice(t: String) { noticeText = t; noticeTick++ }
    // Online play only opens when a connection is detected; otherwise the notice shows and nothing opens.
    fun needNet(go: () -> Unit) { if (Net.isOnline(ctx)) go() else notice("NO INTERNET CONNECTION  ·  connect to Wi-Fi or ethernet to play online") }
    // The server has dealt: open the table.
    LaunchedEffect(onlineLink?.started) {
        if (onlineLink != null && onlineLink.started && vm.mode == null) { vm.startOnline(onlineLink); onlineOpen = false }
    }
    // First launch: the HOW TO PLAY pages open by themselves (OK or tap goes on; the last page starts the practice table). The HOW TO PLAY button replays them.
    LaunchedEffect(Unit) {
        val sp = ctx.getSharedPreferences("tongits", android.content.Context.MODE_PRIVATE)
        if (!sp.getBoolean("intro_seen", false) && vm.mode == null && vm.pendingMode == null) {
            sp.edit().putBoolean("intro_seen", true).apply()
            delay(600)
            if (vm.mode == null && vm.pendingMode == null) tutorialOpen = true
        }
    }
    val reveal = remember { Animatable(if (vm.mode != null && vm.pendingMode == null) 1f else 0f) }
    val t: () -> Float = remember { { reveal.value } }
    val slide = remember { Animatable(if (atMenu) 0f else 1f) }
    val slideV: () -> Float = remember { { slide.value } }
    // The home page (PLAY OFFLINE / PLAY ONLINE) comes before the mode selection. menuPage: 0 = home, 1 = offline (mode selection),
    // 2 = online. homeSlide runs 0 -> 1 as the home page slides out to the left and the picked page slides in from the right.
    var menuPage by remember { mutableStateOf(if (atMenu) 0 else 1) }
    var menuSub by remember { mutableStateOf(1) }       // which page sits behind the home page: 1 modes, 2 online
    var homeFocus by remember { mutableStateOf(0) }     // 0 offline tile, 1 online tile, 3 settings
    val homeSlide = remember { Animatable(if (atMenu) 0f else 1f) }
    val homeV: () -> Float = remember { { homeSlide.value } }
    LaunchedEffect(menuPage) { homeSlide.animateTo(if (menuPage == 0) 0f else 1f, tween(480, easing = FastOutSlowInEasing)) }
    // The connection went away while the online page is showing: back to the home page.
    LaunchedEffect(Net.online) {
        if (!Net.online) {
            delay(1500)
            if (!Net.online && menuPage == 2 && atMenu && !onlineOpen) { Online.cancel(); menuPage = 0; notice("NO INTERNET CONNECTION  ·  connect to Wi-Fi or ethernet to play online") }
        }
    }
    // PLAY ONLINE: connect to the game server first; the online page opens only once the server has answered.
    LaunchedEffect(connecting) {
        if (!connecting) return@LaunchedEffect
        var waited = 0
        while (connecting) {
            val l = Online.link
            if (l != null && l.ready && waited >= 1200) { connecting = false; homeFocus = 1; menuSub = 2; menuPage = 2; return@LaunchedEffect }
            if (l == null || l.error != null || waited >= 15000) {
                val why = l?.error ?: "Can't reach the server"
                Online.cancel(); connecting = false
                notice(why.uppercase() + "  ·  try again in a moment")
                return@LaunchedEffect
            }
            delay(100); waited += 100
        }
    }
    val showHome by remember { derivedStateOf { homeSlide.value < 1f } }
    val showSub by remember { derivedStateOf { homeSlide.value > 0f } }
    LaunchedEffect(atMenu) {
        if (atMenu) {
            if (reveal.value > 0f) { reveal.snapTo(0f); slide.snapTo(0f) }   // back from the table: straight to the main page
            else slide.animateTo(0f, tween(480, easing = FastOutSlowInEasing))   // back from the bet selection: slide back
        } else slide.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    val showMenu by remember { derivedStateOf { slide.value < 1f } }   // the main page only exists (and animates) while it can be seen
    LaunchedEffect(betting, atMenu) {
        if (!betting && !atMenu && reveal.value < 1f) {
            coroutineScope {
                launch { delay(1100); vm.dealFirstRound() }   // the felt is up and the table half in: deal the first round
                reveal.animateTo(1f, tween(2000, easing = LinearEasing))
            }
        }
    }
    val showSelection by remember { derivedStateOf { vm.pendingMode != null || reveal.value < 0.3f } }
    BackHandler(enabled = true) { onQuit() }
    BackHandler(enabled = onlineOpen) { Online.cancel(); onlineOpen = false }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    BackHandler(enabled = profileOpen) { profileOpen = false }
    BackHandler(enabled = s.showDumped) { s.showDumped = false }
    BackHandler(enabled = s.viewing) { s.viewing = false }
    BackHandler(enabled = s.showPayout) { s.showPayout = false }
    BackHandler(enabled = s.showDeck) { s.showDeck = false }
    BackHandler(enabled = s.sapawChoice != null) { s.sapawChoice = null }
    BackHandler(enabled = s.meldChoice != null) { s.meldChoice = null }
    BackHandler(enabled = atMenu && menuPage != 0 && !settingsOpen && !profileOpen && !onlineOpen) { if (menuPage == 2) Online.cancel(); menuPage = 0 }
    BackHandler(enabled = connecting) { Online.cancel(); connecting = false }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF080506))) {
        val scale = minOf(maxWidth.value / 1920f, maxHeight.value / 1080f)
        // No stretching: wide screens keep the 16:9 picture; the side areas are filled with matching decoration (SideMarquee, SideScatter, Backdrop).
        val stretch = 1f
        Box(
            Modifier.align(Alignment.Center).requiredSize(1920.dp, 1080.dp)
                .graphicsLayer { scaleX = scale * stretch; scaleY = scale }
        ) {
            // While any overlay is open, nothing underneath can take D-pad focus.
            val locked = betting || atMenu || s.result != null || s.challenge != null || s.coverStake > 0 || s.showDumped || s.sapawChoice != null || s.meldChoice != null || s.viewing || s.showDeck || s.countingCards
            Box(Modifier.fillMaxSize().focusProperties { canFocus = !locked }) {
                Backdrop(s, vm.mode, if (atMenu) 100 else if (betting) chosen else s.stake, t, slideV)
                SideScatter(atMenu || betting)
                // Elisabeth stands behind your portrait and the bottom bar on the home page, Choose Mode and the online page (Hud is drawn
                // after her, so the bar hides the bottom edge of her render). One mascot, so the pages slide without restarting her.
                AnimeMascot(visible = atMenu)
                if (!s.viewing) SlotPadLayer(t)   // under the cards, so the dumped card shows on top of its pad
                Hud(vm, onQuit, betting || atMenu, t, onlineHub = atMenu && menuPage == 2 && menuSub == 2)
                val slots = s.slots()
                val plain = isHardBet(s.stake)   // hard and super hardcore tables: plain cards, no colour hints at all
                val chow = if (plain) emptySet() else s.chowCards()   // hand cards that can take the top discard

                // On your turn (and after each move) D-pad focus goes to your leftmost hand card.
                val handCards = s.handOf(s.human).map { it.card }
                // D-pad focus starts on the card you just drew or took; otherwise on your leftmost card.
                // While you can take the top discard, D-pad focus starts on the leftmost light-blue card.
                val takeStart = handCards.filter { it in chow }.minWithOrNull(
                    compareBy<Card>({ slots[it]?.x ?: 9999f }, { -(slots[it]?.z ?: 0f) })
                )
                val target = takeStart ?: handCards.lastOrNull { it in s.fresh } ?: handCards.minWithOrNull(
                    compareBy<Card>({ slots[it]?.x ?: 9999f }, { -(slots[it]?.z ?: 0f) })
                )
                val requesters = remember { HashMap<Card, FocusRequester>() }
                fun reqOf(c: Card) = requesters.getOrPut(c) { FocusRequester() }
                val myTurn = s.turn == s.human && s.result == null && s.challenge == null && s.revealed && !s.showDumped && s.sapawChoice == null && s.meldChoice == null
                LaunchedEffect(myTurn, s.phase, handCards.size, target) {
                    if (myTurn && target != null) {
                        repeat(10) {
                            try { reqOf(target).requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
                        }
                    }
                }

                /**
                 * D-pad on your hand moves between CARDS only (focus can never jump to a button or the deck):
                 * LEFT / RIGHT step along the row in display order, so from the last combo card one RIGHT press reaches the first
                 * two-card pair (and LEFT comes back); UP / DOWN switch between the top row (combos + pairs) and the bottom row.
                 */
                fun moveFocus(from: Card, dir: Key) {
                    val rows = handCards.filter { slots[it] != null }.groupBy { slots[it]!!.y }.toSortedMap()   // top row first
                    val fromSlot = slots[from] ?: return
                    val row = (rows[fromSlot.y] ?: return).sortedWith(compareBy({ slots[it]!!.x }, { slots[it]!!.z }))
                    val next: Card? = when (dir) {
                        Key.DirectionLeft -> row.getOrNull(row.indexOf(from) - 1)
                        Key.DirectionRight -> row.getOrNull(row.indexOf(from) + 1)
                        else -> {
                            val ys = rows.keys.toList()
                            val other = ys.getOrNull(ys.indexOf(fromSlot.y) + if (dir == Key.DirectionUp) -1 else 1)
                            other?.let { y -> rows[y]!!.minByOrNull { kotlin.math.abs(slots[it]!!.x - fromSlot.x) } }
                        }
                    }
                    if (next != null) try { reqOf(next).requestFocus() } catch (_: Exception) {}
                }
                val handKeys: (Card) -> (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { card ->
                    { e ->
                        val dir = e.key
                        if (dir == Key.DirectionLeft || dir == Key.DirectionRight || dir == Key.DirectionUp || dir == Key.DirectionDown) {
                            if (e.type == KeyEventType.KeyDown) moveFocus(card, dir)
                            true   // always handled, so focus never leaves the cards
                        } else false
                    }
                }

                Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.5f, 0.7f) }) {   // your hand, the melds and the dealt cards
                for (sp in s.sprites.values.toList()) key(sp.card) {
                    val slot = slots[sp.card]
                    if (slot != null) {
                        val click: (() -> Unit)? = if (sp.zone == Zone.InHand(s.human)) ({ vm.toggle(sp.card) }) else null
                        val standsAs = (sp.zone as? Zone.InMeld)?.let { z -> s.melds.getOrNull(z.p)?.getOrNull(z.i)?.stands?.get(sp.card) }
                        SpriteCard(sp, slot, sp.card in s.selected, click, if (click != null) reqOf(sp.card) else null, sp.card in chow, standsAs, if (click != null) handKeys(sp.card) else null,
                            (sp.zone as? Zone.InMeld)?.let { z -> z.p * 100 + z.i in s.sapawedMelds } == true, plain)
                    }
                }
                }
            }
            if (showHome && vm.mode == null) HomePicker(
                active = atMenu && menuPage == 0 && !settingsOpen && !profileOpen && !onlineOpen && !tutorialOpen, slide = homeV, focus = homeFocus, settingsOpen = settingsOpen,
                onSettings = { homeFocus = 3; settingsOpen = true },
                onTutorial = { homeFocus = 4; tutorialOpen = true },
                onOffline = { homeFocus = 0; menuFocus = 0; menuSub = 1; menuPage = 1 },
                onOnline = { if (!connecting) needNet { connecting = true; Online.prepare(ctx) } },
                coins = vm.coins, onSwap = { vm.swapCoin() },
            )
            if (showMenu && showSub && menuSub == 1) ModePicker(
                active = atMenu && menuPage == 1 && !settingsOpen && !profileOpen && !onlineOpen, slide = slideV, focus = menuFocus, settingsOpen = settingsOpen,
                onSettings = { menuFocus = 3; settingsOpen = true },
                onPick = { menuFocus = when (it) { GameMode.JOKER_SAGA -> 1; GameMode.TIME_TRIAL -> 2; else -> 0 }; vm.choosePending(it) },
                coins = vm.coins, onSwap = { vm.swapCoin() }, trialBest = vm.state.bestStreak, trialFastest = vm.state.fastestWin,
                enter = homeV,
            )
            if (atMenu && showSub && menuSub == 2) OnlinePicker(
                active = menuPage == 2 && !settingsOpen && !profileOpen && !onlineOpen, enter = homeV, settingsOpen = settingsOpen,
                onPick = { kind, mode ->
                    needNet {
                        if (kind == "join") askRoomCode(ctx) { code -> Online.begin(ctx, "join", code); onlineOpen = true }
                        else { Online.begin(ctx, kind, null, mode); onlineOpen = true }
                    }
                },
            )
            if (showSelection) BetSelection(
                chosen = chosen, balance = vm.balance(), active = betting && !profileOpen, t = t, slide = slideV,
                onChoose = { chosen = it },
                onPlay = { val m = vm.pendingMode; if (m != null) vm.startMode(m, emptyList(), chosen, deal = false) },
            )
            if ((atMenu || betting) && !settingsOpen && !profileOpen && !onlineOpen && !tutorialOpen) ProfileButton { profileOpen = true }
            ProfileScreen(open = profileOpen && (atMenu || betting), onClose = { profileOpen = false })
            SettingsScreen(
                open = settingsOpen && atMenu, onProfile = { settingsOpen = false; profileOpen = true }, onClose = { settingsOpen = false },
                onOnline = { kind, code -> needNet { settingsOpen = false; Online.begin(ctx, kind, code); onlineOpen = true } },
            )
            OnlineScreen(
                open = onlineOpen && atMenu, link = Online.link,
                onStart = { Online.link?.send(org.json.JSONObject().put("t", "start")) },
                onCancel = { Online.cancel(); onlineOpen = false },
            )
            TutorialIntro(open = tutorialOpen && atMenu, onClose = { tutorialOpen = false }, onStart = { tutorialOpen = false; vm.startTutorial() })
            for (f in s.fx.toList()) key(f.id) { FxView(f, s) }
            Banner(s)
            TutorialCoach(vm)
            TutorialPointer(vm)
            ConnectionBar(onlineLink)
            Notice(noticeText, noticeTick)
            TrialClock(vm)
            CoinToast(vm)
            for (b in s.chipFlights.toList()) key(b.id) { ChipFlight(s, b) }
            DumpedOverlay(s)
            ChallengeOverlay(vm)
            CoverOverlay(vm)
            SapawChooser(vm)
            MeldChooser(vm)
            ResultOverlay(vm)
            ViewBar(vm)
            DeckOverlay(s)
            CountingCardsOverlay(s)
        }
        ConnectingOverlay(connecting)   // outside the scaled design box: covers the WHOLE screen, bars included
    }
}

// ---------------------------------------------------------------- bet selection

/**
 * The bet selection, laid over the table screen: one bet at a time on a tall banner, and PLAY. LEFT / RIGHT steps through the
 * seven bets while the table's band changes to each bet's colour; OK plays (a bet your balance can't reach says what it needs).
 * It fades out while [t] runs 0 -> .25 after PLAY.
 */
@Composable
private fun BetSelection(
    chosen: Int, balance: Int, active: Boolean, t: () -> Float, slide: () -> Float,
    onChoose: (Int) -> Unit, onPlay: () -> Unit,
) {
    val density = LocalDensity.current.density
    val tiers = remember { STAKE_TIERS.map { it.second } }
    val idx = tiers.indexOf(chosen).coerceAtLeast(0)
    val spot = SPOTS[chosen] ?: Spot("", "", "")
    val need = needFor(chosen)
    val locked = balance < need
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(1800); notice = null } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) {
        if (active) repeat(10) { try { focus.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } }
    }
    val pop = remember { Animatable(1f) }   // the banner squashes in and springs back when the bet changes
    LaunchedEffect(chosen) { pop.snapTo(0.96f); pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    fun tryPlay() {
        if (!active) return
        if (locked) notice = "Needs a balance of ${fmt(need)} to play the ${fmt(chosen)} bet" else onPlay()
    }
    fun move(d: Int) {
        val n = (idx + d).coerceIn(0, tiers.size - 1)
        if (n != idx) { SoundFx.click(); onChoose(tiers[n]) }
    }
    val bright = betPalette(chosen).bright
    val shape = RoundedCornerShape(44.dp)
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val f = seg(t(), 0f, 0.25f); alpha = 1f - f; translationY = -24f * f * density
                translationX = (1f - slide()) * SLIDE_DIST * density   // slides in from the right when a mode is picked
            }
            .pointerInput(active, idx) {
                if (!active) return@pointerInput
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag < -80f) move(1) else if (drag > 80f) move(-1) },
                    onHorizontalDrag = { _, dx -> drag += dx },
                )
            }
            .then(
                if (active) Modifier.focusRequester(focus).onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.DirectionLeft -> { move(-1); true }
                        Key.DirectionRight -> { move(1); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { tryPlay(); true }
                        else -> false
                    }
                }.focusable() else Modifier
            ),
    ) {
        // The banner: the bet's photo with its country, place, amount and what the winner takes.
        Box(at(60f, 272f, 1800f, 610f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            Box(Modifier.fillMaxSize().shadow(if (GameSettings.lowGraphics) 8.dp else 28.dp, shape, clip = true)) {
                SpotPhoto(spot.file, Modifier.fillMaxSize(), 44f)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xE0060C09), 0.4f to Color(0x8C060C09), 0.72f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.12f), 0.3f to Color.Transparent)))
                Box(Modifier.fillMaxSize().drawBehind {
                    drawRoundRect(bright.copy(alpha = 0.7f), cornerRadius = CornerRadius(44.dp.toPx()), style = Stroke(3.dp.toPx()))
                })
                Txt(spot.country, 34f, Gold, FontWeight.Black, spacing = 4f, modifier = at(70f, 44f, 900f))
                Txt(spot.place, 64f, Cream, FontWeight.Black, modifier = at(70f, 90f, 1000f))
                Txt(fmt(chosen), if (chosen >= 50000000) 150f else 190f, Gold, FontWeight.Black, modifier = at(70f, if (chosen >= 50000000) 192f else 168f, 1500f))
                Txt("Winner takes ${fmt(chosen * 3)}", 48f, Cream, FontWeight.Bold, modifier = at(70f, 418f, 1000f))
                Txt("Each player pays ${fmt(chosen + chosen / 2)}", 34f, Cream, FontWeight.Medium, modifier = at(70f, 486f, 1000f))
                if (locked) Txt("Locked: needs ${fmt(need)}", 30f, Color(0xFFE57373), FontWeight.Black, modifier = at(70f, 540f, 1000f))
            }
            if (idx > 0) Txt("‹", 120f, Cream.copy(alpha = 0.85f), FontWeight.Normal, modifier = at(18f, 235f))
            if (idx < tiers.size - 1) Txt("›", 120f, Cream.copy(alpha = 0.85f), FontWeight.Normal, modifier = at(1735f, 235f))
        }
        // PLAY (touch: tap it; remote: OK).
        val playShape = RoundedCornerShape(34.dp)
        Box(
            at(780f, 898f, 360f, 68f)
                .then(if (GameSettings.lowGraphics) Modifier else Modifier.shadow(18.dp, playShape, ambientColor = Gold, spotColor = Gold))
                .clip(playShape)
                .background(if (locked) SolidColor(Color(0xFF6B5A3A)) else Brush.verticalGradient(listOf(Color(0xFFFFE08A), Gold, Color(0xFFD79D2C))))
                .focusProperties { canFocus = false }
                .clickable { SoundFx.click(); tryPlay() },
            contentAlignment = Alignment.Center,
        ) { Txt(if (locked) "LOCKED" else "PLAY", 34f, Ink, FontWeight.Black, center = true) }
        // The hint sits in your bar, where the number-key buttons come in later.
        val msg = notice
        // It doesn't slide in with the banner: it cancels the slide and fades in instead.
        Box(
            at(1000f, 1020f, 830f, 40f).graphicsLayer { translationX = -(1f - slide()) * SLIDE_DIST * density; alpha = slide() },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Txt(msg ?: "Left / Right or swipe: choose  ·  OK: play  ·  Back: main page", 24f, if (msg != null) Color(0xFFE57373) else Cream, FontWeight.Medium)
        }
    }
}

// ---------------------------------------------------------------- helpers

private fun fmt(n: Int): String = String.format(java.util.Locale.US, "%,d", n)

/**
 * Places an element at (x, y) in the 1920x1080 design space with an exact size.
 *
 * The size is allowed to EXCEED the parent's constraints (wrapContent*(unbounded = true) hands the child unbounded
 * space and anchors it top-start). Without that, a plain width()/size() is clamped to the 1920dp design box, so the
 * full-width bands that run past both sides of the design (4720dp wide, starting at -1400) were cut off at 1920dp.
 */
internal fun at(x: Float, y: Float, w: Float? = null, h: Float? = null): Modifier {
    val m = Modifier.offset(x.dp, y.dp)
    return when {
        w != null && h != null ->
            m.wrapContentSize(Alignment.TopStart, unbounded = true).size(w.dp, h.dp)
        w != null ->
            m.wrapContentWidth(Alignment.Start, unbounded = true).width(w.dp)
        else -> m
    }
}

@Composable
internal fun Txt(
    text: String, size: Float, color: Color = Cream, weight: FontWeight = FontWeight.Bold,
    serif: Boolean = false, spacing: Float = 0f, center: Boolean = false, modifier: Modifier = Modifier,
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            color = color, fontSize = size.sp, fontWeight = weight,
            fontFamily = if (serif) FontFamily.Serif else FontFamily.Default,
            letterSpacing = spacing.sp, textAlign = if (center) TextAlign.Center else TextAlign.Start,
        ),
    )
}

/** One-line text that shrinks until it fits the room it is given (a big balance in its pill), instead of wrapping to a second line. */
@Composable
internal fun FitTxt(text: String, size: Float, color: Color = Cream, weight: FontWeight = FontWeight.Bold, modifier: Modifier = Modifier) {
    var sz by remember(text, size) { mutableStateOf(size) }
    BasicText(
        text, modifier,
        style = TextStyle(color = color, fontSize = sz.sp, fontWeight = weight),
        maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && sz > 12f) sz = (sz * 0.92f).coerceAtLeast(12f) },
    )
}

@Composable
private fun Panel(x: Float, y: Float, w: Float, h: Float, brush: Brush, border: Color? = null, a: Float = 1f) {
    Box(
        at(x, y, w, h).alpha(a).background(brush)
            .then(if (border != null) Modifier.border(2.dp, border) else Modifier)
    )
}

@Composable
private fun TvButton(
    label: String, modifier: Modifier, enabled: Boolean = true, active: Boolean = false,
    fontSp: Float = 24f, focusable: Boolean = true, bg: Color? = null, rim: Color? = null, onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.alpha(if (enabled) 1f else 0.4f).slab(14.dp, if (active) Color(0xFF8A6418) else Color(0xFF111111), 6.dp).clip(shape)
            .background(if (active) Gold else (bg ?: Color(0xFF2A2A2A))).raised(shape)
            .border(if (focused) 5.dp else 3.dp, if (focused) Color.White else (rim ?: Color(0xFF7A6A3A)), shape)
            .then(if (focusable) Modifier else Modifier.focusProperties { canFocus = false })
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { SoundFx.click(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Txt(label, fontSp, if (active) Ink else Cream, FontWeight.Black) }
}

/**
 * Frosted-glass look WITHOUT a real blur (blur is far too heavy for TV GPUs): a translucent tinted fill,
 * a soft white sheen fading downward and a thin light rim. Only plain draw calls, no offscreen layers.
 */
private val SheenFill = Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0DFFFFFF)))
private val SheenRim = Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x22FFFFFF)))
internal fun Modifier.frosted(shape: androidx.compose.ui.graphics.Shape, tint: Color = Color(0x99150A24)): Modifier =
    this.background(tint, shape).background(SheenFill, shape).border(1.5.dp, SheenRim, shape)

/**
 * A raised slab: a soft cast shadow and a darker "side" drawn just below the element, so it looks like a thick piece
 * standing on the table. Two plain rectangles per element, no blur and no offscreen layer. Apply BEFORE clip/background.
 */
internal fun Modifier.slab(corner: Dp, edge: Color, depth: Dp = 6.dp): Modifier = this.drawBehind {
    val r = CornerRadius(corner.toPx().coerceAtMost(size.minDimension / 2f))
    val d = depth.toPx()
    drawRoundRect(Color(0x59000000), Offset(d * 0.6f, d * 1.8f), size, r)   // cast shadow
    drawRoundRect(edge, Offset(0f, d), size, r)                              // the slab's side
}

/** Glossy top and bevelled rim: lit from above, shaded below. One gradient fill and one gradient border. */
internal fun Modifier.raised(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.background(Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color(0x00FFFFFF), Color(0x40000000))), shape)
        .border(1.5.dp, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x11FFFFFF), Color(0x66000000))), shape)

// ---------------------------------------------------------------- table

private val Bronze = Color(0xFF8A5A2B)
private val Panel2 = Color(0xFF150A10)
internal val Wine = Color(0xFF12071D)

/** Dark ornate frame: a bronze outer line with a thin gold line inside. */
@Composable
private fun Frame(x: Float, y: Float, w: Float, h: Float, content: @Composable BoxScope.() -> Unit = {}) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        at(x, y, w, h).slab(12.dp, Color(0xFF2A1708), 8.dp).frosted(shape, Color(0xAA150A10)).raised(shape).border(3.dp, Bronze.copy(alpha = 0.85f), shape).padding(5.dp)
            .border(2.dp, Gold.copy(alpha = 0.8f), RoundedCornerShape(9.dp)),
        content = content,
    )
}

/** Straight black stitches in two horizontal rows, just inside the top and bottom edges of the green felt, like a stitched table rim. */
@Composable
private fun StitchEdge() {
    Canvas(at(0f, 590f, 1920f, 385f)) {
        val k = size.width / 1920f              // design units -> pixels
        val arm = 6f                            // half the length of one stitch
        val thread = Path()
        fun stitch(cx: Float, cy: Float) {
            thread.moveTo((cx - arm) * k, cy * k); thread.lineTo((cx + arm) * k, cy * k)
        }
        var x = 24f
        while (x < 1900f) {
            for (y in listOf(20f, 362f)) {      // the two rows, measured from the top of the felt
                stitch(x, y)
            }
            x += 26f
        }
        drawPath(thread, Color.Black, style = Stroke(3f * k))
    }
}

/**
 * A small tileable weave texture, painted once into a bitmap (no image file) and repeated over the felt, the velvet and the bars.
 * It is one textured fill per panel, with no blur and no offscreen layers, so even a weak TV GPU handles it.
 */
private val WeaveBitmap: ImageBitmap by lazy {
    val n = 128
    val px = IntArray(n * n)
    val rnd = java.util.Random(7)
    for (y in 0 until n) for (x in 0 until n) {
        val weave = if ((((x shr 1) + (y shr 1)) and 1) == 0) 5f else -5f          // fine criss-cross threads
        val v = weave + (rnd.nextGaussian() * 9.0).toFloat()                        // fibres
        val a = kotlin.math.min(34f, kotlin.math.abs(v) * 1.6f).toInt()
        px[y * n + x] = if (v > 0) android.graphics.Color.argb(a, 255, 255, 255) else android.graphics.Color.argb(a, 0, 0, 0)
    }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
private val WeaveTexture: Brush by lazy { ShaderBrush(ImageShader(WeaveBitmap, TileMode.Repeated, TileMode.Repeated)) }

/**
 * Static lighting drawn in one pass. The red lane and the green felt are ONE table, so the light treats them as one flat
 * surface: only its outer edges are shaded (under the opponents' bar and above the rail), and a wooden rail runs above your bar.
 * Spans past both sides of the design; popups hide the outer parts.
 */
@Composable
private fun TableLight(overlay: Boolean) {
    Canvas(at(-1400f, 0f, 4720f, 1080f)) {
        val k = size.width / 4720f
        fun px(v: Float) = (v + 1400f) * k
        fun py(v: Float) = v * k
        val w = size.width
        clipRect(if (overlay) px(0f) else 0f, 0f, if (overlay) px(1920f) else w, size.height) {
            // Top edge of the table, under the opponents' bar.
            drawRect(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent), startY = py(230f), endY = py(290f)), Offset(0f, py(230f)), Size(w, py(60f)))
            // Bottom edge of the table, above the rail.
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000)), startY = py(915f), endY = py(975f)), Offset(0f, py(915f)), Size(w, py(60f)))
            // Wooden rail above your bar: body, lit top edge, dark bottom edge.
            drawRect(Color(0xFF3A2012), Offset(0f, py(975f)), Size(w, py(14f)))
            drawRect(Color(0xFF9A6A3C), Offset(0f, py(975f)), Size(w, py(3f)))
            drawRect(Color(0xFF24120A), Offset(0f, py(986f)), Size(w, py(3f)))
        }
    }
}

/** The three shades of the table's middle band (dark edges, bright centre). */
internal class BetPalette(val dark: Color, val mid: Color, val bright: Color)

/** One colour per bet: 100 red, 200 blue, 1,000 purple, 5,000 orange, 10,000 teal, 100,000 pink, 500,000 jade green, 1,000,000 gold, 50,000,000 platinum silver. */
internal fun betPalette(stake: Int): BetPalette = when (stake) {
    200 -> BetPalette(Color(0xFF04122E), Color(0xFF0B2E78), Color(0xFF1F6FE0))
    1000 -> BetPalette(Color(0xFF1A0630), Color(0xFF4A0F80), Color(0xFF8E2FD6))
    5000 -> BetPalette(Color(0xFF2E1404), Color(0xFF80380B), Color(0xFFE8741A))
    10000 -> BetPalette(Color(0xFF03242A), Color(0xFF0A6070), Color(0xFF14B8C4))
    100000 -> BetPalette(Color(0xFF2E0620), Color(0xFF800F55), Color(0xFFE0207F))
    500000 -> BetPalette(Color(0xFF04200E), Color(0xFF0E5A2C), Color(0xFF22B455))   // China: jade green
    1000000 -> BetPalette(Color(0xFF2A2004), Color(0xFF7A5E0B), Color(0xFFE6B422))
    50000000 -> BetPalette(Color(0xFF0E1118), Color(0xFF3B4558), Color(0xFF8D9BB5))   // Korea: platinum silver
    else -> BetPalette(Color(0xFF2A0508), Color(0xFF6E0B15), Color(0xFFD2171F))   // 100
}

/** 0..1 progress of [t] between [a] and [b]. */
private fun seg(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f)

private fun ease(x: Float): Float = FastOutSlowInEasing.transform(x)

/**
 * The table's backdrop. [stake] picks the band's colours (the bet being looked at on the bet selection, the bet being played
 * afterwards) and [t] is the reveal progress (see TableScreenBody): the band shrinks to its normal size while the felt rises
 * under it (0 - .5), the opponents fade in (.25 - .45) and the Hitter's Pot and Bet (.375 - .575).
 */
@Composable
private fun Backdrop(s: TableState, mode: GameMode?, stake: Int, t: () -> Float, slide: () -> Float) {
    val edge = Color(0xFF4A1A28)
    // The middle band changes colour with the bet, and fades from one bet's colours to the next as you move on the bet selection.
    val target = betPalette(stake)
    val dark by animateColorAsState(target.dark, tween(if (GameSettings.lowGraphics) 0 else 550), label = "bandDark")
    val mid by animateColorAsState(target.mid, tween(if (GameSettings.lowGraphics) 0 else 550), label = "bandMid")
    val bright by animateColorAsState(target.bright, tween(if (GameSettings.lowGraphics) 0 else 550), label = "bandBright")
    val density = LocalDensity.current.density
    val weave = !GameSettings.lowGraphics   // LOW graphics: no weave texture anywhere on the table (plain flat colours and gradients)
    // On a screen wider than 16:9 the design is letterboxed. These panels continue each band past both sides of the
    // 1920-wide design, so the bars take the same colours: nothing is stretched or cropped, and on 16:9 they sit off-screen.
    // Popups hide them, so the bars go black behind a popup, as before.
    val overlay = s.result != null || s.challenge != null || s.coverStake > 0 || s.showDumped || s.sapawChoice != null || s.meldChoice != null || s.viewing || s.showDeck || s.countingCards
    val side = 1400f
    @Composable
    fun sides(y: Float, h: Float, brush: Brush, a: Float = 1f) {
        val shown = if (overlay) 0f else a
        Panel(-side, y, side, h, brush, a = shown)
        Panel(1920f, y, side, h, brush, a = shown)
    }
    val feltBrush = Brush.verticalGradient(listOf(Color(0xFF123D28), Color(0xFF0C2A1B)))   // the felt
    val bandBrush = Brush.verticalGradient(0f to dark, 0.30f to mid, 0.59f to bright, 0.88f to mid, 1f to dark)
    // On the bet selection the band fills everything between the bars (230 - 975); on PLAY it shrinks to its normal 360.
    val bandFull = 745f
    @Composable
    fun band(x: Float, w: Float) {
        Box(
            at(x, 230f, w, bandFull)
                .graphicsLayer {
                    scaleY = 1f - (1f - 360f / bandFull) * ease(seg(t(), 0f, 0.5f))
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                .background(bandBrush)
        )
    }
    @Composable
    fun bandLowerWeave(x: Float, w: Float) {   // the weave over the part of the band the felt will cover
        if (weave) Box(at(x, 590f, w, 385f).graphicsLayer { alpha = 1f - ease(seg(t(), 0f, 0.5f)) }.background(WeaveTexture))
    }
    val live = s.result == null
    val g1 by animateFloatAsState(if (live && s.turn == 1) 1f else 0f, label = "g1")
    val g2 by animateFloatAsState(if (live && s.turn == 2) 1f else 0f, label = "g2")
    val gh by animateFloatAsState(if (live && s.turn == s.human && s.revealed) 1f else 0f, label = "gh")
    // Whoever's turn it is gets a steady rectangle (no looping animation, it made the TV lag): blue for opponents, yellow for you.
    val blue = SolidColor(Color(0x553B82F6))
    val yellow = SolidColor(Color(0x44FFD84D))

    // Opponents' bar.
    sides(0f, 230f, SolidColor(Color(0xFF14080D)))
    Panel(0f, 0f, 1920f, 230f, SolidColor(Color(0xFF14080D)))
    if (weave) {
        sides(0f, 230f, WeaveTexture, 0.6f)
        Panel(0f, 0f, 1920f, 230f, WeaveTexture, a = 0.6f)
    }
    // The whole middle area (meld lanes + deck lane) is one vertical gradient: dark red -> bright red -> dark red.
    if (!overlay) { band(-side, side); band(1920f, side) }
    band(0f, 1920f)
    if (weave) {
        sides(230f, 360f, WeaveTexture, 0.8f)
        Panel(0f, 230f, 1920f, 360f, WeaveTexture, a = 0.8f)
    }
    if (!overlay) { bandLowerWeave(-side, side); bandLowerWeave(1920f, side) }
    bandLowerWeave(0f, 1920f)
    // The green table: it rises from behind your bar when PLAY is pressed.
    Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - ease(seg(t(), 0f, 0.5f))) * 400f * density }) {
        sides(590f, 385f, feltBrush)
        val feltArt = remember { CardArt.felt() }   // the felt with its weave, stitches and faint casino name: one ready-made picture
        if (feltArt != null) {
            Box(at(0f, 590f, 1920f, 385f).drawBehind { drawImage(feltArt, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt())) })
            sides(588f, 4f, SolidColor(edge))
            Panel(0f, 588f, 1920f, 4f, SolidColor(edge))
        } else {
            Panel(0f, 590f, 1920f, 385f, feltBrush)
            if (weave) {
                sides(590f, 385f, WeaveTexture)
                Panel(0f, 590f, 1920f, 385f, WeaveTexture)
            }
            StitchEdge()
            sides(588f, 4f, SolidColor(edge))
            Panel(0f, 588f, 1920f, 4f, SolidColor(edge))
            // The casino name, faint, in the middle of the green table (behind your cards).
            Box(at(0f, 722f, 1920f, 120f).alpha(0.10f), contentAlignment = Alignment.Center) {
                Txt("LWRNZ CASINO", 96f, Gold, FontWeight.Black, serif = true, spacing = 14f)
            }
        }
        sides(590f, 385f, yellow, gh)
        Panel(0f, 590f, 1920f, 385f, yellow, a = gh)
        Box(at(6f, 594f, 1908f, 377f).alpha(gh).border(8.dp, Color(0xFFFFD84D)))
    }
    sides(975f, 105f, SolidColor(Color(0xFF12060A)))
    Panel(0f, 975f, 1920f, 105f, SolidColor(Color(0xFF12060A)))
    sides(226f, 4f, SolidColor(edge))
    Panel(0f, 226f, 1920f, 4f, SolidColor(edge))
    TableLight(overlay)

    // The opponents come in after the felt starts to rise.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.25f, 0.45f) }) {
        Panel(0f, 0f, 960f, 226f, blue, a = g1)
        Panel(960f, 0f, 960f, 226f, blue, a = g2)
        Box(at(4f, 4f, 952f, 218f).alpha(g1).border(8.dp, Color(0xFF3B82F6)))
        Box(at(964f, 4f, 952f, 218f).alpha(g2).border(8.dp, Color(0xFF3B82F6)))
        Avatar(s, 1, 100f, true, g1)
        Avatar(s, 2, 1710f, false, g2)
        Bubble(s, 1, 540f, true)
        Bubble(s, 2, 1145f, false)
    }
    CasinoOrnaments(t)
    SideMarquee(t, !overlay)
    Shield(s, mode, t, slide)

    if (!s.viewing) {   // in the table view the same panel is drawn above the cards (ViewBar)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.375f, 0.575f) }) { PotPanel(s) }
    }
}

/** Hitter's Pot (two hits) and the Bet (winner takes it every round) are two separate pots. */
@Composable
internal fun PotPanel(s: TableState) {
    val hasHitter = s.hits > 0 && s.hitter >= 0
    Frame(1360f, 385f, 470f, 120f)
    Box(at(1376f, 400f, 92f, 90f).background(Color(0xFF050205)).border(4.dp, Color(0xFF2EC25E))) {
        if (hasHitter) Portrait(s.cast[s.hitter], Modifier.fillMaxSize().padding(4.dp))
    }
    Box(at(1484f, 440f)) { ChipIcon(34.dp, ChipBlue) }
    Box(at(1508f, 450f)) { ChipIcon(34.dp, ChipBlack) }
    Box(at(1494f, 420f)) { ChipIcon(34.dp) }
    Txt("HITTER’S POT", 26f, Cream, FontWeight.Black, serif = true, modifier = at(1600f, 390f, 240f))
    // The first digit lines up with the H of HITTER'S POT; the chip sits just to its left.
    Row(at(1560f, 440f, 300f, 52f), Arrangement.Start, Alignment.CenterVertically) {
        ChipIcon(30.dp)
        Spacer(Modifier.width(10.dp))
        Txt("${s.pot}", if (s.pot >= 10000000) 34f else 44f, Gold, FontWeight.Black)
    }
    Txt("Hits: ${s.hits}", 18f, Color(0xFFCDB8E8), FontWeight.Medium, modifier = at(1600f, 418f))

    val bar = RoundedCornerShape(10.dp)
    Row(
        at(1360f, 515f, 470f, 56f).frosted(bar, Color(0xAA150A10)).border(3.dp, Bronze.copy(alpha = 0.85f), bar).padding(horizontal = 25.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("BET", 24f, Gold, FontWeight.Black, serif = true)
    }
    // The bet's first digit lines up with the pot's, the chip just to its left.
    Row(at(1560f, 515f, 300f, 56f), Arrangement.Start, Alignment.CenterVertically) {
        ChipIcon(28.dp)
        Spacer(Modifier.width(12.dp))
        Txt("${s.bet}", 38f, Cream, FontWeight.Black)
    }
}

/**
 * Art deco casino ornaments on both sides of the crest (main menu + bet selection): a marquee strip of bulbs, gold scrollwork,
 * a diamond rule and a sunburst fan. Light on purpose for the TV: the shapes are built ONCE (drawWithCache), nothing animates,
 * there are no gradients or shadows, and the whole thing is about a dozen draw calls. The right side is the left side mirrored.
 * LOW graphics also drops the bulb glow. It fades out as the table rises, like the crest text.
 */
@Composable
private fun CasinoOrnaments(t: () -> Float) {
    val low = GameSettings.lowGraphics
    Spacer(
        at(0f, 0f, 1920f, 226f)
            .graphicsLayer { alpha = 1f - seg(t(), 0.1f, 0.35f) }
            .drawWithCache {
                val u = size.width / 1920f
                val m = 1.9f * u                                   // the ornament is drawn in a 400x120 box and scaled up
                fun x(v: Float) = (1.9f * v - 7.6f) * u
                fun y(v: Float) = 1.9f * v * u
                val hi = Color(0xFFFFE98A)
                val bulbOn = Color(0xFFFFF3B0)
                val bulbOff = Color(0xFFC9A24B)
                val scroll = Path().apply {
                    moveTo(x(30f), y(62f))
                    cubicTo(x(60f), y(62f), x(70f), y(36f), x(100f), y(36f))
                    cubicTo(x(125f), y(36f), x(132f), y(62f), x(114f), y(66f))
                    cubicTo(x(100f), y(69f), x(94f), y(52f), x(106f), y(50f))
                    moveTo(x(30f), y(62f))
                    cubicTo(x(60f), y(62f), x(70f), y(88f), x(100f), y(88f))
                    cubicTo(x(125f), y(88f), x(132f), y(62f), x(114f), y(58f))
                    cubicTo(x(100f), y(55f), x(94f), y(72f), x(106f), y(74f))
                }
                val rules = Path().apply {
                    moveTo(x(132f), y(60f)); lineTo(x(278f), y(60f))
                    moveTo(x(132f), y(64f)); lineTo(x(278f), y(64f))
                }
                val diamonds = Path().apply {
                    for (cx in floatArrayOf(160f, 196f, 232f)) {
                        moveTo(x(cx - 7f), y(62f)); lineTo(x(cx), y(55f)); lineTo(x(cx + 7f), y(62f)); lineTo(x(cx), y(69f)); close()
                    }
                }
                val rays = Path()
                val tips = Path()
                for (k in 1..7) {
                    val a = Math.toRadians(k * 22.5)
                    val c = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
                    rays.moveTo(x(340f + 14f * c), y(114f - 14f * sn)); rays.lineTo(x(340f + 64f * c), y(114f - 64f * sn))
                    tips.addOval(androidx.compose.ui.geometry.Rect(Offset(x(340f + 64f * c), y(114f - 64f * sn)), 3.2f * m))
                }
                val arcs = Path()
                for (r in floatArrayOf(28f, 46f, 64f)) {
                    arcs.arcTo(androidx.compose.ui.geometry.Rect(x(340f - r), y(114f - r), x(340f + r), y(114f + r)), 180f, 180f, true)
                }
                val hub = Path().apply {
                    arcTo(androidx.compose.ui.geometry.Rect(x(326f), y(100f), x(354f), y(128f)), 180f, 180f, true); close()
                }
                val on = Path(); val off = Path(); val glow = Path()
                var i = 0
                var bx = 34f
                while (bx < 380f) {
                    val c = Offset(x(bx), y(12f))
                    if (i % 2 == 0) { on.addOval(androidx.compose.ui.geometry.Rect(c, 3.2f * m)); glow.addOval(androidx.compose.ui.geometry.Rect(c, 6.5f * m)) }
                    else off.addOval(androidx.compose.ui.geometry.Rect(c, 3.2f * m))
                    i++; bx += 20f
                }
                val thin = Stroke(1.6f * m)
                val thick = Stroke(2.6f * m, cap = StrokeCap.Round)
                val strip = Stroke(1.5f * m)
                val side: DrawScope.() -> Unit = {
                    drawRoundRect(Color(0xFF120A24), Offset(x(16f), y(3f)), Size(376f * m, 18f * m), CornerRadius(9f * m))
                    drawRoundRect(Gold, Offset(x(16f), y(3f)), Size(376f * m, 18f * m), CornerRadius(9f * m), style = strip)
                    if (!low) drawPath(glow, Color(0x44FFD84D))
                    drawPath(off, bulbOff)
                    drawPath(on, bulbOn)
                    drawPath(scroll, Gold, style = thick)
                    drawPath(rules, Gold, style = thin)
                    drawPath(diamonds, Gold)
                    drawPath(rays, Gold, style = thin)
                    drawPath(arcs, hi, style = thin)
                    drawPath(hub, hi)
                    drawPath(tips, bulbOn)
                    drawCircle(hi, 4f * m, Offset(x(30f), y(62f)))
                }
                onDrawBehind {
                    side()
                    withTransform({ scale(-1f, 1f, Offset(size.width / 2f, 0f)) }) { side() }
                }
            },
    )
}

/** The round badge at the top center: a shield with the round number. */
@Composable
private fun Shield(s: TableState, mode: GameMode?, t: () -> Float, slide: () -> Float) {
    val density = LocalDensity.current.density
    Box(at(780f, 40f, 360f, 210f)) {
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 360f
            val outer = Path().apply {
                moveTo(0f, 0f); lineTo(360f * k, 0f); lineTo(360f * k, 110f * k)
                quadraticBezierTo(360f * k, 165f * k, 180f * k, 210f * k)
                quadraticBezierTo(0f, 165f * k, 0f, 110f * k); close()
            }
            translate(8f * k, 10f * k) { drawPath(outer, Color(0x66000000)) }   // cast shadow
            drawPath(outer, Color(0xFF1D1018))
            drawPath(outer, Bronze, style = Stroke(8f * k))
            drawLine(Color(0x55FFFFFF), Offset(14f * k, 4f * k), Offset(346f * k, 4f * k), 3f * k)   // lit top edge
            val inner = Path().apply {
                moveTo(12f * k, 10f * k); lineTo(348f * k, 10f * k); lineTo(348f * k, 108f * k)
                quadraticBezierTo(348f * k, 156f * k, 180f * k, 198f * k)
                quadraticBezierTo(12f * k, 156f * k, 12f * k, 108f * k); close()
            }
            drawPath(inner, Gold, style = Stroke(3f * k))
        }
        // Bet selection: the shield names the casino; it cross-fades into the round badge once PLAY is pressed.
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - seg(t(), 0.1f, 0.35f) }.padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("LWRNZ CASINO", 30f, Gold, FontWeight.Black, serif = true, spacing = 3f, center = true)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(170.dp).height(2.dp).background(Gold.copy(alpha = 0.6f)))
            Spacer(Modifier.height(12.dp))
            // The line under the casino name: CHOOSE MODE on the main page, BET SELECTION after a mode is picked.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.graphicsLayer { val k = slide(); alpha = 1f - k; translationX = -60f * k * density }) {
                    Txt("CHOOSE MODE", 26f, Cream, FontWeight.Bold, spacing = 3f, center = true)
                }
                Box(Modifier.graphicsLayer { val k = slide(); alpha = k; translationX = 60f * (1f - k) * density }) {
                    Txt("BET SELECTION", 26f, Cream, FontWeight.Bold, spacing = 3f, center = true)
                }
            }
        }
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = seg(t(), 0.1f, 0.35f) }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(mode?.title ?: "", 32f, Gold, FontWeight.Black, serif = true, center = true)   // old Times-style serif
            val spotName = SPOTS[s.stake]?.country ?: "CARDS ROYALE"
            BasicText(
                if (isSupreme(s.stake)) "$spotName · SUPREME HARDCORE" else if (isSuperHard(s.stake)) "$spotName · SUPER HARDCORE" else if (isVeryHard(s.stake)) "$spotName · VERY HARD" else spotName, Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = Color(0xFFFFE98A), fontFamily = rememberAbrilFont(), fontWeight = FontWeight.Normal,
                    fontSize = 20.sp, textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(2.dp))
            Txt("ROUND", 28f, Cream, FontWeight.Black, center = true)
            val digits = maxOf(s.round, 1).toString()
            BasicText(
                digits, Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = Color(0xFFFF4F6E), fontFamily = rememberAbrilFont(), fontWeight = FontWeight.Normal,
                    fontSize = (if (digits.length <= 2) 64f else if (digits.length == 3) 52f else 40f).sp, textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

/** The font of the round number: app/src/main/assets/fonts/AbrilFatface-Regular.ttf (SIL Open Font License); a system serif if the file is missing. */
@Composable
private fun rememberAbrilFont(): FontFamily {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember {
        try { FontFamily(android.graphics.Typeface.createFromAsset(ctx.assets, "fonts/AbrilFatface-Regular.ttf")) } catch (_: Exception) { FontFamily.Serif }
    }
}

private val JollyColors = listOf(
    Color(0xFFFF5FA2), Color(0xFFFF9F1C), Color(0xFFFFD93B), Color(0xFF2EC4B6),
    Color(0xFF4CC9F0), Color(0xFF9B5DE5), Color(0xFF7BD74F), Color(0xFFFF6B6B),
)

/**
 * The font for opponent reactions. The font is app/src/main/assets/fonts/interaction.ttf (Mochibop Bold);
 * if that file is missing, a heavy system font is used.
 */
@Composable
internal fun rememberJollyFont(): FontFamily {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember {
        listOf("fonts/interaction.ttf", "fonts/interaction.otf").firstNotNullOfOrNull { path ->
            try { FontFamily(android.graphics.Typeface.createFromAsset(ctx.assets, path)) } catch (_: Exception) { null }
        } ?: FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL))
    }
}

/** The font for the FIGHT / FOLD labels: app/src/main/assets/fonts/milkyway.ttf (Milkyway DEMO); a heavy system font if it is missing. */
@Composable
internal fun rememberMilkyFont(): FontFamily {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember {
        try { FontFamily(android.graphics.Typeface.createFromAsset(ctx.assets, "fonts/milkyway.ttf")) }
        catch (_: Exception) { FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)) }
    }
}

/** What an opponent says, e.g. "Sapaw! 😈": plain text (no bubble), a random bright color with a white sticker outline, that pops in and fades by itself. */
@Composable
private fun Bubble(s: TableState, p: Int, x: Float, left: Boolean) {
    val m = s.chat[p]
    LaunchedEffect(m) { if (m != null) { delay(2400); if (s.chat[p] == m) s.chat.remove(p) } }
    val font = rememberJollyFont()
    val emoji = rememberEmojiFont()
    if (m == null) return
    val pop = remember(m) { Animatable(0.4f) }
    LaunchedEffect(m) { pop.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    val fill = remember(m) { JollyColors.random() }   // a different bright color for every line
    fun style(stroke: Boolean) = TextStyle(
        color = if (stroke) Color.White else fill,
        fontSize = 38.sp, fontFamily = font, fontWeight = FontWeight.Normal, letterSpacing = 1.sp,
        textAlign = if (left) TextAlign.Start else TextAlign.End, lineHeight = 38.sp,
        drawStyle = if (stroke) Stroke(width = 14f, join = androidx.compose.ui.graphics.StrokeJoin.Round) else null,
    )
    Box(
        at(x, 30f, 240f, 80f).graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f); rotationZ = if (left) -3f else 3f },
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        BasicText(emojify(m.first, emoji, hide = true), style = style(true))
        BasicText(emojify(m.first, emoji), style = style(false))
    }
}

/** An opponent: portrait with their name below, chips beside it (right before the card fan), and Won / Rounds next to the shield. */
@Composable
private fun Avatar(s: TableState, p: Int, x: Float, left: Boolean, glow: Float) {
    val c = s.cast[p]
    Box(at(x - 5f, 67f, 120f, 120f).slab(0.dp, Color(0xFF14233F), 7.dp).border(5.dp, Color(0xFF2D5BD6)))
    Box(at(x, 72f, 110f, 110f).border((3 + 3 * glow).dp, Gold)) { Portrait(c, Modifier.fillMaxSize()) }
    Txt(c.name, 30f, Gold, center = true, modifier = at(x - 15f, 190f, 140f))
    // What this opponent did in the current fight, under their name.
    val milky = rememberMilkyFont()
    val emojiFont = rememberEmojiFont()
    s.stance[p]?.let { st ->
        val label = if (st == "FOLD") "🏳️ FOLD" else "⚔️ FIGHT"
        val col = if (st == "FOLD") Color(0xFF9AA3B5) else Color(0xFFE57373)
        BasicText(emojify(label, emojiFont), at(x - 15f, 222f, 140f), style = TextStyle(color = col, fontSize = 24.sp, fontFamily = milky, textAlign = TextAlign.Center))
    }
    if (left) {
        Row(at(232f, 66f, 300f, 44f), verticalAlignment = Alignment.CenterVertically) {
            ChipIcon(30.dp); Spacer(Modifier.width(10.dp)); Txt(fmt(s.oppChips[p]), 32f, Gold)
        }
    } else {
        Row(at(1480f, 66f, 300f, 44f), verticalAlignment = Alignment.CenterVertically) {
            ChipIcon(30.dp); Spacer(Modifier.width(10.dp)); Txt(fmt(s.oppChips[p]), 32f, Gold)
        }
    }
    val won = s.won(p)
    val stats = "Won: ${if (won > 0) "+" else ""}$won   Rounds: ${s.roundsWon[p]}"
    Box(at(if (left) 430f else 1170f, 194f, 320f, 32f), contentAlignment = if (left) Alignment.CenterEnd else Alignment.CenterStart) {
        Txt(stats, 22f, Cream, FontWeight.Medium)
    }
}

@Composable
private fun Hud(vm: TableViewModel, onQuit: () -> Unit, betting: Boolean, t: () -> Float, onlineHub: Boolean = false) {
    val s = vm.state
    val myTurn = s.turn == s.human && s.result == null && s.challenge == null && s.revealed
    val draw = myTurn && s.phase == Phase.DRAW
    val act = myTurn && s.phase == Phase.ACT
    val mine = s.handOf(s.human).map { it.card }
    val value = deadwoodPoints(mine)   // only the cards outside your combos count, whatever the sort

    // The deck and the dump come in with the middle of the table (the group stays above the dealt cards, as the deck did).
    if (!s.viewing) Box(Modifier.fillMaxSize().zIndex(100f).graphicsLayer { alpha = seg(t(), 0.375f, 0.575f) }) {
        StockPile(s.stockCount, draw, s.dealingNow) { vm.draw() }
        DiscardPile(s)
    }

    // FIGHT, your Won / Rounds, Hand's Value and SORT come in with your hand.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.5f, 0.7f) }) {
    // Left: FIGHT only (hold OK also fights). Back quits.
    Frame(100f, 650f, 150f, 150f)
    TvButton("FIGHT", at(115f, 672f, 120f, 68f), draw, fontSp = 30f, focusable = false, bg = Color(0xFF2A1A08), rim = Color(0xFFE0A030)) { vm.fight() }
    if (s.hintsVisible) Txt("hold OK = fight", 17f, Color(0xFFE0A030), FontWeight.Medium, center = true, modifier = at(100f, 752f, 150f))
    // Your own Won / Rounds, same format as the opponents' line.
    val myWon = s.won(s.human)
    Txt("Won: ${if (myWon > 0) "+" else ""}$myWon  Rounds: ${s.roundsWon[s.human]}", 20f, Cream, FontWeight.Medium, center = true, modifier = at(60f, 810f, 230f))
    if (hasSecretMeld(mine)) {
        Txt("SECRET MELD", 22f, Gold, FontWeight.Black, center = true, modifier = at(60f, 850f, 230f))
        Txt("you can accept fights", 18f, Cream, center = true, modifier = at(60f, 880f, 230f))
    }

    // Right: Hand's Value and the sort button (the 1 key does the same).
    Frame(1690f, 620f, 140f, 340f)
    Txt("HAND’S", 19f, Cream, center = true, modifier = at(1690f, 636f, 140f))
    Txt("VALUE", 19f, Cream, center = true, modifier = at(1690f, 658f, 140f))
    Box(at(1722f, 690f, 76f, 76f).slab(40.dp, Color(0xFF8A6418), 5.dp).clip(CircleShape).background(Wine).border(5.dp, Gold, CircleShape), contentAlignment = Alignment.Center) {
        Txt("$value", if (value >= 100) 30f else 38f, Cream, FontWeight.Black)
    }
    if (s.hintsVisible) Txt("SORT · 1", 24f, Cream, center = true, modifier = at(1690f, 786f, 140f))
    val sortShape = RoundedCornerShape(12.dp)
    Box(
        at(1708f, 824f, 104f, 100f).slab(12.dp, Color(0xFF8A6418), 6.dp).clip(sortShape).background(Color(0xFF1B0B10)).raised(sortShape).border(3.dp, Gold, sortShape)
            .focusProperties { canFocus = false }
            .clickable {
                SoundFx.click()
                s.sort = when (s.sort) { SortMode.BEST -> SortMode.SUITS; SortMode.SUITS -> SortMode.RANKS; SortMode.RANKS -> SortMode.BEST }
                s.fresh.clear()
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("♠ ♦", 32f, Cream, FontWeight.Normal)
            Txt(when (s.sort) { SortMode.BEST -> "BEST"; SortMode.SUITS -> "SUITS"; SortMode.RANKS -> "RANKS" }, 24f, Gold, FontWeight.Black)
        }
    }

    }

    // Bottom bar: you, your chips, and the number-key buttons (keys unchanged).
    Box(at(90f, 982f, 94f, 94f).slab(0.dp, Color(0xFF8A6418), 5.dp).border(4.dp, Gold)) { Portrait(s.cast[s.human], Modifier.fillMaxSize()) }
    // Your chip balance in a pill like the DRAW button, right beside your portrait (only you, not the opponents).
    val balShape = RoundedCornerShape(30.dp)
    Row(
        at(200f, 1004f, 300f, 70f).slab(30.dp, Color(0xFF160B2A), 6.dp).clip(balShape).frosted(balShape, Color(0xB32B1744)).raised(balShape)
            .border(2.dp, Gold, balShape).clickable(remember { MutableInteractionSource() }, null) { vm.secretEight() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChipIcon(38.dp)
        Spacer(Modifier.width(12.dp))
        FitTxt(fmt(if (onlineHub) com.vclwrnz.tongitstv.game.OnlineAccount.chips else if (betting) vm.balance() else s.chips), 42f, Gold, FontWeight.Black)   // the online page shows your ONLINE chips
    }
    // Your coins (a rare currency: 1 coin swaps for 100,000 chips on the main page), in a pill beside the balance.
    Row(
        at(516f, 1004f, 170f, 70f).slab(30.dp, Color(0xFF160B2A), 6.dp).clip(balShape).frosted(balShape, Color(0xB32B1744)).raised(balShape)
            .border(2.dp, Gold, balShape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinIcon(52.dp)
        Spacer(Modifier.width(12.dp))
        FitTxt(fmt(vm.coins), 42f, Gold, FontWeight.Black)
    }
    // The number-key buttons come in last.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.7f, 0.9f) }) {
    KeyButton("2", "DRAW", at(820f, 1010f, 190f, 60f), draw) { vm.draw() }
    KeyButton("3", "TAKE", at(1025f, 1010f, 190f, 60f), draw && s.dumped.isNotEmpty()) { vm.take() }
    KeyButton("4", "MELD", at(1230f, 1010f, 190f, 60f), act) { vm.meld() }
    KeyButton("5", "SAPAW", at(1435f, 1010f, 190f, 60f), act) { vm.sapaw() }
    KeyButton("6", "DISCARD", at(1640f, 1010f, 190f, 60f), act, fontSp = 22f) { vm.discard() }
    }
}

/** Pill button with its number key on a gold circle. */
@Composable
private fun KeyButton(key: String, label: String, modifier: Modifier, enabled: Boolean, fontSp: Float = 25f, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.alpha(if (enabled) 1f else 0.4f).slab(30.dp, Color(0xFF160B2A), 6.dp).clip(shape).frosted(shape, Color(0xB32B1744)).raised(shape)
            .border(if (focused) 5.dp else 2.dp, if (focused) Color.White else Gold, shape)
            .focusProperties { canFocus = false }   // D-pad stays on the cards; these work by touch and the number keys
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { SoundFx.click(); onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Gold), contentAlignment = Alignment.Center) {
            Txt(key, 22f, Wine, FontWeight.Black)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Txt(label, fontSp, Cream, FontWeight.Black) }
    }
}

/**
 * The pad under the deck and the dump, with the dump's dashed outline. It is drawn below the cards (the Hud group that holds the
 * deck sits above them), so a card dumped onto the pile is no longer hidden under the pad. Fades in with the deck and the dump.
 */
@Composable
private fun SlotPadLayer(t: () -> Float) {
    val slotPad = LocalSlotPad.current
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seg(t(), 0.375f, 0.575f) }) {
        Box(at(814f, 366f, 304f, 174f).background(slotPad, RoundedCornerShape(6.dp)).border(3.dp, Color(0x66000000), RoundedCornerShape(6.dp)))
        Canvas(at(978f, 374f, 116f, 158f)) {
            drawRoundRect(
                Gold.copy(alpha = 0.7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(14f),
                style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 16f))),
            )
        }
    }
}

@Composable
private fun StockPile(count: Int, enabled: Boolean, dealing: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    // Big while the cards are dealt out of it, then back to its normal size (scaled around its center).
    val grow by animateFloatAsState(if (dealing) DEAL_DECK_SCALE else 1f, tween(300, easing = FastOutSlowInEasing), label = "deckGrow")
    // The deck slot, then the deck on top of it with the remaining-card count above it.
    Box(
        at(STOCK_POS.x, STOCK_POS.y, STOCK_W, STOCK_W * 1.4f).zIndex(100f)   // over the cards, so a dealt card comes out from under the deck
            .border(if (focused) 5.dp else 0.dp, Color.White, RoundedCornerShape(9.dp))   // white edge around the deck
            .focusProperties { canFocus = false }   // D-pad stays on the cards; DRAW is key 2 (or touch)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { SoundFx.click(); onClick() },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = grow; scaleY = grow }) {
            // The deck's thickness: a couple of card edges peeking out below the top card (fewer as it runs out).
            val edges = if (count > 20) 3 else if (count > 6) 2 else if (count > 0) 1 else 0
            for (i in edges downTo 1) {
                Box(Modifier.offset(0.dp, (i * 3).dp).fillMaxSize().clip(RoundedCornerShape((STOCK_W * .09f).dp)).background(if (i % 2 == 0) Color(0xFF5A100C) else Color(0xFFCFC6AE)))
            }
            CardBack(STOCK_W, rimOn = { false })   // no inner outline on the deck: the flying cards keep their edge outline
        }
        Box(
            Modifier.align(Alignment.Center).size(54.dp)
                .clip(CircleShape).background(Gold).border(4.dp, Wine, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Txt("$count", 28f, Wine, FontWeight.Black) }
    }
}

@Composable
private fun DiscardPile(s: TableState) {
    var focused by remember { mutableStateOf(false) }
    Box(
        at(970f, 372f, 134f, 162f).zIndex(1f)
            .border(if (focused) 4.dp else 0.dp, Gold, RoundedCornerShape(14.dp))
            .focusProperties { canFocus = false }
            .onFocusChanged { focused = it.isFocused }
            .clickable { SoundFx.click(); s.showDumped = true },
    )
    Txt(if (s.hintsVisible) "Dumped: ${s.dumped.size}  ·  press 0 to view" else "Dumped: ${s.dumped.size}", 20f, Cream, FontWeight.Medium, center = true, modifier = at(766f, 548f, 400f))
}

/** The turn prompt sits in the dark lane above the deck, clear of every card. */
/**
 * Time Trial: your turn clock, a bar above the action buttons that drains as the seconds go (blue while frozen, red over the last
 * 5 seconds), with the seconds left, your hot streak and the freezes you have. Press 9 or tap the bar to freeze the clock.
 */
@Composable
private fun TrialClock(vm: TableViewModel) {
    val s = vm.state
    if (vm.mode != GameMode.TIME_TRIAL || !s.clockOn || s.result != null || s.viewing) return
    val left = s.clockLeft.coerceAtLeast(0f)
    val frozen = s.clockFrozen > 0f
    val urgent = left <= 5f && !frozen
    val frac = (left / s.clockTotal).coerceIn(0f, 1f)
    val fill = when { frozen -> Color(0xFF7FD3FF); urgent -> Color(0xFFE5484D); else -> Gold }
    val level = minOf(s.streak, TRIAL_MAX_STREAK)
    val info = if (s.online) "ONLINE TIME TRIAL  ·  at 0 the game plays for you"
        else (if (level > 0) "HOT STREAK ${s.streak}  x1.$level" else "STREAK 0") + "     FREEZE x${s.freezes}" + (if (s.hintsVisible) "  (key 9)" else "")
    val track = RoundedCornerShape(8.dp)
    Box(Modifier.fillMaxSize().zIndex(150f)) {
        Txt(String.format(java.util.Locale.US, "%.1f", left), 40f, if (urgent) Color(0xFFFF6B6B) else Cream, FontWeight.Black, modifier = at(700f, 934f, 160f))
        Txt(info, 22f, if (frozen) Color(0xFF7FD3FF) else Gold, FontWeight.Black, modifier = at(880f, 946f, 950f))
        Box(
            at(700f, 984f, 1130f, 16f).clip(track).background(Color(0xFF2A0F18)).border(2.dp, fill.copy(alpha = 0.7f), track)
                .focusProperties { canFocus = false }
                .clickable { vm.freeze() }
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(fill))
        }
    }
}

@Composable
private fun Banner(s: TableState) {
    val b = s.banner ?: return
    if (!s.hintsVisible && b.startsWith("YOUR TURN")) return   // after your first 10 rounds the turn prompt goes away
    // Right beside the deck and the dump pile, in the gap before the Hitter's Pot; long messages wrap onto a few lines.
    Box(Modifier.zIndex(200f).offset(1132.dp, 380.dp).width(216.dp), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).frosted(RoundedCornerShape(22.dp), Color(0xDD0B0409))
                .border(3.dp, Gold, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Txt(b, 23f, center = true, modifier = Modifier.fillMaxWidth()) }
    }
}

/**
 * A premium gold coin stamped MVC: a rim lit like brushed metal, a reeded edge, a groove and a ring of beads around a raised
 * face with a soft sheen, the letters MVC engraved (dark letters, light lower edge) under a small star, and a sparkle on the rim.
 */
@Composable
private fun CoinIcon(size: Dp, modifier: Modifier = Modifier) {
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.CENTER
            letterSpacing = 0.03f
        }
    }
    Canvas(modifier.size(size)) {
        val d = this.size.minDimension
        val side = d * 0.08f                         // visible thickness under the coin
        val r = (d - side) / 2f
        val c = Offset(d / 2f, r)
        val deep = Color(0xFF7A4E06)
        val mid = Color(0xFFB07A12)
        val light = Color(0xFFFFF0B0)
        drawCircle(Color(0x66000000), r, Offset(c.x + d * 0.03f, c.y + side + d * 0.04f))   // cast shadow
        drawCircle(deep, r, Offset(c.x, c.y + side))                                        // the coin's side
        drawCircle(                                                                         // rim: light sweeping round like polished metal
            Brush.sweepGradient(
                listOf(
                    Color(0xFFFFE9A0), Color(0xFFD79D2C), Color(0xFF9A6A0C), Color(0xFFF2C14E),
                    Color(0xFFFFF0B0), Color(0xFFD79D2C), Color(0xFF9A6A0C), Color(0xFFFFE9A0),
                ),
                center = c,
            ), r, c,
        )
        drawCircle(deep, r, c, style = Stroke(d * 0.025f))                                  // outline
        drawCircle(                                                                         // reeded edge
            deep.copy(alpha = 0.55f), r * 0.93f, c,
            style = Stroke(d * 0.045f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(d * 0.012f, d * 0.022f))),
        )
        drawCircle(deep, r * 0.80f, c, style = Stroke(d * 0.03f))                           // groove round the face
        drawCircle(                                                                         // raised face with a sheen
            Brush.radialGradient(
                listOf(Color(0xFFFFE08A), Gold, Color(0xFFC98E22)),
                center = Offset(c.x - r * 0.3f, c.y - r * 0.35f), radius = r * 1.1f,
            ), r * 0.78f, c,
        )
        drawCircle(                                                                         // ring of beads
            mid, r * 0.70f, c,
            style = Stroke(d * 0.025f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(d * 0.014f, d * 0.03f))),
        )
        // Small star above the letters.
        val star = Path()
        val sc = Offset(c.x, c.y - r * 0.36f)
        for (k in 0 until 10) {
            val rad = if (k % 2 == 0) r * 0.11f else r * 0.045f
            val a = (-PI / 2 + k * PI / 5).toFloat()
            val pt = Offset(sc.x + rad * cos(a), sc.y + rad * sin(a))
            if (k == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y)
        }
        star.close()
        drawPath(star, deep)
        // MVC, engraved: a light lower edge first, then the dark letters on top.
        val ts = r * 0.52f
        paint.textSize = ts
        val base = c.y + r * 0.30f
        val nc = drawContext.canvas.nativeCanvas
        paint.color = 0xCCFFF0B0.toInt()
        nc.drawText("MVC", c.x + d * 0.012f, base + d * 0.016f, paint)
        paint.color = 0xFF5E3A04.toInt()
        nc.drawText("MVC", c.x, base, paint)
        // A four-point sparkle on the rim and a soft light from the top left.
        val g = Offset(c.x - r * 0.62f, c.y - r * 0.64f)
        val gl = r * 0.17f
        drawPath(
            Path().apply {
                moveTo(g.x, g.y - gl); lineTo(g.x + gl * 0.22f, g.y - gl * 0.22f); lineTo(g.x + gl, g.y); lineTo(g.x + gl * 0.22f, g.y + gl * 0.22f)
                lineTo(g.x, g.y + gl); lineTo(g.x - gl * 0.22f, g.y + gl * 0.22f); lineTo(g.x - gl, g.y); lineTo(g.x - gl * 0.22f, g.y - gl * 0.22f); close()
            },
            Color(0xDDFFFFFF),
        )
        drawArc(
            Color(0x55FFFFFF), startAngle = 200f, sweepAngle = 70f, useCenter = false,
            topLeft = Offset(c.x - r * 0.9f, c.y - r * 0.9f), size = Size(r * 1.8f, r * 1.8f), style = Stroke(d * 0.04f),
        )
    }
}

/** Slides over everything for a few seconds when you earn or swap coins. */
@Composable
private fun CoinToast(vm: TableViewModel) {
    val msg = vm.coinToast ?: return
    Box(Modifier.zIndex(600f).offset(410.dp, 905.dp).width(1100.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(36.dp)).frosted(RoundedCornerShape(36.dp), Color(0xEE0B0409))
                .border(3.dp, Gold, RoundedCornerShape(36.dp)).padding(horizontal = 28.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoinIcon(52.dp)
            Spacer(Modifier.width(16.dp))
            Txt(msg, 30f, Gold, FontWeight.Black)
        }
    }
}

// ---------------------------------------------------------------- effects

/**
 * A short one-shot effect (no looping, so it stays light on the TV).
 * FIRE: flames rising off the cards and fading orange -> red. SAPAW: a golden ring, sparks and a "SAPAW!" pop.
 */
@Composable
private fun FxView(f: Fx, s: TableState) {
    val density = LocalDensity.current.density
    val t = remember { Animatable(0f) }
    val dur = if (f.kind == FxKind.FIRE) 950 else 900
    LaunchedEffect(f.id) {
        delay(f.delayMs)
        t.animateTo(1f, tween(dur, easing = LinearEasing))
        s.fx.remove(f)
    }
    // Per-particle random seeds: x position, birth time, rise speed, sway.
    val seeds = remember { val r = kotlin.random.Random(f.id * 31 + 7); List(if (GameSettings.lowGraphics) 12 else 32) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    if (t.value <= 0f) return
    val u0 = t.value
    Canvas(Modifier.requiredSize(1920.dp, 1080.dp).zIndex(160f)) {
        val cx = f.center.x * density
        val cy = f.center.y * density
        val w = f.w * density
        val h = f.h * density
        if (f.kind == FxKind.FIRE) {
            seeds.forEach { sd ->
                val birth = sd[1] * 0.45f
                val u = ((u0 - birth) / 0.55f)
                if (u in 0f..1f) {
                    val x = cx + (sd[0] - 0.5f) * w * 1.05f + kotlin.math.sin((u * 6f + sd[3] * 6f)) * w * 0.05f
                    val y = cy + h * 0.38f - u * h * (0.7f + sd[2] * 0.7f)
                    val r = (w * 0.10f * (1f - u * 0.8f)) + 3f
                    val col = androidx.compose.ui.graphics.lerp(Color(0xFFFFE066), Color(0xFFFF3B1F), u)
                    drawCircle(col.copy(alpha = (1f - u) * 0.9f), r, Offset(x, y))
                    drawCircle(Color(0xFFFFF4B0).copy(alpha = (1f - u) * 0.8f), r * 0.45f, Offset(x, y + r * 0.2f))
                }
            }
        } else {
            val e = 1f - (1f - u0) * (1f - u0)            // ease-out
            // Light yellow wash over the card: fades in quickly, then fades out.
            val a = if (u0 < 0.3f) u0 / 0.3f else (1f - u0) / 0.7f
            val wash = Color(0xFFFFF3A6)
            drawRoundRect(wash.copy(alpha = a * 0.35f), Offset(cx - w * 0.58f, cy - h * 0.55f), androidx.compose.ui.geometry.Size(w * 1.16f, h * 1.1f), androidx.compose.ui.geometry.CornerRadius(w * 0.12f))
            drawRoundRect(wash.copy(alpha = a * 0.75f), Offset(cx - w / 2f, cy - h / 2f), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w * 0.09f))
            // Small grain sparks drifting off the card.
            seeds.forEachIndexed { i, sd ->
                val ang = sd[3] * 2f * PI.toFloat()
                val dist = (0.25f + 0.75f * sd[2]) * w * 0.9f * e
                val px = cx + (sd[0] - 0.5f) * w * 0.8f + kotlin.math.cos(ang) * dist
                val py = cy + (sd[1] - 0.5f) * h * 0.8f + kotlin.math.sin(ang) * dist - 14f * density * e
                val life = (1f - u0).coerceIn(0f, 1f)
                drawCircle((if (i % 3 == 0) Color.White else Color(0xFFFFE680)).copy(alpha = life), (1.2f + sd[2] * 1.8f) * density, Offset(px, py))
            }
        }
    }
    if (f.kind == FxKind.SAPAW) {
        val e = 1f - (1f - u0) * (1f - u0)
        Box(Modifier.zIndex(161f).offset((f.center.x - 120f).dp, (f.center.y - f.h / 2f - 60f - 50f * e).dp).width(240.dp)
            .graphicsLayer { alpha = if (u0 < 0.6f) 1f else (1f - u0) / 0.4f; scaleX = 0.7f + 0.4f * e; scaleY = 0.7f + 0.4f * e },
            contentAlignment = Alignment.Center) {
            Txt("SAPAW!", 44f, Gold, FontWeight.Black, serif = true)
        }
    }
}

// ---------------------------------------------------------------- cards

/** One animated card: arcs to its slot, resizes, rotates and flips. */
@Composable
private fun SpriteCard(sp: Sprite, slot: Slot, selected: Boolean, onClick: (() -> Unit)?, focusRequester: FocusRequester? = null, chow: Boolean = false, standsAs: Card? = null, onKey: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null, sapawed: Boolean = false, plain: Boolean = false) {
    val density = LocalDensity.current.density
    val target = Offset(slot.x, slot.y - if (selected) 26f else 0f)
    // Dealt cards leave the (enlarged) deck: start at its size, centered on it, and shrink while flying.
    val bigW = STOCK_W * DEAL_DECK_SCALE
    val spawn = if (sp.deal) Offset(sp.spawn.x - (bigW - STOCK_W) / 2f, sp.spawn.y - (bigW - STOCK_W) * 0.7f) else sp.spawn
    var start by remember { mutableStateOf(spawn) }
    var end by remember { mutableStateOf(spawn) }
    var arc by remember { mutableStateOf(0f) }
    val t = remember { Animatable(0f) }
    val w = remember { Animatable(if (sp.deal) STOCK_W * DEAL_DECK_SCALE else STOCK_W) }
    var curve by remember { mutableStateOf(false) }
    var ctrl by remember { mutableStateOf(Offset.Zero) }
    val rot = remember { Animatable(0f) }

    fun pos(): Offset {
        if (curve) {   // dealing: a curved (quadratic) path from the deck to the hand
            val u = t.value; val a = 1f - u
            return Offset(a * a * start.x + 2f * a * u * ctrl.x + u * u * end.x, a * a * start.y + 2f * a * u * ctrl.y + u * u * end.y)
        }
        val p = lerp(start, end, t.value)
        return Offset(p.x, p.y - arc * sin(PI.toFloat() * t.value))
    }

    LaunchedEffect(target) {
        start = pos(); end = target
        val far = (end - start).getDistance() > 160f
        val dealFlight = sp.deal && far
        curve = dealFlight
        arc = if (far && !dealFlight) 70f else 0f
        if (dealFlight) {
            // Bow the path sideways/upward so every card swoops in a curve instead of a straight line.
            val d = end - start
            val mid = lerp(start, end, 0.5f)
            val len = d.getDistance()
            var nx = d.y / len; var ny = -d.x / len                 // one perpendicular
            if (ny > 0f) { nx = -nx; ny = -ny }                      // pick the one that bows upward
            ctrl = Offset(mid.x + nx * len * 0.32f, mid.y + ny * len * 0.32f)
        }
        t.snapTo(0f)
        // Dealing: each card starts slow and accelerates (ease-in); later cards are flung faster (shorter flightMs).
        if (dealFlight) t.animateTo(1f, tween(sp.flightMs, easing = CubicBezierEasing(0.5f, 0f, 0.9f, 0.45f)))
        else t.animateTo(1f, tween(if (far) 430 else 300, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(slot.w) { w.animateTo(slot.w, tween(350)) }
    LaunchedEffect(slot.rot) { rot.animateTo(slot.rot, tween(300)) }

    val ryState = animateFloatAsState(if (sp.faceUp) 0f else 180f, tween(260), label = "flip")
    val showFace by remember { derivedStateOf { ryState.value <= 90f } }   // recomposes only when the card passes edge-on, not on every frame of the flip
    var focused by remember { mutableStateOf(false) }

    Box(
        Modifier.zIndex(slot.z)
            .fixedCardSize(slot.w)
            .graphicsLayer {   // position, size, turn and flip are all done here, on the GPU: a moving card is not laid out again every frame
                val c = pos(); val cw = w.value; val k = cw / slot.w
                translationX = (c.x + (cw - slot.w) / 2f) * density
                translationY = (c.y + 0.7f * (cw - slot.w)) * density
                scaleX = k; scaleY = k
                rotationZ = rot.value; rotationY = ryState.value; cameraDistance = 14f * density
            }
            .then(if (onKey != null) Modifier.onPreviewKeyEvent(onKey) else Modifier)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        // The face is built once at the slot's size and only scaled while the card resizes, so a resize never rebuilds its text.
        Box(Modifier.fillMaxSize()) {
            if (showFace) CardFace(sp.card, slot.w, slot.tint && !plain, selected || focused, chow && !plain, slot.gray && !plain, standsAs, slot.pink && !plain, sapawed && !plain)
            else Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { CardBack(slot.w) }   // every card back keeps its white outline at the edge
        }
    }
}

/** The card's layout size is fixed at its slot width; growing and shrinking while it flies is done by the graphics layer, not by layout. */
private fun Modifier.fixedCardSize(design: Float): Modifier = this.layout { measurable, _ ->
    val pw = (design * density).roundToInt()
    val ph = (design * 1.4f * density).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(pw, ph))
    layout(pw, ph) { placeable.place(0, 0) }
}

/** Lays the card out at its CURRENT animated width. [width] is read in the layout step, so a resize never recomposes the card. */
private fun Modifier.animatedCardSize(width: () -> Float): Modifier = this.layout { measurable, _ ->
    val pw = (width() * density).roundToInt()
    val ph = (width() * 1.4f * density).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(pw, ph))
    layout(pw, ph) { placeable.place(0, 0) }
}

/** Builds its content once at [design] width and scales it to the current [width] in the draw step (no recomposition, no re-measuring text). */
private fun Modifier.scaledFromDesign(design: Float, width: () -> Float): Modifier = this.layout { measurable, constraints ->
    val dw = (design * density).roundToInt()
    val dh = (design * 1.4f * density).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(dw, dh))
    val lw = if (constraints.hasBoundedWidth) constraints.maxWidth else dw
    val lh = if (constraints.hasBoundedHeight) constraints.maxHeight else dh
    layout(lw, lh) {
        placeable.placeWithLayer(0, 0) {
            val k = width() / design
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** High: the normal elevation shadow. Low: one dark rounded rectangle under the card, no blur, much lighter for a weak TV GPU. */
private fun Modifier.cardShadow(elevation: Dp, shape: androidx.compose.ui.graphics.Shape, corner: Dp): Modifier =
    if (GameSettings.lowGraphics) this.drawBehind {
        drawRoundRect(Color(0x55000000), Offset(0f, elevation.toPx() * 0.4f), size, CornerRadius(corner.toPx()))
    } else this.shadow(elevation, shape)

@Composable
internal fun CardFace(card: Card, w: Float, tint: Boolean, highlight: Boolean, chow: Boolean = false, gray: Boolean = false, standsAs: Card? = null, pink: Boolean = false, yellow: Boolean = false) {
    val shape = RoundedCornerShape((w * .09f).dp)
    val stand = card.isJoker && standsAs != null
    val art = remember(card, stand) { CardArt.face(card, blank = stand) }   // a ready-made picture, loaded once
    Box(
        Modifier.fillMaxSize().cardShadow(6.dp, shape, (w * .09f).dp).clip(shape)
            .background(if (yellow) Color(0xFFFFF59D) else if (pink) Color(0xFFF2A9F0) else if (chow) Color(0xFF9EDBFF) else if (tint) Color(0xFFBFE8B0) else if (gray) Color(0xFFD3D3D3) else Color(0xFFFBF7EE))
            .then(if (highlight) Modifier.border(4.dp, Gold, shape) else Modifier)
            .drawBehind { if (art != null) drawImage(art, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt())) }
    ) {
        if (stand && standsAs != null) {   // a joker laid in a meld: the card it stands for, written over the picture
            val standInk = if (standsAs.suit == Suit.HEARTS || standsAs.suit == Suit.DIAMONDS) Color(0xFFB3261E) else Ink
            BasicText(
                "${standsAs.rank.label}\n${standsAs.suit.symbol}",
                Modifier.offset((w * .08f).dp, (w * .28f).dp),
                style = TextStyle(color = standInk, fontSize = (w * .22f).sp, fontWeight = FontWeight.Bold, lineHeight = (w * .23f).sp, textAlign = TextAlign.Center),
            )
        }
    }
}

/** Small five-point star in a joker's corner. */
private fun DrawScope.drawStar(ink: Color) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) size.width / 2f else size.width / 4.4f
        val a = (-PI / 2 + i * PI / 5).toFloat()
        val pt = Offset(c.x + r * kotlin.math.cos(a), c.y + r * sin(a))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    drawPath(path, ink)
}

/** Jester cap with three bells: the joker's picture (red joker in red ink, black joker in black ink). */
internal fun DrawScope.drawJester(ink: Color) {
    val s = size.width / 70f
    fun horn(x0: Float, cx: Float, tx: Float, ty: Float, x1: Float) = Path().apply {
        moveTo(x0 * s, 52f * s); quadraticBezierTo(cx * s, (ty + 16f) * s, tx * s, ty * s)
        quadraticBezierTo((x1 - 8f) * s, (ty + 22f) * s, x1 * s, 52f * s); close()
    }
    val horns = listOf(horn(6f, 2f, 5f, 14f, 28f), horn(22f, 26f, 35f, 4f, 48f), horn(42f, 52f, 65f, 14f, 64f))
    horns.forEachIndexed { i, h ->
        drawPath(h, if (i == 1) Gold else ink)
        drawPath(h, ink, style = Stroke(2.5f * s))
    }
    listOf(Offset(5f, 14f), Offset(35f, 4f), Offset(65f, 14f)).forEach { p ->
        drawCircle(Gold, 5f * s, Offset(p.x * s, p.y * s))
        drawCircle(ink, 5f * s, Offset(p.x * s, p.y * s), style = Stroke(2f * s))
    }
    drawRoundRect(ink, Offset(6f * s, 50f * s), androidx.compose.ui.geometry.Size(58f * s, 12f * s), androidx.compose.ui.geometry.CornerRadius(5f * s))
    drawRoundRect(Gold, Offset(10f * s, 54f * s), androidx.compose.ui.geometry.Size(50f * s, 4f * s), androidx.compose.ui.geometry.CornerRadius(2f * s))
}

/** Simple crowned figure used for J / Q / K. */
private fun DrawScope.drawFigure(ink: Color) {
    val s = size.width / 70f
    val head = Offset(35f * s, 40f * s)
    drawCircle(Color(0xFFF3D9B1), 14f * s, head)
    drawCircle(ink, 14f * s, head, style = Stroke(3f * s))
    val crown = Path().apply {
        moveTo(14f * s, 26f * s); lineTo(20f * s, 8f * s); lineTo(28f * s, 20f * s); lineTo(35f * s, 4f * s)
        lineTo(42f * s, 20f * s); lineTo(50f * s, 8f * s); lineTo(56f * s, 26f * s); close()
    }
    drawPath(crown, Gold)
    drawPath(crown, ink, style = Stroke(3f * s))
    val body = Path().apply { moveTo(8f * s, 84f * s); quadraticBezierTo(35f * s, 52f * s, 62f * s, 84f * s); close() }
    drawPath(body, ink)
}

/** A minimal country symbol for the bet the table is played at, drawn in the middle of the card back. The 1,000,000 bet is the Philippines: three stars and a sun with eight rays. */
private fun DrawScope.drawCountryEmblem(stake: Int) {
    val u = size.width
    val cx = size.width / 2f
    val cy = size.height / 2f
    val cream = Color(0xFFFBF7EE)
    val gold = Color(0xFFFFE98A)
    when (stake) {
        100 -> drawEmblemStar(cx, cy, u * .22f, cream)                                   // USA (Las Vegas): a star
        200 -> drawCircle(cream, u * .2f, Offset(cx, cy))                               // Japan: the sun as a disc
        1000 -> {                                                                       // Singapore: a crescent and five stars
            drawArc(cream, 120f, 300f, false, Offset(cx - u * .2f, cy - u * .2f), Size(u * .4f, u * .4f), style = Stroke(u * .05f))
            for (i in 0 until 5) {
                val a = Math.toRadians(-150.0 + i * 30.0)
                drawEmblemStar(cx + u * .34f * Math.cos(a).toFloat(), cy + u * .34f * Math.sin(a).toFloat(), u * .06f, cream)
            }
        }
        5000 -> {                                                                       // Paris: the Eiffel tower outline
            val tower = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - u * .25f); lineTo(cx + u * .12f, cy + u * .22f); lineTo(cx - u * .12f, cy + u * .22f); close()
            }
            drawPath(tower, cream, style = Stroke(u * .025f))
            drawLine(cream, Offset(cx - u * .09f, cy), Offset(cx + u * .09f, cy), strokeWidth = u * .025f)
        }
        10000 -> for ((i, c) in listOf(Color(0xFF1B7F3B), cream, Color(0xFF111111)).withIndex()) {   // UAE (Dubai): horizontal stripes
            drawRect(c, Offset(cx - u * .2f, cy - u * .15f + i * u * .1f), Size(u * .4f, u * .08f))
        }
        100000 -> for ((i, c) in listOf(Color(0xFF1B7F3B), cream, Color(0xFFD32F2F)).withIndex()) {   // Italy: vertical stripes
            drawRect(c, Offset(cx - u * .15f + i * u * .1f, cy - u * .22f), Size(u * .1f, u * .44f))
        }
        500000 -> {                                                                     // China: a big star and four small ones
            drawEmblemStar(cx - u * .12f, cy - u * .12f, u * .13f, gold)
            for ((dx, dy) in listOf(.08f to -.2f, .16f to -.1f, .16f to .02f, .08f to .12f)) drawEmblemStar(cx + u * dx, cy + u * dy, u * .045f, gold)
        }
        50000000 -> {                                                                  // Korea: the taegeuk, red over blue
            drawArc(Color(0xFFCD2E3A), 180f, 180f, true, Offset(cx - u * .2f, cy - u * .2f), Size(u * .4f, u * .4f))
            drawArc(Color(0xFF0047A0), 0f, 180f, true, Offset(cx - u * .2f, cy - u * .2f), Size(u * .4f, u * .4f))
        }
        else -> {                                                                       // Philippines: a sun with eight rays and three stars
            drawCircle(gold, u * .11f, Offset(cx, cy - u * .1f))
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                drawLine(
                    gold,
                    Offset(cx + u * .16f * Math.cos(a).toFloat(), cy - u * .1f + u * .16f * Math.sin(a).toFloat()),
                    Offset(cx + u * .26f * Math.cos(a).toFloat(), cy - u * .1f + u * .26f * Math.sin(a).toFloat()),
                    strokeWidth = u * .03f,
                )
            }
            for (x in listOf(-.18f, 0f, .18f)) drawEmblemStar(cx + u * x, cy + u * .26f, u * .07f, gold)
        }
    }
}

/** A five-point star. */
private fun DrawScope.drawEmblemStar(cx: Float, cy: Float, r: Float, color: Color) {
    val p = androidx.compose.ui.graphics.Path()
    for (i in 0 until 10) {
        val rad = if (i % 2 == 0) r else r * .4f
        val a = Math.toRadians(-90.0 + i * 36.0)
        val x = cx + rad * Math.cos(a).toFloat()
        val y = cy + rad * Math.sin(a).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}

@Composable
private fun CardBack(w: Float, rimOn: () -> Boolean = { true }, rimColor: Color = Color(0xFFFBF7EE)) {
    val shape = RoundedCornerShape((w * .09f).dp)
    val rimW = (w * .035f).coerceAtLeast(2f)
    val stake = LocalStake.current
    val art = remember(stake) { CardArt.back(stake) }   // stripes and the bet's emblem: a ready-made picture
    Box(
        Modifier.fillMaxSize().cardShadow(4.dp, shape, (w * .09f).dp).clip(shape)
            .drawWithContent {
                drawContent()
                if (art != null) drawImage(art, dstSize = androidx.compose.ui.unit.IntSize(size.width.roundToInt(), size.height.roundToInt()))
                // The cream outline, drawn here rather than as a border so it can be held back while a dealt card is leaving the deck.
                if (rimOn()) {
                    val s = rimW.dp.toPx()
                    drawRoundRect(
                        color = rimColor,
                        topLeft = Offset(s / 2f, s / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - s, size.height - s),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius((w * .09f).dp.toPx() - s / 2f),
                        style = Stroke(s),
                    )
                }
            }
    )
}

// ---------------------------------------------------------------- chips

internal val ChipRed = Color(0xFFC62828)
internal val ChipBlue = Color(0xFF1E5BC6)
internal val ChipBlack = Color(0xFF232323)

/**
 * A casino chip seen from slightly above: a coloured body with its thickness below, eight white inserts around the rim,
 * a dashed inner ring, a darker centre disc with a gold ring and a small gold star, and a soft highlight. Plain draw calls only.
 */
@Composable
private fun ChipIcon(size: Dp, base: Color = ChipRed, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val d = this.size.minDimension
        val side = d * 0.07f                       // visible thickness under the chip
        val r = (d - side) / 2f
        val c = Offset(d / 2f, r)
        val dark = androidx.compose.ui.graphics.lerp(base, Color.Black, 0.45f)
        drawCircle(Color(0x59000000), r, Offset(c.x + d * 0.03f, c.y + side + d * 0.04f))    // cast shadow
        drawCircle(dark, r, Offset(c.x, c.y + side))                                       // the chip's side
        drawCircle(base, r, c)                                                             // body
        // Eight white inserts along the rim.
        val rimW = r * 0.24f
        val arcR = r - rimW / 2f
        for (i in 0 until 8) {
            drawArc(
                Color(0xFFF4EFE2), startAngle = i * 45f - 11f, sweepAngle = 22f, useCenter = false,
                topLeft = Offset(c.x - arcR, c.y - arcR), size = Size(arcR * 2f, arcR * 2f), style = Stroke(rimW),
            )
        }
        drawCircle(dark, r, c, style = Stroke(d * 0.025f))                                 // outline
        // Dashed ring inside the rim, then the centre disc.
        drawCircle(
            Color(0xCCF4EFE2), r * 0.70f, c,
            style = Stroke(d * 0.03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(d * 0.05f, d * 0.04f))),
        )
        drawCircle(dark, r * 0.56f, c)
        drawCircle(Gold, r * 0.56f, c, style = Stroke(d * 0.035f))
        // A five-point gold star in the middle.
        val star = Path()
        for (k in 0 until 10) {
            val rad = if (k % 2 == 0) r * 0.30f else r * 0.13f
            val a = (-PI / 2 + k * PI / 5).toFloat()
            val pt = Offset(c.x + rad * cos(a), c.y + rad * sin(a))
            if (k == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y)
        }
        star.close()
        drawPath(star, Gold)
        // Soft light from the top left.
        drawArc(
            Color(0x55FFFFFF), startAngle = 200f, sweepAngle = 70f, useCenter = false,
            topLeft = Offset(c.x - r * 0.84f, c.y - r * 0.84f), size = Size(r * 1.68f, r * 1.68f), style = Stroke(d * 0.05f),
        )
    }
}

/** Gold chips arcing from one spot to another, one after the other. */
@Composable
private fun ChipFlight(s: TableState, b: ChipBurst) {
    val density = LocalDensity.current.density
    val prog = remember { List(b.count) { Animatable(0f) } }
    LaunchedEffect(b.id) {
        coroutineScope {
            prog.forEachIndexed { i, a ->
                launch { delay(b.startDelay + i * 55L); a.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
            }
        }
        s.chipFlights.remove(b)
    }
    prog.forEachIndexed { i, a ->
        val t = a.value
        if (t > 0f && t < 1f) {
            val spread = 1f - t
            val x = b.from.x + (b.to.x - b.from.x) * t + ((i % 3) - 1) * 14f * spread - 20f
            val y = b.from.y + (b.to.y - b.from.y) * t + (((i / 3) % 3) - 1) * 10f * spread - 20f - 70f * sin(PI.toFloat() * t)
            ChipIcon(
                40.dp, if (i % 3 == 0) ChipRed else if (i % 3 == 1) ChipBlue else ChipBlack,
                Modifier.zIndex(150f).offset { IntOffset((x * density).roundToInt(), (y * density).roundToInt()) },
            )
        }
    }
}

// ---------------------------------------------------------------- overlays

/** Shown after VIEW: the table with everyone's cards open, plus buttons for the deck and back to the result. */
@Composable
private fun ViewBar(vm: TableViewModel) {
    val s = vm.state
    if (!s.viewing) return
    val fr = remember { FocusRequester() }
    LaunchedEffect(s.viewing, s.showDeck) {
        if (!s.showDeck) repeat(10) {
            try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
        }
    }
    Box(Modifier.requiredSize(1920.dp, 1080.dp).zIndex(280f)) {
        ViewPiles(s)      // remaining deck and dumped cards, fanned out on the table
        Box(at(0f, 975f, 1920f, 105f).background(Color(0xFF12060A)))
        Txt("TABLE VIEW  ·  everyone’s cards are open  ·  Back = results", 26f, Gold, modifier = at(40f, 1025f))
        TvButton("RESULTS", at(968f, 1009f, 220f, 62f).focusRequester(fr), active = true) { s.viewing = false }
        TvButton("CHANGE TABLE", at(1202f, 1009f, 220f, 62f), fontSp = 22f) { vm.changeTable() }
        TvButton("NEXT ROUND", at(1436f, 1009f, 220f, 62f), fontSp = 22f) { vm.newRound() }
    }
}

/** Table view: remaining deck and dumped cards as overlapping rows, the last card (next draw / latest dump) in pink. */
@Composable
private fun ViewPiles(s: TableState) {
    val cw = VIEW_PILE_W
    @Composable
    fun Fan(label: String, cards: List<Card>, y: Float) {
        Txt(label, 20f, Gold, FontWeight.Bold, modifier = at(VIEW_PILE_X, y - 26f))
        if (cards.isEmpty()) { Txt("empty", 18f, Cream, modifier = at(VIEW_PILE_X, y + 20f)); return }
        val step = minOf(cw * 0.5f, (VIEW_PILE_MAX - cw) / maxOf(1, cards.size - 1)).coerceAtLeast(14f)
        cards.forEachIndexed { i, c ->
            Box(at(VIEW_PILE_X + i * step, y, cw, cw * 1.4f).zIndex(i.toFloat())) {
                CardFace(c, cw, false, false, pink = i == cards.lastIndex)
            }
        }
    }
    Fan("DUMPED CARDS (${s.dumped.size})", s.dumped.map { it.first }, VIEW_DUMP_Y)
    Fan("REMAINING DECK (${s.deckList.size})  ·  pink = next draw", s.deckList.reversed(), VIEW_DECK_Y)
}

/**
 * Shown when the deck runs out: the table fades to a dark backdrop and four aces flip one after the other
 * (face up in turn, then face down in turn) above "Counting Cards". Fades in and out.
 */
@Composable
private fun CountingCardsOverlay(s: TableState) {
    AnimatedVisibility(
        s.countingCards, Modifier.zIndex(400f),
        enter = fadeIn(tween(450)), exit = fadeOut(tween(150)),
    ) {
        Box(
            Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xE6000000)).pointerInput(Unit) { detectTapGestures { } },   // swallows taps
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.size(620.dp, 360.dp).clip(RoundedCornerShape(36.dp)).background(Color(0xFF262626)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                FlippingAces()
                Spacer(Modifier.height(38.dp))
                Txt("Counting Cards", 46f, Color.White, FontWeight.Bold, center = true)
            }
        }
    }
}

/** Four aces (spade, heart, club, diamond) that turn over one by one and then turn back, in a loop. */
@Composable
private fun FlippingAces() {
    // Low graphics: the four aces stay face up instead of looping.
    val tState: State<Float> = if (GameSettings.lowGraphics) remember { mutableStateOf(0.45f) } else rememberInfiniteTransition(label = "aces").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "acesT",
    )
    val t by tState
    val aces = listOf(Suit.SPADES, Suit.HEARTS, Suit.CLUBS, Suit.DIAMONDS)
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        aces.forEachIndexed { i, suit ->
            val up = ((t - (0.06f + 0.09f * i)) / 0.12f).coerceIn(0f, 1f)      // turning face up
            val down = ((t - (0.58f + 0.09f * i)) / 0.12f).coerceIn(0f, 1f)    // turning back face down
            val f = up - down                                                   // 0 = back, 1 = face
            val showFace = f > 0.5f
            val angle = if (showFace) (1f - f) * 180f else f * 180f
            val lift = kotlin.math.sin(f * PI.toFloat()) * 10f
            Box(
                Modifier.size(100.dp, 140.dp).graphicsLayer {
                    rotationY = if (showFace) -angle else angle
                    cameraDistance = 14f * density
                    translationY = -lift * density
                },
            ) {
                if (showFace) AceFace(suit) else CardBack(100f)
            }
        }
    }
}

@Composable
private fun AceFace(suit: Suit) {
    val red = suit == Suit.HEARTS || suit == Suit.DIAMONDS
    val ink = if (red) Color(0xFFB3261E) else Ink
    val shape = RoundedCornerShape(9.dp)
    Box(Modifier.fillMaxSize().cardShadow(4.dp, shape, 9.dp).clip(shape).background(Color(0xFFFBF7EE))) {
        Column(Modifier.padding(start = 10.dp, top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("A", 26f, ink, FontWeight.Medium)
            Txt(suit.symbol, 28f, ink, FontWeight.Black)
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt(suit.symbol, 64f, ink, FontWeight.Black) }
    }
}

@Composable
private fun DeckOverlay(s: TableState) {
    AnimatedVisibility(
        s.showDeck, Modifier.zIndex(290f),
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f), exit = fadeOut(tween(150)),
    ) {
        val fr = remember { FocusRequester() }
        LaunchedEffect(Unit) { fr.requestFocus() }
        Box(
            Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xA6000000))
                .clickable(remember { MutableInteractionSource() }, null) { s.showDeck = false }
        ) {
            Column(
                Modifier.offset(300.dp, 200.dp).size(1320.dp, 680.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFF1A0710))
                    .border(4.dp, Gold, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(36.dp)
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Txt("REMAINING DECK (${s.deckList.size})", 40f, Gold, FontWeight.Black, serif = true)
                    TvButton("CLOSE", Modifier.size(170.dp, 64.dp).focusRequester(fr), active = true) { s.showDeck = false }
                }
                Txt(
                    if (s.deckList.isEmpty()) "The deck is empty." else "In drawing order: the first card is the next one to be drawn.",
                    22f, modifier = Modifier.padding(top = 6.dp),
                )
                LazyVerticalGrid(
                    GridCells.Adaptive(130.dp), Modifier.weight(1f).padding(top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(s.deckList.withIndex().toList()) { (i, c) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(110.dp, 154.dp)) { CardFace(c, 110f, false, false) }
                            Txt("${i + 1}", 20f)
                        }
                    }
                }
            }
        }
    }
}

/** More than one meld fits your sapaw: highlight them all and let the D-pad pick one. */
@Composable
private fun SapawChooser(vm: TableViewModel) {
    val s = vm.state
    val opts = s.sapawChoice ?: return
    Box(Modifier.requiredSize(1920.dp, 1080.dp).zIndex(260f)) {
        Box(
            at(360f, 420f, 1200f, 56f).clip(RoundedCornerShape(28.dp)).background(Color(0xF0120A0C)),
            contentAlignment = Alignment.Center,
        ) { Txt("Choose the meld for your sapaw  ·  Back to cancel", 28f, Gold, FontWeight.Black) }
        opts.forEachIndexed { idx, o ->
            val r = s.meldRect(o.p, o.i)
            val fr = remember { FocusRequester() }
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (idx == 0) repeat(10) {
                    try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
                }
            }
            Box(
                at(r.left - 12f, r.top - 12f, r.width + 24f, r.height + 24f)
                    .border(if (focused) 8.dp else 4.dp, if (focused) Gold else Color(0x99F2C14E), RoundedCornerShape(12.dp))
                    .background(if (focused) Color(0x44F2C14E) else Color.Transparent, RoundedCornerShape(12.dp))
                    .focusRequester(fr)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { vm.chooseSapaw(o) }
            )
        }
    }
}

/** Tap MELD with nothing selected: every combo you can drop, to pick from. */
@Composable
private fun MeldChooser(vm: TableViewModel) {
    val s = vm.state
    val opts = s.meldChoice ?: return
    Box(Modifier.requiredSize(1920.dp, 1080.dp).zIndex(260f).background(Color(0xCC000000))) {
        Txt("Choose the combo to drop  ·  Back to cancel", 40f, Gold, FontWeight.Black, center = true, modifier = at(0f, 130f, 1920f))
        val cols = 3
        val cellW = 400f
        val cellH = 150f
        val x0 = (1920f - cols * cellW) / 2f
        opts.forEachIndexed { idx, cards ->
            val fr = remember { FocusRequester() }
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (idx == 0) repeat(10) {
                    try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
                }
            }
            val shape = RoundedCornerShape(16.dp)
            Box(
                at(x0 + (idx % cols) * cellW + 10f, 230f + (idx / cols) * (cellH + 14f), cellW - 20f, cellH)
                    .clip(shape)
                    .background(if (focused) Color(0x55F2C14E) else Color(0xE6120A0C))
                    .border(if (focused) 8.dp else 3.dp, if (focused) Gold else Color(0x99F2C14E), shape)
                    .focusRequester(fr)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { vm.chooseMeld(cards) },
            ) {
                val cw = 64f
                cards.forEachIndexed { i, c ->
                    Box(Modifier.offset((18f + i * 34f).dp, 22f.dp).size(cw.dp, (cw * 1.4f).dp)) { CardFace(c, cw, false, false) }
                }
            }
        }
    }
}

@Composable
private fun DumpedOverlay(s: TableState) {
    AnimatedVisibility(
        s.showDumped, Modifier.zIndex(250f),
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f), exit = fadeOut(tween(150)),
    ) {
        val fr = remember { FocusRequester() }
        LaunchedEffect(Unit) { fr.requestFocus() }
        Box(
            Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xA6000000))
                .clickable(remember { MutableInteractionSource() }, null) { s.showDumped = false }
        ) {
            Column(
                Modifier.offset(300.dp, 230.dp).size(1320.dp, 620.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFF1A0710))
                    .border(4.dp, Gold, RoundedCornerShape(20.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(36.dp)
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Txt("DUMPED CARDS (${s.dumped.size})", 40f, Gold, FontWeight.Black, serif = true)
                    TvButton("CLOSE", Modifier.size(170.dp, 64.dp).focusRequester(fr), active = true) { s.showDumped = false }
                }
                Txt("Oldest first. Gold outline = latest dump.", 22f, modifier = Modifier.padding(top = 6.dp))
                LazyVerticalGrid(
                    GridCells.Adaptive(130.dp), Modifier.weight(1f).padding(top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    items(s.dumped.toList()) { (c, p) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(110.dp, 154.dp)) { CardFace(c, 110f, false, c == s.dumped.last().first) }
                            Txt(s.names[p], 20f)
                        }
                    }
                }
            }
        }
    }
}

/** You can't cover the bet you picked anymore: the only way on is back to the 100 bet game. */
@Composable
private fun CoverOverlay(vm: TableViewModel) {
    val s = vm.state
    AnimatedVisibility(s.coverStake > 0, Modifier.zIndex(400f), enter = fadeIn(), exit = fadeOut()) {
        val fr = remember { FocusRequester() }
        LaunchedEffect(Unit) { repeat(10) { try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) } } }
        Box(Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF1A0710))
                    .border(4.dp, Gold, RoundedCornerShape(24.dp)).padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Txt("CAN'T COVER THE ${fmt(s.coverStake)} BET", 44f, Gold, FontWeight.Black, serif = true)
                Spacer(Modifier.height(14.dp))
                Txt("You don't have enough chips to keep playing at this bet.", 28f)
                Spacer(Modifier.height(6.dp))
                Txt(
                    if (s.coverRefill) "You go back to the ${fmt(DEFAULT_STAKE)} bet game with a fresh ${fmt(REFILL_BALANCE)} chips."
                    else "You go back to the ${fmt(DEFAULT_STAKE)} bet game.",
                    28f, Cream,
                )
                Spacer(Modifier.height(32.dp))
                TvButton("BACK TO ${fmt(DEFAULT_STAKE)} BET", Modifier.size(420.dp, 84.dp).focusRequester(fr), active = true, fontSp = 28f) { vm.confirmCover() }
            }
        }
    }
}

@Composable
private fun ChallengeOverlay(vm: TableViewModel) {
    val s = vm.state
    AnimatedVisibility(s.challenge != null, Modifier.zIndex(260f), enter = fadeIn(), exit = fadeOut()) {
        val fr = remember { FocusRequester() }
        LaunchedEffect(Unit) { fr.requestFocus() }
        Box(Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF1A0710))
                    .border(4.dp, Gold, RoundedCornerShape(24.dp)).padding(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Txt("${s.names[s.challengeCaller]} calls FIGHT!", 44f, Gold, FontWeight.Black, serif = true)
                Spacer(Modifier.height(12.dp))
                Txt("Challenge, or fold and lose the round?", 28f)
                Spacer(Modifier.height(32.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    TvButton("CHALLENGE", Modifier.size(300.dp, 80.dp).focusRequester(fr), active = true) { vm.answerChallenge(true) }
                    TvButton("FOLD", Modifier.size(300.dp, 80.dp)) { vm.answerChallenge(false) }
                }
                if (s.challengeLeft > 0f) {   // Time Trial: no answer in time = fold
                    Spacer(Modifier.height(20.dp))
                    Txt("Fold in ${(s.challengeLeft + 0.99f).toInt()} s", 28f, Color(0xFFFF6B6B), FontWeight.Black)
                }
            }
        }
    }
}

private val resultArt = HashMap<String, ImageBitmap?>()

/** One of the pre-drawn round-end frames (assets/results/NAME.png), decoded once and kept; null if the file is missing. */
@Composable
private fun rememberResultArt(name: String): ImageBitmap? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(name) {
        var bmp = resultArt[name]
        if (bmp == null) {
            bmp = try {
                ctx.assets.open("results/$name.png").use { android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap() }
            } catch (_: Exception) { null }
            if (bmp != null) resultArt[name] = bmp
        }
        bmp
    }
}

private fun chipsText(n: Int) = "${if (n >= 0) "+" else "-"}${fmt(kotlin.math.abs(n))}"
private val ResultRed = Color(0xFFE57373)
private val ResultOrange = Color(0xFFF2A63A)

private fun hitterLine(s: TableState) = when {
    s.hitWinner >= 0 -> "TWO HITS - ${s.names[s.hitWinner]} takes the Hitter’s Pot"
    s.hits > 0 && s.hitter >= 0 -> "${s.names[s.hitter]} has 1 hit - one more takes the Hitter’s Pot"
    else -> "Hitter’s Pot carries over to ${fmt(s.potCarry + s.potAnte * 3)}"
}

@Composable
private fun ResultOverlay(vm: TableViewModel) {
    val s = vm.state
    val r = s.result
    AnimatedVisibility(r != null && !s.viewing && s.coverStake == 0, Modifier.zIndex(300f), enter = fadeIn(tween(700)), exit = fadeOut()) {
        Box(Modifier.requiredSize(1920.dp, 1080.dp).background(Color(0xF2000000))) {
            if (r != null) { if (s.showPayout) PayoutPanel(vm, r) else ResultPanel(vm, r) }
        }
    }
}

/** The round's result: one pre-drawn frame (results.png) with only the names, numbers and portraits drawn on top. */
@Composable
private fun ResultPanel(vm: TableViewModel, r: GameResult) {
    val s = vm.state
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(10) {
            try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
        }
    }
    val me = s.human
    val won = r.winner == me
    Txt("LWRNZ CASINO", 44f, Gold, FontWeight.Black, serif = true, spacing = 10f, center = true, modifier = at(460f, 6f, 1000f))
    Txt(if (won) "YOU WIN!" else "YOU LOSE!", 70f, if (won) Gold else Color(0xFFF6B8E6), FontWeight.Black, serif = true, center = true, modifier = at(460f, 58f, 1000f))
    Box(at(210f, 150f, 1500f, 920f)) {
        val art = rememberResultArt("results")
        if (art != null) Image(art, null, at(0f, 0f, 1500f, 920f), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = FilterQuality.Low)
        else Box(at(0f, 40f, 1500f, 880f).background(Color(0xFF15110F)))
        val why = when (r.kind) {
            ResultKind.TONGITS -> "Tongits!"
            ResultKind.FIGHT -> "wins the fight"
            ResultKind.FIGHT_ALL_FOLDED -> "everyone folded"
            ResultKind.STOCK_EMPTY -> "lowest hand when the deck ran out" + if (r.burned.isEmpty()) "" else " (burned: ${r.burned.joinToString(", ") { s.names[it] }})"
        }
        Txt("${s.names[r.winner]} wins: $why", 26f, Cream, center = true, modifier = at(50f, 90f, 1400f))
        for ((cx, i) in listOf(390f to 1, 1110f to 2)) {
            if (i == r.winner) {
                Txt("WINNER!", 30f, Color(0xFF6FD36F), FontWeight.Black, center = true, modifier = at(cx - 150f, 122f, 300f))
                Box(at(cx - 71f, 154f, 142f, 142f).border(4.dp, Gold, RoundedCornerShape(8.dp)))
            }
            Portrait(s.cast[i], at(cx - 65f, 160f, 130f, 130f))
            Txt(s.names[i], 34f, ResultOrange, FontWeight.Black, center = true, modifier = at(cx - 200f, 298f, 400f))
            Txt("${r.points[i]}", 58f, ResultOrange, FontWeight.Black, center = true, modifier = at(cx - 150f, 380f, 300f))
            Txt(chipsText(s.seatDelta[i]), 32f, if (s.seatDelta[i] >= 0) Gold else ResultRed, center = true, modifier = at(cx - 200f, 446f, 400f))
        }
        if (won) {
            Txt("WINNER!", 26f, Color(0xFF6FD36F), FontWeight.Black, center = true, modifier = at(600f, 508f, 300f))
            Box(at(750f - 56f, 534f, 112f, 112f).border(4.dp, Gold, RoundedCornerShape(8.dp)))
        }
        Portrait(s.cast[me], at(750f - 50f, 540f, 100f, 100f))
        Txt(s.names[me], 30f, ResultOrange, FontWeight.Black, center = true, modifier = at(550f, 648f, 400f))
        Txt("${r.points[me]}", 46f, ResultOrange, FontWeight.Black, center = true, modifier = at(600f, 716f, 300f))
        ChipIcon(40.dp, modifier = at(150f, 606f))
        Txt(fmt(s.chips), 46f, Cream, FontWeight.Black, modifier = at(202f, 602f, 340f))
        Txt(chipsText(s.delta), 64f, if (s.delta >= 0) Gold else ResultRed, FontWeight.Black, center = true, modifier = at(1030f, 606f, 400f))
        Txt(hitterLine(s), 26f, Cream, center = true, modifier = at(50f, 784f, 1400f))
        TvButton("VIEW", at(222f, 832f, 240f, 68f), fontSp = 30f) { vm.viewTable() }
        TvButton("PAYOUT", at(490f, 832f, 340f, 68f), fontSp = 30f) { s.showPayout = true }
        TvButton("NEXT ROUND", at(858f, 832f, 420f, 68f).focusRequester(fr), active = true, fontSp = 30f) { vm.newRound() }
    }
}

/** The payment breakdown (opened by PAYOUT): one pre-drawn table (payout.png) with the amounts drawn on top. */
@Composable
private fun PayoutPanel(vm: TableViewModel, r: GameResult) {
    val s = vm.state
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(10) {
            try { fr.requestFocus(); return@LaunchedEffect } catch (_: Exception) { delay(50) }
        }
    }
    val colX = floatArrayOf(460f, 800f, 1140f)
    val won = r.winner == s.human
    Txt("LWRNZ CASINO", 44f, Gold, FontWeight.Black, serif = true, spacing = 10f, center = true, modifier = at(460f, 6f, 1000f))
    Txt(if (won) "YOU WIN!" else "YOU LOSE!", 70f, if (won) Gold else Color(0xFFF6B8E6), FontWeight.Black, serif = true, center = true, modifier = at(460f, 58f, 1000f))
    Box(at(210f, 150f, 1500f, 920f)) {
        val art = rememberResultArt("payout")
        if (art != null) Image(art, null, at(0f, 0f, 1500f, 920f), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, filterQuality = FilterQuality.Low)
        else Box(at(0f, 40f, 1500f, 880f).background(Color(0xFF15110F)))
        Box(at(colX[r.winner] - 5f, 124f, 340f, 646f).background(Color(0x1FF2C14E)))
        for (i in 0..2) {
            val cx = colX[i] + 165f
            if (i == r.winner) Txt("WINNER!", 28f, Color(0xFF6FD36F), FontWeight.Black, center = true, modifier = at(cx - 150f, 98f, 300f))
            Portrait(s.cast[i], at(cx - 45f, 136f, 90f, 90f))
            Txt(s.names[i], 28f, ResultOrange, FontWeight.Black, center = true, modifier = at(cx - 160f, 234f, 320f))
            val rows = listOf(
                if (i == r.winner) s.bet - s.stake else -s.stake,
                s.aceNet[i] + s.kingNet[i],
                s.quadNet[i],
                s.fightNet[i],
                s.burnNet[i],
                s.potNet[i],
            )
            rows.forEachIndexed { k, v ->
                if (v != 0) Txt(chipsText(v), 30f, if (v > 0) Gold else ResultRed, FontWeight.Black, center = true, modifier = at(cx - 150f, 276f + k * 70f + 12f, 300f))
            }
            Txt(chipsText(s.seatDelta[i]), 32f, if (s.seatDelta[i] >= 0) Gold else ResultRed, FontWeight.Black, center = true, modifier = at(cx - 150f, 700f + 12f, 300f))
        }
        val perCard = listOfNotNull(
            if (GameSettings.aceBonus) "Ace ${s.aceValue}" else null,
            if (GameSettings.kingBonus) "King ${s.kingValue}" else null,
        ).joinToString(" · ")
        val paidLine = listOfNotNull(
            if (perCard.isNotEmpty()) "Per card kept, paid by each opponent: $perCard" else null,
            if (GameSettings.quadBonus) "Four of a kind in hand: ${s.quadValue}" else null,
            "Losing a fight: ${s.fightPenalty}",
        ).joinToString("  |  ")
        Txt(paidLine, 22f, Cream, center = true, modifier = at(50f, 772f, 1400f))
        Txt(hitterLine(s), 24f, Cream, center = true, modifier = at(50f, 802f, 1400f))
        TvButton("BACK", at(370f, 840f, 360f, 64f).focusRequester(fr), active = true, fontSp = 28f) { s.showPayout = false }
        TvButton("NEXT ROUND", at(770f, 840f, 360f, 64f), fontSp = 28f) { vm.newRound() }
    }
}

/** On screens wider than 16:9 the cards scattered over the red band carry on into both side areas. Off screen on 16:9. */
@Composable
private fun SideScatter(show: Boolean) {
    val clock: State<Float> = rememberInfiniteTransition(label = "sideCards").animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "sideClock")
    if (!show || GameSettings.lowGraphics) return
    ScatterCard(clock, -170f, 300f, 12f, 2, 0.20f, Card(Rank.TEN, Suit.HEARTS))
    ScatterCard(clock, -215f, 530f, -9f, 3, 0.55f, Card(Rank.KING, Suit.CLUBS))
    ScatterCard(clock, -165f, 760f, 10f, 2, 0.90f, Card(Rank.NINE, Suit.SPADES))
    ScatterCard(clock, 1975f, 285f, -12f, 2, 0.35f, Card(Rank.QUEEN, Suit.DIAMONDS))
    ScatterCard(clock, 2020f, 520f, 9f, 3, 0.75f, Card(Rank.ACE, Suit.DIAMONDS))
    ScatterCard(clock, 1970f, 755f, -11f, 2, 0.05f, Card(Rank.SEVEN, Suit.HEARTS))
}

/** The marquee strip of bulbs along the top carries on to both screen edges, in the same colours and spacing as the ornaments. Off screen on 16:9. */
@Composable
private fun SideMarquee(t: () -> Float, show: Boolean) {
    if (!show) return
    val low = GameSettings.lowGraphics
    Canvas(at(-1400f, 0f, 4720f, 226f).graphicsLayer { alpha = 1f - seg(t(), 0.1f, 0.35f) }) {
        val k = size.width / 4720f
        fun px(v: Float) = (v + 1400f) * k
        fun py(v: Float) = v * k
        val top = py(5.7f); val hgt = 34.2f * k; val line = 2.85f * k
        fun body(x0: Float, x1: Float) {
            drawRect(Color(0xFF120A24), Offset(px(x0), top), Size((x1 - x0) * k, hgt))
            drawRect(Gold, Offset(px(x0), top), Size((x1 - x0) * k, line))
            drawRect(Gold, Offset(px(x0), top + hgt - line), Size((x1 - x0) * k, line))
        }
        body(-1400f, 40f)       // the ornament's own strip has its rounded end here; this covers it and runs on to the edge
        body(1880f, 3320f)
        for (n in 1..16) {
            val lit = n % 2 == 0
            val c = if (lit) Color(0xFFFFF3B0) else Color(0xFFC9A24B)
            for (bx in floatArrayOf(57f - 38f * n, 1863f + 38f * n)) {
                if (lit && !low) drawCircle(Color(0x44FFD84D), 12.35f * k, Offset(px(bx), py(22.8f)))
                drawCircle(c, 6.08f * k, Offset(px(bx), py(22.8f)))
            }
        }
    }
}
