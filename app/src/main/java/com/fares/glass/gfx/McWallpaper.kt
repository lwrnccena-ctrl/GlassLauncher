package com.fares.glass.gfx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Minecraft-style wallpapers with a realism shader (soft sun shadows, ambient occlusion, bloom, light shafts,
 * reflective water, haze). They were drawn once by a ray tracer and are bundled as .jpg files, one for each
 * time of day (sunrise, day, sunset, night), dry and rainy, so the TV only decodes a picture: nothing is drawn
 * while the launcher runs. The rain streaks and drops on the glass are drawn live on top (ui/RainGlass.kt).
 *
 *  - [loadRoom]: the "Auto" wallpaper, the living room with the TV and the window, built from blocks.
 *    The TV is at the same place as in SkyWallpaper (see ui/TvLyrics.kt: TvScreen), so the lyrics still fit it.
 *  - [loadValley]: the "Ambient Minecraft" wallpaper: a lake, a cabin and mountains.
 */
object McWallpaper {

    fun loadRoom(context: Context, phase: SkyWallpaper.Phase, rain: Boolean): Bitmap =
        decode(context, "mcroom", phase, rain) ?: SkyWallpaper.render(phase, rain)

    /** Rain wins over clouds: there is one picture for each, per time of day. */
    fun loadValley(context: Context, phase: SkyWallpaper.Phase, rain: Boolean, cloudy: Boolean = false): Bitmap =
        decode(context, "mc", phase, rain, if (cloudy && !rain) "_cloudy" else "") ?: SkyWallpaper.render(phase, rain)

    private fun decode(context: Context, dir: String, phase: SkyWallpaper.Phase, rain: Boolean, sky: String = ""): Bitmap? {
        val name = "$dir/" + phase.name.lowercase() + (if (rain) "_rain" else sky) + ".jpg"
        return try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            context.assets.open(name).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }
}
