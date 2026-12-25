package com.fares.glass.sys

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.FileOutputStream

/** The last picture of each app, shown on the recent apps cards. Saved as small JPEGs in the cache folder. */
object Screenshots {
    private var dir: File? = null
    // Only the newest few stay in memory; the rest are read again from their files when needed.
    private val cache = LruCache<String, ImageBitmap>(10)

    /** Changes every time a picture is saved, so the screen redraws. */
    var version by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        if (dir != null) return
        dir = File(context.applicationContext.cacheDir, "recents").also { it.mkdirs() }
        // When the TV runs short of memory, or Glass is off screen, let the pictures go.
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) cache.evictAll()
            }
            override fun onLowMemory() = cache.evictAll()
            override fun onConfigurationChanged(newConfig: Configuration) {}
        })
    }

    fun get(pkg: String): ImageBitmap? {
        if (version < 0) return null // reading it makes Compose redraw when a new picture arrives
        cache.get(pkg)?.let { return it }
        val file = File(dir ?: return null, "$pkg.jpg")
        if (!file.exists()) return null
        // RGB_565 takes half the memory, and a screenshot has no transparency.
        val half = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        val bmp = BitmapFactory.decodeFile(file.path, half) ?: return null
        return bmp.asImageBitmap().also { cache.put(pkg, it) }
    }

    fun save(pkg: String, shot: Bitmap) {
        val folder = dir ?: return
        val w = 640
        val h = (w * shot.height.toFloat() / shot.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(shot, w, h, true)
        try {
            FileOutputStream(File(folder, "$pkg.jpg")).use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        } catch (e: Exception) {
            return
        }
        cache.put(pkg, (small.copy(Bitmap.Config.RGB_565, false) ?: small).asImageBitmap())
        version++
    }

    fun remove(pkg: String) {
        cache.remove(pkg)
        dir?.let { File(it, "$pkg.jpg").delete() }
        version++
    }
}
