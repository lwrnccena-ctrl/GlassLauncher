package com.fares.glass

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.File

/** Plays one voice message without opening any screen. Call only from the UI thread. */
object FamilyVoice {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var current: String? = null
    private var changed: ((Boolean) -> Unit)? = null

    /** Starts this message, or stops it if it is the one playing. */
    fun toggle(c: Context, mxc: String, onChange: (Boolean) -> Unit) {
        val same = current == mxc
        stop()
        if (same) return
        current = mxc
        changed = onChange
        onChange(true)
        Thread {
            val result = runCatching {
                val file = File(c.cacheDir, "family_voice_" + mxc.hashCode())
                if (!file.exists()) {
                    val part = File(file.path + ".part")
                    FamilyChat.download(c, mxc, part)
                    check(part.renameTo(file))
                }
                file
            }
            main.post {
                // Stopped or replaced while it was downloading.
                if (changed !== onChange) return@post
                runCatching {
                    val file = result.getOrThrow()
                    player = MediaPlayer().apply {
                        setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                        setDataSource(file.path)
                        setOnCompletionListener { stop() }
                        prepare()
                        start()
                    }
                }.onFailure {
                    Toast.makeText(c, "Couldn't play that voice message", Toast.LENGTH_SHORT).show()
                    stop()
                }
            }
        }.start()
    }

    fun isPlaying(mxc: String) = current == mxc

    /** How far this message has played, 0 to 1. */
    fun progress(mxc: String): Float {
        val p = player ?: return 0f
        if (current != mxc || p.duration <= 0) return 0f
        return (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f)
    }

    fun stop() {
        player?.release()
        player = null
        current = null
        val tell = changed
        changed = null
        tell?.invoke(false)
    }
}
