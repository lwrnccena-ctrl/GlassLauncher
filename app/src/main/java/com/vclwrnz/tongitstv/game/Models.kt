package com.vclwrnz.tongitstv.game

// ---------- Cards ----------

enum class Suit(val symbol: String) { SPADES("♠"), HEARTS("♥"), DIAMONDS("♦"), CLUBS("♣") }

/** Ace is low only (A-2-3 is a run, Q-K-A is not). J/Q/K are worth 10. */
enum class Rank(val label: String, val order: Int, val points: Int) {
    ACE("A", 1, 1), TWO("2", 2, 2), THREE("3", 3, 3), FOUR("4", 4, 4), FIVE("5", 5, 5),
    SIX("6", 6, 6), SEVEN("7", 7, 7), EIGHT("8", 8, 8), NINE("9", 9, 9), TEN("10", 10, 10),
    JACK("J", 11, 10), QUEEN("Q", 12, 10), KING("K", 13, 10),
    /** Joker Saga only: a wild card that stands in for any card it fits in a set or run. Costs 15 points if left in hand. */
    JOKER("JK", 14, 15)
}

/** The ways to play: the traditional 52-card game, Joker Saga (two jokers added to the deck), or Time Trial (52 cards, a clock on every turn). */
enum class GameMode(val title: String, val jokers: Boolean) {
    CLASSIC("CLASSIC", false),
    JOKER_SAGA("JOKER SAGA", true),
    TIME_TRIAL("TIME TRIAL", false),
}

/** [phantom] is 0 for every real card. Online play uses non-zero values as stand-ins for an opponent's face-down cards (see OnlineSession). */
data class Card(val rank: Rank, val suit: Suit, val phantom: Int = 0) {
    val points: Int get() = rank.points
    /** The black joker is Card(JOKER, SPADES), the red one Card(JOKER, HEARTS). */
    val isJoker: Boolean get() = rank == Rank.JOKER
    override fun toString() = if (isJoker) "JK" else rank.label + suit.symbol
}

fun fullDeck(jokers: Boolean = false): List<Card> {
    val deck = Suit.values().flatMap { s -> Rank.values().filter { it != Rank.JOKER }.map { Card(it, s) } }
    return if (jokers) deck + Card(Rank.JOKER, Suit.SPADES) + Card(Rank.JOKER, Suit.HEARTS) else deck
}

// ---------- Melds ----------

/**
 * Arranges [cs] as a set (3-4 of a kind, different suits) or a run (3+ in a row, same suit) and returns them in display
 * order, or null if they are not a valid meld. Used for hand combos: a joker is wild and stands in for any card it fits (a missing suit of a
 * set, or a gap / either end of a run), but a meld needs at least one real card.
 */
fun arrangeMeld(cs: List<Card>): List<Card>? {
    if (cs.size < 3 || cs.distinct().size != cs.size) return null
    val jokers = cs.filter { it.isJoker }
    val nat = cs.filter { !it.isJoker }
    if (nat.isEmpty()) return null
    if (nat.all { it.rank == nat[0].rank }) {
        if (cs.size > 4 || nat.map { it.suit }.toSet().size != nat.size) return null
        return nat.sortedBy { it.suit.ordinal } + jokers
    }
    if (nat.any { it.suit != nat[0].suit }) return null              // a run: same suit, consecutive
    val sorted = nat.sortedBy { it.rank.order }
    if (sorted.zipWithNext().any { (x, y) -> x.rank.order == y.rank.order }) return null
    var lo = sorted.first().rank.order
    var hi = sorted.last().rank.order
    val gaps = (hi - lo + 1) - sorted.size
    var extra = jokers.size - gaps
    if (extra < 0) return null
    while (extra > 0) {                                              // spare jokers extend the run (up first, then down)
        if (hi < Rank.KING.order) hi++ else if (lo > Rank.ACE.order) lo-- else return null
        extra--
    }
    val spare = jokers.iterator()
    return (lo..hi).map { o -> sorted.firstOrNull { it.rank.order == o } ?: spare.next() }
}

