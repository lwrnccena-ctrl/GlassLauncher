package com.fares.glass.ui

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
    fun Wallpaper(modifier: Modifier) {
        val context = LocalContext.current
        var picture by remember { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(version) {
            val files = files(context)
            var i = 0
            while (files.isNotEmpty()) {
                val next = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(files[i % files.size].path) }
                if (next != null) picture = next.asImageBitmap()
                if (files.size == 1) break
                i++
                delay(SECONDS * 1000)
            }
        }
        picture?.let { SceneWipe(it, false, modifier) }
    }
}
