package com.vclwrnz.tongitstv.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.content.Context
import com.fares.glass.R
import com.vclwrnz.tongitstv.game.GameSettings
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Card sounds (deal, draw, my turn, opponent's turn, select, drop meld, sapaw, dump, fight, opponent fight, fold) are your recorded clips in res/raw; the rest are synthesized here. */
object SoundFx {
    private const val SR = 22050
    var enabled = true

    /** Master volume times the SFX slider (both 0..1, from the settings page). */
    private val vol: Float get() = GameSettings.masterVolume * GameSettings.sfxVolume

    private fun n(ms: Int) = SR * ms / 1000

    // ---- recorded clips (res/raw), played with a SoundPool so they can overlap
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val loaded = CopyOnWriteArraySet<Int>()
    @Volatile private var pendingId = -1   // a clip asked for before it finished loading (the first deal)

    private var appCtx: Context? = null
    private var voice: MediaPlayer? = null

    /** How many of the recorded clips have finished loading (the loading screen shows this). */
    val soundsLoaded: Int get() = loaded.size
    val soundsTotal: Int get() = ids.size

    fun init(ctx: Context) {
        if (pool != null) return
        appCtx = ctx.applicationContext
        val p = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            ).build()
        p.setOnLoadCompleteListener { sp, id, status ->
            if (status == 0) {
                loaded.add(id)
                if (pendingId == id) { pendingId = -1; val v = vol; sp.play(id, v, v, 1, 0, 1f) }
            }
        }
        val app = ctx.applicationContext
        ids["dealing"] = p.load(app, R.raw.dealingcards, 1)
        ids["myturn"] = p.load(app, R.raw.myturns, 1)
        ids["select"] = p.load(app, R.raw.selectingcards, 1)
        ids["dropmeld"] = p.load(app, R.raw.dropmeld, 1)
        ids["sapaw"] = p.load(app, R.raw.sapaw, 1)
        ids["dump"] = p.load(app, R.raw.dump, 1)
        ids["draw"] = p.load(app, R.raw.draw, 1)
        ids["oppturn"] = p.load(app, R.raw.opponentsturn, 1)
        ids["fight"] = p.load(app, R.raw.fight, 1)
        ids["oppfight"] = p.load(app, R.raw.opponentfight, 1)
        ids["fold"] = p.load(app, R.raw.fold, 1)
        // Elisabeth's voice lines (res/raw/voice_<clip>.ogg): played with her speech card, see mascotVoice()
        ids["v_hello"] = p.load(app, R.raw.voice_hello, 1)
        ids["v_lets_play"] = p.load(app, R.raw.voice_lets_play, 1)
        ids["v_how_is_your_day"] = p.load(app, R.raw.voice_how_is_your_day, 1)
        ids["v_good_luck"] = p.load(app, R.raw.voice_good_luck, 1)
        ids["v_welcome_back"] = p.load(app, R.raw.voice_welcome_back, 1)
        ids["v_nice_to_meet_you"] = p.load(app, R.raw.voice_nice_to_meet_you, 1)
        pool = p
    }

    private fun sample(name: String) {
        if (!enabled) return
        val p = pool ?: return
        val id = ids[name] ?: return
        if (id in loaded) { val v = vol; p.play(id, v, v, 1, 0, 1f) } else pendingId = id
    }

    @Volatile private var voiceStream = 0

    /** Elisabeth says the line of a talking clip (hello, lets_play, how_is_your_day, welcome_back, good_luck, nice_to_meet_you). Clips without a voice file stay silent. */
    fun mascotVoice(clip: String) {
        if (!enabled) return
        val p = pool ?: return
        val id = ids["v_$clip"] ?: return
        if (id !in loaded) return            // not loaded yet: skip, a late voice would not match her mouth
        stopMascotVoice()
        val v = vol
        voiceStream = p.play(id, v, v, 2, 0, 1f)
    }

    /** Cuts her voice off (she was tapped into another clip, or she left the screen). */
    fun stopMascotVoice() {
        val p = pool
        if (p != null && voiceStream != 0) { try { p.stop(voiceStream) } catch (_: Exception) {} }
        voiceStream = 0
    }

    private fun sine(freq: Float, ms: Int, vol: Float, decay: Float): FloatArray =
        FloatArray(n(ms)) { i -> (sin(2.0 * PI * freq * i / SR) * vol * exp(-decay * i.toDouble() / n(ms))).toFloat() }

    private fun noise(ms: Int, vol: Float, decay: Float, smooth: Float): FloatArray {
        val r = Random(7)
        var y = 0f
        return FloatArray(n(ms)) { i ->
            y += smooth * ((r.nextFloat() * 2f - 1f) - y)
            (y * vol * exp(-decay * i.toDouble() / n(ms))).toFloat()
        }
    }

    private fun mix(vararg parts: Pair<Int, FloatArray>): ShortArray {
        val len = parts.maxOf { n(it.first) + it.second.size }
        val out = FloatArray(len)
        parts.forEach { (at, s) -> val o = n(at); for (i in s.indices) out[o + i] += s[i] }
        return ShortArray(len) { (out[it].coerceIn(-1f, 1f) * 32000f).toInt().toShort() }
    }

    private val dealClip by lazy { mix(0 to noise(90, 0.8f, 6f, 0.3f)) }
    private val drawClip by lazy { mix(0 to noise(120, 0.7f, 4f, 0.25f)) }
    private val flipClip by lazy { mix(0 to sine(1500f, 30, 0.4f, 8f), 0 to noise(25, 0.5f, 8f, 0.6f)) }
    private val discardClip by lazy { mix(0 to noise(70, 0.9f, 7f, 0.5f), 0 to sine(150f, 90, 0.7f, 6f)) }
    private val meldClip by lazy { mix(0 to sine(784f, 260, 0.4f, 5f), 70 to sine(1175f, 300, 0.35f, 5f)) }
    private val clickClip by lazy { mix(0 to sine(900f, 25, 0.35f, 6f)) }
        private val winClip by lazy {
        mix(0 to sine(523f, 260, 0.45f, 4f), 130 to sine(659f, 260, 0.45f, 4f), 260 to sine(784f, 260, 0.45f, 4f), 390 to sine(1047f, 600, 0.5f, 3f))
    }
    private val loseClip by lazy {
        mix(0 to sine(392f, 300, 0.4f, 4f), 220 to sine(330f, 300, 0.4f, 4f), 440 to sine(262f, 600, 0.45f, 3f))
    }

    private fun play(buf: ShortArray) {
        if (!enabled) return
        try {
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SR)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buf.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            t.setVolume(vol)
            t.write(buf, 0, buf.size)
            t.setNotificationMarkerPosition(buf.size - 1)
            t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(track: AudioTrack) { track.release() }
                override fun onPeriodicNotification(track: AudioTrack) {}
            })
            t.play()
        } catch (e: Exception) {
            // Sound is optional: never crash the game because of audio.
        }
    }

    fun dealing() = sample("dealing")
    fun myTurn() = sample("myturn")
    fun select() = sample("select")
    fun dropMeld() = sample("dropmeld")
    fun sapaw() = sample("sapaw")
    fun dump() = sample("dump")
    fun deal() = play(dealClip)
    fun draw() = sample("draw")
    fun opponentTurn() = sample("oppturn")
    fun flip() = play(flipClip)
    fun discard() = play(discardClip)
    fun meld() = play(meldClip)
    fun click() = play(clickClip)
    /** Your own FIGHT call (your recorded clip). */
    fun fight() = sample("fight")
    /** An opponent calls FIGHT (your recorded clip). */
    fun opponentFight() = sample("oppfight")
    /** Someone folds to a fight (your recorded clip). */
    fun fold() = sample("fold")
    fun win() = playLong(R.raw.win)
    fun lose() = playLong(R.raw.lose)

    /** Your recorded win / lose clips are several seconds long, so they play through MediaPlayer. */
    private fun playLong(res: Int) {
        if (!enabled) return
        val c = appCtx ?: run { play(if (res == R.raw.win) winClip else loseClip); return }
        try {
            voice?.release()
            val mp = MediaPlayer.create(c, res) ?: return
            mp.setOnCompletionListener { it.release(); if (voice === it) voice = null }
            voice = mp
            mp.setVolume(vol, vol)
            mp.start()
        } catch (e: Exception) {
            play(if (res == R.raw.win) winClip else loseClip)
        }
    }

    /** Stops a still-playing win / lose clip (called when the next round starts). */
    fun stopResult() { try { voice?.release() } catch (_: Exception) {}; voice = null }
}