/** A set (3-4 of a kind) or a run (3+ in a row, same suit) laid on the table. Never contains a joker (see [isValid]). */
data class Meld(val cards: List<Card>) {
    val isSet: Boolean get() = cards.filter { !it.isJoker }.let { n -> n.all { it.rank == n[0].rank } }

    /** What each joker in this meld stands in for right now (empty when there is no joker). */
    val stands: Map<Card, Card>
        get() {
            val nat = cards.filter { !it.isJoker }
            if (nat.isEmpty() || cards.none { it.isJoker }) return emptyMap()
            val out = LinkedHashMap<Card, Card>()
            if (nat.all { it.rank == nat[0].rank }) {
                val free = Suit.values().filter { s -> nat.none { it.suit == s } }.iterator()
                for (j in cards.filter { it.isJoker }) { if (!free.hasNext()) break; out[j] = Card(nat[0].rank, free.next()) }
                return out
            }
            val first = cards.indexOfFirst { !it.isJoker }
            for ((i, c) in cards.withIndex()) {
                if (!c.isJoker) continue
                val ord = nat[0].rank.order - first + i
                val rank = Rank.values().firstOrNull { it != Rank.JOKER && it.order == ord } ?: continue
                out[c] = Card(rank, nat[0].suit)
            }
            return out
        }

    fun canSapaw(card: Card): Boolean = isValid(cards + card)

    companion object {
        /** Can these cards be laid on the table? Joker combos are hand-only, so a joker is never droppable. */
        fun isValid(cs: List<Card>): Boolean = cs.none { it.isJoker } && arrangeMeld(cs) != null

        fun of(cs: List<Card>): Meld = Meld(requireNotNull(arrangeMeld(cs)) { "Invalid meld: $cs" })
    }
}

/** Every combo in this hand, including ones that use a joker as a wild card (those only count in the hand, they cannot be dropped). */
internal fun meldCandidates(hand: List<Card>): List<List<Card>> {
    val cand = ArrayList<List<Card>>()
    val seen = HashSet<Set<Card>>()
    fun add(c: List<Card>) { if (seen.add(c.toSet())) cand.add(c) }
    val naturals = hand.filter { !it.isJoker }
    naturals.groupBy { it.rank }.values.forEach { g ->
        if (g.size == 3) add(g)
        if (g.size == 4) {
            add(g)
            g.indices.forEach { i -> add(g.filterIndexed { j, _ -> j != i }) }
        }
    }
    naturals.groupBy { it.suit }.values.forEach { g ->
        val s = g.sortedBy { it.rank.order }
        for (i in s.indices) for (j in i + 2 until s.size) {
            val run = s.subList(i, j + 1)
            if (run.zipWithNext().all { (a, b) -> b.rank.order - a.rank.order == 1 }) add(run.toList())
        }
    }
    // Jokers: wild cards that complete a set or fill / extend a run.
    val jokers = hand.filter { it.isJoker }
    if (jokers.isNotEmpty()) {
        val joker1 = jokers.map { listOf(it) }
        val joker2 = if (jokers.size >= 2) listOf(jokers.take(2)) else emptyList()
        naturals.groupBy { it.rank }.values.forEach { g ->
            for (i in g.indices) for (k in i + 1 until g.size) {
                val pair = listOf(g[i], g[k])
                joker1.forEach { add(pair + it) }
                joker2.forEach { add(pair + it) }
            }
            if (g.size == 3) joker1.forEach { add(g + it) }
        }
        naturals.groupBy { it.suit }.values.forEach { g ->
            val have = g.associateBy { it.rank.order }
            for (lo in 1..13) for (hi in lo + 2..13) {
                val present = (lo..hi).count { it in have }
                val missing = (hi - lo + 1) - present
                if (present < 2 || missing < 1 || missing > jokers.size) continue
                val body = (lo..hi).mapNotNull { have[it] }
                if (missing == 1) joker1.forEach { add(body + it) } else joker2.forEach { add(body + it) }
            }
            // a plain run of naturals extended by a joker at either end
            val s = g.sortedBy { it.rank.order }
            for (i in s.indices) for (j in i + 2 until s.size) {
                val run = s.subList(i, j + 1)
                if (run.zipWithNext().all { (a, b) -> b.rank.order - a.rank.order == 1 } &&
                    (run.last().rank.order < 13 || run.first().rank.order > 1)) joker1.forEach { add(run.toList() + it) }
            }
        }
    }
    return cand
}

