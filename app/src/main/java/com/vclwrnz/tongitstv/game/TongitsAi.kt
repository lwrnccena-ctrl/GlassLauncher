package com.vclwrnz.tongitstv.game

import kotlin.math.abs
import kotlin.random.Random

/** How one opponent plays. Every number is a dial, so a new character is just a new row in [AiStyles]. */
class AiStyle(
    val label: String,                 // shown under the opponent's name
    val fightAt: Int,                  // calls FIGHT when their hand value is this low or lower (needs a meld on the table)
    val challengeAt: Int,              // accepts someone else's fight when their hand value is this low or lower
    val bluff: Float = 0f,             // chance to fight anyway when the hand is up to 6 points above fightAt
    val takeChance: Float = 1f,        // chance to take the top discard when it makes a meld
    val meldChance: Float = 1f,        // chance per move to lay down a meld they hold (low = hides melds, aims for a surprise Tongits)
    val sapawChance: Float = 1f,       // chance to sapaw when they can (a card that fits a meld must be sapawed if nothing else can be dumped)
    val burnFirst: Boolean = false,    // sapaw on OTHER players' melds first (this stops them from fighting) instead of their own
    val pointWeight: Int = 1,          // discard: how much heavy cards (J/Q/K, 10) are wanted gone
    val synergyWeight: Int = 4,        // discard: how much cards that go with their hand are kept
    val caution: Int = 0,              // discard: how much cards close to the opponents' melds are kept back (safer dumps)
    val noise: Int = 0,                // discard: random wobble, makes a player unpredictable
    val oneMeldEarly: Boolean = false, // early in the round (deck still has 10+ cards) they lay down at most one meld
    val fightNoMeld: Boolean = false,  // hard tables and up: fight at once, however early, when no rival has a meld on the table
    val smart: Boolean = false,        // super hardcore: remembers the table, estimates hands from public information, plans a hidden Tongits
    val supreme: Boolean = false,      // supreme hardcore (on top of smart): sharper hand guesses, counts outs when it throws, breaks a combo to take a card when that leaves less deadwood
    val holdBack: Boolean = false,     // supreme: after the opening it never has to answer a rival's meld or sapaw a combo onto it, keeps its combos hidden in hand (loose cards still sapaw)
)

/** The playstyle of each character (by name). Anyone not listed plays [BALANCED]. */
object AiStyles {
    val BALANCED = AiStyle("Balanced", fightAt = 7, challengeAt = 14)

    private val byName: Map<String, AiStyle> = mapOf(
        // Family
        "Merly" to AiStyle("Careful", fightAt = 5, challengeAt = 9, takeChance = 0.6f, sapawChance = 0.5f, caution = 3),
        "Carlos" to BALANCED,
        "Lwrnz" to AiStyle("Rusher", fightAt = 11, challengeAt = 17, bluff = 0.1f, burnFirst = true, pointWeight = 2, synergyWeight = 3),
        "Magda" to AiStyle("Hoarder", fightAt = 4, challengeAt = 12, meldChance = 0.35f, sapawChance = 0.3f, synergyWeight = 7),
        "Mizche" to AiStyle("Gambler", fightAt = 8, challengeAt = 20, bluff = 0.3f, takeChance = 0.8f, meldChance = 0.8f, sapawChance = 0.7f, noise = 6),
        "Kaylot" to AiStyle("Nervous", fightAt = 4, challengeAt = 7, takeChance = 0.5f, sapawChance = 0.5f, caution = 4),
        "Bogsie" to AiStyle("Bully", fightAt = 9, challengeAt = 16, bluff = 0.1f, burnFirst = true, pointWeight = 2),
        // Casino regulars
        "Dante" to AiStyle("Patient", fightAt = 6, challengeAt = 11, takeChance = 0.8f, meldChance = 0.5f, burnFirst = true, caution = 4),
        "Jolo" to AiStyle("Opportunist", fightAt = 8, challengeAt = 14, bluff = 0.15f, burnFirst = true, caution = 2),
        "Vic" to AiStyle("Calculator", fightAt = 7, challengeAt = 10, takeChance = 0.7f, sapawChance = 0.7f, synergyWeight = 5, caution = 5),
        "Tonyo" to AiStyle("Builder", fightAt = 6, challengeAt = 12, synergyWeight = 6),
        "Lea" to AiStyle("Defender", fightAt = 5, challengeAt = 13, takeChance = 0.6f, sapawChance = 0.6f, caution = 5),
        // VIPs (super hardcore table only)
        "Dominic" to AiStyle("VIP", fightAt = 8, challengeAt = 14, takeChance = 1f, synergyWeight = 6, caution = 6, pointWeight = 2, burnFirst = true),
        "Cassius" to AiStyle("VIP", fightAt = 7, challengeAt = 12, takeChance = 1f, synergyWeight = 7, caution = 7, pointWeight = 2, burnFirst = true),
        "Maximus" to AiStyle("VIP", fightAt = 8, challengeAt = 15, takeChance = 1f, synergyWeight = 6, caution = 5, pointWeight = 2, burnFirst = true),
        "Celeste" to AiStyle("VIP", fightAt = 7, challengeAt = 13, takeChance = 1f, synergyWeight = 7, caution = 6, pointWeight = 2, burnFirst = true),
        "Seraphina" to AiStyle("VIP", fightAt = 7, challengeAt = 13, takeChance = 1f, synergyWeight = 7, caution = 6, pointWeight = 2, burnFirst = true),
        "Isadora" to AiStyle("VIP", fightAt = 8, challengeAt = 14, takeChance = 1f, synergyWeight = 7, caution = 6, pointWeight = 2, burnFirst = true),
    )

