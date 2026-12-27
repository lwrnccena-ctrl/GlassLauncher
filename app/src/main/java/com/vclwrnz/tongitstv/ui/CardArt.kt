package com.vclwrnz.tongitstv.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vclwrnz.tongitstv.game.Card
import com.vclwrnz.tongitstv.game.Rank
import com.vclwrnz.tongitstv.game.Suit

/**
 * The cards are ready-made PNG pictures (app/src/main/assets/cards: rank_suit.png for every face, back_<bet>.png for every bet,
 * joker_*_blank.png for a joker that stands in for another card). Each one is loaded once, on the loading screen, and kept here;
 * during a game a card is only a picture copied to the screen.
 */
internal object CardArt {
    private var assets: android.content.res.AssetManager? = null
    private val cache = HashMap<String, ImageBitmap>()
    private val STAKES = intArrayOf(100, 200, 1000, 5000, 10000, 100000, 500000, 1000000, 50000000)

    fun init(ctx: Context) { assets = ctx.applicationContext.assets }

    private fun load(name: String, dir: String = "cards"): ImageBitmap? {
        val key = "$dir/$name"
        synchronized(this) { cache[key]?.let { return it } }
        val bmp = try { assets?.open("$dir/$name")?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() } } catch (_: Throwable) { null } ?: return null
        return synchronized(this) { cache.getOrPut(key) { bmp } }
    }

    /** The green felt of the table (gradient, woven texture, stitches, faint casino name) as one picture, or null if it is missing. */
    fun felt(): ImageBitmap? = load("felt.png", "table")

    /** A card face. [blank] is the joker without its JOKER letters (the game writes the card it stands for on top). */
    fun face(card: Card, blank: Boolean = false): ImageBitmap? =
        load("${card.rank.name.lowercase()}_${card.suit.name.lowercase()}${if (blank && card.isJoker) "_blank" else ""}.png")

    /** The back for a bet (any bet without its own picture gets the 1,000,000 one). */
    fun back(stake: Int): ImageBitmap? = load("back_$stake.png") ?: load("back_1000000.png")

    /** Loads every picture now (the loading screen calls this), so nothing is decoded during a game. */
    fun prewarm() {
        felt()
        for (s in STAKES) back(s)
        for (suit in Suit.values()) for (rank in Rank.values()) {
            val joker = rank == Rank.JOKER
            if (!joker || suit == Suit.SPADES || suit == Suit.HEARTS) { face(Card(rank, suit)); if (joker) face(Card(rank, suit), blank = true) }
        }
    }
}
