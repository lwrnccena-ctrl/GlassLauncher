package com.fares.glass.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import com.fares.glass.sys.NowPlaying

/**
 * The cover of the playing song as a full screen wallpaper. A new song wipes in like the
 * Ambient Minecraft scenes; pausing or stopping fades back to the normal wallpaper.
 */
@Composable
fun AlbumHero(allowed: Boolean) {
    val art = NowPlaying.art
    // Players often resend the same cover as a new picture: compare a few pixels, so it wipes once per cover.
    val look = remember(art) {
        art?.asAndroidBitmap()?.let { b ->
            (1..4).flatMap { x -> (1..4).map { y -> b.getPixel(b.width * x / 5, b.height * y / 5) } }
        }
    }
    // Between two songs players often drop the cover or report "not playing" for a moment. Keep the last
    // cover and wait a little before leaving, so the wipe has the old picture to start from.
    var cover by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(look) { if (art != null) cover = art }
    val wanted = NowPlaying.active && NowPlaying.playing
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(wanted) {
        if (!wanted) delay(2500)
        showing = wanted
    }
    val alpha by animateFloatAsState(
        if (allowed && showing && cover != null) 1f else 0f,
        tween(700), label = "albumHero",
    )
    val picture = cover
    // Stays composed while hidden, so it still knows the previous cover.
    if (picture != null) {
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
            SceneWipe(picture, false, Modifier.fillMaxSize(), fromRight = true)
            // Darker towards the bottom, so the controls and the dock stay readable.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)),
                ),
            )
        }
    }
}
