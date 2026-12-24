package com.fares.glass

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.VideoView
import java.io.File

/** Plays a family video or voice message full screen. Back returns to what was on before. */
class FamilyPlayerActivity : Activity() {
    private var player: VideoView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val name = intent.getStringExtra("name").orEmpty()
        val voice = intent.getBooleanExtra("voice", false)
        val mxc = intent.getStringExtra("media").orEmpty()
        val video = VideoView(this)
        val label = TextView(this).apply {
            text = "Loading..."
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            addView(label, FrameLayout.LayoutParams(-1, -1))
        })
        player = video
        video.setOnPreparedListener {
            label.text = if (voice) "Voice message from $name\nPress the red button to reply" else ""
            video.start()
        }
        video.setOnCompletionListener { if (!voice) finish() }
        video.setOnErrorListener { _, _, _ ->
            label.text = "This TV can't play that file. Press Back."
            true
        }
        val app = applicationContext
        Thread {
            val result = runCatching {
                val file = File(app.cacheDir, "family_media")
                FamilyChat.download(app, mxc, file)
                file
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result.fold({ video.setVideoPath(it.absolutePath) }, { label.text = "Couldn't download. Press Back." })
            }
        }.start()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_PROG_RED) return super.onKeyDown(keyCode, event)
        player?.stopPlayback()
        val name = intent.getStringExtra("name").orEmpty()
        val what = if (intent.getBooleanExtra("voice", false)) "Voice message" else "Video"
        startActivity(Intent(this, FamilyReplyActivity::class.java).putExtra("message", "$name: $what"))
        finish()
        return true
    }
}