    fun of(name: String): AiStyle = byName[name] ?: BALANCED

    /** The same character at a hard table: no bluffs, no random wobble, always takes and melds what it can, and keeps its cards safer. */
    fun hard(name: String): AiStyle {
        val s = of(name)
        return AiStyle(
            s.label, s.fightAt, s.challengeAt,
            bluff = 0f, takeChance = 1f, meldChance = 1f, sapawChance = 1f,
            burnFirst = s.burnFirst, pointWeight = s.pointWeight,
            synergyWeight = maxOf(s.synergyWeight, 5), caution = maxOf(s.caution, 4), noise = 0, fightNoMeld = true,
        )
    }
}

/**
 * The 500,000 bet table (China, Great Wall): sharper than a hard table, one step below super hardcore. It fights a little earlier,
 * accepts fights more readily, sapaws your melds first, keeps the safest dumps, lays down only ONE meld early in the round
 * and sometimes keeps a meld in hand instead of dropping it, aiming for a surprise Tongits.
 */
fun AiStyles.veryHard(name: String): AiStyle {
    val s = hard(name)
    return AiStyle(
        "Very Hard", s.fightAt + 1, s.challengeAt + 2,
        bluff = 0f, takeChance = 1f, meldChance = 0.75f, sapawChance = 1f,
        burnFirst = true, pointWeight = maxOf(s.pointWeight, 2),
        synergyWeight = maxOf(s.synergyWeight, 6), caution = maxOf(s.caution, 5), noise = 0, oneMeldEarly = true, fightNoMeld = true,
    )
}

/**
 * The 1,000,000 bet table: the same character, played as sharply as the AI can. Compared to a hard table it fights a little earlier,
 * accepts fights more readily (it counts your cards), stops you from fighting by sapawing your melds first, wants heavy cards gone
 * and keeps the safest dumps.
 */
fun AiStyles.superHard(name: String): AiStyle {
    val s = hard(name)
    return AiStyle(
        "Super Hardcore", s.fightAt + 2, s.challengeAt + 3,
        bluff = 0f, takeChance = 1f, meldChance = 1f, sapawChance = 1f,
        burnFirst = true, pointWeight = maxOf(s.pointWeight, 2),
        synergyWeight = maxOf(s.synergyWeight, 6), caution = maxOf(s.caution, 6), noise = 0, oneMeldEarly = true, smart = true, fightNoMeld = true,
    )
}

