package com.fares.glass.gfx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * The "Auto" wallpaper: a Minecraft-style valley with a realism shader (soft sun shadows, ambient
 * occlusion, reflective water, haze, sun rays, bloom). Eight pictures are included in assets/mc,
 * one for each time of day (sunrise, day, sunset, night), dry and rainy. They were drawn once by a
 * ray tracer, so the TV only has to decode a .jpg: nothing is drawn while the launcher runs.
 *
 * The rain streaks and the drops on the glass are drawn live on top (ui/RainGlass.kt).
 */
object McWallpaper {

    fun load(context: Context, phase: SkyWallpaper.Phase, rain: Boolean): Bitmap {
        val name = "mc/" + phase.name.lowercase() + (if (rain) "_rain" else "") + ".jpg"
        try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            context.assets.open(name).use { BitmapFactory.decodeStream(it, null, opts) }?.let { return it }
        } catch (e: Exception) {
            // fall through to the old living room
        }
        return SkyWallpaper.render(phase, rain)
    }
}
