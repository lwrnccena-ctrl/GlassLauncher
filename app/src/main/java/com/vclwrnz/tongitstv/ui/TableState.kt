package com.vclwrnz.tongitstv.ui

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.audio.Speech
import com.vclwrnz.tongitstv.game.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val START_CHIPS = 9800
/** Length of res/raw/dealingcards.wav in milliseconds: the whole deal animation lasts exactly this long. */
const val DEAL_MS = 2206
const val DEAL_CARDS = 37   // 12 each + 1 extra for the dealer

/** Your one balance for the whole game (both modes). A new player starts here. */
const val START_BALANCE = 1000
/** When you can't cover the ante at the 100 bet, your chips refill to this. */
const val REFILL_BALANCE = 1000
const val DEFAULT_STAKE = 100
/** Every online table plays this bet (the server does the same maths). Your online chips are kept apart from the offline ones. */
const val ONLINE_STAKE = 100
/** Coins: a rare second currency. One coin swaps for this many chips (SWAP on the main page). */
const val COIN_CHIPS = 100_000
/** Chance per finished round that a coin turns up in the deck (0.012 = about 1 round in 80). Lower it to make coins rarer. */
const val COIN_DECK_CHANCE = 0.012
/** Coins for a new player's first launch, and for reaching each new bet tier for the first time. */
const val COIN_WELCOME = 1
const val COIN_PER_TIER = 1
/** Bets from this one up are hard tables: the casino regulars only, and sharper AI (AiStyles.hard). */
const val HARD_FROM = 10000
/** The 1,000,000 bet and up: super hardcore tables (AiStyles.superHard). It needs a balance of 50,000,000. */
const val SUPER_HARD_FROM = 1000000
/** The 500,000 bet (China, Great Wall): very hard tables, sharper than hard and one step below super hardcore (AiStyles.veryHard). It needs a balance of 5,000,000. */
const val VERY_HARD_FROM = 500000
/** The 50,000,000 bet (Korea, Seoul Tower): supreme hardcore tables, a step above super hardcore (AiStyles.supreme). It needs a balance of 250,000,000. */
const val SUPREME_FROM = 50000000
/** After this many rounds played (counted across launches) the on-screen hint texts disappear for good. */
const val HINT_ROUNDS = 10
/** Time Trial: seconds you get for a turn at the start of a round. Every 3 of your turns the clock loses 1 second, down to TRIAL_MIN_SECONDS. */
const val TRIAL_TURN_SECONDS = 15
const val TRIAL_MIN_SECONDS = 7
/** Time Trial: a timeout costs this percent of the stake, paid into the Hitter's Pot (the game then plays the turn for you). */
const val TRIAL_FINE_PERCENT = 10
/** Time Trial: freezes per round (key 9, or tap the clock), and how long each one stops your clock. */
const val TRIAL_FREEZES = 2
const val TRIAL_FREEZE_SECONDS = 5f
/** Time Trial: seconds you get to answer a fight (a timeout folds). */
const val TRIAL_FIGHT_SECONDS = 10f
/** Time Trial: a turn finished with at least this share of its clock left builds the hot streak (x1.1 per step, up to TRIAL_MAX_STREAK steps = x1.5). */
const val TRIAL_STREAK_SHARE = 0.5f
const val TRIAL_MAX_STREAK = 5
/** Burned (no meld when the deck ran out): you pay the round winner this many times the stake. */
const val BURN_RATIO = 5
/** The characters who sit at hard tables. */
val HARD_NAMES = listOf("Vic", "Dante", "Tonyo", "Lea")
fun isHardBet(stake: Int): Boolean = stake >= HARD_FROM
fun isSuperHard(stake: Int): Boolean = stake >= SUPER_HARD_FROM
fun isSupreme(stake: Int): Boolean = stake >= SUPREME_FROM