/**
 * The 50,000,000 bet table (Korea): everything the super hardcore AI does, and more. It guesses a rival's hand more sharply (it learns from
 * what they throw), counts how many unseen cards could still complete a meld before it throws a card, and will break up a combo it holds
 * to take the top discard when that leaves it with less deadwood. It also fights a little earlier and keeps its throws the safest of all.
 * Right after the deal it may lay down a first meld. After that it is never forced to answer a rival's meld, or to sapaw onto it with a
 * combo: it keeps its combos hidden in its hand (a surprise Tongits) instead of dropping them (e.g. it keeps 7-8-9 of spades in hand
 * when you lay 4-5-6 of spades). A loose card that is not part of a combo still sapaws onto the fitting meld as usual.
 * It also reads fights better than super hardcore: it only weighs the rivals who can really accept (a meld on the table or a secret
 * meld in hand), stops hiding combos when a rival with a light hand could call a fight it could not accept, and sheds its heaviest
 * cards first once the deck is nearly gone.
 */
fun AiStyles.supreme(name: String): AiStyle {
    val s = hard(name)
    return AiStyle(
        "Supreme Hardcore", s.fightAt + 3, s.challengeAt + 4,
        bluff = 0f, takeChance = 1f, meldChance = 1f, sapawChance = 1f,
        burnFirst = true, pointWeight = maxOf(s.pointWeight, 2),
        synergyWeight = maxOf(s.synergyWeight, 6), caution = maxOf(s.caution, 8), noise = 0, oneMeldEarly = true, smart = true, fightNoMeld = true, supreme = true, holdBack = true,
    )
}

/**
 * Returns ONE action at a time so the UI can animate each step and add
 * "thinking" delays between them.
 */
object TongitsAi {

    fun chooseAction(engine: TongitsEngine, index: Int, style: AiStyle = AiStyles.BALANCED, memory: TableMemory? = null): Action {
        val me = engine.players[index]
        return when (engine.phase) {
            Phase.DRAW -> chooseDraw(engine, me, style, memory)
            Phase.ACT -> if (style.smart && memory != null) chooseActSmart(engine, me, index, style, memory) else chooseAct(engine, me, index, style)
            Phase.GAME_OVER -> error("Game is over")
        }
    }

    /**
     * Fight response. We can't see the caller's hand, but we can see how many cards they still hold: a caller with many
     * cards left probably has a heavy hand, so a heavy hand of our own can still win. Challenge when our points are at or
     * below the fixed nerve limit OR below what we guess the caller holds (guess scaled by this player's nerve).
     */
    fun wantsToChallenge(me: PlayerState, style: AiStyle = AiStyles.BALANCED, caller: PlayerState? = null, callerEstimate: Int? = null): Boolean {
        val mine = me.handPoints()
        // Super hardcore: accept only when our hand beats a fair guess at theirs (public information only), or is just very light.
        if (style.smart && callerEstimate != null) return mine <= maxOf(callerEstimate, 3)
        if (mine <= style.challengeAt) return true
        if (caller == null) return false
        val nerve = (style.challengeAt / 14f).coerceIn(0.6f, 1.4f)
        val guess = caller.hand.size * 5 * nerve
        return mine <= guess
    }

    private fun roll(chance: Float) = chance >= 1f || Random.nextFloat() < chance

    private fun chooseDraw(engine: TongitsEngine, me: PlayerState, style: AiStyle, memory: TableMemory?): Action {
        if (me.canFight) {   // needs a meld on the table and not sapawed
            val v = me.handPoints()
            // We can't see their hands, only how many cards they hold: only fight when ours looks lighter than theirs (5 points a card).
            val rivals = engine.players.filter { it !== me }
            // Nobody else can accept (no meld on the table; supreme also counts a secret meld in hand), so the fight wins the round.
            // Supreme only weighs the rivals who can really accept: a rival who must fold cannot beat us.
            val threats = if (style.supreme) rivals.filter { it.canChallenge } else rivals.filter { it.melds.isNotEmpty() }
            if (style.fightNoMeld && threats.isEmpty()) return Action.CallFight
            val judged = if (style.supreme && threats.isNotEmpty()) threats else rivals
            val theirs = if (style.smart && memory != null) judged.minOf { if (style.supreme) memory.estimateHandPointsSharp(engine, me, it) else memory.estimateHandPoints(engine, me, it) } - 1
            else judged.minOf { it.hand.size * 5 }
            if (v < theirs && (v <= style.fightAt || (v <= style.fightAt + 6 && style.bluff > 0f && roll(style.bluff)))) return Action.CallFight
        }
        val top = engine.topDiscard
        if (top != null && roll(style.takeChance)) {
            // Super hardcore never breaks a combo it already holds to take a card.
            val locked: Set<Card> = if (style.smart) bestMelds(me.hand).flatten().toHashSet() else emptySet()
            val source = me.hand.filter { it !in locked }
            for (k in 2..3) {
                val using = source.combinations(k).firstOrNull { Meld.isValid(it + top) }
                if (using != null) return Action.TakeDiscard(using)
            }
            if (style.supreme) {
                // Supreme: also breaks a combo to take the card, but only when that leaves less deadwood than holding it.
                val base = deadwoodPoints(me.hand)
                var bestUsing: List<Card>? = null
                var bestLeft = base
                for (k in 2..3) for (using in me.hand.combinations(k)) {
                    if (!Meld.isValid(using + top)) continue
                    val left = deadwoodPoints(me.hand - using.toSet())
                    if (left < bestLeft) { bestLeft = left; bestUsing = using }
                }
                if (bestUsing != null) return Action.TakeDiscard(bestUsing)
            }
        }
        return Action.DrawStock
    }