/** Best set of non-overlapping melds in a hand (most points melded). Also used by the BEST sort button. */
fun bestMelds(hand: List<Card>): List<List<Card>> {
    val cand = meldCandidates(hand)
    var best: List<List<Card>> = emptyList()
    var bestV = -1
    val used = HashSet<Card>()
    fun dfs(from: Int, chosen: List<List<Card>>, v: Int) {
        if (v > bestV) { bestV = v; best = chosen }
        for (k in from until cand.size) {
            val m = cand[k]
            if (m.any { it in used }) continue
            used.addAll(m)
            dfs(k + 1, chosen + listOf(m), v + m.sumOf { it.points })
            used.removeAll(m.toSet())
        }
    }
    dfs(0, emptyList(), 0)
    return best
}

/** What the BEST sort shows: real combos (sets / runs) plus two-card "almost combos" built from the cards left over. */
data class Arrangement(val melds: List<List<Card>>, val pairs: List<List<Card>>)

/** Two-card groups worth keeping together: same rank, or the same suit and next to each other (like 2 and 3). */
private fun pairCandidates(all: List<Card>): List<List<Card>> {
    val rest = all.filter { !it.isJoker }   // jokers are not paired here; they fit into combos instead
    val out = ArrayList<List<Card>>()
    for (i in rest.indices) for (j in i + 1 until rest.size) {
        val a = rest[i]; val b = rest[j]
        if (a.rank == b.rank || (a.suit == b.suit && kotlin.math.abs(a.rank.order - b.rank.order) == 1)) out.add(listOf(a, b))
    }
    return out
}

/** Pairs that cover the most cards (then the most points), never using a card twice. */
private fun bestPairs(rest: List<Card>): List<List<Card>> {
    val cand = pairCandidates(rest)
    var best: List<List<Card>> = emptyList()
    var bestKey = -1L
    val used = HashSet<Card>()
    fun dfs(from: Int, chosen: List<List<Card>>) {
        val key = chosen.size * 1000L + chosen.sumOf { g -> g.sumOf { it.points } }
        if (key > bestKey) { bestKey = key; best = chosen }
        for (k in from until cand.size) {
            val g = cand[k]
            if (g.any { it in used }) continue
            used.addAll(g)
            dfs(k + 1, chosen + listOf(g))
            used.removeAll(g.toSet())
        }
    }
    dfs(0, emptyList())
    return best
}

/**
 * The most useful setup for a hand: the combos worth the most points first; among equally good combo choices,
 * the one that leaves the most two-card pairs (so you are closest to your next combo).
 */
fun bestArrangement(hand: List<Card>): Arrangement {
    val cand = meldCandidates(hand)
    var best = Arrangement(emptyList(), bestPairs(hand))
    var bestV = 0
    var bestPairKey = best.pairs.size * 1000L + best.pairs.sumOf { g -> g.sumOf { it.points } }
    val used = HashSet<Card>()
    fun dfs(from: Int, chosen: List<List<Card>>, v: Int) {
        if (v >= bestV && chosen.isNotEmpty()) {
            val pairs = bestPairs(hand.filter { it !in used })
            val key = pairs.size * 1000L + pairs.sumOf { g -> g.sumOf { it.points } }
            if (v > bestV || key > bestPairKey) { bestV = v; bestPairKey = key; best = Arrangement(chosen, pairs) }
        }
        for (k in from until cand.size) {
            val m = cand[k]
            if (m.any { it in used }) continue
            used.addAll(m)
            dfs(k + 1, chosen + listOf(m), v + m.sumOf { it.points })
            used.removeAll(m.toSet())
        }
    }
    dfs(0, emptyList(), 0)
    return best
}