/** Chip maths that never wraps past Int.MAX_VALUE (the 50,000,000 bet works with big balances) and never goes below 0. */
internal fun satAdd(a: Int, b: Int): Int = (a.toLong() + b.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
fun isVeryHard(stake: Int): Boolean = stake in VERY_HARD_FROM until SUPER_HARD_FROM
fun hardRoster(): List<Persona> = ROSTER.filter { it.name in HARD_NAMES }
/** Super hardcore tables: the VIPs only. Hard tables: the casino regulars. Everything else: the whole roster. */
fun tableRoster(stake: Int): List<Persona> = when {
    isSuperHard(stake) && VIPS.size >= 3 -> VIPS
    isHardBet(stake) -> hardRoster()
    else -> ROSTER
}

/**
 * The bet follows your balance automatically: every player puts the stake into the bet and into the Hitter's Pot each
 * round. Each pair is (balance needed, stake). Add rows here for higher tables.
 */
val STAKE_TIERS = listOf(0 to 100, 5000 to 200, 10000 to 1000, 50000 to 5000, 100000 to 10000, 1000000 to 100000, 5000000 to 500000, 50000000 to 1000000, 250000000 to 50000000)
fun stakeFor(balance: Int): Int = STAKE_TIERS.last { balance >= it.first }.second
/** The balance you need to sit at a bet (STAKE_TIERS). */
fun needFor(stake: Int): Int = STAKE_TIERS.firstOrNull { it.second == stake }?.first ?: Int.MAX_VALUE

/** Opponents sit down with the balance that bet needs: 1,000 at the 100 bet, 5,000 at 200, 10,000 at 1,000, 50,000 at 5,000, 100,000 at 10,000, 1,000,000 at 100,000, 50,000,000 at 1,000,000 (STAKE_TIERS). */
fun oppStartFor(stake: Int): Int = if (stake <= DEFAULT_STAKE) REFILL_BALANCE else needFor(stake)

/** One meld a pending sapaw could go on, and the order the selected cards are added in. */
class SapawOption(val p: Int, val i: Int, val order: List<Card>)

/** One-shot visual effects: flames when a meld drops or a discard is taken, a golden burst for a sapaw. */
enum class FxKind { FIRE, SAPAW }
class Fx(val id: Int, val kind: FxKind, val center: Offset, val w: Float, val h: Float, val delayMs: Long)

/** A stream of chips flying between two points (design-space coordinates). */
class ChipBurst(val id: Int, val from: Offset, val to: Offset, val count: Int, val startDelay: Long = 0L) {
    val totalMs: Long get() = startDelay + (count - 1) * 55L + 650L
}

/** The chip icon beside the Hitter's Pot number and the one beside the Bet number: chips land on them and leave from them. */
val HIT_POS = Offset(1580f, 466f)
val BET_POS = Offset(1611f, 543f)
/** The chip icon beside each seat's balance: you = bottom bar, 1 = left opponent, 2 = right opponent. Chips leave from it when betting and land on the winner's. */
fun seatChipPos(p: Int) = when (p) { 0 -> Offset(281f, 1039f); 1 -> Offset(247f, 88f); else -> Offset(1495f, 88f) }

enum class SortMode { BEST, SUITS, RANKS }

/** Where a card currently lives. */
sealed interface Zone {
    data class InHand(val p: Int) : Zone
    data class InMeld(val p: Int, val i: Int) : Zone
    object OnPile : Zone
    object InStock : Zone      // a dumped joker, flying back face down onto the deck
}

/** One on-screen card. [spawn] is where it first appears (the stock). */
data class Sprite(
    val card: Card, val zone: Zone, val faceUp: Boolean, val seq: Int, val spawn: Offset,
    val deal: Boolean = false,      // this move is part of the opening deal: it flies along a curve
    val flightMs: Int = 0,          // how long that flight takes (later cards are faster)
)

/** Target position (in a 1920x1080 design space) for a card. */
data class Slot(val x: Float, val y: Float, val w: Float, val z: Float, val rot: Float = 0f, val tint: Boolean = false, val gray: Boolean = false, val pink: Boolean = false)

const val DEAL_DECK_SCALE = 1.45f           // the deck grows to this size while dealing, then shrinks back
const val STOCK_W = 104f                    // deck / discard cards are 104 wide (146 tall)
val STOCK_POS = Offset(834f, 380f)
val DISCARD_POS = Offset(984f, 380f)

/** Melds: 84-wide cards overlapping by half. Where each seat's first meld starts (you, left opponent, right opponent). */
const val MELD_W = 84f
const val MELD_STEP = 42f
const val MELD_GAP = 28f
/** Table view: where the dumped-card row and the remaining-deck row sit (small overlapping cards in the middle lane). */
const val VIEW_PILE_W = 54f
const val VIEW_PILE_X = 650f
const val VIEW_PILE_MAX = 640f
const val VIEW_DUMP_Y = 402f
const val VIEW_DECK_Y = 506f

// Your melds sit 26 above the bottom of the red table, like the opponents' melds sit 26 below its top.
val MELD_ORIGIN = listOf(Offset(56f, 446f), Offset(56f, 256f), Offset(1170f, 256f))

private val byRank = compareBy<Card>({ it.rank.order }, { it.suit.ordinal })
private val bySuit = compareBy<Card>({ it.suit.ordinal }, { it.rank.order })

class TableState(val human: Int = 0) {
    var online by mutableStateOf(false)                   // an online table: no chips change hands, opponents are real people
    var tutorial by mutableStateOf(false)                 // the HOW TO PLAY practice table: a coach explains each move and nothing is saved or paid
    var cast by mutableStateOf(listOf(YOU, ROSTER[0], ROSTER[1]))   // you + the two opponents (look + name)
    val names: List<String> get() = cast.mapIndexed { i, c -> if (i == human) com.vclwrnz.tongitstv.game.Profile.username else c.name }
    val sprites = mutableStateMapOf<Card, Sprite>()
    val melds: List<MutableList<Meld>> = List(3) { mutableStateListOf<Meld>() }
    val dumped = mutableStateListOf<Pair<Card, Int>>()   // oldest first, with who dumped it
    val selected = mutableStateListOf<Card>()
    var showPayout by mutableStateOf(false)              // the payout breakdown is open on top of the result
    val burnNet = mutableStateListOf(0, 0, 0)            // chips each seat won/lost from burned players (included in seatDelta)
    val potNet = mutableStateListOf(0, 0, 0)             // chips each seat won/lost through the Hitter's Pot (included in seatDelta)
    var viewing by mutableStateOf(false)                 // result screen hidden so you can look at the whole table
    var showDeck by mutableStateOf(false)                // the remaining deck cards are open
    var deckList by mutableStateOf<List<Card>>(emptyList())
    var sapawChoice by mutableStateOf<List<SapawOption>?>(null)   // set while you pick which meld to sapaw
    var meldChoice by mutableStateOf<List<List<Card>>?>(null)     // set while you pick which combo to lay down
    val sapawedMelds = mutableStateListOf<Int>()                  // sapawed melds of ANY seat, as seat * 100 + meld index: lit light yellow until that seat's no-fight effect ends
    val chipFlights = mutableStateListOf<ChipBurst>()
    val fx = mutableStateListOf<Fx>()
    private var fxId = 0
    fun effect(kind: FxKind, center: Offset, w: Float, h: Float, delayMs: Long = 0L) { fx.add(Fx(fxId++, kind, center, w, h, delayMs)) }
    var burstId = 0
    val fresh = mutableStateListOf<Card>()               // just drawn: shown at the end of your row

    var deckSize = 52                                    // 52 in Classic, 54 in Joker Saga
    var stockCount by mutableStateOf(52)
    var turn by mutableStateOf(0)
    var phase by mutableStateOf(Phase.DRAW)
    var sort by mutableStateOf(SortMode.BEST)
    var revealed by mutableStateOf(false)                // your hand turned face up and sorted
    var banner by mutableStateOf<String?>(null)
    var challenge by mutableStateOf<CompletableDeferred<Boolean>?>(null)
    var challengeCaller by mutableStateOf(0)
    val stance = mutableStateMapOf<Int, String>()   // what each opponent did in the current fight: FIGHT or FOLD
    var coverStake by mutableStateOf(0)                 // > 0: a dialog says you can't cover this bet anymore and sends you back to the 100 game
    var coverRefill by mutableStateOf(false)            // that dialog also refills your chips (you couldn't even cover the 100 game)
    var result by mutableStateOf<GameResult?>(null)
    var showDumped by mutableStateOf(false)
    val oppChips = mutableStateListOf(0, START_CHIPS, START_CHIPS)   // opponents' balances (index 0 unused: that is you)
    val chat = mutableStateMapOf<Int, Pair<String, Int>>()   // speech bubbles: seat -> (text, id)
    private var chatId = 0
    fun say(p: Int, k: Say) {
        if (p == human || online || !GameSettings.interaction) return
        val line = cast[p].line(k)
        chat[p] = line to chatId++
        Speech.speak(cast[p].name, line)   // the same line, out loud, in Tagalog or English
    }
    val aceCount = mutableStateListOf(0, 0, 0)           // aces each seat kept to the end of the round
    val aceNet = mutableStateListOf(0, 0, 0)             // chips each seat won/lost from aces (already included in seatDelta)
    val kingCount = mutableStateListOf(0, 0, 0)          // kings each seat kept to the end of the round
    val kingNet = mutableStateListOf(0, 0, 0)            // chips won/lost from kings (included in seatDelta)
    val quadCount = mutableStateListOf(0, 0, 0)          // four-of-a-kinds each seat still held in hand (never dropped)
    val quadNet = mutableStateListOf(0, 0, 0)            // chips won/lost from those (included in seatDelta)
    val fightNet = mutableStateListOf(0, 0, 0)           // chips won/lost from the fight penalty (included in seatDelta)
    val roundsWon = mutableStateListOf(0, 0, 0)          // rounds each seat has won since the game opened
    var sessionStart by mutableStateOf(listOf(0, START_CHIPS, START_CHIPS))   // balances when the game opened
    fun won(p: Int): Int = (if (p == human) chips else oppChips[p]) - sessionStart[p]
    val seatDelta = mutableStateListOf(0, 0, 0)          // chips each seat won/lost in the finished round
    var chips by mutableStateOf(START_BALANCE)             // your balance (kept between rounds and launches)
    var round by mutableStateOf(0)
    var anteHeld by mutableStateOf(false)                 // this round's bet + pot payment was taken and the round isn't finished yet
    var humanActed by mutableStateOf(false)               // you touched a card or made a move this round (no refund after that)
    var roundsPlayed by mutableStateOf(0)                 // rounds finished since the app was installed (saved between launches)
    /** The helper texts on the table ("press 0 to view", "SORT · 1", "hold OK = fight", ...) show only for your first HINT_ROUNDS rounds. */
    val hintsVisible: Boolean get() = roundsPlayed < HINT_ROUNDS
    var stake by mutableStateOf(DEFAULT_STAKE)          // set from your balance each round: every player puts this into the bet and the Hitter's Pot each round
    val bet: Int get() = stake * 3                      // the round winner takes it
    val potAnte: Int get() = stake / 2                  // each player pays this into the Hitter's Pot each round: 50% of the stake
    val aceValue: Int get() = stake / 10                // paid per ace kept, by each opponent (10 at a stake of 100)
    val kingValue: Int get() = stake / 20               // paid per king kept, by each opponent (5 at a stake of 100)
    val quadValue: Int get() = stake                    // paid per four of a kind still in hand, by each opponent (100 at a stake of 100)
    val fightPenalty: Int get() = stake                 // a fighter who loses a fight pays the winner this (100 at a stake of 100)
    var pot by mutableStateOf(DEFAULT_STAKE / 2 * 3)        // Hitter's Pot: only the two-hits rule pays it out
    var potCarry = 0                                      // Hitter's Pot left over from rounds nobody won by Tongits
    var hitter by mutableStateOf(-1)                     // who is on a hit streak (a win by Tongits or deck-out)
    var hits by mutableStateOf(0)                        // how many hits in a row (2 takes the pot)
    var hitWinner by mutableStateOf(-1)                  // set when the finished round triggered two hits
    var potCarried by mutableStateOf(false)              // the finished round added to the pot instead of paying it out
    var delta by mutableStateOf(0)                       // chips won/lost in the finished round (after the ante)
    var seq = 0
    var justDealt = true
    var dealingNow by mutableStateOf(false)              // the deck is shown big while the cards are being dealt
    var countingCards by mutableStateOf(false)           // "Counting Cards" overlay while the round ends because the deck ran out
    // ---- Time Trial (the clock itself runs in the view model)
    var clockOn by mutableStateOf(false)                 // your turn clock is showing
    var clockLeft by mutableStateOf(0f)                  // seconds left on it
    var clockTotal by mutableStateOf(TRIAL_TURN_SECONDS.toFloat())   // how long this turn's clock is
    var clockFrozen by mutableStateOf(0f)                // seconds of freeze left (the clock waits)
    var freezes by mutableStateOf(TRIAL_FREEZES)         // freezes left this round
    var streak by mutableStateOf(0)                      // quick turns in a row (a timeout resets it)
    var challengeLeft by mutableStateOf(0f)              // seconds left to answer a fight (0 = no countdown)
    var bestStreak by mutableStateOf(0)                  // records, saved between launches
    var fastestWin by mutableStateOf(0)                  // seconds of a round you won, 0 = none yet

    /** True while a dropped game is replayed after reconnecting: every wait is skipped. */
    @Volatile var fastForward = false

    fun reset() {
        for (i in 0..2) { aceCount[i] = 0; aceNet[i] = 0; kingCount[i] = 0; kingNet[i] = 0; quadCount[i] = 0; quadNet[i] = 0; fightNet[i] = 0; burnNet[i] = 0; potNet[i] = 0 }
        showPayout = false
        chat.clear(); sprites.clear(); melds.forEach { it.clear() }; dumped.clear(); selected.clear(); fresh.clear()
        stockCount = deckSize; countingCards = false; turn = 0; phase = Phase.DRAW; revealed = false; banner = null
        challenge = null; result = null; showDumped = false; seq = 0; justDealt = true; dealingNow = true; delta = 0; potCarried = false; hitWinner = -1; chipFlights.clear(); fx.clear(); sapawChoice = null; meldChoice = null; sapawedMelds.clear(); viewing = false; showDeck = false; stance.clear()
        clockOn = false; clockFrozen = 0f; challengeLeft = 0f
    }

    /** On-screen rectangle of one exposed meld (same layout as [slots]). */
    fun meldRect(p: Int, i: Int): Rect {
        var x = MELD_ORIGIN[p].x
        for (k in 0 until i) x += MELD_W + (melds[p][k].cards.size - 1) * MELD_STEP + MELD_GAP
        val w = MELD_W + (melds[p][i].cards.size - 1) * MELD_STEP
        return Rect(x, MELD_ORIGIN[p].y, x + w, MELD_ORIGIN[p].y + MELD_W * 1.4f)
    }

    /** Your cards that could take the top discard (2-3 of them make a meld with it) - only while you may still draw. */
    /** Every different set of 2-4 cards from your hand that makes a meld with the top discard. */
    fun takeOptions(): List<List<Card>> {
        val top = dumped.lastOrNull()?.first ?: return emptyList()
        if (turn != human || phase != Phase.DRAW || result != null || !revealed) return emptyList()
        val hand = handOf(human).map { it.card }
        val out = ArrayList<List<Card>>()
        for (k in 2..minOf(4, hand.size)) hand.combinations(k).filter { Meld.isValid(it + top) }.forEach { out.add(it) }
        return out
    }

    /** The light-blue cards: every card that is part of a take option. */
    fun chowCards(): Set<Card> = takeOptions().flatten().toSet()

    fun burst(from: Offset, to: Offset, count: Int, startDelay: Long = 0L): ChipBurst {
        val b = ChipBurst(burstId++, from, to, count, startDelay)
        chipFlights.add(b)
        return b
    }

    fun handOf(p: Int): List<Sprite> =
        sprites.values.filter { it.zone == Zone.InHand(p) }.sortedBy { it.seq }

    /** A group in display order; a joker is shown where it stands in (a plain sort would push it to the end). */
    private fun arranged(g: List<Card>, cmp: Comparator<Card>): List<Card> =
        if (g.any { it.isJoker }) (arrangeMeld(g) ?: g.sortedWith(cmp)) else g.sortedWith(cmp)

    private fun orderedGroups(base: List<Card>, cmp: Comparator<Card>): List<List<Card>> =
        bestMelds(base).map { g -> arranged(g, cmp) }.sortedWith { x, y -> cmp.compare(x[0], y[0]) }

    /**
     * SUITS sort only: 2+ cards of the same suit in a row (like 2 and 3) that are not a combo yet, shown gray.
     * Cards already in a combo are left out.
     */
    private fun looseGroups(base: List<Card>, melded: Set<Card>, bySuitMode: Boolean, cmp: Comparator<Card>): List<List<Card>> {
        val rest = base.filter { it !in melded && !it.isJoker }
        val raw: List<List<Card>> = if (bySuitMode) {
            rest.groupBy { it.suit }.values.flatMap { cs ->
                val s = cs.sortedBy { it.rank.order }
                val chains = ArrayList<MutableList<Card>>()
                for (c in s) {
                    val last = chains.lastOrNull()
                    if (last != null && c.rank.order - last.last().rank.order == 1) last.add(c) else chains.add(mutableListOf(c))
                }
                chains.filter { it.size >= 2 }
            }
        } else {
            rest.groupBy { it.rank }.values.filter { it.size >= 2 }.map { g -> g.sortedBy { it.suit.ordinal } }
        }
        return raw.sortedWith { x, y -> cmp.compare(x[0], y[0]) }
    }

    /** Combos (green) then near-combos (gray) in the top row, everything else sorted in the bottom row (newly drawn cards last). */
    private fun placeGrouped(
        out: HashMap<Card, Slot>, base: List<Card>, tail: List<Card>,
        groups: List<List<Card>>, cmp: Comparator<Card>, loose: List<List<Card>> = emptyList(),
    ) {
        var x = 300f
        groups.forEach { g ->
            g.forEachIndexed { k, c -> out[c] = Slot(x + k * 80f, 625f, 136f, 4f + k, tint = true) }
            x += 136f + (g.size - 1) * 80f + 36f
        }
        loose.forEach { g ->
            g.forEachIndexed { k, c -> out[c] = Slot(x + k * 80f, 625f, 136f, 4f + k, gray = true) }
            x += 136f + (g.size - 1) * 80f + 36f
        }
        val grouped = (groups + loose).flatten().toSet()
        (base.filter { it !in grouped }.sortedWith(cmp) + tail).forEachIndexed { i, c -> out[c] = Slot(300f + i * 80f, 745f, 136f, 10f + i) }
    }

    /** Computes where every card should be right now. Cards animate toward these. */
    fun slots(): Map<Card, Slot> {
        val out = HashMap<Card, Slot>()
        // Opponents' hands are small and face-down, but big and open when you view the table after a round.
        // The fans sit right beside each portrait (left one grows rightward, right one grows leftward).
        handOf(1).forEachIndexed { i, s -> out[s.card] = if (viewing) Slot(240f + i * 40f, 106f, 86f, i.toFloat()) else Slot(232f + i * 22f, 118f, 42f, i.toFloat()) }
        // Only in the open table view (after a round) the right fan stacks rightmost-on-top, so every card shows its own
        // rank/suit corner like the left opponent's fan. During play it keeps the original stacking.
        val n2 = handOf(2).size
        handOf(2).forEachIndexed { i, s -> out[s.card] = if (viewing) Slot(1604f - i * 40f, 106f, 86f, (n2 - i).toFloat()) else Slot(1648f - i * 22f, 118f, 42f, i.toFloat()) }

        val mine = handOf(human).map { it.card }
        val tail = mine.filter { it in fresh }
        val base = mine.filter { it !in tail }
        fun row(cs: List<Card>) = cs.forEachIndexed { i, c -> out[c] = Slot(300f + i * 80f, 745f, 136f, 10f + i) }
        if (!revealed) {
            row(mine)
        } else when (sort) {
            // BEST: combos (green), then the most useful two-card pairs (gray), rest sorted by rank.
            SortMode.BEST -> bestArrangement(base).let { a ->
                val order = { gs: List<List<Card>> -> gs.map { g -> arranged(g, byRank) }.sortedWith { x, y -> byRank.compare(x[0], y[0]) } }
                placeGrouped(out, base, tail, order(a.melds), byRank, order(a.pairs))
            }
            // Suits / Ranks: combos go to the top row too (ordered by suit or by rank); the rest sorted below.
            SortMode.SUITS -> orderedGroups(base, bySuit).let { g ->
                placeGrouped(out, base, tail, g, bySuit, looseGroups(base, g.flatten().toSet(), true, bySuit))
            }
            SortMode.RANKS -> placeGrouped(out, base, tail, orderedGroups(base, byRank), byRank)   // gray pairs are SUITS only
        }

        for (p in 0..2) {
            var x = MELD_ORIGIN[p].x
            melds[p].forEach { m ->
                m.cards.forEachIndexed { k, c -> out[c] = Slot(x + k * MELD_STEP, MELD_ORIGIN[p].y, MELD_W, 20f + k) }
                x += MELD_W + (m.cards.size - 1) * MELD_STEP + MELD_GAP
            }
        }

        val n = dumped.size
        val vStep = minOf(VIEW_PILE_W * 0.5f, (VIEW_PILE_MAX - VIEW_PILE_W) / maxOf(1, n - 1)).coerceAtLeast(14f)
        dumped.forEachIndexed { i, (c, _) ->
            out[c] = if (viewing) Slot(VIEW_PILE_X + i * vStep, VIEW_DUMP_Y, VIEW_PILE_W, 30f + i, pink = i == n - 1) else when (n - 1 - i) {
                0 -> Slot(984f, 380f, STOCK_W, 30f)
                1 -> Slot(974f, 386f, STOCK_W, 29f, -9f)
                else -> Slot(994f, 376f, STOCK_W, 28f, 7f)
            }
        }
        // A dumped joker on its way back into the deck sits on top of the stock pile.
        sprites.values.filter { it.zone == Zone.InStock }.forEach { out[it.card] = Slot(STOCK_POS.x, STOCK_POS.y, STOCK_W, 31f) }
        return out
    }
}

/** Plays one animation per engine event; the controller waits for each to finish. */
class TongitsTableUi(
    private val s: TableState,
    private val onResult: (GameResult) -> Unit = {},
    private val payout: (GameResult) -> Boolean = { false },
) : TableUi {

    private var dealing = false

    /** Waiting is skipped while a dropped game is being replayed after reconnecting. */
    private suspend fun pause(ms: Long) { if (!s.fastForward) delay(ms) }

    /** The replay starts from an empty table: forget a deal that was half way. */
    fun resetForReplay() { dealing = false; dealCount = 0 }

    private fun put(card: Card, zone: Zone, up: Boolean, deal: Boolean = false, flightMs: Int = 0) {
        val old = s.sprites[card]
        s.sprites[card] = Sprite(card, zone, up, old?.seq ?: s.seq++, old?.spawn ?: STOCK_POS, deal, flightMs)
    }

    private var dealCount = 0
    private var dealStart = 0L

    /**
     * Moment (ms after the first card) each card leaves the deck. The gaps shrink steadily (slow -> fast), and they
     * are scaled so that the LAST card lands exactly DEAL_MS after the first one left: the same length as the sound.
     */
    private val dealAt: DoubleArray = run {
        val last = 300.0                                   // the last card's flight
        val n = DEAL_CARDS - 1                             // gaps between launches
        val r = Math.pow(0.25, 1.0 / (n - 1))              // last gap = 1/4 of the first
        var sum = 0.0; var g = 1.0
        repeat(n) { sum += g; g *= r }
        val g0 = (DEAL_MS - last) / sum
        val at = DoubleArray(DEAL_CARDS)
        var gap = g0
        for (i in 1 until DEAL_CARDS) { at[i] = at[i - 1] + gap; gap *= r }
        at
    }

    /** Every card flies along a curve; each flight is quicker than the one before it. */
    override suspend fun onDealt(player: Int, card: Card) {
        val n = dealCount++
        if (n == 0) dealStart = SystemClock.uptimeMillis()
        val flight = (650 - 350.0 * n / (DEAL_CARDS - 1)).toInt().coerceIn(300, 650)
        put(card, Zone.InHand(player), false, deal = true, flightMs = flight)
        s.stockCount--
        if (!dealing) { dealing = true; SoundFx.stopResult(); SoundFx.dealing() }   // one clip for the whole deal
        if (n + 1 < DEAL_CARDS) {                    // wait for the next card's launch time, so the deal never drifts
            val wait = dealStart + dealAt[n + 1].toLong() - SystemClock.uptimeMillis()
            pause(wait.coerceAtLeast(0L))
        }
    }

    override suspend fun onDrew(player: Int, card: Card, fromDiscard: Boolean) {
        if (fromDiscard) {
            val fromYou = s.dumped.any { it.first == card && it.second == s.human }   // you dumped the card they're taking
            s.dumped.removeAll { it.first == card }
            s.say(player, if (fromYou) Say.TAKE_YOURS else Say.TAKE)
            if (player == s.human) s.fresh.add(card)   // focus lands on the card you took
            put(card, Zone.InHand(player), player == s.human)
            pause(300)
        } else {
            put(card, Zone.InHand(player), false)
            s.stockCount--
            SoundFx.draw()
            if (player == s.human) {
                s.fresh.add(card)
                pause(480); SoundFx.flip(); put(card, Zone.InHand(player), true); pause(300)  // arrive, then flip
            } else pause(520)
        }
        if (player == s.human) s.phase = Phase.ACT
    }

    override suspend fun onMelded(player: Int, meld: Meld) {
        val idx = s.melds[player].size
        s.melds[player].add(meld)
        meld.cards.forEach { c -> put(c, Zone.InMeld(player, idx), true); s.selected.remove(c); s.fresh.remove(c) }
        SoundFx.dropMeld()
        s.meldRect(player, idx).let { r -> s.effect(FxKind.FIRE, r.center, r.width, r.height, 500L) }   // flames only once the meld has landed (cards fly ~430 ms)
        s.say(player, Say.MELD)
        pause(600)
    }

    override suspend fun onSapawed(player: Int, target: Int, meldIndex: Int, card: Card) {
        val old = s.melds[target][meldIndex]
        s.melds[target][meldIndex] = Meld.of(old.cards + card)
        if (target != player && target * 100 + meldIndex !in s.sapawedMelds) s.sapawedMelds.add(target * 100 + meldIndex)   // the whole meld lights up (that seat cannot fight)
        put(card, Zone.InMeld(target, meldIndex), true)
        SoundFx.sapaw()
        s.slots()[card]?.let { sl -> s.effect(FxKind.SAPAW, Offset(sl.x + sl.w / 2, sl.y + sl.w * 0.7f), sl.w, sl.w * 1.4f, 450L) }
        if (player != s.human) s.say(player, Say.SAPAW) else s.say(target, Say.SAPAWED)
        s.selected.remove(card); s.fresh.remove(card)
        pause(550)
    }

    override suspend fun onDiscarded(player: Int, card: Card, toDeck: Boolean) {
        if (toDeck) {
            // A joker goes back into the deck: it flies face down onto the stock and the deck count goes up.
            s.selected.remove(card); s.fresh.remove(card)
            put(card, Zone.InStock, false)
            s.stockCount++
            SoundFx.dump()
            pause(600)
            s.sprites.remove(card)              // from now on it is just one more card in the deck
            return
        }
        s.dumped.add(card to player)
        put(card, Zone.OnPile, true)
        SoundFx.dump()
        if (kotlin.random.Random.nextInt(4) == 0) s.say(player, Say.QUIP)
        s.selected.remove(card); s.fresh.remove(card)
        pause(600)
    }

    override suspend fun onFightCalled(player: Int, challengers: List<Int>) {
        val who = if (challengers.isEmpty()) "everyone folded" else challengers.joinToString { s.names[it] } + " challenge"
        s.stance.clear()
        for (p in 0..2) if (p != s.human) s.stance[p] = if (p == player || p in challengers) "FIGHT" else "FOLD"
        s.banner = "${s.names[player]} calls FIGHT: $who"
        // Your own fight clip plays the moment you press FIGHT, the opponent's with the fight dialog, your fold when you tap FOLD.
        // If an opponent called but you were never asked (nothing to challenge with), there is no dialog: play their clip here.
        if (player != s.human && !oppFightHeard) SoundFx.opponentFight()
        oppFightHeard = false
        s.say(player, Say.FIGHT)
        val folded = (0..2).any { it != player && it !in challengers }
        if (folded) {
            pause(2000)           // let the fight call land, then the fold
        } else pause(1600)
    }

    override suspend fun onTurnChanged(player: Int) {
        s.sapawedMelds.removeAll { it / 100 == s.turn }   // that seat's turn is over: its sapaw effect ended, it can fight again
        s.turn = player
        s.fresh.clear()
        if (s.justDealt) {
            s.justDealt = false
            dealing = false
            dealCount = 0
            s.phase = Phase.ACT                         // the dealer starts by melding/discarding
            s.banner = "Dealing done"
            pause(500)
            SoundFx.flip()
            s.handOf(s.human).forEach { sp -> s.sprites[sp.card] = sp.copy(faceUp = true, deal = false) }   // all cards flip at the same time
            pause(260)                                  // let the 260 ms flip finish
            s.dealingNow = false                        // deck shrinks back to its normal size after the cards are flipped
            pause(900)
            s.revealed = true                           // flat row -> sorted rows
            pause(700)
        } else s.phase = Phase.DRAW
        s.banner = if (player == s.human) "YOUR TURN: draw, or take the top discard" else "${s.names[player].uppercase()}'S TURN"
        if (player == s.human) SoundFx.myTurn() else SoundFx.opponentTurn()
    }

    override suspend fun onGameOver(result: GameResult) {
        if (result.kind == ResultKind.STOCK_EMPTY) {   // the deck ran out: "Counting Cards" for 2 seconds before the hands are shown
            s.countingCards = true
            pause(2600)
            s.countingCards = false   // no pause: the hands flip open right away while the overlay fades out
        }
        s.sprites.values.filter { it.zone is Zone.InHand }.forEach { s.sprites[it.card] = it.copy(faceUp = true, deal = false) }
        s.revealed = true
        pause(2000)
        if (result.winner == s.human) SoundFx.win() else SoundFx.lose()
        for (p in 1..2) s.say(p, if (p == result.winner) Say.WIN else Say.LOSE)
        val betFlight = s.burst(BET_POS, seatChipPos(result.winner), 8)   // the bet always goes to the round winner
        var wait = betFlight.totalMs
        if (payout(result)) {   // the second hit in a row also takes the Hitter's Pot
            wait = maxOf(wait, s.burst(HIT_POS, seatChipPos(result.winner), 12, 250L).totalMs)
        }
        pause(wait)
        onResult(result)
        s.result = result
    }

    private var oppFightHeard = false   // the opponent-fight clip already played for the current fight (with the dialog)

    override suspend fun askChallenge(caller: Int): Boolean {
        val d = CompletableDeferred<Boolean>()
        s.challengeCaller = caller
        s.challenge = d
        SoundFx.opponentFight()          // the fight dialog just appeared
        oppFightHeard = true
        val answer = d.await()
        s.challenge = null
        return answer
    }
}

class TableViewModel(app: Application) : AndroidViewModel(app) {
    val state = TableState()
    private val prefs = app.getSharedPreferences("tongits", Context.MODE_PRIVATE)
    private val players = listOf(PlayerState("You", true), PlayerState("Opponent 1"), PlayerState("Opponent 2"))
    private var engine = TongitsEngine(players, mandatorySapaw = { GameSettings.mandatorySapaw })
    private var controller: GameSession = GameController(engine, TongitsTableUi(state, ::settle, ::willPayout), viewModelScope, humanIndex = 0, styleOf = { seat -> styleFor(state.cast[seat].name) })
    private var dealer = 0   // you start the first round

    init {
        state.roundsPlayed = prefs.getInt("rounds_played", 0)
        state.bestStreak = prefs.getInt("tt_best_streak", 0)
        state.fastestWin = prefs.getInt("tt_fastest", 0)
    }

    // ------------------------------------------------------------ coins
    /** Coins you own (saved). 1 coin = COIN_CHIPS chips; swap them on the main page. */
    var coins by mutableStateOf(prefs.getInt("coins", 0))
        private set
    /** Bumped when the saved balance changes outside a round (a swap) so the balance on screen refreshes. */
    private var bankTick by mutableStateOf(0)
    /** A short message about coins (earned or swapped), shown for a few seconds. */
    var coinToast by mutableStateOf<String?>(null)
        private set

    private fun toast(msg: String) {
        coinToast = msg
        viewModelScope.launch { delay(3500); if (coinToast == msg) coinToast = null }
    }

    private fun addCoins(n: Int) {
        coins += n
        prefs.edit().putInt("coins", coins).apply()
    }

    /** The highest bet tier (index in STAKE_TIERS) a balance reaches. */
    private fun tierOf(balance: Int): Int = STAKE_TIERS.indexOfLast { balance >= it.first }.coerceAtLeast(0)

    /** Coins owed for bet tiers reached for the first time (each tier pays once, ever). Marks them as paid. */
    private fun claimTierCoins(balance: Int): Int {
        val reached = tierOf(balance)
        val paid = prefs.getInt("coin_tier", 0)
        if (reached <= paid) return 0
        prefs.edit().putInt("coin_tier", reached).apply()
        return (reached - paid) * COIN_PER_TIER
    }

    init {
        // A brand new player (nothing saved yet) gets a welcome coin; the flag keeps it from ever being given twice.
        if (!prefs.getBoolean("coin_welcome", false)) {
            val brandNew = !prefs.contains("bank") && prefs.getInt("rounds_played", 0) == 0
            prefs.edit().putBoolean("coin_welcome", true).apply()
            if (brandNew) { addCoins(COIN_WELCOME); toast("+$COIN_WELCOME COIN  ·  Welcome to LWRNZ Casino") }
        }
        // Someone who already climbed to a higher bet before this update gets those tier coins once.
        val owed = claimTierCoins(prefs.getInt("bank", START_BALANCE))
        if (owed > 0) { addCoins(owed); toast("+$owed COIN  ·  For the bets you reached") }
    }

    /** After a Google save was loaded: re-read what the screen shows from the saved values. */
    fun reloadFromPrefs() {
        coins = prefs.getInt("coins", 0)
        state.roundsPlayed = prefs.getInt("rounds_played", 0)
        bankTick++
        toast("Progress loaded from your Google account")
    }

    /** SWAP on the main page: 1 coin becomes COIN_CHIPS chips on your balance. Returns true if it swapped. */
    fun swapCoin(): Boolean {
        if (mode != null || pendingMode != null) return false
        if (coins < 1) { toast("You have no coins to swap"); return false }
        val base = balance()
        val next = (base.toLong() + COIN_CHIPS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        coins -= 1
        // Tiers reached by swapping don't pay a coin: those coins are earned by playing your way up.
        prefs.edit().putInt("coins", coins).putInt("bank", next)
            .putInt("coin_tier", maxOf(prefs.getInt("coin_tier", 0), tierOf(next))).apply()
        bankTick++
        CloudSave.sync()
        toast("Swapped 1 coin for ${String.format(java.util.Locale.US, "%,d", COIN_CHIPS)} chips")
        return true
    }

    /** Which playstyle a seat uses: normal, hard table, or the super hardcore 1,000,000 table. */
    private fun styleFor(name: String): AiStyle = when {
        isSupreme(state.stake) -> AiStyles.supreme(name)
        isSuperHard(state.stake) -> AiStyles.superHard(name)
        isVeryHard(state.stake) -> AiStyles.veryHard(name)
        isHardBet(state.stake) -> AiStyles.hard(name)
        else -> AiStyles.of(name)
    }

    /** null = the main page (pick a mode); otherwise the mode being played. */
    var mode by mutableStateOf<GameMode?>(null)
        private set

    /** Classic keeps the original saved keys; Joker Saga has its own balance and pot. */
    private fun key(name: String) = keyFor(mode, name)
    private fun keyFor(m: GameMode?, name: String) = when (m) {
        GameMode.JOKER_SAGA -> "${name}_joker"
        GameMode.TIME_TRIAL -> "${name}_time"
        else -> name
    }

    /** The main page's pick comes first; the bet screen opens next, and the table after that. */
    var pendingMode by mutableStateOf<GameMode?>(null)
        private set

    fun choosePending(m: GameMode) {
        state.reset(); state.dealingNow = false   // no leftovers of the last game behind the bet selection
        pendingMode = m
    }
    fun cancelPending() { pendingMode = null }

    /** The one balance shown on the main page and used in both modes; a balance too low to ante shows as the refill. */
    fun balance(): Int {
        val b = prefs.getInt("bank", START_BALANCE) + 0 * bankTick   // reading bankTick makes the screen refresh after a swap
        return if (b < stakeFor(b) + stakeFor(b) / 2) REFILL_BALANCE else b
    }

    /** The bet for the next round, from the balance. */
    fun currentStake(): Int = stakeFor(balance())

    /** The two opponents who sat down last time, so the bet screen opens on them. */
    val lastCast: List<String> get() = (prefs.getString("last_cast", "") ?: "").split(",").filter { it.isNotBlank() }

    /** Bet screen choice: sets up a fresh table for that mode, stake and two opponents, and deals the first round. */
    fun startMode(m: GameMode, opponents: List<String>, chosenStake: Int = currentStake(), deal: Boolean = true) {
        controller.stop()
        state.online = false
        state.tutorial = false
        pendingMode = null
        state.chips = balance()
        state.coverStake = 0
        // The bet you picked on the bet screen, if your balance allows it; otherwise the highest one it does.
        state.stake = if (state.chips >= needFor(chosenStake)) chosenStake else stakeFor(state.chips)
        mode = m
        engine = TongitsEngine(players, jokers = m.jokers, mandatorySapaw = { GameSettings.mandatorySapaw })
        // Time Trial: the opponents think and move faster, so the table keeps up with your clock.
        val trial = m == GameMode.TIME_TRIAL
        controller = GameController(
            engine, TongitsTableUi(state, ::settle, ::willPayout), viewModelScope, humanIndex = 0,
            thinkMs = if (trial) 350L else 700L, stepMs = if (trial) 220L else 450L,
            styleOf = { seat -> styleFor(state.cast[seat].name) },
        )
        state.streak = 0
        state.deckSize = if (m.jokers) 54 else 52
        // The two opponents picked on the bet screen sit down.
        val picked = opponents.mapNotNull { n -> (ROSTER + VIPS).firstOrNull { it.name == n } }.distinct().take(2)
            .takeIf { it.size == 2 } ?: (tableRoster(state.stake)).shuffled().take(2)
        state.cast = listOf(YOU) + picked
        prefs.edit().putString("last_cast", picked.joinToString(",") { it.name }).apply()
        state.sessionStart = listOf(state.chips, oppStartFor(state.stake), oppStartFor(state.stake))
        state.potCarry = prefs.getInt(key("pot_carry"), 0)
        state.hitter = -1; state.hits = 0   // new opponents: the hit streak starts over
        for (p in 1..2) state.oppChips[p] = oppStartFor(state.stake)
        for (p in 0..2) state.roundsWon[p] = 0
        state.round = 0
        dealer = 0
        if (deal) newRound() else {
            // The table screen brings the table in first and then calls dealFirstRound().
            state.reset(); state.dealingNow = false
            state.pot = satAdd(state.potCarry, state.potAnte * 3)
        }
    }

    /**
     * HOW TO PLAY: a practice Classic table against two computer players at the 100 bet. Nothing is saved or paid: the balance, the
     * coins, the Hitter's Pot, your profile stats and the rounds count stay exactly as they were (see the `tutorial` checks in
     * settle / startRound / exitToMenu). A coach panel (TutorialCoach) explains each move as the game reaches it. The table screen
     * deals the first round, as it does after the bet selection.
     */
    fun startTutorial() {
        controller.stop()
        state.online = false
        state.tutorial = true
        pendingMode = null
        state.chips = balance()
        state.coverStake = 0
        state.stake = DEFAULT_STAKE
        mode = GameMode.CLASSIC
        engine = TongitsEngine(players, jokers = false, mandatorySapaw = { GameSettings.mandatorySapaw })
        controller = GameController(
            engine, TongitsTableUi(state, ::settle, ::willPayout), viewModelScope, humanIndex = 0,
            thinkMs = 900L, stepMs = 600L,   // a little slower than normal, so a new player can follow
            styleOf = { seat -> styleFor(state.cast[seat].name) },
        )
        state.streak = 0
        state.deckSize = 52
        state.cast = listOf(YOU, ROSTER[0], ROSTER[1])
        state.sessionStart = listOf(state.chips, oppStartFor(state.stake), oppStartFor(state.stake))
        state.potCarry = 0
        state.hitter = -1; state.hits = 0
        for (p in 1..2) state.oppChips[p] = oppStartFor(state.stake)
        for (p in 0..2) state.roundsWon[p] = 0
        state.round = 0
        dealer = 0
        state.reset(); state.dealingNow = false
        state.pot = satAdd(state.potCarry, state.potAnte * 3)
    }

    /**
     * Opens an ONLINE table from a connected [link] (the table screen calls this once the server has dealt). A friendly game:
     * the stake is 0, so no chips change hands. The opponents are real players (or the server's bots); you always sit at seat 0
     * and the others are turned around to match.
     */
    fun startOnline(link: OnlineLink) {
        controller.stop()
        pendingMode = null
        state.online = true
        state.tutorial = false
        state.chips = link.startBals.getOrNull(link.you) ?: OnlineAccount.chips   // the online balance, never the offline one
        state.coverStake = 0
        state.stake = ONLINE_STAKE
        mode = when (link.mode) { "joker" -> GameMode.JOKER_SAGA; "time" -> GameMode.TIME_TRIAL; else -> GameMode.CLASSIC }
        controller = OnlineSession(
            link, state, players, TongitsTableUi(state, ::settle, { false }), viewModelScope,
            onProblem = { msg, fatal -> flash(msg); if (fatal) exitToMenu() },
        )
        state.streak = 0
        state.deckSize = if (mode == GameMode.JOKER_SAGA) 54 else 52
        val looks = ROSTER.shuffled()
        val oppPics = link.opponentPics()
        val opp = link.opponentNames().mapIndexed { i, n -> val l = looks[i % looks.size]; Persona(n, l.bg, l.skin, l.hair, l.shirt, l.style, l.beard, l.glasses, l.family, oppPics.getOrNull(i)) }
        state.cast = listOf(YOU) + opp
        state.sessionStart = listOf(state.chips, link.startBals.getOrNull((1 + link.you) % 3) ?: OnlineAccount.START, link.startBals.getOrNull((2 + link.you) % 3) ?: OnlineAccount.START)
        state.potCarry = 0; state.hitter = -1; state.hits = 0
        for (p in 1..2) state.oppChips[p] = link.startBals.getOrNull((p + link.you) % 3) ?: OnlineAccount.START
        for (p in 0..2) state.roundsWon[p] = 0
        state.round = 0
        dealer = 0
        state.reset(); state.dealingNow = false
        state.pot = 0
    }

    /** Deals the first round of a table opened with startMode(deal = false). */
    fun dealFirstRound() { if (mode != null && state.round == 0) newRound() }

    /**
     * Change table (after a round): two different opponents from the roster sit down at random, with fresh balances
     * and no hit streak, as when a game opens. The Hitter's Pot carries on. Then the next round is dealt.
     */
    fun changeTable() {
        val sitting = state.names.drop(1)
        val last = (prefs.getString("last_cast", "") ?: "").split(",")
        val base = tableRoster(state.stake)
        val pool = base.filter { it.name !in sitting && it.name !in last }.ifEmpty { base.filter { it.name !in sitting } }
        val picked = pool.shuffled().take(2)
        state.cast = listOf(YOU) + picked
        prefs.edit().putString("last_cast", picked.joinToString(",") { it.name }).apply()
        for (p in 1..2) {
            state.oppChips[p] = oppStartFor(state.stake)
            state.roundsWon[p] = 0
        }
        state.sessionStart = listOf(state.sessionStart[0], oppStartFor(state.stake), oppStartFor(state.stake))
        state.hitter = -1; state.hits = 0
        prefs.edit().putInt(key("hitter"), -1).putInt(key("hits"), 0).apply()
        newRound()
    }

    /** Back from the table to the main page. */
    fun exitToMenu() {
        controller.stop()
        val wasOnline = state.online
        val wasTutorial = state.tutorial
        state.online = false
        clockJob?.cancel(); state.clockOn = false; state.challengeLeft = 0f; state.streak = 0
        // Backed out of a dealt round before touching a card or making any move: the bet and the pot payment come back.
        if (state.anteHeld && !state.humanActed && state.result == null) {
            state.chips = satAdd(state.chips, state.stake + state.potAnte)
            if (!wasOnline && !wasTutorial) prefs.edit().putInt("bank", state.chips).apply()
        }
        state.anteHeld = false
        // Leaving the game room: the Hitter's Pot and the hit streak start over next time.
        if (mode != null) {
            state.potCarry = 0; state.hitter = -1; state.hits = 0
            if (!wasOnline && !wasTutorial) prefs.edit().putInt(key("pot_carry"), 0).putInt(key("hitter"), -1).putInt(key("hits"), 0).apply()
        }
        state.challenge?.complete(false)
        state.coverStake = 0
        pendingMode = null
        mode = null
        state.tutorial = false
        // The main page is drawn by the table screen now, so nothing of the old round may stay behind it.
        state.reset(); state.dealingNow = false
    }

    /** Every win counts as a hit: Tongits, a fight, or the deck running out. */
    private fun isHit(r: GameResult) = true

    /** True when this result is the winner's second hit in a row (so it pays out the pot). */
    private fun willPayout(r: GameResult) = isHit(r) && r.winner == state.hitter && state.hits >= 1

    /**
     * Hitter's Pot. A "hit" is any win (Tongits, a fight, or the deck running out). Two hits in a row by the
     * same player take the whole pot, which then resets to the 3 antes. Until then nothing is paid
     * out: the pot carries over and the next round's antes are added on top. Someone
     * else's win breaks the streak but does not reset the pot. The ante was paid when the round started.
     */
    private fun settle(r: GameResult) {
        state.anteHeld = false
        dealer = r.winner   // the winner deals next: first card, 13 cards, first to dump
        if (!state.tutorial) {
            state.roundsPlayed++
            prefs.edit().putInt("rounds_played", state.roundsPlayed).apply()
        }
        val payout = willPayout(r)
        val potBefore = state.pot
        if (isHit(r)) {
            if (r.winner == state.hitter) state.hits++ else { state.hitter = r.winner; state.hits = 1 }
        } else {
            state.hitter = -1; state.hits = 0
        }
        val youWon = r.winner == state.human
        if (!state.online && !state.tutorial) com.vclwrnz.tongitstv.game.Profile.recordGame(youWon)   // online games count in your online stats (the server keeps them)
        state.roundsWon[r.winner]++
        // The bet is separate: whoever wins the round takes it, every round.
        var delta = if (youWon) state.bet - state.stake else -state.stake
        if (youWon) state.chips = satAdd(state.chips, state.bet)
        if (payout) {
            // Two hits in a row: also take the whole Hitter's Pot, which resets to the 3 antes.
            if (youWon) { state.chips = satAdd(state.chips, state.pot); delta += state.pot - state.potAnte } else delta -= state.potAnte
            state.hitWinner = r.winner
            state.hitter = -1; state.hits = 0
            state.potCarry = 0
            state.pot = state.potAnte * 3
        } else {
            delta -= state.potAnte   // your Hitter's payment stays in the pot, which carries over
            state.potCarried = true
            state.potCarry = state.pot
        }
        state.delta = delta
        // Opponents pay the same antes; the winner takes the bet (and the pot on a second hit).
        val gain = IntArray(3)
        gain[r.winner] = satAdd(gain[r.winner], state.bet)
        if (payout) gain[r.winner] = satAdd(gain[r.winner], potBefore)
        for (p in 1..2) { state.oppChips[p] = satAdd(state.oppChips[p], gain[p]); state.seatDelta[p] = gain[p] - (state.stake + state.potAnte) }
        state.seatDelta[0] = delta
        for (p in 0..2) { state.potNet[p] = (if (payout && p == r.winner) potBefore else 0) - state.potAnte; state.burnNet[p] = 0 }
        // Side payments, all straight from the losers' balances (not from the bet or the Hitter's Pot):
        //  - every ace / king you kept (in hand or laid down in melds) is paid by EACH opponent,
        //  - every four of a kind you still hold in hand (never dropped) is paid by EACH opponent,
        //  - a fighter who loses a FIGHT pays the winner the fight penalty.
        // Aces/kings/fours use the same "everyone pays everyone" net, so the total always adds up to zero.
        for (p in 0..2) {
            val hand = state.handOf(p).map { it.card }
            val laid = state.melds[p].flatMap { it.cards }
            // A bonus switched off in the settings page counts nothing and pays nothing.
            state.aceCount[p] = if (state.online || GameSettings.aceBonus) (hand + laid).count { it.rank == Rank.ACE } else 0
            state.kingCount[p] = if (state.online || GameSettings.kingBonus) (hand + laid).count { it.rank == Rank.KING } else 0
            state.quadCount[p] = if (state.online || GameSettings.quadBonus) hand.filter { !it.isJoker }.groupBy { it.rank }.count { it.value.size == 4 } else 0
        }
        val aceTotal = state.aceCount.sum()
        val kingTotal = state.kingCount.sum()
        val quadTotal = state.quadCount.sum()
        val fightLosers = if (r.kind == ResultKind.FIGHT) r.fighters.filter { it != r.winner } else emptyList()
        for (p in 0..2) {
            state.aceNet[p] = state.aceValue * (3 * state.aceCount[p] - aceTotal)
            state.kingNet[p] = state.kingValue * (3 * state.kingCount[p] - kingTotal)
            state.quadNet[p] = state.quadValue * (3 * state.quadCount[p] - quadTotal)
            state.fightNet[p] = when {
                p == r.winner -> state.fightPenalty * fightLosers.size
                p in fightLosers -> -state.fightPenalty
                else -> 0
            }
            val net = state.aceNet[p] + state.kingNet[p] + state.quadNet[p] + state.fightNet[p]
            state.seatDelta[p] += net
            if (p == state.human) { state.chips = satAdd(state.chips, net); state.delta += net } else state.oppChips[p] = satAdd(state.oppChips[p], net)
        }
        if (state.chips < 0) state.chips = 0
        for (p in 1..2) if (state.oppChips[p] < 0) state.oppChips[p] = 0
        if (mode == GameMode.TIME_TRIAL && !state.online) trialSettle(youWon)
        // Burned (no meld when the deck ran out): each one pays the round winner BURN_RATIO x the stake, up to what they hold.
        for (p in r.burned) {
            val pay = minOf(state.stake * BURN_RATIO, if (p == state.human) state.chips else state.oppChips[p])
            if (p == state.human) { state.chips -= pay; state.delta -= pay } else state.oppChips[p] -= pay
            if (r.winner == state.human) { state.chips = satAdd(state.chips, pay); state.delta += pay } else state.oppChips[r.winner] = satAdd(state.oppChips[r.winner], pay)
            state.seatDelta[p] -= pay
            state.seatDelta[r.winner] += pay
            state.burnNet[p] -= pay
            state.burnNet[r.winner] += pay
        }
        if (!state.online && !state.tutorial) prefs.edit().putInt("bank", state.chips).putInt(key("pot_carry"), state.potCarry)
            .putInt(key("hitter"), state.hitter).putInt(key("hits"), state.hits).apply()
        // Coins: one for each new bet tier your balance has reached, and now and then one turns up in the deck.
        val tierCoins = if (state.online || state.tutorial) 0 else claimTierCoins(state.chips)
        val deckCoin = if (!state.online && !state.tutorial && Math.random() < COIN_DECK_CHANCE) 1 else 0
        if (tierCoins + deckCoin > 0) {
            addCoins(tierCoins + deckCoin)
            val why = listOfNotNull(
                if (tierCoins > 0) "You reached a higher bet" else null,
                if (deckCoin > 0) "Found in the deck" else null,
            ).joinToString(" · ")
            toast("+${tierCoins + deckCoin} COIN  ·  $why")
        }
        if (!state.tutorial) CloudSave.sync()   // saves your progress to your Google account when you are signed in
    }

    /**
     * An opponent who can't cover the next bet leaves the table and a new character from the roster sits down in the
     * seat with fresh chips (a new player, so no old streak or round count). Returns a message about who swapped, or null.
     */
    private fun replaceBrokeOpponents(): String? {
        val cast = state.cast.toMutableList()
        val notes = mutableListOf<String>()
        for (p in 1..2) {
            if (state.oppChips[p] >= state.stake + state.potAnte) continue
            val pool = tableRoster(state.stake)
            val next = pool.filter { r -> cast.none { it.name == r.name } }.randomOrNull() ?: continue   // nobody free: old refill applies
            notes += "${cast[p].name} is out of chips, ${next.name} sits down"
            cast[p] = next
            state.oppChips[p] = oppStartFor(state.stake)
            state.roundsWon[p] = 0
            state.sessionStart = state.sessionStart.toMutableList().also { it[p] = oppStartFor(state.stake) }
            if (state.hitter == p) {
                state.hitter = -1; state.hits = 0
                prefs.edit().putInt(key("hitter"), -1).putInt(key("hits"), 0).apply()
            }
        }
        if (notes.isEmpty()) return null
        state.cast = cast
        prefs.edit().putString("last_cast", cast.drop(1).joinToString(",") { it.name }).apply()
        return notes.joinToString(" · ")
    }

    /** The bet stays the one you picked. If you can't cover it anymore, a dialog sends you back to the 100 game first. */
    fun newRound() {
        if (state.chips < state.stake + state.potAnte && state.stake > DEFAULT_STAKE) {
            state.coverStake = state.stake
            state.coverRefill = state.chips < DEFAULT_STAKE * 2
            state.viewing = false
            return
        }
        startRound()
    }

    /** The dialog's OK: drop to the 100 bet game (refilling the chips if even that can't be covered) and deal. */
    fun confirmCover() {
        if (state.coverStake == 0) return
        state.coverStake = 0
        state.stake = DEFAULT_STAKE
        startRound()
    }

    private fun startRound() {
        state.reset()
        state.round++
        var refilled = false
        if (state.chips < state.stake + state.potAnte) { state.chips = REFILL_BALANCE; refilled = true }   // out of chips at the 100 game: refill 1,000
        val swapped = if (state.online || state.tutorial) null else replaceBrokeOpponents()   // online: the opponents are real players
        state.chips -= state.stake + state.potAnte
        state.anteHeld = true; state.humanActed = false
        for (p in 1..2) {
            if (state.oppChips[p] < state.stake + state.potAnte) state.oppChips[p] = oppStartFor(state.stake)   // broke with nobody to swap in: refill
            state.oppChips[p] -= state.stake + state.potAnte
        }
        val note = listOfNotNull(
            if (refilled) "Out of chips: refilled ${REFILL_BALANCE}" else null,
            swapped,
        ).joinToString(" · ")
        if (note.isNotEmpty()) flash(note)
        for (p in 0..2) {
            state.burst(seatChipPos(p), BET_POS, 5, p * 250L)         // everyone bets the stake
            state.burst(seatChipPos(p), HIT_POS, 5, p * 250L + 120L)  // and adds the stake to the Hitter's Pot
        }
        state.pot = satAdd(state.potCarry, state.potAnte * 3)   // carried Hitter's Pot + everyone's pot payment
        if (!state.online && !state.tutorial) prefs.edit().putInt("bank", state.chips).apply()   // the online balance is kept by the server
        startClock()
        controller.start(dealer)
    }

    private fun flash(msg: String) {
        state.banner = msg
        viewModelScope.launch { delay(1800); if (state.banner == msg) state.banner = null }
    }

    private fun act(a: Action) {
        viewModelScope.launch {
            clockHold = true   // Time Trial: the clock waits while your move plays out
            try {
                if (controller.submit(a)) { state.humanActed = true; state.selected.clear() } else flash("That move isn't allowed right now")
            } finally { clockHold = false }
        }
    }

    // ------------------------------------------------------------ Time Trial
    private var clockJob: kotlinx.coroutines.Job? = null
    private var clockHold = false            // one of your moves (or the auto-play) is being played out: the clock waits
    private var timedOut = false             // this turn ended because the clock ran out
    private var myTurnsThisRound = 0
    private var roundClockStartMs = 0L       // when your first clock of the round started (for FASTEST WIN)

    /** Starts the clock loop for a new round (does nothing outside Time Trial). It watches the table; the engine is never touched here except through the controller. */
    private fun startClock() {
        clockJob?.cancel()
        val s = state
        s.clockOn = false; s.clockFrozen = 0f; s.challengeLeft = 0f; s.freezes = TRIAL_FREEZES
        myTurnsThisRound = 0; roundClockStartMs = 0L; timedOut = false; clockHold = false
        if (mode != GameMode.TIME_TRIAL) return
        clockJob = viewModelScope.launch {
            var wasMine = false
            var wasAsked = false
            while (true) {
                delay(100)
                // A fight waits for your answer: 10 seconds, then you fold.
                val asked = s.challenge != null && s.result == null
                if (asked) {
                    if (!wasAsked) s.challengeLeft = TRIAL_FIGHT_SECONDS
                    s.challengeLeft -= 0.1f
                    if (s.challengeLeft <= 0f) { s.challengeLeft = 0f; flash("Out of time: you fold"); answerChallenge(false) }
                } else s.challengeLeft = 0f
                wasAsked = asked
                // Your turn clock.
                val mine = s.turn == s.human && s.revealed && !s.dealingNow && s.result == null && s.challenge == null
                if (mine && !wasMine) {   // your turn just began
                    myTurnsThisRound++
                    val secs = maxOf(TRIAL_MIN_SECONDS, TRIAL_TURN_SECONDS - (myTurnsThisRound - 1) / 3)   // the clock shrinks as the round goes on
                    s.clockTotal = secs.toFloat(); s.clockLeft = secs.toFloat(); s.clockFrozen = 0f
                    if (roundClockStartMs == 0L) roundClockStartMs = System.currentTimeMillis()
                    timedOut = false
                    s.clockOn = true
                } else if (!mine && wasMine) {   // your turn is over
                    s.clockOn = false
                    if (!timedOut && s.clockLeft >= s.clockTotal * TRIAL_STREAK_SHARE) {
                        s.streak++
                        if (s.streak > s.bestStreak) {
                            s.bestStreak = s.streak
                            prefs.edit().putInt("tt_best_streak", s.streak).apply()
                            if (s.streak >= 3) flash("NEW BEST STREAK: ${s.streak}")
                        }
                    }
                }
                if (mine) {
                    if (s.clockFrozen > 0f) s.clockFrozen = maxOf(0f, s.clockFrozen - 0.1f)
                    else if (!clockHold) {
                        val before = s.clockLeft
                        s.clockLeft = maxOf(0f, before - 0.1f)
                        if (s.clockLeft <= 5f && before.toInt() != s.clockLeft.toInt() && s.clockLeft > 0f) SoundFx.click()   // a soft tick over the last 5 seconds
                        if (s.clockLeft <= 0f) timeUp()
                    }
                }
                wasMine = mine
            }
        }
    }

    /** The clock ran out: the fine goes into the Hitter's Pot, then the game plays your turn (draws if you hadn't, dumps your heaviest loose card). */
    private fun timeUp() {
        val s = state
        clockHold = true; timedOut = true
        s.streak = 0
        s.selected.clear(); s.sapawChoice = null; s.meldChoice = null
        viewModelScope.launch {
            try {
                val fine = minOf(maxOf(s.stake * TRIAL_FINE_PERCENT / 100, 1), s.chips)
                if (fine > 0) {
                    s.chips -= fine
                    s.potCarry = satAdd(s.potCarry, fine); s.pot = satAdd(s.pot, fine)
                    prefs.edit().putInt("bank", s.chips).putInt(key("pot_carry"), s.potCarry).apply()
                }
                flash("TIME'S UP: -$fine to the pot, the game plays for you")
                s.humanActed = true
                if (engine.current == s.human && engine.phase == Phase.DRAW) controller.submit(Action.DrawStock)
                if (engine.current == s.human && engine.phase == Phase.ACT) {
                    for (c in autoDiscardOrder()) {
                        if (engine.current != s.human || engine.phase == Phase.GAME_OVER) break
                        if (controller.submit(Action.Discard(c))) break
                    }
                }
            } finally { clockHold = false }
        }
    }

    /** The cards the game may dump for you, best first: not in a combo, not fitting a meld on the table, heaviest first. */
    private fun autoDiscardOrder(): List<Card> {
        val hand = players[state.human].hand.toList()
        val inCombo = meldCandidates(hand).flatten().toSet()
        val sapawable = if (GameSettings.mandatorySapaw) hand.filter { c -> players.any { p -> p.melds.any { it.canSapaw(c) } } }.toSet() else emptySet()
        return hand.sortedWith(compareBy<Card>({ it in sapawable }, { it in inCombo }).thenByDescending { it.points })
    }

    /** Key 9 (or a tap on the clock): stops your clock for TRIAL_FREEZE_SECONDS. TRIAL_FREEZES per round. */
    fun freeze() {
        val s = state
        if (mode != GameMode.TIME_TRIAL || state.online || !s.clockOn || s.result != null) return
        if (s.clockFrozen > 0f) return
        if (s.freezes <= 0) { flash("No freezes left this round"); return }
        s.freezes--; s.clockFrozen = TRIAL_FREEZE_SECONDS
        flash("FREEZE: the clock waits ${TRIAL_FREEZE_SECONDS.toInt()} s  ·  ${s.freezes} left")
    }

    /** Hot streak bonus on a round you won, and the fastest-win record. Called from settle(). */
    private fun trialSettle(youWon: Boolean) {
        if (!youWon) return
        val s = state
        val level = minOf(s.streak, TRIAL_MAX_STREAK)
        if (level > 0) {
            val bonus = ((s.bet - s.stake).toLong() * level / 10L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()   // x1.1 per step on what you won
            if (bonus > 0) {
                s.chips = satAdd(s.chips, bonus); s.delta += bonus; s.seatDelta[0] += bonus
                toast("HOT STREAK x1.$level  ·  +$bonus")
            }
        }
        if (roundClockStartMs > 0L) {
            val secs = ((System.currentTimeMillis() - roundClockStartMs) / 1000L).toInt().coerceAtLeast(1)
            if (s.fastestWin == 0 || secs < s.fastestWin) {
                s.fastestWin = secs
                prefs.edit().putInt("tt_fastest", secs).apply()
                flash("NEW FASTEST WIN: ${secs}s")
            }
        }
    }

    /** The records line on the Time Trial tile. */
    fun trialRecordText(): String =
        "BEST STREAK ${state.bestStreak}   ·   FASTEST WIN " + (if (state.fastestWin > 0) "${state.fastestWin}s" else "--")

    fun toggle(c: Card) { state.humanActed = true; SoundFx.select(); if (!state.selected.remove(c)) state.selected.add(c) }
    fun draw() = act(Action.DrawStock)
    fun fight() {
        val me = players[state.human]
        if (state.turn == state.human && state.phase == Phase.DRAW && state.result == null) {
            if (me.melds.isEmpty()) { flash("You need a meld on the table to start a fight"); return }
            if (me.burned) { flash("Your meld was sapawed - no fighting this turn"); return }
            SoundFx.fight()   // you called the fight
        }
        act(Action.CallFight)
    }

    fun take() {
        val options = state.takeOptions()
        when {
            state.selected.size < 2 && options.size == 1 && !isHardBet(state.stake) -> {   // only one meld is possible: take it and lay it down
                state.selected.clear()
                act(Action.TakeDiscard(options[0]))
            }
            state.selected.size < 2 -> flash("Pick 2-3 cards that make a meld with the top discard")
            else -> act(Action.TakeDiscard(state.selected.toList()))
        }
    }

    /** Meld / sapaw / discard only work after you draw; say so instead of a vague "not allowed". */
    private fun needsDraw(what: String): Boolean {
        if (state.turn == state.human && state.phase == Phase.DRAW && state.result == null) {
            flash("Draw a card first, then $what"); return true
        }
        return false
    }

    /** Sapaw is mandatory for the card you dump: if the card you picked to discard fits a meld, refuse. */
    private fun selectMandatorySapaw(): Boolean {
        val c = state.selected.singleOrNull() ?: return false
        if (GameSettings.mandatorySapaw && players.any { pl -> pl.melds.any { it.canSapaw(c) } }) {
            flash("That card fits a meld - sapaw it instead of discarding")
            return true   // the card stays selected, so SAPAW works right away
        }
        return false
    }

    fun meld() {
        if (needsDraw("meld")) return
        if (state.selected.any { it.isJoker }) { flash("Joker combos stay in your hand - they can't be dropped"); return }
        if (state.selected.isNotEmpty()) { act(Action.MeldCards(state.selected.toList())); return }
        if (isHardBet(state.stake)) { flash("Select the cards you want to meld"); return }   // hard tables give no hints
        // Nothing selected: list every combo you could drop and let you choose (no cards jump up).
        val options = meldCandidates(players[0].hand).filter { m -> m.none { it.isJoker } }
            .sortedWith(compareByDescending<List<Card>> { it.size }.thenByDescending { m -> m.sumOf { it.points } })
            .take(12)
        when {
            options.isEmpty() -> flash("No meld to lay down")
            options.size == 1 -> act(Action.MeldCards(options[0]))
            else -> state.meldChoice = options
        }
    }

    fun chooseMeld(cards: List<Card>) {
        state.meldChoice = null
        act(Action.MeldCards(cards))
    }

    /** Order in which [sel] can be added one by one to a meld of [base], or null if they don't all fit. */
    private fun sapawOrder(base: List<Card>, sel: List<Card>): List<Card>? {
        var cur = base
        val rem = sel.toMutableList()
        val out = ArrayList<Card>()
        while (rem.isNotEmpty()) {
            val c = rem.firstOrNull { Meld.isValid(cur + it) } ?: return null
            out.add(c); rem.remove(c); cur = cur + c
        }
        return out
    }

    /** Sapaws every selected card onto the first meld that accepts all of them. */
    fun sapaw() {
        if (needsDraw("sapaw")) return
        val sel = state.selected.toList()
        if (sel.isEmpty()) { flash("Select one or more cards to sapaw"); return }
        val options = ArrayList<SapawOption>()
        for ((p, pl) in players.withIndex()) for ((i, m) in pl.melds.withIndex()) {
            val order = sapawOrder(m.cards, sel) ?: continue
            options.add(SapawOption(p, i, order))
        }
        when {
            options.isEmpty() -> flash(if (sel.size == 1) "No meld takes that card" else "Those cards don't all fit one meld")
            options.size == 1 -> runSapaw(options[0])
            else -> state.sapawChoice = options   // more than one meld fits: you choose
        }
    }

    /** After a round: hide the result, open every hand and let you look at the whole table. */
    fun viewTable() {
        state.deckList = if (state.online) emptyList() else engine.stock.reversed()   // next card to draw first
        state.viewing = true
        for (p in 0..2) state.handOf(p).forEach { sp -> state.sprites[sp.card] = sp.copy(faceUp = true, deal = false) }
    }

    /** Opens the cards still left in the deck, next card to draw first. */
    fun openDeck() {
        if (state.online) { flash("The deck is hidden in online games"); return }
        state.deckList = engine.stock.reversed()
        state.showDeck = true
    }

    fun chooseSapaw(o: SapawOption) {
        state.sapawChoice = null
        runSapaw(o)
    }

    private fun runSapaw(o: SapawOption) {
        viewModelScope.launch {
            for (c in o.order) if (!controller.submit(Action.Sapaw(c, o.p, o.i))) break
            state.selected.clear()
        }
    }

    fun discard() {
        if (needsDraw("discard")) return
        if (state.turn == state.human && selectMandatorySapaw()) return
        val c = state.selected.singleOrNull()
        if (c == null) flash("Select one card to discard") else act(Action.Discard(c))
    }

    // ---- secret trick: press 8 ten times in a row (each press within 2 seconds of the last) = +100,000,000 chips
    private var eightCount = 0
    private var lastEightAt = 0L

    fun secretEight() {
        val now = System.currentTimeMillis()
        eightCount = if (now - lastEightAt > 2000L) 1 else eightCount + 1
        lastEightAt = now
        if (eightCount < 10) return
        eightCount = 0
        val base = if (mode != null) state.chips else balance()
        val next = (base.toLong() + 100_000_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (mode != null) state.chips = next
        prefs.edit().putInt("bank", next).putInt("coin_tier", maxOf(prefs.getInt("coin_tier", 0), tierOf(next))).apply()
        bankTick++
        CloudSave.sync()
        if (mode != null) flash("+100,000,000 chips") else toast("+100,000,000 chips")
    }

    /** Remote number keys: 0 = open/close dumped cards, 1 = cycle sort, 2 draw, 3 take, 4 meld, 5 sapaw, 6 discard. Returns true if handled. */
    fun hotkey(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_8 || keyCode == KeyEvent.KEYCODE_NUMPAD_8) { secretEight(); return true }
        eightCount = 0   // any other number key breaks the streak
        if (mode == null) return false   // main page: number keys do nothing
        if (keyCode == KeyEvent.KEYCODE_7 || keyCode == KeyEvent.KEYCODE_NUMPAD_7) {   // 7 = voices on/off
            Speech.enabled = !Speech.enabled
            if (!Speech.enabled) Speech.stop()
            prefs.edit().putBoolean("voice", Speech.enabled).apply()
            flash(if (Speech.enabled) "Voices on" else "Voices off")
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_9 || keyCode == KeyEvent.KEYCODE_NUMPAD_9) {   // 9 = freeze the clock (Time Trial)
            if (mode == GameMode.TIME_TRIAL) freeze()
            return true
        }
        val n = when (keyCode) {
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> 0
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_6 -> keyCode - KeyEvent.KEYCODE_0
            in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_6 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
            else -> return false
        }
        val s = state
        if (n == 0) {
            if (s.result == null && s.challenge == null && s.sapawChoice == null && s.meldChoice == null) s.showDumped = !s.showDumped
            return true
        }
        if (s.result != null || s.challenge != null || s.showDumped || s.sapawChoice != null || s.meldChoice != null) return true
        when (n) {
            1 -> {
                s.sort = when (s.sort) { SortMode.BEST -> SortMode.SUITS; SortMode.SUITS -> SortMode.RANKS; SortMode.RANKS -> SortMode.BEST }
                s.fresh.clear()
            }
            2 -> draw()
            3 -> take()
            4 -> meld()
            5 -> sapaw()
            6 -> discard()
        }
        return true
    }

    /** Long-press OK: call FIGHT, but only when it is actually your draw phase. */
    fun fightIfPossible(): Boolean {
        val s = state
        val ok = mode != null && s.turn == s.human && s.result == null && s.challenge == null && !s.showDumped &&
            s.revealed && s.phase == Phase.DRAW
        if (ok) fight()
        return ok
    }

    fun answerChallenge(challenge: Boolean) {
        if (!challenge && state.challenge != null) SoundFx.fold()   // you folded
        state.challenge?.complete(challenge)
    }
}
