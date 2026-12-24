package com.fares.glass.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntSize
import com.fares.glass.sys.NowPlaying
import kotlinx.coroutines.delay

object PlayerIdle {
    var stamp by mutableIntStateOf(0)
        private set
    /** 0 = normal player, 1 = big cover with faded controls. */
    var progress by mutableFloatStateOf(0f)
    /** Top-left corner of the small cover, in screen pixels. */
    var anchor by mutableStateOf(Offset.Zero)

    fun poke() { stamp++ }
}

/** A blurred copy of the cover behind the big player, so the sharp cover stands out. */
@Composable
fun HeroBackdrop() {
    val art = NowPlaying.art ?: return
    val soft = remember(art) { Bitmap.createScaledBitmap(art.asAndroidBitmap(), 24, 24, true).asImageBitmap() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = PlayerIdle.progress.coerceIn(0f, 1f) }) {
        drawImage(soft, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
        drawRect(Color.Black.copy(alpha = 0.4f))
    }
}

@Composable
fun NowPlayingHero(eligible: Boolean, bottomLimit: Dp) {
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(PlayerIdle.stamp, eligible) {
        idle = false
        if (eligible) {
            delay(5000)
            idle = true
        }
    }
    val p by animateFloatAsState(if (idle && eligible) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 110f, visibilityThreshold = 0.001f), label = "hero")
    LaunchedEffect(p) { PlayerIdle.progress = p }

    val config = LocalConfiguration.current
    val center by animateFloatAsState(
        if (SideLyrics.on && SideLyrics.showing) 0.28f else 0.5f, tween(600), label = "heroSide",
    )
    if (p <= 0.001f) return

    val top = 56.dp
    // About half the screen height, but never into the dock.
    val big = minOf(config.screenHeightDp.dp * 0.5f, bottomLimit - top - 76.dp)
    var textWidth by remember { mutableIntStateOf(0) }
    fun mix(a: Float, b: Float) = a + (b - a) * p

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .size(big)
                .graphicsLayer {
                    val scale = mix(48.dp.toPx() / big.toPx(), 1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = mix(PlayerIdle.anchor.x, config.screenWidthDp.dp.toPx() * center - big.toPx() / 2)
                    translationY = mix(PlayerIdle.anchor.y, top.toPx())
                    shape = RoundedCornerShape(14.dp.toPx() / scale.coerceAtLeast(0.5f))
                    clip = true
                }
                .background(Color.White.copy(alpha = 0.15f)),
        ) {
            NowPlaying.art?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(
            Modifier
                .widthIn(max = 380.dp)
                .onSizeChanged { textWidth = it.width }
                .graphicsLayer {
                    val scale = mix(15f / 26f, 1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = mix(PlayerIdle.anchor.x + 60.dp.toPx(), config.screenWidthDp.dp.toPx() * center - textWidth / 2f)
                    translationY = mix(PlayerIdle.anchor.y + 4.dp.toPx(), (top + big + 14.dp).toPx())
                },
            horizontalAlignment = if (p > 0.5f) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            BasicText(
                NowPlaying.title.ifBlank { "Now playing" },
                style = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                NowPlaying.artist,
                style = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 20.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val BUBBLE = "M8 6H40A6 6 0 0 1 46 12V32A6 6 0 0 1 40 38H24L14 46V38H8A6 6 0 0 1 2 32V12A6 6 0 0 1 8 6Z"
private const val QUOTES = "M14 18a4.5 4.5 0 1 1 8.5 2c-1 4-3.5 7-7 9l-1.5-2c2.5-1.5 4-3 4.5-5a4.5 4.5 0 0 1-4.5-4Z" +
    "M27 18a4.5 4.5 0 1 1 8.5 2c-1 4-3.5 7-7 9l-1.5-2c2.5-1.5 4-3 4.5-5a4.5 4.5 0 0 1-4.5-4Z"

private fun icon(name: String) = ImageVector.Builder(name, 24.dp, 24.dp, 48f, 48f)

/** Lyrics off: an outlined speech bubble with quote marks. */
val LyricsOffIcon: ImageVector = icon("lyricsOff")
    .addPath(addPathNodes(BUBBLE), stroke = SolidColor(Color.White), strokeLineWidth = 3f, strokeLineJoin = StrokeJoin.Round)
    .addPath(addPathNodes(QUOTES), fill = SolidColor(Color.White))
    .build()

/** Lyrics on: a solid bubble with the quote marks cut out. */
val LyricsOnIcon: ImageVector = icon("lyricsOn")
    .addPath(addPathNodes(BUBBLE + QUOTES), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.White))
    .build()
