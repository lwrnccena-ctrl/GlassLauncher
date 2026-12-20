package com.fares.glass.gfx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Wallpapers that are drawn by code (the four colour wallpapers, the desk room, the gamer room) are
 * saved once as a .jpg in the app's private storage. The next time the same wallpaper is needed it is
 * simply decoded from the file, so the TV does not redraw it (and no longer burns CPU doing so).
 *
 * The file name holds the app version, so a new version of Glass draws everything again once.
 */
object WallpaperCache {

    private const val QUALITY = 92

    private fun dir(context: Context): File = File(context.filesDir, "wallpapers").apply { mkdirs() }

    @Suppress("DEPRECATION")
    private fun version(context: Context): Int = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionCode
    } catch (e: Exception) {
        0
    }

    /**
     * Returns the saved picture for [prefix] + [key], or draws it with [render], saves it and returns it.
     * Only the [keep] newest pictures of a [prefix] stay on disk. Call it off the main thread.
     */
    fun get(context: Context, prefix: String, key: String, keep: Int = 4, render: () -> Bitmap): Bitmap {
        val d = dir(context)
        val v = version(context)
        val safe = key.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(d, "${prefix}_v${v}_$safe.jpg")
        if (file.isFile && file.length() > 0L) {
            val bmp = try {
                BitmapFactory.decodeFile(file.path)
            } catch (e: Throwable) {
                null
            }
            if (bmp != null) {
                file.setLastModified(System.currentTimeMillis())
                return bmp
            }
            file.delete() // broken file: draw it again
        }
        val bmp = render()
        try {
            val tmp = File(d, file.name + ".tmp")
            FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            if (!tmp.renameTo(file)) tmp.delete()
            prune(d, prefix, v, keep)
        } catch (e: Exception) {
            // Out of space or no write access: the wallpaper still shows, it just is not saved.
        }
        return bmp
    }

    private fun prune(d: File, prefix: String, v: Int, keep: Int) {
        val mine = d.listFiles { f -> f.name.startsWith("${prefix}_") } ?: return
        for (f in mine) if (!f.name.startsWith("${prefix}_v${v}_")) f.delete() // older app versions
        mine.filter { it.exists() }
            .sortedByDescending { it.lastModified() }
            .drop(keep)
            .forEach { it.delete() }
    }
}
