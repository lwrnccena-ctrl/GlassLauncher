package com.fares.glass.ui

import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/** Two black panels that close from the top and bottom (screen off) and open again (screen on). */
object Shutter {
    /** 0 = open, 1 = closed. */
    val closed = Animatable(0f)
    private val spec = tween<Float>(700, easing = CubicBezierEasing(0.7f, 0f, 0.2f, 1f))

    suspend fun close() {
        // AndroidUiDispatcher supplies the frame clock that animations need.
        withContext(AndroidUiDispatcher.Main) { closed.animateTo(1f, spec) }
    }

    suspend fun open() {
        // AndroidUiDispatcher supplies the frame clock that animations need.
        withContext(AndroidUiDispatcher.Main) { closed.animateTo(0f, spec) }
    }
}

@Composable
fun Modifier.tvShutter(): Modifier {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                scope.launch {
                    if (intent.action == Intent.ACTION_SCREEN_OFF) {
                        // Close while going to sleep, so the home screen is already covered on wake.
                        Shutter.closed.snapTo(1f)
                    } else {
                        Shutter.closed.snapTo(1f)
                        delay(150)
                        Shutter.open()
                    }
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        context.registerReceiver(receiver, filter)
        // Never stay black: if the screen is already on when this starts, open.
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (power.isInteractive && Shutter.closed.value > 0f) scope.launch { Shutter.open() }
        onDispose { context.unregisterReceiver(receiver) }
    }
    return this
        .drawWithContent {
            drawContent()
            val h = size.height / 2f * Shutter.closed.value
            if (h > 0f) {
                drawRect(Color.Black, size = Size(size.width, h + 1f))
                drawRect(Color.Black, topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
            }
        }
        .graphicsLayer {
            val s = 1f - 0.06f * Shutter.closed.value
            scaleX = s
            scaleY = s
        }
}
