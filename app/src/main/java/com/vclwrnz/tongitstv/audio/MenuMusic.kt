package com.vclwrnz.tongitstv.audio

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.fares.glass.R
import com.vclwrnz.tongitstv.game.GameSettings

/**
 * Quiet looping music (res/raw/menu_music.mp3) for the pages outside the game: the mode pick and the bet selection.
 * It fades in there, fades out when a table opens, and stays silent during play. Everything runs on the main thread.
 */
object MenuMusic {
    private const val VOLUME = 0.18f   // low on purpose, it sits under the voices and the card sounds

    private var appCtx: Context? = null
    private var player: MediaPlayer? = null
    private var ready = false
    private var wanted = false      // we are outside the game and music should be playing
    private var suspended = false   // the app is in the background
    private var level = 0f
    private var fade: ValueAnimator? = null

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        wanted = true
        if (suspended) return
        if (player == null) prepare() else if (ready) play()
    }

    /** A table is opening (or sound is off): fade out and pause. */
    fun stop() {
        wanted = false
        fadeTo(0f, 600) { try { player?.pause() } catch (_: Exception) {} }
    }

    fun suspend() {
        suspended = true
        fade?.cancel()
        try { player?.pause() } catch (_: Exception) {}
    }

    fun resume() {
        suspended = false
        if (!wanted) return
        if (player == null) prepare() else if (ready) play()
    }

    fun release() {
        wanted = false
        fade?.cancel()
        try { player?.release() } catch (_: Exception) {}
        player = null
        ready = false
        level = 0f
    }

    /** Re-applies the current fade level times the master volume (called when the settings slider moves). */
    fun applyVolume() {
        val v = level * GameSettings.masterVolume
        try { player?.setVolume(v, v) } catch (_: Exception) {}
    }

    private fun prepare() {
        val app = appCtx ?: return
        try {
            val afd = app.resources.openRawResourceFd(R.raw.menu_music)
            val mp = MediaPlayer()
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnPreparedListener { ready = true; if (wanted && !suspended) play() }
            mp.setOnErrorListener { _, _, _ -> release(); true }
            player = mp
            mp.prepareAsync()
        } catch (_: Exception) {
            player = null
        }
    }

    private fun play() {
        val p = player ?: return
        try { if (!p.isPlaying) p.start() } catch (_: Exception) { return }
        fadeTo(VOLUME, 1500)
    }

    private fun fadeTo(target: Float, ms: Long, done: (() -> Unit)? = null) {
        fade?.cancel()
        val a = ValueAnimator.ofFloat(level, target).setDuration(ms)
        a.addUpdateListener {
            level = it.animatedValue as Float
            applyVolume()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) { cancelled = true }
            override fun onAnimationEnd(animation: Animator) { if (!cancelled) done?.invoke() }
        })
        fade = a
        a.start()
    }
}
