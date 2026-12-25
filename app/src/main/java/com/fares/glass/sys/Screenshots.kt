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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** The last picture of each app, shown on the recent apps cards. Saved as JPEGs in the cache folder. */
object Screenshots {
    private const val WIDTH = 1280
    private var dir: File? = null
    private val cache = LruCache<String, ImageBitmap>(6)

    /** Changes every time a picture is saved or removed. */
    var version by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        if (dir != null) return
        dir = File(context.applicationContext.cacheDir, "recents").also { it.mkdirs() }
        context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) cache.evictAll()
            }
            override fun onLowMemory() = cache.evictAll()
            override fun onConfigurationChanged(newConfig: Configuration) {}
        })
    }

    /** The picture if it is already in memory. */
    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)

    /** The picture, read from its file away from the UI thread. */
    suspend fun load(pkg: String): ImageBitmap? = peek(pkg) ?: withContext(Dispatchers.IO) { read(pkg) }

    /** Same as load, on the caller's thread (the older card screens use it). */
    fun get(pkg: String): ImageBitmap? {
        if (version < 0) return null
        return peek(pkg) ?: read(pkg)
    }

    private fun read(pkg: String): ImageBitmap? {
        val file = File(dir ?: return null, "$pkg.jpg")
        if (!file.exists()) return null
        val half = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        val bmp = BitmapFactory.decodeFile(file.path, half) ?: return null
        bmp.prepareToDraw()
        return bmp.asImageBitmap().also { cache.put(pkg, it) }
    }

    fun save(pkg: String, shot: Bitmap) {
        val folder = dir ?: return
        val w = minOf(WIDTH, shot.width)
        val h = (w * shot.height.toFloat() / shot.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(shot, w, h, true)
        try {
            // Written to a second file first, so a half-written picture is never read.
            val tmp = File(folder, "$pkg.tmp")
            FileOutputStream(tmp).use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (!tmp.renameTo(File(folder, "$pkg.jpg"))) return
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
