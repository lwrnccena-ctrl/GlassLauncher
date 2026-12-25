package com.fares.glass.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.fares.glass.data.AppEntry
import com.fares.glass.sys.MemoryBoost
import com.fares.glass.sys.Screenshots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The card is this share of the screen, in the same shape as the TV. */
private const val CARD = 0.68f
private val CardRadius = 24.dp
private val LabelH = 44.dp

// Where a card sits, by how many places it is from the selected one.
// Negative = newer (waits on the right), positive = older (stacked on the left).
private val StackD = floatArrayOf(-2f, -1f, 0f, 1f, 2f, 3f)
private val StackX = floatArrayOf(1.40f, 0.714f, 0f, -0.156f, -0.205f, -0.227f)
private val StackS = floatArrayOf(1f, 1f, 1f, 0.92f, 0.86f, 0.82f)
private val StackA = floatArrayOf(1f, 1f, 1f, 1f, 1f, 0f)
private val StackName = floatArrayOf(1f, 1f, 1f, 0f, 0f, 0f)

private val Glide = spring<Float>(dampingRatio = 1f, stiffness = 220f)

private fun pose(values: FloatArray, d: Float): Float {
    if (d <= StackD.first()) return values.first()
    for (i in 1 until StackD.size) {
        if (d <= StackD[i]) {
            return values[i - 1] + (values[i] - values[i - 1]) * (d - StackD[i - 1]) / (StackD[i] - StackD[i - 1])
        }
    }
    return values.last()
}

/**
 * The recent apps screen, like the iPhone app switcher. All movement is read only while drawing,
 * so animating it never rebuilds the screen. progress: 0 = closed, 1 = open.
 */
@Composable
fun RecentsSwitcher(
    items: List<AppEntry>,
    selected: Int,
    progress: () -> Float,
    onClosed: (AppEntry) -> Unit,
    fallback: @Composable (AppEntry) -> Unit,
) {
    val opening = RecentsMotion.opening
    // While an app opens, the cards stay where they are (opening it moves it to the front of the list).
    val memory = remember { object { var items = items } }
    if (opening == null) memory.items = items
    val shown = memory.items

    val scroll = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        if (DockSettings.anim == 0 || progress() < 0.1f) scroll.snapTo(selected.toFloat())
        else scroll.animateTo(selected.toFloat(), Glide)
    }
    // 1 = the chosen card fills the screen.
    val open = animateFloatAsState(if (opening != null) 1f else 0f, RecentsMotion.spec(360), label = "openCard")

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.5f * progress().coerceIn(0f, 1f))) },
    ) {
        val screenW = maxWidth
        val screenH = maxHeight
        shown.forEachIndexed { i, entry ->
            if (i >= selected - 3 && i <= selected + 4) key(entry.pkg) {
                SwitcherCard(
                    entry = entry,
                    index = i,
                    scroll = { scroll.value },
                    progress = progress,
                    open = { open.value },
                    opened = opening == entry.pkg,
                    closing = Recents.closing == entry.pkg,
                    screenW = screenW,
                    screenH = screenH,
                    onGone = { onClosed(entry) },
                    fallback = fallback,
                )
            }
        }
        if (shown.isEmpty()) {
            BasicText(
                "No Recent Apps",
                Modifier.align(Alignment.Center).graphicsLayer { alpha = progress() },
                style = txt(Color.White, 20.sp, FontWeight.SemiBold),
            )
        }
        RamPill(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .zIndex(1f)
                .graphicsLayer { alpha = progress() * (1f - open.value) },
        )
    }
}

