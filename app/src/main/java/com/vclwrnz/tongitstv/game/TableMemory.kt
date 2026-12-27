package com.vclwrnz.tongitstv.game

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a sharp human could remember by watching the table: every discard, who threw it, and which cards each player picked up
 * from the discard pile. It never looks at anyone's hand. Used by the super hardcore AI only.
 */
class TableMemory {
    private val discarded = ArrayList<Card>()
    private val discardedBy = Array(3) { ArrayList<Card>() }
    private val pickedUp = Array(3) { ArrayList<Card>() }

    fun reset() {
        discarded.clear()
        for (l in discardedBy) l.clear()
        for (l in pickedUp) l.clear()
    }

    /** Fed with every game event as it happens. */
    fun observe(e: GameEvent) {
        when (e) {
            is GameEvent.Drew -> if (e.fromDiscard && e.player in 0..2) pickedUp[e.player].add(e.card)
            is GameEvent.Discarded -> if (!e.toDeck && e.player in 0..2) {
                discarded.add(e.card)
                discardedBy[e.player].add(e.card)
            }
            else -> {}
        }
    }

    /** Every card nobody has shown yet (not discarded, not in a meld on the table, not in my own hand): the stock plus the rivals' hands. */
    fun unseen(engine: TongitsEngine, myHand: List<Card>): List<Card> {
        val known = HashSet<Card>(discarded)
        for (p in engine.players) for (m in p.melds) known.addAll(m.cards)
        known.addAll(myHand)
        return fullDeck(engine.jokers).filter { it !in known }
    }

    private fun averagePoints(pool: List<Card>): Double =
        if (pool.isEmpty()) 5.0 else pool.sumOf { it.points }.toDouble() / pool.size

    /**
     * A fair guess at a rival's hand value, from public information only: how many cards they hold, what is still unseen,
     * and how often they picked up from the pile (someone building melds is left with lighter cards).
     */
    fun estimateHandPoints(engine: TongitsEngine, me: PlayerState, rival: PlayerState): Int {
        val avg = averagePoints(unseen(engine, me.hand))
        val seat = engine.players.indexOf(rival)
        val pickups = if (seat in 0..2) pickedUp[seat].size else 0
        return (rival.hand.size * avg * 0.8 - 2.0 * pickups).coerceAtLeast(0.0).roundToInt()
    }

    /**
     * Supreme hardcore's sharper guess at a rival's hand. Players throw their heaviest useless cards, so a rival whose throws were
     * heavier than the average unseen card has probably already got rid of their weight, and what they still hold is lighter.
     */
    fun estimateHandPointsSharp(engine: TongitsEngine, me: PlayerState, rival: PlayerState): Int {
        val avg = averagePoints(unseen(engine, me.hand))
        val seat = engine.players.indexOf(rival)
        val thrown = if (seat in 0..2) discardedBy[seat] else emptyList<Card>()
        val pickups = if (seat in 0..2) pickedUp[seat].size else 0
        val thrownAvg = if (thrown.isEmpty()) avg else thrown.sumOf { it.points }.toDouble() / thrown.size
        val factor = (0.8 - 0.03 * (thrownAvg - avg)).coerceIn(0.55, 0.95)
        return (rival.hand.size * avg * factor - 2.0 * pickups).coerceAtLeast(0.0).roundToInt()
    }

    /** How many still-unseen cards would turn [c], together with a card already in [hand], into a meld: the more, the more [c] is worth keeping. */
    fun outsFor(c: Card, hand: List<Card>, unseen: List<Card>): Int {
        val others = hand.filter { it != c }
        return unseen.count { u -> others.any { o -> Meld.isValid(listOf(c, o, u)) } }
    }

    /** A rival who calls a fight has chosen to, so their hand is probably on the light side: a lower guess, capped. */
    fun estimateCallerPoints(engine: TongitsEngine, me: PlayerState, caller: PlayerState): Int {
        val avg = averagePoints(unseen(engine, me.hand))
        return minOf(caller.hand.size * avg * 0.5, 11.0).roundToInt()
    }

    private fun related(a: Card, b: Card): Boolean =
        a.rank == b.rank || (a.suit == b.suit && abs(a.rank.order - b.rank.order) in 1..2)

    /**
     * How risky it is to throw [c]: low when the cards that could join it are all accounted for, high when plenty are
     * still out there and a rival picked up or kept cards like it (and lower when a rival threw cards like it away).
     */
    fun dangerOf(c: Card, engine: TongitsEngine, myIndex: Int): Int {
        val pool = unseen(engine, engine.players[myIndex].hand)
        val sameRank = pool.count { it.rank == c.rank }
        val nearSuit = pool.count { it.suit == c.suit && abs(it.rank.order - c.rank.order) in 1..2 }
        val wild = pool.count { it.isJoker }
        val matching = sameRank + nearSuit + wild
        if (matching < 2) return 0   // nobody can build a meld with this card any more
        var total = 0
        for (p in engine.players.indices) {
            if (p == myIndex || p !in 0..2) continue
            val wanted = pickedUp[p].count { related(it, c) }
            val dropped = discardedBy[p].count { related(it, c) }
            total += (minOf(matching, 4) + 2 * wanted - minOf(dropped, 2)).coerceAtLeast(0)
        }
        return (total + 1) / 2
    }
}
