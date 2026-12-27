package com.vclwrnz.tongitstv.ui

import com.vclwrnz.tongitstv.audio.SoundFx
import com.vclwrnz.tongitstv.game.Action
import com.vclwrnz.tongitstv.game.Card
import com.vclwrnz.tongitstv.game.GameResult
import com.vclwrnz.tongitstv.game.GameSession
import com.vclwrnz.tongitstv.game.Meld
import com.vclwrnz.tongitstv.game.PlayerState
import com.vclwrnz.tongitstv.game.Rank
import com.vclwrnz.tongitstv.game.ResultKind
import com.vclwrnz.tongitstv.game.Suit
import com.vclwrnz.tongitstv.game.TableUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Plays an online round through the SAME table screen as offline play. The server sends what happened (the deal, each move);
 * this turns those messages into the calls the table already understands (onDealt, onDrew, onMelded ...).
 *
 * Seats: the server numbers seats 0..2 with you somewhere; the screen always puts you at seat 0, so every seat number is
 * turned with `ui = (server - you) mod 3` (turn order is preserved).
 *
 * Face-down cards: the server never tells you an opponent's hidden card. Each one is shown as a numbered stand-in card
 * (a Card with phantom != 0). When the opponent later plays that card for real (melds, sapaws, discards it, or the round
 * ends) the stand-in is swapped for the real card, keeping the same sprite so the animation is unbroken.
 *
 * `players` (the same PlayerState objects the table's logic reads: your hand, every meld) are kept up to date here.
 */
internal class OnlineSession(
    private val link: OnlineLink,
    private val state: TableState,
    private val players: List<PlayerState>,
    private val ui: TableUi,
    private val scope: CoroutineScope,
    private val onProblem: (String, Boolean) -> Unit,
) : GameSession {
    private var pump: Job? = null
    private var firstRound = true
    private var phantomId = 0
    private var lastTaken: Card? = null
    private var cur = 0
    private var actId = 0
    private var clockJob: Job? = null
    private var clockMine = false        // the server says it is your turn
    private var clockEnd = 0L            // when your turn runs out, on THIS phone's clock

    private val you get() = link.you
    private fun uiSeat(server: Int) = ((server - you) % 3 + 3) % 3
    private fun srvSeat(ui: Int) = (ui + you) % 3

    override fun start(dealer: Int) {     // the server decides who deals; only the first round's deal is already waiting
        pump?.cancel()
        if (!firstRound) link.send(JSONObject().put("t", "next"))
        firstRound = false
        for (p in players) { p.hand.clear(); p.melds.clear(); p.burned = false }
        lastTaken = null
        pump = scope.launch { for (m in link.inbox) handle(m) }
        clockJob?.cancel()
        if (link.mode == "time") clockJob = scope.launch { while (true) { delay(100); tickClock() } }
    }

    /** Time Trial: the server's turn clock, shown as the table's clock (it plays for you at 0). */
    private fun syncClock(m: JSONObject) {
        if (link.mode != "time") return
        val v = m.optJSONObject("view") ?: return
        val left = v.optLong("leftMs", 0L)
        val mine = left > 0 && v.optInt("current", -1) == you
        if (mine && !clockMine) { state.clockTotal = left / 1000f; state.clockFrozen = 0f }
        clockMine = mine
        clockEnd = System.currentTimeMillis() + left
        if (mine) state.clockTotal = maxOf(state.clockTotal, left / 1000f)
    }

    private fun tickClock() {
        val s = state
        val show = clockMine && s.turn == s.human && s.revealed && !s.dealingNow && s.result == null && s.challenge == null
        if (show) { s.clockLeft = maxOf(0f, (clockEnd - System.currentTimeMillis()) / 1000f); s.clockOn = true } else s.clockOn = false
    }

    override fun stop() {
        pump?.cancel()
        clockJob?.cancel(); state.clockOn = false
        link.close()
        if (Online.link === link) Online.link = null
    }

    override suspend fun submit(action: Action): Boolean {
        val a = when (action) {
            is Action.DrawStock -> JSONObject().put("k", "draw")
            is Action.TakeDiscard -> JSONObject().put("k", "take").put("cards", codes(action.using))
            is Action.MeldCards -> JSONObject().put("k", "meld").put("cards", codes(action.cards))
            is Action.Sapaw -> JSONObject().put("k", "sapaw").put("card", code(action.card)).put("target", srvSeat(action.targetPlayer)).put("meld", action.meldIndex)
            is Action.Discard -> JSONObject().put("k", "discard").put("card", code(action.card))
            is Action.CallFight -> JSONObject().put("k", "fight")
        }
        link.send(JSONObject().put("t", "act").put("id", "a${++actId}").put("a", a))
        return true      // the server answers with the move (or an error); the table plays it when it arrives
    }

    private fun code(c: Card) = "${c.rank.name}:${c.suit.name}"
    private fun codes(cs: List<Card>) = JSONArray(cs.map { code(it) })
    private fun cardOf(s: String?): Card? = try {
        val (r, su) = s!!.split(":"); Card(Rank.valueOf(r), Suit.valueOf(su))
    } catch (_: Exception) { null }
    private fun phantom() = Card(Rank.ACE, Suit.SPADES, ++phantomId)

    private suspend fun handle(m: JSONObject) {
        when (m.optString("t")) {
            "start", "events" -> {
                val arr = m.optJSONArray("events") ?: return
                val resume = m.optBoolean("resume", false)
                if (resume && !beginReplay(arr)) return          // we were never behind: nothing to rebuild
                val sound = SoundFx.enabled
                if (resume) SoundFx.enabled = false              // a silent, fast replay
                try {
                    for (i in 0 until arr.length()) play(arr.getJSONObject(i))
                } finally {
                    if (resume) { state.fastForward = false; SoundFx.enabled = sound }
                }
                syncClock(m)
            }
            "over" -> {
                // The server paid the round: its numbers are the real ones (the table's own sums only drive the animation).
                val b = m.optJSONArray("bals")
                if (b != null && b.length() == 3) {
                    state.chips = b.optInt(srvSeat(0))
                    for (u in 1..2) state.oppChips[u] = b.optInt(srvSeat(u))
                }
            }
            "reconnecting" -> { }          // the reconnecting bar on screen shows this until we are back
            "reconnected" -> onProblem("Back online", false)
            "ask" -> {
                val caller = uiSeat(m.optInt("caller"))
                scope.launch {          // separate, so the table keeps playing events (the server may time the question out)
                    val yes = ui.askChallenge(caller)
                    link.send(JSONObject().put("t", "challenge").put("yes", yes))
                }
            }
            "error" -> onProblem(m.optString("msg", "Something went wrong"), false)
            "lost" -> onProblem(m.optString("msg", "Connection lost"), true)
        }
    }

    /**
     * Back after a dropped connection: the server sent the whole round again. The table is emptied and the round is played
     * through again with every wait skipped. Returns false if the round's result is already on the screen (nothing was missed).
     */
    private fun beginReplay(arr: JSONArray): Boolean {
        var over = false
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("k") == "gameover") over = true
        if (over && state.result != null) return false
        state.challenge?.complete(false)
        for (p in players) { p.hand.clear(); p.melds.clear(); p.burned = false }
        lastTaken = null; cur = 0
        state.reset()
        (ui as? TongitsTableUi)?.resetForReplay()
        state.fastForward = true
        return true
    }

    /** An opponent's hidden card turned out to be [card]: swap one of their stand-ins for it. */
    private fun reveal(seat: Int, card: Card) {
        if (seat == 0) return
        val h = players[seat].hand
        if (card in h) return
        val ph = h.firstOrNull { it.phantom != 0 } ?: return
        h.remove(ph); h.add(card)
        state.sprites.remove(ph)?.let { state.sprites[card] = it.copy(card = card) }
    }

    private suspend fun play(e: JSONObject) {
        val p = if (e.has("p")) uiSeat(e.optInt("p")) else -1
        when (e.optString("k")) {
            "dealt" -> {
                val c = cardOf(e.optString("card", "")) ?: phantom()
                players[p].hand.add(c)
                ui.onDealt(p, c)
            }
            "drew" -> {
                if (e.optBoolean("fromDiscard")) {
                    val c = cardOf(e.optString("card", "")) ?: return
                    lastTaken = c
                    ui.onDrew(p, c, true)             // goes straight into the meld that follows, so it isn't added to the hand
                } else {
                    val c = cardOf(e.optString("card", "")) ?: phantom()
                    players[p].hand.add(c)
                    ui.onDrew(p, c, false)
                }
            }
            "melded" -> {
                val arr = e.optJSONArray("cards") ?: return
                val cards = (0 until arr.length()).mapNotNull { cardOf(arr.getString(it)) }
                for (c in cards) { if (c != lastTaken) reveal(p, c); players[p].hand.remove(c) }
                lastTaken = null
                val meld = Meld(cards)
                players[p].melds.add(meld)
                ui.onMelded(p, meld)
            }
            "sapawed" -> {
                val c = cardOf(e.optString("card", "")) ?: return
                val target = uiSeat(e.optInt("target")); val idx = e.optInt("meld")
                reveal(p, c); players[p].hand.remove(c)
                val old = players[target].melds[idx]
                players[target].melds[idx] = Meld.of(old.cards + c)
                if (target != p) players[target].burned = true
                ui.onSapawed(p, target, idx, c)
            }
            "discarded" -> {
                val c = cardOf(e.optString("card", "")) ?: return
                reveal(p, c); players[p].hand.remove(c)
                ui.onDiscarded(p, c, e.optBoolean("toDeck"))
            }
            "fight" -> {
                state.challenge?.complete(false)       // the question timed out on the server: it counts as a fold
                val a = e.optJSONArray("challengers")
                val ch = if (a == null) emptyList() else (0 until a.length()).map { uiSeat(a.getInt(it)) }
                ui.onFightCalled(p, ch)
            }
            "turn" -> {
                players.getOrNull(cur)?.burned = false
                cur = p
                ui.onTurnChanged(p)
            }
            "gameover" -> {
                val r = e.getJSONObject("result")
                val hands = r.getJSONArray("hands")
                for (u in 1..2) {
                    val real = hands.getJSONArray(srvSeat(u)).let { a -> (0 until a.length()).mapNotNull { cardOf(a.getString(it)) } }
                    val missing = real.filter { c -> players[u].hand.none { it == c } }.toMutableList()
                    repeat(players[u].hand.count { it.phantom != 0 }) { missing.removeFirstOrNull()?.let { c -> reveal(u, c) } }
                }
                val pts = r.getJSONArray("points")
                fun seats(key: String): List<Int> = r.optJSONArray(key)?.let { a -> (0 until a.length()).map { uiSeat(a.getInt(it)) } } ?: emptyList()
                ui.onGameOver(
                    GameResult(
                        uiSeat(r.getInt("winner")), ResultKind.valueOf(r.getString("kind")),
                        List(3) { u -> pts.getInt(srvSeat(u)) }, seats("fighters"), seats("burned"),
                    ),
                )
            }
        }
    }
}