    private fun chooseAct(engine: TongitsEngine, me: PlayerState, index: Int, style: AiStyle): Action {
        // 1. Expose the most valuable meld we hold (a hider only does it now and then).
        val best = (3..4).flatMap { k -> me.hand.combinations(k).filter { Meld.isValid(it) }.toList() }
            .maxByOrNull { m -> m.sumOf { it.points } }
        val holdBack = style.oneMeldEarly && me.melds.isNotEmpty() && engine.stock.size >= 10   // super hardcore: one meld only, early on
        val rushFirst = style.fightNoMeld && me.melds.isEmpty() && engine.players.withIndex().none { (i, p) -> i != index && p.melds.isNotEmpty() }
        if (best != null && !holdBack && (rushFirst || roll(style.meldChance))) return Action.MeldCards(best)

        // 2. Sapaw onto an exposed meld. A card that fits a meld cannot be dumped, so if nothing else
        //    is dumpable the sapaw is forced, whatever the player's taste.
        val canDump = me.hand.filter { !engine.mustSapaw(it) }
        if (canDump.isEmpty() || roll(style.sapawChance)) {
            val seats = engine.players.indices.toList()
            val order = if (style.burnFirst) seats.filter { it != index } + index else listOf(index) + seats.filter { it != index }
            for (card in me.hand) {
                for (p in order) {
                    for ((i, meld) in engine.players[p].melds.withIndex()) {
                        if (meld.canSapaw(card)) return Action.Sapaw(card, p, i)
                    }
                }
            }
        }

        // 3. Dump the card that helps us least. A joker completes combos in hand (it can't be laid down), so keep it unless it is the only card left to dump.
        val others = engine.players.withIndex().filter { it.index != index }.flatMap { (_, pl) -> pl.melds.flatMap { it.cards } }
        // A joker is wild and worth 15 to the opponents' melds, so keep it unless it is the only card left to dump.
        val pool = canDump.filter { !it.isJoker }.ifEmpty { canDump }.ifEmpty { me.hand }
        val card = pool.maxByOrNull { c ->
            c.points * style.pointWeight - style.synergyWeight * synergy(c, me.hand) - style.caution * danger(c, others) +
                (if (style.noise > 0) Random.nextInt(-style.noise, style.noise + 1) else 0)
        }!!
        return Action.Discard(card)
    }

