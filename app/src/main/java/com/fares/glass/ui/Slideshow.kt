package com.fares.glass.ui

import android.graphics.Bitmap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.IntSize
import com.fares.glass.gfx.Blur
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** "My photos": the user's own pictures as the wallpaper, changing with the Ambient Minecraft wipe. */
object SlideSettings {
    private const val SECONDS = 30L

    var on by mutableStateOf(false)
        private set
    private var version by mutableIntStateOf(0)

    fun folder(context: Context) = File(context.filesDir, "slides")
    fun files(context: Context): List<File> = folder(context).listFiles()?.sortedBy { it.name }.orEmpty()

    fun load(context: Context) {
        on = context.getSharedPreferences("glass_slides", Context.MODE_PRIVATE).getBoolean("on", false)
    }

    fun set(context: Context, value: Boolean) {
        on = value
        version++
        context.getSharedPreferences("glass_slides", Context.MODE_PRIVATE).edit().putBoolean("on", value).apply()
    }

    @Composable
    fun Wallpaper(backdrop: Backdrop, modifier: Modifier) {
        val context = LocalContext.current
        var picture by remember { mutableStateOf<ImageBitmap?>(null) }
        // Leaving "My photos" gives the glass its normal wallpaper back.
        DisposableEffect(Unit) { onDispose { backdrop.photo = null } }
        LaunchedEffect(version, backdrop.screen) {
            val files = files(context)
            var i = 0
            while (files.isNotEmpty()) {
                val next = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(files[i % files.size].path) }
                if (next != null) {
                    picture = next.asImageBitmap()
                    val screen = backdrop.screen
                    backdrop.photo = withContext(Dispatchers.Default) { blurred(next, screen) }
                }
                if (files.size == 1) break
                i++
                delay(SECONDS * 1000)
                while (FocusMode.on) delay(1000)
            }
        }
        picture?.let { SceneWipe(it, false, modifier) }
    }

    /** The photo cropped the way it is shown (centred, filling the screen), then blurred for the glass. */
    private fun blurred(photo: Bitmap, screen: IntSize): Pair<ImageBitmap, ImageBitmap> {
        val aspect = if (screen.width > 0 && screen.height > 0) screen.width.toFloat() / screen.height else 16f / 9f
        val w = minOf(photo.width, (photo.height * aspect).toInt()).coerceAtLeast(1)
        val h = minOf(photo.height, (photo.width / aspect).toInt()).coerceAtLeast(1)
        val crop = Bitmap.createBitmap(photo, (photo.width - w) / 2, (photo.height - h) / 2, w, h)
        fun blur(sigma: Float, saturation: Float) =
            Blur.frosted(crop.copy(Bitmap.Config.ARGB_8888, false), 480, sigma, saturation, 1.0f).asImageBitmap()
        return blur(3.5f, 1.3f) to blur(10f, 1.45f)
    }
}
