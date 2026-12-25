package com.fares.glass.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.BiasAlignment
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.sys.NowPlaying
import kotlinx.coroutines.delay

object PlayerIdle {
    /** 0 = normal player, 1 = big cover with faded controls. */
    var progress by mutableFloatStateOf(0f)
    /** Where the small cover and names really are; the big ones start and land exactly there. */
    /** True while a song is really playing. A paused player never expands. */
    var live by mutableStateOf(false)
    /** With expanding switched off: 0 = above the dock, 1 = resting in the bottom left corner. */
    var rest by mutableFloatStateOf(0f)
    /** The "Expand cover art" switch in the Dock settings. */
    var enabled by mutableStateOf(true)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("player_expand", Context.MODE_PRIVATE)

    fun load(c: Context) {
        enabled = prefs(c).getBoolean("on", true)
    }

    fun toggle(c: Context) {
        enabled = !enabled
        prefs(c).edit().putBoolean("on", enabled).apply()
    }
    var art: LayoutCoordinates? = null
    var names: LayoutCoordinates? = null

    /** One curve for the dock and the player: quick start, long soft landing. */
    val curve = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    const val DURATION = 750
}

/** The last cover, kept while the player drops it for a moment between two songs. */
@Composable
private fun rememberCover(): ImageBitmap? {
    val art = NowPlaying.art
    // Compare a few pixels: players often resend the same cover as a new picture.
    val look = remember(art) {
        art?.asAndroidBitmap()?.let { b ->
            (1..4).flatMap { x -> (1..4).map { y -> b.getPixel(b.width * x / 5, b.height * y / 5) } }
        }
    }
    var cover by remember { mutableStateOf(art) }
    LaunchedEffect(look) { if (art != null) cover = art }
    return cover
}

/** A tiny, box-blurred copy of the cover: stretched over the screen it is very soft and costs almost nothing. */
private fun softCopy(art: ImageBitmap): ImageBitmap {
    val source = art.asAndroidBitmap()
    val cropH = (source.width * 9 / 16).coerceIn(1, source.height)
    val wide = Bitmap.createBitmap(source, 0, (source.height - cropH) / 2, source.width, cropH)
    val w = 96
    val h = 54
    val small = Bitmap.createScaledBitmap(wide, w, h, true).copy(Bitmap.Config.ARGB_8888, false)
    var pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    repeat(3) {
        for (horizontal in listOf(true, false)) {
            val from = pixels
            pixels = IntArray(w * h) { i ->
                var r = 0
                var g = 0
                var b = 0
                for (d in -5..5) {
                    val x = if (horizontal) (i % w + d).coerceIn(0, w - 1) else i % w
                    val y = if (horizontal) i / w else (i / w + d).coerceIn(0, h - 1)
                    val c = from[y * w + x]
                    r += c shr 16 and 255
                    g += c shr 8 and 255
                    b += c and 255
                }
                (255 shl 24) or (r / 11 shl 16) or (g / 11 shl 8) or (b / 11)
            }
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** While the player is expanded, the whole background is a soft blur of the cover. */
@Composable
fun HeroBackdrop() {
    val cover = rememberCover() ?: return
    val soft = remember(cover) { softCopy(cover) }
    val visible by remember { derivedStateOf { PlayerIdle.progress > 0.001f } }
    if (!visible) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = PlayerIdle.progress.coerceIn(0f, 1f) }) {
        Crossfade(soft, animationSpec = tween(1800), label = "heroBackdrop") {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
    }
}

@Composable
fun NowPlayingHero(expanded: Boolean) {
    val cover = rememberCover()
    // "Not playing" for a moment between two songs must not shrink the player.
    val context = LocalContext.current
    LaunchedEffect(Unit) { PlayerIdle.load(context) }
    LaunchedEffect(NowPlaying.playing, PlayerIdle.enabled) {
        if (!NowPlaying.playing) delay(1500)
        PlayerIdle.live = NowPlaying.playing
    }
    val target = if (expanded && PlayerIdle.live && PlayerIdle.enabled) 1f else 0f
    LaunchedEffect(target) {
        Animatable(PlayerIdle.progress).animateTo(target, tween(PlayerIdle.DURATION, easing = PlayerIdle.curve)) {
            PlayerIdle.progress = value
        }
    }

    val center by animateFloatAsState(
        if (SideLyrics.on && SideLyrics.showing) 0.28f else 0.5f, tween(PlayerIdle.DURATION, easing = PlayerIdle.curve), label = "heroSide",
    )
    val visible by remember { derivedStateOf { PlayerIdle.progress > 0.001f } }
    if (!visible) return

    var textWidth by remember { mutableIntStateOf(0) }
    var origin by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Where a part of the small player sits, measured inside this layer (not the whole window).
    fun spot(part: LayoutCoordinates?): Offset {
        val here = origin
        return if (here != null && part != null && here.isAttached && part.isAttached) here.localPositionOf(part, Offset.Zero) else Offset.Zero
    }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it }) {
        // Half the screen height, centred together with the names.
        val big = maxHeight * 0.5f
        val top = (maxHeight - big - 70.dp) / 2
        val width = constraints.maxWidth.toFloat()
        Box(
            Modifier
                .size(big)
                .graphicsLayer {
                    val p = PlayerIdle.progress
                    val scale = mix(48.dp.toPx() / big.toPx(), 1f, p)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    val from = spot(PlayerIdle.art)
                    translationX = mix(from.x, width * center - big.toPx() / 2, p)
                    translationY = mix(from.y, top.toPx(), p)
                    shape = RoundedCornerShape(mix(10.dp.toPx(), 14.dp.toPx(), p) / scale)
                    clip = true
                }
                .background(Color.White.copy(alpha = 0.15f)),
        ) {
            cover?.let { SceneWipe(it, false, Modifier.fillMaxSize(), fromRight = true) }
        }
        Column(
            Modifier
                .widthIn(max = 380.dp)
                .onSizeChanged { textWidth = it.width }
                .graphicsLayer {
                    val p = PlayerIdle.progress
                    val scale = mix(15f / 26f, 1f, p)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    val from = spot(PlayerIdle.names)
                    translationX = mix(from.x, width * center - textWidth / 2f, p)
                    translationY = mix(from.y, (top + big + 14.dp).toPx(), p)
                },
            horizontalAlignment = BiasAlignment.Horizontal(PlayerIdle.progress - 1f),
        ) {
            // A new song: the old names slide up and out while the new ones rise in.
            AnimatedContent(
                NowPlaying.title.ifBlank { "Now playing" } to NowPlaying.artist,
                transitionSpec = {
                    (slideInVertically(tween(500, delayMillis = 150)) { it / 2 } + fadeIn(tween(500, delayMillis = 150))) togetherWith
                        (slideOutVertically(tween(300)) { -it / 2 } + fadeOut(tween(250)))
                },
                label = "heroNames",
            ) { (title, artist) ->
                Column(horizontalAlignment = BiasAlignment.Horizontal(PlayerIdle.progress - 1f)) {
                    BasicText(
                        title,
                        style = txt(Color.White, 26.sp, FontWeight.SemiBold),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        artist,
                        style = txt(Color.White.copy(alpha = 0.75f), 20.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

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
