package com.fares.glass.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fares.glass.gfx.DepthSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

    /** One title's picture, kept still with no details. The clock and the other widgets stay. */
    var still by mutableStateOf<ImageBitmap?>(null)
        private set

    private fun stillFile(c: Context) = java.io.File(c.filesDir, "hero_still.jpg")

    /** Saves [picture] so it outlives the daily hero cache, then shows it. Call [showStill] on the main thread. */
    fun saveStill(c: Context, picture: ImageBitmap): Boolean = runCatching {
        stillFile(c).outputStream().use { picture.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
    }.getOrDefault(false)

    fun showStill(c: Context, picture: ImageBitmap) {
        VideoSettings.set(c, false)
        SlideSettings.set(c, false)
        DepthSettings.set(c, false)
        row = null
        still = picture
        prefs(c).edit().remove("row").putBoolean("still", true).apply()
    }

    private fun prefs(c: Context) = c.getSharedPreferences("glass_hero_wallpaper", Context.MODE_PRIVATE)

    fun load(c: Context) {
        row = prefs(c).getString("row", null)
        still = if (prefs(c).getBoolean("still", false))
            android.graphics.BitmapFactory.decodeFile(stillFile(c).path)?.asImageBitmap() else null
    }

    fun set(c: Context, name: String) {
        // These draw instead of the wallpaper, so they are switched off.
        VideoSettings.set(c, false)
        SlideSettings.set(c, false)
        DepthSettings.set(c, false)
        still = null
        row = name
        prefs(c).edit().remove("still").putString("row", name).apply()
    }

    /** Called when any other wallpaper is chosen. The widgets come back as they were set before. */
    fun off(c: Context) {
        row = null
        still = null
        prefs(c).edit().remove("row").remove("still").apply()
    }
}

private class Slide(val movie: ForYou.Movie, val image: ImageBitmap)

private const val HOLD_MS = 12_000L

/** [textAlpha] lets the details leave with the home screen header while apps or cards scroll over. */
@Composable
fun HeroWallpaperScene(textAlpha: () -> Float) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val name = HeroWallpaper.row ?: return
    var current by remember(name) { mutableStateOf<Slide?>(null) }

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
            current = Slide(movie, image)
            delay(HOLD_MS)
            // Nothing changes while another app or a dialog is in front.
            while (!view.hasWindowFocus()) delay(1000)
        }
    }

    // The same change as the card hero: a soft crossfade while the picture settles, then the details rise in.
    val words = remember { Animatable(0f) }
    LaunchedEffect(current) {
        words.snapTo(0f)
        if (current == null) return@LaunchedEffect
        delay(80)
        words.animateTo(1f, tween(350))
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(current, animationSpec = tween(550, easing = FastOutSlowInEasing), label = "heroWallpaper") { slide ->
            if (slide != null) {
                val zoom = remember { Animatable(1.07f) }
                LaunchedEffect(Unit) { zoom.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) }
                Image(slide.image, null, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
                    contentScale = ContentScale.Crop)
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.65f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        current?.let {
            MovieDetails(it.movie, false, Modifier.graphicsLayer {
                alpha = words.value * textAlpha()
                translationY = (1f - words.value) * 14.dp.toPx()
            })
        }
    }
}
