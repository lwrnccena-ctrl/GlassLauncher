package com.vclwrnz.tongitstv.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vclwrnz.tongitstv.BuildConfig
import com.vclwrnz.tongitstv.audio.SoundFx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Set once the opening loading screen has finished, so it only runs once per launch (not again when the screen is recreated). */
internal object Startup { @Volatile var loaded = false }

private const val MIN_MS = 1400f     // the bar never fills faster than this, so the screen never just flashes by
private const val MAX_MS = 6000L     // and a clip that never loads can't hold the game back
private val AceThresholds = floatArrayOf(0.02f, 0.33f, 0.66f, 0.999f)
private val AceInk = Color(0xFF111111)
private val AceRed = Color(0xFFC8302B)
private val SuitPaths = listOf(
    "M12 2C9 6 4 9 4 13a4 4 0 0 0 7 2.5C10.6 18 9.7 19.7 8 21h8c-1.7-1.3-2.6-3-3-5.5A4 4 0 0 0 20 13c0-4-5-7-8-11z",   // spade
    "M12 21C5 15 3 11.5 3 8.5A4.5 4.5 0 0 1 12 6.5 4.5 4.5 0 0 1 21 8.5C21 11.5 19 15 12 21z",                          // heart
    "M12 2l7 10-7 10-7-10z",                                                                                          // diamond
    "M11 14h2l1.5 7h-5z",                                                                                             // club stem (the three circles are drawn)
)

/**
 * The opening screen: pure black (AMOLED), the wordmark, a thin gold line and four aces under it. The line follows the REAL loading
 * (bet photos, avatars, the emoji font and the recorded sounds are prepared here), and each ace lights up as the line passes it.
 */
@Composable
internal fun LoadingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var shown by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        var assets by mutableStateOf(0f)
        val start = SystemClock.uptimeMillis()
        val job = launch(Dispatchers.IO) {
            val avatars = ctx.assets.list("avatars")?.toList() ?: emptyList()
            val spots = SPOTS.values.map { it.file }.distinct()
            val total = (avatars.size + spots.size + 2).toFloat()
            var n = 0
            for (f in avatars) { preloadAvatar(ctx, f); n++; assets = n / total }
            for (f in spots) { preloadSpot(ctx, f); n++; assets = n / total }
            EmojiFonts.get(ctx); n++; assets = n / total
            CardArt.prewarm(); n++; assets = n / total   // every card picture, loaded now, so nothing is made during a game
        }
        while (true) {
            val elapsed = SystemClock.uptimeMillis() - start
            val sTotal = SoundFx.soundsTotal
            val sounds = if (sTotal == 0) 1f else (SoundFx.soundsLoaded.toFloat() / sTotal).coerceAtMost(1f)
            val real = if (elapsed > MAX_MS) 1f else 0.8f * assets + 0.2f * sounds
            val t = (elapsed / MIN_MS).coerceAtMost(1f)
            shown = minOf(real, t)
            if (real >= 0.999f && t >= 1f) break
            delay(16)
        }
        shown = 1f
        job.cancelAndJoin()
        Startup.loaded = true
        onDone()
    }
    val status = when {
        shown < 0.33f -> "Shuffling the deck"
        shown < 0.66f -> "Dealing the cards"
        shown < 0.999f -> "Setting the table"
        else -> "Ready"
    }
    LoadingLook(shown, status, "${(shown * 100).toInt()}%", Modifier.fillMaxSize())
}

/**
 * The opening screen's picture, shared with the CONNECTING screen so both look the same: pure black over the whole screen,
 * the wordmark, a status line, a thin gold bar and the four aces. [shown] 0..1 fills the bar and lights the aces;
 * [right] is the text at the right end of the status line (the percentage); [footer] is an optional hint under the aces.
 */
@Composable
internal fun LoadingLook(shown: Float, status: String, right: String, modifier: Modifier = Modifier, footer: String? = null) {
    BoxWithConstraints(modifier.background(Color(0xFF000000))) {
        val scale = minOf(maxWidth.value / 1920f, maxHeight.value / 1080f)
        Box(
            Modifier.align(Alignment.Center).requiredSize(1920.dp, 1080.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
        ) {
            Txt("LWRNZ", 168f, Gold, FontWeight.Black, serif = true, spacing = 24f, center = true, modifier = at(0f, 360f, 1920f).padding(start = 24.dp))
            Txt("CASINO", 30f, Color(0xFFE9E2D0), FontWeight.Medium, spacing = 18.6f, center = true, modifier = at(0f, 590f, 1920f).padding(start = 19.dp))
            Row(at(700f, 850f, 520f), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt(status, 24f, Color(0xFFA39A85), FontWeight.Normal)
                Txt(right, 24f, Color(0xFFA39A85), FontWeight.Normal)
            }
            Box(at(700f, 892f, 520f, 4f).background(Color(0xFF26211A)))
            Box(at(700f, 892f, 520f * shown.coerceIn(0f, 1f), 4f).background(Gold))
            Row(at(874f, 922f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (i in 0..3) LoadAce(i, shown >= AceThresholds[i])
            }
            if (footer != null) Txt(footer, 26f, Color(0xFFA39A85), FontWeight.Medium, center = true, modifier = at(0f, 1000f, 1920f))
            Txt("v${BuildConfig.VERSION_NAME}", 20f, Color(0xFF8C8472), FontWeight.Normal, modifier = at(96f, 990f))
        }
    }
}

/** One small ace card (spades, hearts, diamonds, clubs): dim until the line reaches it, then it lifts a little, settles and stays bright. */
@Composable
private fun LoadAce(suit: Int, lit: Boolean) {
    val a by animateFloatAsState(if (lit) 1f else 0.35f, tween(350), label = "aceAlpha")
    val lift = remember { Animatable(0f) }
    LaunchedEffect(lit) {
        if (lit) {
            lift.animateTo(-6f, tween(160, easing = FastOutSlowInEasing))
            lift.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        }
    }
    val ink = if (suit == 1 || suit == 2) AceRed else AceInk
    val path = remember(suit) { PathParser().parsePathString(SuitPaths[suit]).toPath() }
    Box(
        Modifier.size(34.dp, 48.dp)
            .graphicsLayer { this.alpha = a; translationY = lift.value * density }
            .clip(RoundedCornerShape(5.dp)).background(Color(0xFFF4F0E6))
    ) {
        Txt("A", 12f, ink, FontWeight.Black, serif = true, modifier = Modifier.offset(5.dp, 3.dp))
        Canvas(Modifier.offset(9.dp, 21.dp).size(17.dp)) {
            withTransform({ scale(size.width / 24f, size.height / 24f, Offset.Zero) }) {
                drawPath(path, ink)
                if (suit == 3) {
                    drawCircle(ink, 4.3f, Offset(12f, 7.5f))
                    drawCircle(ink, 4.3f, Offset(7f, 14f))
                    drawCircle(ink, 4.3f, Offset(17f, 14f))
                }
            }
        }
    }
}
