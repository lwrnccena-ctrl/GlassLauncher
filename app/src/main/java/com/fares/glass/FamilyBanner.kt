package com.fares.glass

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** A message card in the top right corner, drawn over whatever app is open. */
object FamilyBanner {
    private val main = Handler(Looper.getMainLooper())
    private var shown: View? = null
    private val hide = Runnable { remove() }

    fun show(context: Context, name: String, text: String) {
        val c = context.applicationContext
        main.post {
            // Without the permission, a plain toast is the best there is.
            if (!Settings.canDrawOverlays(c)) {
                Toast.makeText(c, "$name: $text", Toast.LENGTH_LONG).show()
                return@post
            }
            remove()
            val d = c.resources.displayMetrics.density
            fun px(v: Int) = (v * d).toInt()
            fun line(value: String, size: Float, color: Int, max: Int) = TextView(c).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                maxLines = max
                ellipsize = TextUtils.TruncateAt.END
            }
            val card = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(18), px(12), px(18), px(14))
                background = GradientDrawable().apply {
                    setColor(Color.argb(235, 30, 30, 40))
                    cornerRadius = 18 * d
                }
                addView(line(name, 14f, Color.rgb(190, 170, 255), 1))
                addView(line(text, 17f, Color.WHITE, 3))
            }
            @Suppress("DEPRECATION")
            val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
            // Not focusable or touchable, so the remote keeps working in the app underneath.
            val params = WindowManager.LayoutParams(
                px(340), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = px(24)
                y = px(24)
            }
            runCatching {
                (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(card, params)
                shown = card
                card.alpha = 0f
                card.translationX = px(60).toFloat()
                card.animate().alpha(1f).translationX(0f).setDuration(350).start()
                main.postDelayed(hide, 8_000)
            }
        }
    }

    private fun remove() {
        main.removeCallbacks(hide)
        shown?.let { v ->
            runCatching { (v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
        }
        shown = null
    }
}
