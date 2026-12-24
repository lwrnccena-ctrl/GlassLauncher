package com.fares.glass.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.fares.glass.sys.NowPlaying

/** Lyrics on the right half of the other wallpapers, turned on and off from the playback controls. */
object SideLyrics {
    var on by mutableStateOf(false)
        private set
    private var loaded = false

    /** True while lyric lines are really on screen. */
    var showing by mutableStateOf(false)
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        on = context.getSharedPreferences("glass_side_lyrics", Context.MODE_PRIVATE).getBoolean("on", false)
    }

    fun toggle(context: Context) {
        on = !on
        context.getSharedPreferences("glass_side_lyrics", Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
    }

    @Composable
    fun Panel(backdrop: Backdrop) {
        val context = LocalContext.current
        remember { load(context); true }
        if (!on || !NowPlaying.active) return
        var found by remember { mutableStateOf(false) }
        val alpha by animateFloatAsState(if (found) 1f else 0f, tween(600), label = "sideLyrics")
        // A tiny copy stretched back up is a soft blur that works on every Android version.
        val art = NowPlaying.art
        val soft: ImageBitmap? = remember(art) {
            art?.asAndroidBitmap()?.let { b ->
                val h = (b.width * 9 / 16).coerceIn(1, b.height)
                val wide = Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
                Bitmap.createScaledBitmap(wide, 32, 18, true).asImageBitmap()
            }
        }
        val source = (if (NowPlaying.playing) soft else null) ?: backdrop.frosted
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().graphicsLayer {
                    // The expanded player brings its own blurred cover.
                    this.alpha = alpha * (1f - PlayerIdle.progress).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            ) {
                val whole = IntSize(size.width.toInt(), size.height.toInt())
                if (source != null) drawImage(source, dstOffset = IntOffset.Zero, dstSize = whole, filterQuality = FilterQuality.Medium)
                drawRect(Color.Black.copy(alpha = 0.38f))
                // Only the right half, fading in softly from the middle.
                drawRect(Brush.horizontalGradient(0.40f to Color.Transparent, 0.60f to Color.Black), blendMode = BlendMode.DstIn)
            }
            TvLyrics(
                Modifier.fillMaxSize(),
                area = { w, h ->
                    android.graphics.Rect((w * 0.56f).toInt(), (h * 0.17f).toInt(), (w * 0.95f).toInt(), (h * 0.70f).toInt())
                },
                onShowing = { found = it; showing = it },
            )
        }
    }
}
