package com.fares.glass.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Gentle ripples and glints on the Ambient Minecraft lake. Coordinates are on a 1672 x 941 picture. */
@Composable
fun LakeShimmer(image: ImageBitmap, rain: Boolean, modifier: Modifier = Modifier) {
    var time by remember { mutableStateOf(0f) }
    LaunchedEffect(FocusMode.on) {
        while (!FocusMode.on) {
            withFrameNanos { time = (it % 600_000_000_000L) / 1e9f }
            delay(33) // about 20 to 30 frames a second is enough
        }
    }
    val glints = remember {
        val r = Random(1)
        List(45) { floatArrayOf(345f + (r.nextFloat() + r.nextFloat() - 1f) * 60f, 605f + r.nextFloat() * 105f, r.nextFloat() * 6.28f, 3f + r.nextFloat() * 5f) }
    }
    Canvas(modifier) {
        val k = size.width / 1672f
        fun shape(vararg p: Int) = Path().apply {
            moveTo(p[0] * k, p[1] * k)
            for (i in 2 until p.size step 2) lineTo(p[i] * k, p[i + 1] * k)
            close()
        }
        var water = shape(84,598, 250,595, 380,596, 470,606, 600,618, 700,628, 745,643, 690,650, 660,672, 610,690, 590,712, 520,716,
            450,722, 470,740, 528,752, 528,790, 470,790, 400,780, 300,800, 225,790, 232,765, 200,745, 170,720, 84,672)
        // The dock, boat and posts stay still.
        for (hole in listOf(
            shape(320,726, 386,709, 535,750, 535,813, 470,818, 363,768, 320,750),
            shape(233,734, 300,727, 365,750, 355,783, 273,783, 237,764),
            shape(245,670, 315,670, 315,754, 245,754),
            shape(443,666, 471,666, 471,742, 443,742),
            shape(519,637, 583,637, 583,850, 519,850),
        )) water = Path.combine(PathOperation.Difference, water, hole)

        val s = image.width / 1672f
        clipPath(water) {
            var y = 592f
            while (y < 802f) {
                val depth = (y - 592f) / 210f
                val h = 2f + 3f * depth
                val dx = (0.7f + 2.6f * depth) * (sin(y / (2.5f + 5f * depth) + time * 2.1f) + 0.5f * sin(y / 9f - time * 3.1f))
                drawImage(
                    image,
                    srcOffset = IntOffset(0, (y * s).toInt()),
                    srcSize = IntSize((780 * s).toInt(), max(1, (h * s).toInt() + 1)),
                    dstOffset = IntOffset((dx * k).toInt(), (y * k).toInt()),
                    dstSize = IntSize((780 * k).toInt(), (h * k).toInt() + 1),
                    filterQuality = FilterQuality.Low,
                )
                y += h
            }
            if (!rain) for (g in glints) {
                val a = max(0f, sin(time * 2.4f + g[2]))
                val glow = a * a * a * a * 0.8f
                if (glow > 0.03f) drawLine(Color(1f, 0.88f, 0.65f, glow), Offset((g[0] - g[3]) * k, g[1] * k), Offset((g[0] + g[3]) * k, g[1] * k), 1.6f * k)
            }
        }
    }
}
