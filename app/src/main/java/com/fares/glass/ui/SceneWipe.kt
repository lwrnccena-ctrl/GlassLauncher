package com.fares.glass.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import kotlin.random.Random

private const val W = 160
private const val H = 90
private const val SOFT = 0.09f

/** How late each point of the screen changes: left to right, with a wavy "burnt paper" line. */
private fun edgeMap(): FloatArray {
    val r = Random(3)
    val out = FloatArray(W * H) { (it % W) / (W - 1f) - 0.125f }
    for ((gw, gh, amount) in listOf(Triple(5, 4, 0.15f), Triple(16, 9, 0.075f), Triple(48, 27, 0.025f))) {
        val g = FloatArray((gw + 1) * (gh + 1)) { r.nextFloat() }
        for (y in 0 until H) for (x in 0 until W) {
            val fx = x * gw / W.toFloat()
            val fy = y * gh / H.toFloat()
            val i = fy.toInt() * (gw + 1) + fx.toInt()
            val tx = fx - fx.toInt()
            val ty = fy - fy.toInt()
            val top = g[i] + (g[i + 1] - g[i]) * tx
            val bottom = g[i + gw + 1] + (g[i + gw + 2] - g[i + gw + 1]) * tx
            out[y * W + x] += (top + (bottom - top) * ty) * amount
        }
    }
    return out
}

@Composable
private fun Scene(image: ImageBitmap, rain: Boolean, modifier: Modifier) {
    Box(modifier) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
    }
}

/** Changes the Ambient Minecraft scene with a soft wipe from left to right. */
@Composable
fun SceneWipe(image: ImageBitmap, rain: Boolean, modifier: Modifier = Modifier, fromRight: Boolean = false) {
    var current by remember { mutableStateOf(image to rain) }
    var previous by remember { mutableStateOf<Pair<ImageBitmap, Boolean>?>(null) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(image) {
        if (image !== current.first) {
            progress.snapTo(0f)
            previous = current
            current = image to rain
            progress.animateTo(1f, tween(3000, easing = FastOutSlowInEasing))
            previous = null
        }
    }
    val edges = remember { edgeMap().let { e -> if (fromRight) FloatArray(e.size) { e[it - it % W + (W - 1 - it % W)] } else e } }
    val lo = remember { edges.minOrNull() ?: 0f }
    val hi = remember { edges.maxOrNull() ?: 1f }
    val pixels = remember { IntArray(W * H) }
    val mask = remember { Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888) }
    val maskImage = remember { mask.asImageBitmap() }
    Box(modifier) {
        previous?.let { old -> key(old.first) { Scene(old.first, old.second, Modifier.fillMaxSize()) } }
        key(current.first) {
            val wiping = previous != null
            Box(Modifier.fillMaxSize().graphicsLayer { if (wiping) compositingStrategy = CompositingStrategy.Offscreen }) {
                Scene(current.first, current.second, Modifier.fillMaxSize())
                if (wiping) Canvas(Modifier.fillMaxSize()) {
                    val front = lo - SOFT + progress.value * (hi - lo + 2 * SOFT)
                    for (i in pixels.indices) {
                        val m = ((front - edges[i]) / SOFT * 0.5f + 0.5f).coerceIn(0f, 1f)
                        pixels[i] = (m * m * (3 - 2 * m) * 255).toInt() shl 24
                    }
                    mask.setPixels(pixels, 0, W, 0, 0, W, H)
                    drawImage(maskImage, dstSize = IntSize(size.width.toInt(), size.height.toInt()), blendMode = BlendMode.DstIn, filterQuality = FilterQuality.Low)
                }
            }
        }
    }
}
