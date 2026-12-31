package com.fares.glass.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fares.glass.gfx.DepthSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Set as wallpaper" on a movie or anime row: the full screen hero of that row, one title after another.
 * While it is on, the clock, greeting, verse, music, lyrics and TV alerts are locked off (see Features).
 */
object HeroWallpaper {
    /** The row in use ("Top Movies" or "Trending Anime"), or null while a normal wallpaper is showing. */
    var row by mutableStateOf<String?>(null)
        private set
    val on get() = row != null

    private fun prefs(c: Context) = c.getSharedPreferences("glass_hero_wallpaper", Context.MODE_PRIVATE)

    fun load(c: Context) {
        row = prefs(c).getString("row", null)
    }

    fun set(c: Context, name: String) {
        // These draw instead of the wallpaper, so they are switched off.
        VideoSettings.set(c, false)
        SlideSettings.set(c, false)
        DepthSettings.set(c, false)
        row = name
        prefs(c).edit().putString("row", name).apply()
    }

    /** Called when any other wallpaper is chosen. The widgets come back as they were set before. */
    fun off(c: Context) {
        row = null
        prefs(c).edit().remove("row").apply()
    }
}

private class Slide(val movie: ForYou.Movie, val image: ImageBitmap) {
    val reveal = Animatable(0f)
}

private const val HOLD_MS = 12_000L
private const val WIPE_MS = 1100

/** [textAlpha] lets the details leave with the home screen header while apps or cards scroll over. */
@Composable
fun HeroWallpaperScene(textAlpha: () -> Float) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val name = HeroWallpaper.row ?: return
    var under by remember(name) { mutableStateOf<Slide?>(null) }
    var over by remember(name) { mutableStateOf<Slide?>(null) }

    LaunchedEffect(name) {
        ForYou.restore(context)
        var next = 0
        while (true) {
            val list = if (name == "Trending Anime") ForYou.anime else ForYou.movies
            if (list.isEmpty()) { delay(1000); continue }
            val movie = list[next % list.size]
            next = (next + 1) % list.size
            val image = withContext(Dispatchers.IO) { HeroPictures.load(context, movie.art) }
            if (image == null) { delay(1000); continue }
            under = over
            val slide = Slide(movie, image)
            over = slide
            delay(HOLD_MS)
            // Nothing changes while another app or a dialog is in front.
            while (!view.hasWindowFocus()) delay(1000)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        under?.let { key(it) { SlideView(it, textAlpha) } }
        over?.let { key(it) { SlideView(it, textAlpha) } }
    }
}

/** One title. It comes in with a slanted wipe from the right while the picture drifts closer. */
@Composable
private fun SlideView(slide: Slide, textAlpha: () -> Float) {
    val zoom = remember { Animatable(1f) }
    val words = remember { Animatable(0f) }
    val path = remember { Path() }
    LaunchedEffect(slide) {
        launch { zoom.animateTo(1.09f, tween((HOLD_MS + WIPE_MS).toInt(), easing = LinearEasing)) }
        launch { delay(WIPE_MS * 2L / 3); words.animateTo(1f, tween(500)) }
        slide.reveal.animateTo(1f, tween(WIPE_MS, easing = CubicBezierEasing(0.7f, 0f, 0.2f, 1f)))
    }
    Box(Modifier.fillMaxSize().drawWithContent {
        val p = slide.reveal.value
        if (p >= 1f) {
            drawContent()
        } else {
            val slant = size.width * 0.18f
            val edge = size.width - p * (size.width + slant)
            path.reset()
            path.moveTo(edge + slant, 0f)
            path.lineTo(size.width, 0f)
            path.lineTo(size.width, size.height)
            path.lineTo(edge, size.height)
            path.close()
            clipPath(path) { this@drawWithContent.drawContent() }
        }
    }) {
        Image(slide.image, null, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
            contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.65f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        MovieDetails(slide.movie, false, Modifier.graphicsLayer {
            alpha = words.value * textAlpha()
            translationY = (1f - words.value) * 18.dp.toPx()
        })
    }
}
