package com.fares.glass

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import java.io.File
import java.util.concurrent.Executors

/** Downloads shared pictures and shows them; GIFs move on Android 9 and newer. */
object FamilyMedia {
    private val worker = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun show(c: Context, mxc: String, into: ImageView, maxSide: Int, onFail: () -> Unit = {}) {
        val app = c.applicationContext
        worker.execute {
            val result = runCatching { decode(app, fetch(app, mxc), maxSide) }
            main.post {
                result.fold({
                    into.setImageDrawable(it)
                    (it as? Animatable)?.start()
                }, { onFail() })
            }
        }
    }

    private fun fetch(c: Context, mxc: String): File {
        val file = File(c.cacheDir, "family_pic_" + mxc.hashCode())
        if (!file.exists()) {
            val part = File(file.path + "." + Thread.currentThread().id + ".part")
            FamilyChat.download(c, mxc, part)
            check(part.renameTo(file) || file.exists())
        }
        return file
    }

    private fun decode(c: Context, file: File, maxSide: Int): Drawable {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { d, info, _ ->
                val big = maxOf(info.size.width, info.size.height)
                if (big > maxSide) d.setTargetSize(
                    maxOf(1, info.size.width * maxSide / big), maxOf(1, info.size.height * maxSide / big),
                )
            }
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / sample > maxSide) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        return BitmapDrawable(c.resources, checkNotNull(bitmap))
    }
}