/** Points left over after the best in-hand combos are set aside (the "Hand's Value"). */
fun deadwoodPoints(hand: List<Card>): Int =
    hand.sumOf { it.points } - bestMelds(hand).sumOf { m -> m.sumOf { it.points } }

// ---------- Secret meld ----------

/** A run this long (same suit) counts as a secret meld, like four of a kind. */
const val SECRET_RUN_LENGTH = 5

/** Four of a kind, or a long straight flush, held in hand: lets you accept a fight without a meld on the table (not start one). Jokers do not count. */
fun hasSecretMeld(hand: List<Card>): Boolean {
    val naturals = hand.filter { !it.isJoker }
    if (naturals.groupBy { it.rank }.any { it.value.size >= 4 }) return true
    return naturals.groupBy { it.suit }.values.any { cards ->
        var run = 0; var best = 0; var prev = -10
        for (o in cards.map { it.rank.order }.toSortedSet()) {
            run = if (o == prev + 1) run + 1 else 1
            best = maxOf(best, run); prev = o
        }
        best >= SECRET_RUN_LENGTH
    }
}

// ---------- Players ----------

class PlayerState(val name: String, val isHuman: Boolean = false) {
    val hand = mutableListOf<Card>()
    val melds = mutableListOf<Meld>()

    /** Set when someone sapaws this player's meld: no fighting on their next turn (cleared when that turn ends). */
    var burned = false

    /** Starting a fight needs a meld on the table (a secret meld does not count here). */
    val canFight: Boolean get() = melds.isNotEmpty() && !burned

    /** Answering someone else's fight needs a meld on the table or a secret meld in hand; otherwise you must fold. */
    val canChallenge: Boolean get() = melds.isNotEmpty() || hasSecretMeld(hand)

    fun handPoints(): Int = deadwoodPoints(hand)
}

// ---------- Game flow ----------

enum class Phase { DRAW, ACT, GAME_OVER }

enum class ResultKind { TONGITS, FIGHT, FIGHT_ALL_FOLDED, STOCK_EMPTY }

/** [fighters] = everyone who actually fought (the caller plus the challengers); empty unless the round ended in a real FIGHT. */
data class GameResult(val winner: Int, val kind: ResultKind, val points: List<Int>, val fighters: List<Int> = emptyList(), val burned: List<Int> = emptyList())

sealed interface Action {
    object DrawStock : Action
    data class TakeDiscard(val using: List<Card>) : Action
    data class MeldCards(val cards: List<Card>) : Action
    data class Sapaw(val card: Card, val targetPlayer: Int, val meldIndex: Int) : Action
    data class Discard(val card: Card) : Action
    object CallFight : Action
}

sealed interface GameEvent {
    data class Dealt(val player: Int, val card: Card) : GameEvent
    data class Drew(val player: Int, val card: Card, val fromDiscard: Boolean) : GameEvent
    data class Melded(val player: Int, val meld: Meld) : GameEvent
    data class Sapawed(val player: Int, val target: Int, val meldIndex: Int, val card: Card) : GameEvent
    data class Discarded(val player: Int, val card: Card, val toDeck: Boolean = false) : GameEvent
    data class FightCalled(val player: Int, val challengers: List<Int>) : GameEvent
    data class TurnChanged(val player: Int) : GameEvent
    data class GameOver(val result: GameResult) : GameEvent
}
