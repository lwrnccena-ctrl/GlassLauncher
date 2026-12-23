package com.fares.glass.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    val cover = remember(look) { art }
    val alpha by animateFloatAsState(
        if (allowed && NowPlaying.active && NowPlaying.playing && cover != null) 1f else 0f,
        tween(700), label = "albumHero",
    )
    if (alpha > 0f && cover != null) {
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
            SceneWipe(cover, false, Modifier.fillMaxSize())
            // Darker towards the bottom, so the controls and the dock stay readable.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)),
                ),
            )
        }
    }
}
