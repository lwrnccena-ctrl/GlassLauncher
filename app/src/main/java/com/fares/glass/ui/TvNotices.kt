package com.fares.glass.ui

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fares.glass.sys.Notice
import com.fares.glass.sys.Notices
import kotlinx.coroutines.delay

/**
 * Messages on the TV screen of the living-room wallpaper, when no lyrics are on it: notifications from other apps
 * and the "Glass has an update" message. They stay strictly inside the TV screen (the same rectangle the lyrics use,
 * [TvScreen]), so they never touch the lamp, the plant, the books or the frame.
 */
@Composable
fun TvNotices(modifier: Modifier = Modifier, blurAmount: Float = 0f) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            Notices.prune(now)
            delay(1000)
        }
    }
    val shown = Notices.items.filter { now < it.postedAt + it.ttlMs }.take(3)
    if (shown.isEmpty() || Notices.lyricsShowing) return

    BoxWithConstraints(modifier) {
        val tv = TvScreen.bounds(constraints.maxWidth, constraints.maxHeight)
        val density = LocalDensity.current
        // Android 7-11 can't blur live: a soft copy of the cards is made and faded in over them.
        val layer = rememberGraphicsLayer()
        var soft by remember { mutableStateOf<ImageBitmap?>(null) }
        val blurred = Build.VERSION.SDK_INT < 31 && blurAmount > 0.01f
        LaunchedEffect(blurred, shown.map { it.id }) {
            if (!blurred) { soft = null; return@LaunchedEffect }
            suspend fun snap() {
                runCatching {
                    val shot = layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                    soft = withContext(Dispatchers.Default) { soften(shot).asImageBitmap() }
                }.onFailure { if (it is CancellationException) throw it }
            }
            snap()
            // Again once a card that just arrived has finished sliding in.
            delay(600)
            snap()
        }
        Box(
            Modifier
                .offset { IntOffset(tv.left, tv.top) }
                .size(with(density) { tv.width().toDp() }, with(density) { tv.height().toDp() })
                .then(
                    if (Build.VERSION.SDK_INT >= 31 && blurAmount > 0.01f) {
                        Modifier.blur(14.dp * blurAmount, BlurredEdgeTreatment.Unbounded)
                    } else Modifier,
                )
                .graphicsLayer { alpha = 1f - 0.3f * blurAmount }
                .clipToBounds(),
        ) {
            Box(
                Modifier.fillMaxSize()
                    // Never quite zero, so the cards keep being recorded for the next copy.
                    .graphicsLayer { alpha = if (soft == null) 1f else (1f - blurAmount).coerceAtLeast(0.004f) }
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    shown.forEach { n ->
                        androidx.compose.runtime.key(n.id) { NoticeCard(n, now, shown.size) }
                    }
                }
            }
            soft?.let {
                Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = blurAmount }, contentScale = ContentScale.FillBounds)
            }
        }
    }
}

/** A cheap blur that keeps transparency: shrink in halves, then grow back in halves. */
private fun soften(source: Bitmap): Bitmap {
    var b = source
    val sizes = mutableListOf<Pair<Int, Int>>()
    repeat(3) {
        sizes.add(b.width to b.height)
        b = Bitmap.createScaledBitmap(b, maxOf(1, b.width / 2), maxOf(1, b.height / 2), true)
    }
    for ((w, h) in sizes.asReversed()) b = Bitmap.createScaledBitmap(b, w, h, true)
    return b
}

@Composable
private fun NoticeCard(n: Notice, now: Long, count: Int) {
    val context = LocalContext.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 260f)) }
    // It fades a moment before it leaves.
    val leaving = n.postedAt + n.ttlMs - now < 1500L
    val fade by animateFloatAsState(if (leaving) 0f else 1f, tween(600), label = "noticeFade")
    val shape = RoundedCornerShape(14.dp)
    val tint = if (n.isUpdate) {
        Brush.horizontalGradient(listOf(Color(0xFFE91E4F).copy(alpha = 0.55f), Color(0xFFFF5A1F).copy(alpha = 0.55f), Color(0xFFFFB033).copy(alpha = 0.55f)))
    } else {
        Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.34f)))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f) * fade
                translationY = (1f - appear.value) * -18.dp.toPx()
            }
            .clip(shape)
            .background(tint)
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .pointerInput(n.id) {
                detectTapGestures {
                    if (!n.isUpdate) Notices.remove(n.id)
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (n.icon != null) {
            Image(n.icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                n.app.uppercase(),
                style = txt(Color.White.copy(alpha = 0.7f), 9.sp, FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (n.title.isNotEmpty()) {
                BasicText(
                    n.title,
                    style = txt(Color.White, 13.sp, FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (n.text.isNotEmpty()) {
                BasicText(
                    n.text,
                    style = txt(Color.White.copy(alpha = 0.85f), 11.sp, FontWeight.Medium),
                    maxLines = if (count > 2) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