@Composable
private fun SwitcherCard(
    entry: AppEntry,
    index: Int,
    scroll: () -> Float,
    progress: () -> Float,
    open: () -> Float,
    opened: Boolean,
    closing: Boolean,
    screenW: Dp,
    screenH: Dp,
    onGone: () -> Unit,
    fallback: @Composable (AppEntry) -> Unit,
) {
    val context = LocalContext.current
    val cardW = screenW * CARD
    val cardH = screenH * CARD

    // The card's own place in the stack: it glides over when a newer card is closed.
    val slot = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index) {
        if (DockSettings.anim == 0) slot.snapTo(index.toFloat()) else slot.animateTo(index.toFloat(), Glide)
    }
    val lift = remember { Animatable(0f) }
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(closing) {
        if (closing) {
            lift.animateTo(1f, tween(if (DockSettings.anim == 0) 0 else 320, easing = FastOutSlowInEasing))
            gone()
        }
    }

    var picture by remember { mutableStateOf(Screenshots.peek(entry.pkg)) }
    var looked by remember { mutableStateOf(picture != null) }
    val version = Screenshots.version
    LaunchedEffect(version) {
        picture = Screenshots.load(entry.pkg) ?: picture
        looked = true
    }
    val icon by produceState<ImageBitmap?>(null, entry.pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(entry.pkg)
                val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                drawable.setBounds(0, 0, 96, 96)
                drawable.draw(Canvas(bitmap))
                bitmap.asImageBitmap()
            }.getOrNull()
        }
    }

    // Newer cards are drawn on top of older ones.
    Box(Modifier.fillMaxSize().zIndex(-index.toFloat()), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .requiredSize(cardW, cardH + LabelH)
                .graphicsLayer {
                    val d = slot.value - scroll()
                    val enter = progress()
                    val t = if (opened) open() else 0f
                    val others = if (opened) 0f else open()
                    val rest = pose(StackS, d)
                    val full = screenW.toPx() / cardW.toPx()
                    val scale = rest + (full - rest) * t
                    // The pivot is the middle of the picture, so scaling never shifts it.
                    transformOrigin = TransformOrigin(0.5f, (LabelH.toPx() + cardH.toPx() / 2f) / size.height)
                    scaleX = scale
                    scaleY = scale
                    // The whole stack slides in from the left edge to the middle.
                    translationX = (pose(StackX, d) - (1f - enter)) * screenW.toPx() * (1f - t)
                    translationY = screenH.toPx() * 0.018f * (1f - t) - LabelH.toPx() / 2f -
                        lift.value * screenH.toPx()
                    alpha = (pose(StackA, d) * (enter * 2.5f).coerceAtMost(1f) * (1f - others) * (1f - lift.value)).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
        ) {
            Row(
                Modifier
                    .height(LabelH)
                    .padding(start = 6.dp)
                    .graphicsLayer { alpha = 1f - (if (opened) open() else 0f) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icon?.let { Image(it, null, Modifier.size(28.dp).clip(RoundedCornerShape(7.dp))) }
                Spacer(Modifier.width(10.dp))
                BasicText(
                    entry.label,
                    Modifier.graphicsLayer { alpha = pose(StackName, slot.value - scroll()) },
                    style = txt(Color.White, 17.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .padding(top = LabelH)
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = if (opened) open() else 0f
                        shape = RoundedCornerShape(CardRadius.toPx() * (1f - t))
                        clip = true
                        shadowElevation = 24.dp.toPx() * (1f - t)
                    }
                    .background(Color(0xFF17171C)),
                contentAlignment = Alignment.Center,
            ) {
                val shot = picture
                if (shot != null) {
                    Image(
                        shot, entry.label, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium,
                    )
                } else if (looked) {
                    // No picture yet (or the app blocks screenshots): show its tile.
                    Box(
                        Modifier
                            .requiredSize(Metrics.TileW, Metrics.TileH)
                            .graphicsLayer {
                                scaleX = 2.2f
                                scaleY = 2.2f
                            },
                    ) { fallback(entry) }
                }
            }
        }
    }
}

@Composable
private fun RamPill(modifier: Modifier) {
    val context = LocalContext.current
    var ram by remember { mutableStateOf(MemoryBoost.read(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            ram = MemoryBoost.read(context)
        }
    }
    Row(
        modifier
            .background(Color(0xD91E1E26), CircleShape)
            .padding(horizontal = 18.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            "RAM available: ${MemoryBoost.mb(ram.availBytes)} of ${MemoryBoost.gb(ram.totalBytes)}",
            style = txt(Color.White, 14.sp, FontWeight.SemiBold),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(60.dp).height(6.dp).background(Color.White.copy(alpha = 0.25f), CircleShape)) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(1f - ram.usedFraction)
                    .background(Color(0xFF30D158), CircleShape),
            )
        }
    }
}
