package com.vclwrnz.tongitstv.game

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.roundToInt

/** Ranks, by total wins. */
enum class PlayerRank(val title: String, val minWins: Int) {
    ROOKIE("ROOKIE", 0), REGULAR("REGULAR", 25), HIGH_ROLLER("HIGH ROLLER", 75), SHARK("SHARK", 200), LEGEND("LEGEND", 500)
}

/**
 * Your profile (saved between launches): username, picture, games played, wins, best win streak, rank and the time you have
 * spent in the game. Games are counted from the update that added the profile. Time counts while the app is on screen.
 */
object Profile {
    const val DEFAULT_NAME = "You"
    const val MAX_NAME = 14

    private var prefs: SharedPreferences? = null
    private var dir: File? = null

    var username by mutableStateOf(DEFAULT_NAME)
        private set
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    var games by mutableStateOf(0)
        private set
    var wins by mutableStateOf(0)
        private set
    var bestStreak by mutableStateOf(0)
        private set

    private var streak = 0
    private var playMs = 0L
    private var startedAt = 0L

    val losses: Int get() = games - wins
    /** Whole percent of games won (0 with no games). */
    val winRate: Int get() = if (games == 0) 0 else (wins * 100f / games).roundToInt()
    val rank: PlayerRank get() = PlayerRank.values().last { wins >= it.minWins }
    val nextRank: PlayerRank? get() = PlayerRank.values().firstOrNull { it.minWins > wins }
    /** How far you are from your rank to the next one, 0..1 (1 at the top rank). */
    val rankProgress: Float
        get() {
            val n = nextRank ?: return 1f
            val r = rank
            return ((wins - r.minWins).toFloat() / (n.minWins - r.minWins)).coerceIn(0f, 1f)
        }

    fun load(ctx: Context) {
        val app = ctx.applicationContext
        val p = app.getSharedPreferences("tongits", Context.MODE_PRIVATE)
        prefs = p
        dir = app.filesDir
        OnlineAccount.load(app)
        username = (p.getString("pf_name", DEFAULT_NAME) ?: DEFAULT_NAME).ifBlank { DEFAULT_NAME }
        games = p.getInt("pf_games", 0)
        wins = p.getInt("pf_wins", 0)
        bestStreak = p.getInt("pf_best", 0)
        streak = p.getInt("pf_streak", 0)
        playMs = p.getLong("pf_ms", 0L)
        picture = try {
            val f = File(app.filesDir, "profile.jpg")
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        } catch (_: Exception) { null }
    }

    /** A round finished: [won] is true when you won it. */
    fun recordGame(won: Boolean) {
        games++
        if (won) { wins++; streak++; if (streak > bestStreak) bestStreak = streak } else streak = 0
        prefs?.edit()?.putInt("pf_games", games)?.putInt("pf_wins", wins)?.putInt("pf_best", bestStreak)?.putInt("pf_streak", streak)?.apply()
    }

    fun setName(v: String) {
        val n = v.trim().take(MAX_NAME)
        username = if (n.isEmpty()) DEFAULT_NAME else n
        prefs?.edit()?.putString("pf_name", username)?.apply()
    }

    /** Takes the picked photo, crops the middle square, shrinks it to 256x256 and keeps it. Returns false if it could not be read. */
    fun setPicture(ctx: Context, uri: Uri): Boolean {
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return false
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val out = Bitmap.createScaledBitmap(square, 256, 256, true)
            File(dir ?: ctx.applicationContext.filesDir, "profile.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            picture = out.asImageBitmap()
            true
        } catch (_: Exception) { false }
    }

    /** A small (96x96) copy of your picture as base64 JPEG, sent to the other players online; null if you have no picture. */
    fun pictureForOnline(): String? {
        val src = picture ?: return null
        return try {
            val small = Bitmap.createScaledBitmap(src.asAndroidBitmap(), 96, 96, true)
            val bos = java.io.ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 70, bos)
            android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
        } catch (_: Exception) { null }
    }

    fun onResume() { startedAt = SystemClock.elapsedRealtime() }

    fun onPause() {
        if (startedAt > 0L) {
            playMs += SystemClock.elapsedRealtime() - startedAt
            startedAt = 0L
            prefs?.edit()?.putLong("pf_ms", playMs)?.apply()
        }
    }

    /** Total time in the game, including the session that is running now ([now] is SystemClock.elapsedRealtime()). */
    fun totalMs(now: Long): Long = playMs + (if (startedAt > 0L) now - startedAt else 0L)

    fun formatTime(ms: Long): String {
        val m = ms / 60000L
        return "${m / 1440L}d ${(m % 1440L) / 60L}h ${m % 60L}m"
    }
}

/**
 * Your ONLINE account: chips and stats, kept apart from the offline balance and the offline profile. The server is the one that
 * knows them (it keeps them in its database); this is the copy the phone last heard, so the profile can show it any time.
 */
object OnlineAccount {
    const val START = 1000

    private var prefs: SharedPreferences? = null

    var chips by mutableStateOf(START)
        private set
    var games by mutableStateOf(0)
        private set
    var wins by mutableStateOf(0)
        private set
    var bestStreak by mutableStateOf(0)
        private set
    var streak by mutableStateOf(0)
        private set

    val losses: Int get() = games - wins
    val winRate: Int get() = if (games == 0) 0 else (wins * 100f / games).roundToInt()
    val rank: PlayerRank get() = PlayerRank.values().last { wins >= it.minWins }
    val nextRank: PlayerRank? get() = PlayerRank.values().firstOrNull { it.minWins > wins }
    val rankProgress: Float
        get() {
            val n = nextRank ?: return 1f
            val r = rank
            return ((wins - r.minWins).toFloat() / (n.minWins - r.minWins)).coerceIn(0f, 1f)
        }

    fun load(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences("tongits", Context.MODE_PRIVATE)
        prefs = p
        chips = p.getInt("on_chips", START)
        games = p.getInt("on_games", 0)
        wins = p.getInt("on_wins", 0)
        bestStreak = p.getInt("on_best", 0)
        streak = p.getInt("on_streak", 0)
    }

    /** The server told us the numbers (when you connect and after every round). */
    fun update(newChips: Int, newGames: Int, newWins: Int, newStreak: Int, newBest: Int) {
        chips = newChips; games = newGames; wins = newWins; streak = newStreak; bestStreak = newBest
        prefs?.edit()?.putInt("on_chips", chips)?.putInt("on_games", games)?.putInt("on_wins", wins)?.putInt("on_best", bestStreak)?.putInt("on_streak", streak)?.apply()
    }
}