    /**
     * Super hardcore turn. It keeps combos hidden in its hand (a hand made only of combos is Tongits, laid down or not), lays
     * down just one meld to be allowed to fight, and only drops that meld early if the deck is running low. Cards are thrown
     * by what the table has shown: the safest card first, never one a rival is probably waiting for.
     */
    private fun chooseActSmart(engine: TongitsEngine, me: PlayerState, index: Int, style: AiStyle, memory: TableMemory): Action {
        val combos = bestMelds(me.hand)
        val inCombos = combos.flatten().toHashSet()
        val loose = me.hand.filter { it !in inCombos }
        val layable = combos.filter { Meld.isValid(it) }
        val hasTable = me.melds.isNotEmpty()

        // Everything left is a combo: laying one down (or throwing a spare card) finishes with Tongits.
        if (loose.isEmpty()) {
            if (layable.isNotEmpty()) return Action.MeldCards(layable.first())
            val finisher = me.hand.firstOrNull { c -> !engine.mustSapaw(c) && deadwoodPoints(me.hand - c) == 0 }
            if (finisher != null) return Action.Discard(finisher)
        }

        // Planned surprise Tongits: with a meld already on the table the others stay hidden; without one, hold two or more
        // while the hand is close to done and the deck is not low.
        val rushFirst = style.fightNoMeld && !hasTable && engine.players.withIndex().none { (i, p) -> i != index && p.melds.isNotEmpty() }
        // Korea: a rival laying down a meld, or a chance to sapaw it, does not force a combo out of its hand. It keeps the combo hidden
        // (a surprise Tongits) unless the deck is low or a rival is close to going out.
        val rivalClose = engine.players.withIndex().any { (i, p) -> i != index && p.hand.size <= 3 }
        // Right after the deal (deck still nearly full) it may lay down a first meld; the holding starts after that.
        val opening = style.holdBack && !hasTable && engine.stock.size >= 13
        // ... and not while a rival with a meld on the table and a light hand can call a fight we could not accept (no meld, no secret meld).
        val fightThreat = engine.players.withIndex().any { (i, p) -> i != index && p.canFight && p.hand.size <= 5 }
        val patient = style.holdBack && !hasTable && engine.stock.size >= 8 && !rivalClose && (!fightThreat || hasSecretMeld(me.hand))
        val hold = layable.isNotEmpty() && !rushFirst && !opening && (hasTable || patient || (combos.size >= 2 && loose.size <= 3 && engine.stock.size >= 8))
        if (layable.isNotEmpty() && !hold) {
            return Action.MeldCards(layable.maxByOrNull { m -> m.sumOf { it.points } }!!)
        }

        // Sapaw only with loose cards, so a hidden combo is never broken up.
        val canDump = loose.filter { !engine.mustSapaw(it) }
        if (canDump.isEmpty() || roll(style.sapawChance)) {
            val seats = engine.players.indices.toList()
            val order = if (style.burnFirst) seats.filter { it != index } + index else listOf(index) + seats.filter { it != index }
            for (card in loose) {
                for (p in order) {
                    for ((i, meld) in engine.players[p].melds.withIndex()) {
                        if (meld.canSapaw(card)) return Action.Sapaw(card, p, i)
                    }
                }
            }
        }

        val others = engine.players.withIndex().filter { it.index != index }.flatMap { (_, pl) -> pl.melds.flatMap { it.cards } }
        val pool = canDump.filter { !it.isJoker }.ifEmpty { canDump }
            .ifEmpty { me.hand.filter { !engine.mustSapaw(it) } }.ifEmpty { me.hand }
        // Supreme also counts the unseen cards that could still turn a card into a meld, and keeps the ones with many outs.
        val unseenNow = if (style.supreme) memory.unseen(engine, me.hand) else emptyList()
        // Deck nearly gone: the lowest hand wins when it runs out, so supreme sheds its heaviest cards first.
        val endgame = if (style.supreme && engine.stock.size <= 5) 3 else 1
        val card = pool.maxByOrNull { c ->
            c.points * style.pointWeight * endgame - style.synergyWeight * synergy(c, me.hand) -
                style.caution * (danger(c, others) + memory.dangerOf(c, engine, index)) -
                (if (style.supreme) 2 * memory.outsFor(c, me.hand, unseenNow) else 0)
        }!!
        return Action.Discard(card)
    }

    private fun synergy(c: Card, hand: List<Card>): Int {
        val others = hand.filter { it != c }
        return others.count { it.rank == c.rank } +
            others.count { it.suit == c.suit && abs(it.rank.order - c.rank.order) in 1..2 }
    }

    /** How many cards on the opponents' melds are close to [c]: a card like that may be just what they are waiting for. */
    private fun danger(c: Card, onTable: List<Card>): Int =
        onTable.count { it.rank == c.rank || (it.suit == c.suit && abs(it.rank.order - c.rank.order) in 1..2) }
}

internal fun <T> List<T>.combinations(k: Int): Sequence<List<T>> {
    val src = this
    return sequence {
        if (k == 0) {
            yield(emptyList())
        } else {
            for (i in src.indices) {
                for (rest in src.drop(i + 1).combinations(k - 1)) {
                    yield(listOf(src[i]) + rest)
                }
            }
        }
    }
}
