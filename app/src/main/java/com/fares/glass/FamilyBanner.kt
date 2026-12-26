package com.fares.glass

import android.content.Context
import android.graphics.Bitmap
import android.widget.ImageView
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.content.Intent
import android.view.KeyEvent
import java.lang.ref.WeakReference
import android.widget.FrameLayout
import android.view.ViewGroup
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
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** A message card in the top right corner, drawn over whatever app is open. */
object FamilyBanner {
    private val main = Handler(Looper.getMainLooper())
    private var shown: View? = null
    private val hide = Runnable { dismiss() }
    private var launcher = WeakReference<MainActivity>(null)

    private var message = ""
    /** The photo on the card, so the reply box can show the same one. */
    var picture: Bitmap? = null
        private set

    /** The voice message on the card, so the reply box can show the same one. */
    var audio: FamilyChat.Voice? = null
        private set

    /** The reply box is on screen: the card underneath or above it can go. */
    fun handOff() = remove()
    /** A video or voice message waiting for the red button. */
    private var playable: Intent? = null
    /** A voice message waiting for the red button: it plays on the card itself. */
    private var voiceUrl: String? = null
    private var hint: TextView? = null

    /** The red button, while a message card is up, opens the reply box. */
    fun onKey(context: Context, event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_PROG_RED || shown == null) return false
        if (event.action == KeyEvent.ACTION_UP) {
            val voice = voiceUrl
            if (voice != null) {
                // First press plays it here; the next press opens the reply box.
                voiceUrl = null
                main.removeCallbacks(hide)
                FamilyVoice.toggle(context.applicationContext, voice) { playing ->
                    hint?.text = if (playing) "Playing. Press the red button to reply" else "Press the red button to reply"
                    main.removeCallbacks(hide)
                    if (!playing) main.postDelayed(hide, 8_000L)
                }
                return true
            }
            FamilyVoice.stop()
            // The card stays until the reply box has drawn over it. The video player just replaces it.
            main.removeCallbacks(hide)
            main.postDelayed(hide, 2_000)
            if (playable != null) remove()
            context.startActivity(
                (playable ?: Intent(context, FamilyReplyActivity::class.java).putExtra("message", message))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
        return true
    }

    fun attach(activity: MainActivity) {
        launcher = WeakReference(activity)
    }

    fun show(context: Context, name: String, text: String, image: Bitmap? = null, media: String? = null, audio: FamilyChat.Voice? = null,
             /** What the red button opens, instead of the reply box. */
             action: Intent? = null, hintText: String? = null, onShown: () -> Unit = {}) {
        val c = context.applicationContext
        main.post {
            chime(c)
            // On its own screen the launcher draws the card itself: no permission needed.
            val home = launcher.get()?.takeIf { MainActivity.isForeground && !it.isDestroyed }
            // The living-room wallpaper already shows messages on its TV.
            if (home != null && home.isLivingRoom()) return@post
            // In other apps without the permission, a plain toast is the best there is.
            if (home == null && !Settings.canDrawOverlays(c)) {
                Toast.makeText(c, "$name: $text", Toast.LENGTH_LONG).show()
                return@post
            }
            FamilyVoice.stop()
            remove()
            message = "$name: $text"
            picture = image
            this.audio = audio
            voiceUrl = audio?.url
            playable = action ?: media?.takeIf { audio == null }?.let {
                Intent(c, FamilyPlayerActivity::class.java)
                    .putExtra("name", name).putExtra("media", it)
            }
            val d = c.resources.displayMetrics.density
            fun px(v: Int) = (v * d).toInt()
            fun line(value: String, size: Float, color: Int, max: Int) = TextView(c).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                maxLines = max
                ellipsize = TextUtils.TruncateAt.END
            }
            val card = LinearLayout(home ?: c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(18), px(12), px(18), px(14))
                background = GradientDrawable().apply {
                    setColor(Color.argb(235, 30, 30, 40))
                    cornerRadius = 18 * d
                }
                addView(line(name, 14f, Color.rgb(190, 170, 255), 1))
                if (audio != null) {
                    addView(FamilyVoiceView(home ?: c, audio), LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(6) })
                } else {
                    addView(line(text, 17f, Color.WHITE, 3))
                }
                if (image != null) {
                    val picture = ImageView(home ?: c).apply {
                        setImageBitmap(image)
                        adjustViewBounds = true
                        maxHeight = px(190)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    addView(picture, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
                }
                val tip = line(hintText ?: if (media != null) "Press the red button to play" else "Press the red button to reply", 12f, Color.LTGRAY, 1)
                hint = tip
                addView(tip)
            }
            // Just under the launcher's icon bar.
            val right = px(40)
            val top = px(84)
            // The card sits in a larger see-through box, so it can drop in and lift away without being cut off.
            val holder = FrameLayout(home ?: c).apply {
                clipChildren = false
                clipToPadding = false
                setPadding(px(24), top, right, px(24))
                addView(card, FrameLayout.LayoutParams(px(340), FrameLayout.LayoutParams.WRAP_CONTENT))
            }
            val wide = px(24) + px(340) + right
            runCatching {
                if (home != null) {
                    home.addContentView(
                        holder,
                        FrameLayout.LayoutParams(wide, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    else WindowManager.LayoutParams.TYPE_PHONE
                    // Not focusable or touchable, so the remote keeps working in the app underneath.
                    val params = WindowManager.LayoutParams(
                        wide, WindowManager.LayoutParams.WRAP_CONTENT, type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT,
                    ).apply { gravity = Gravity.TOP or Gravity.END }
                    (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(holder, params)
                }
                shown = card
                onShown()
                card.alpha = 0f
                card.pivotX = px(340).toFloat()
                card.pivotY = 0f
                card.translationY = -px(80).toFloat()
                card.scaleX = 0.6f
                card.scaleY = 0.6f
                // Drops in with a small bounce.
                card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setInterpolator(PathInterpolator(0.22f, 1.25f, 0.36f, 1f)).setDuration(600).start()
                main.postDelayed(hide, if (media != null || action != null) 20_000L else if (image != null) 12_000L else 8_000L)
            }
        }
    }

    /** Played on the notification volume; also heard on the living-room wallpaper. */
    fun chime(c: Context) {
        runCatching {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            MediaPlayer.create(c, R.raw.family_chime, attributes, 0)?.apply {
                setOnCompletionListener { it.release() }
                start()
            }
        }
    }

    /** Slides the card back out to the right, then takes it away. */
    private fun dismiss() {
        val v = shown ?: return
        v.animate().alpha(0f).translationY(-v.resources.displayMetrics.density * 80).scaleX(0.7f).scaleY(0.7f)
            .setInterpolator(PathInterpolator(0.5f, 0f, 0.75f, 0f)).setDuration(320)
            .withEndAction { if (shown === v) remove() }
            .start()
    }

    private fun remove() {
        main.removeCallbacks(hide)
        (shown?.parent as? View)?.let { v ->
            runCatching {
                val parent = v.parent
                // Inside the launcher it is a normal child view; over other apps it is its own window.
                if (parent is ViewGroup) parent.removeView(v)
                else (v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
            }
        }
        shown = null
        hint = null
    }
}
