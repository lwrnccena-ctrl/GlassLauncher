package com.fares.glass

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private class Channel(val name: String, val url: String)

class IptvActivity : Activity(), Player.Listener {
    private val prefs by lazy { getSharedPreferences("iptv", Context.MODE_PRIVATE) }
    private val cache by lazy { File(filesDir, "iptv.m3u") }
    private lateinit var root: FrameLayout
    private lateinit var surface: SurfaceView
    private lateinit var list: ListView
    private var channels: List<Channel> = emptyList()
    private var current = -1
    private var player: ExoPlayer? = null
    private var triedHls = false
    private var loads = 0
    private var note: Toast? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        surface = SurfaceView(this)
        surface.keepScreenOn = true
        list = ListView(this)
        list.setBackgroundColor(0xCC101418.toInt())
        list.setOnItemClickListener { _, _, pos, _ -> if (pos == 0) askUrl() else open(pos - 1) }
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(list, FrameLayout.LayoutParams((360 * resources.displayMetrics.density).toInt(), -1))
        setContentView(root)
        show(emptyList())
        load()
    }

    override fun onStart() {
        super.onStart()
        player = ExoPlayer.Builder(this).build().also {
            it.setAudioAttributes(AudioAttributes.DEFAULT, true)
            it.addListener(this)
            it.setVideoSurfaceView(surface)
        }
        if (current >= 0) play(current)
    }

    override fun onStop() {
        player?.release()
        player = null
        super.onStop()
    }

    private fun load() {
        val url = prefs.getString("url", "").orEmpty()
        if (url.isEmpty()) { askUrl(); return }
        val id = ++loads
        thread {
            if (cache.exists()) {
                val old = runCatching { parse(cache) }.getOrDefault(emptyList())
                runOnUiThread { if (id == loads) show(old) }
            }
            val found = runCatching {
                val tmp = File(filesDir, "iptv.tmp")
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                parse(tmp).also { if (it.isNotEmpty() && id == loads) tmp.renameTo(cache) }
            }.getOrDefault(emptyList())
            runOnUiThread {
                if (id != loads || isDestroyed) return@runOnUiThread
                if (found.isEmpty()) toast("Couldn't load playlist")
                else if (found.map { it.url } != channels.map { it.url }) show(found)
            }
        }
    }

    private fun parse(file: File): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        file.useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("#EXTINF")) {
                    name = line.substring(line.indexOf(',', line.lastIndexOf('"') + 1) + 1).trim()
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    name?.let { out.add(Channel(it, line)) }
                    name = null
                }
            }
        }
        return out
    }

    private fun show(found: List<Channel>) {
        val playing = channels.getOrNull(current)?.url ?: prefs.getString("last", null)
        channels = found
        current = found.indexOfFirst { it.url == playing }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
            listOf("⚙ Change playlist") + found.map { it.name })
        list.setSelection(current + 1)
        list.requestFocus()
        if (current >= 0 && player?.currentMediaItem == null) play(current)
    }

    private fun askUrl() {
        val box = EditText(this)
        box.setSingleLine()
        box.hint = "http://…/playlist.m3u"
        box.setText(prefs.getString("url", ""))
        AlertDialog.Builder(this).setTitle("M3U playlist link").setView(box)
            .setPositiveButton("Load") { _, _ ->
                prefs.edit().putString("url", box.text.toString().trim()).remove("last").apply()
                cache.delete()
                current = -1
                player?.stop()
                player?.clearMediaItems()
                show(emptyList())
                load()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun open(i: Int) {
        list.visibility = View.GONE
        play(i)
    }

    private fun play(i: Int) {
        if (channels.isEmpty()) return
        current = i.mod(channels.size)
        triedHls = false
        val ch = channels[current]
        prefs.edit().putString("last", ch.url).apply()
        start(MediaItem.fromUri(ch.url))
        toast(ch.name)
    }

    private fun start(item: MediaItem) {
        val p = player ?: return
        p.setMediaItem(item)
        p.prepare()
        p.playWhenReady = true
    }

    override fun onPlayerError(error: PlaybackException) {
        val ch = channels.getOrNull(current) ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player?.seekToDefaultPosition()
            player?.prepare()
        } else if (!triedHls) {
            // Some links are HLS without ending in .m3u8
            triedHls = true
            start(MediaItem.Builder().setUri(ch.url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
        } else {
            toast("Can't play ${ch.name}")
        }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width == 0 || videoSize.height == 0) return
        val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        var w = root.width
        var h = (w / ratio).toInt()
        if (h > root.height) { h = root.height; w = (h * ratio).toInt() }
        surface.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val hidden = list.visibility != View.VISIBLE
        val key = event.keyCode
        val step = when {
            key == KeyEvent.KEYCODE_CHANNEL_UP || (hidden && key == KeyEvent.KEYCODE_DPAD_UP) -> 1
            key == KeyEvent.KEYCODE_CHANNEL_DOWN || (hidden && key == KeyEvent.KEYCODE_DPAD_DOWN) -> -1
            else -> 0
        }
        if (step != 0) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) play(current + step)
            return true
        }
        if (hidden && (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER ||
                key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_BACK)) {
            if (event.action == KeyEvent.ACTION_UP) {
                list.visibility = View.VISIBLE
                list.setSelection(current + 1)
                list.requestFocus()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun toast(msg: String) {
        note?.cancel()
        note = Toast.makeText(this, msg, Toast.LENGTH_SHORT).also { it.show() }
    }
}
