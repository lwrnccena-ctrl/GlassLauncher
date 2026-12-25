package com.fares.glass

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** The message card, unfolded into a reply box. It starts as an exact copy of the card. */
class FamilyReplyActivity : Activity() {
    private var close: () -> Unit = { finish() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val message = intent.getStringExtra("message").orEmpty()

        // Same sizes and spacing as FamilyBanner, so the swap can't be seen.
        fun line(value: String, size: Float, color: Int, max: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            maxLines = max
            ellipsize = TextUtils.TruncateAt.END
        }
        fun shape(color: Int, radius: Int, ring: Boolean = false) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * d
            if (ring) setStroke(px(2), Color.WHITE)
        }
        fun focusable(color: Int) = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(color, 22, true))
            addState(intArrayOf(), shape(color, 22))
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(12), px(18), px(14))
            background = shape(Color.argb(235, 30, 30, 40), 18)
            clipToOutline = true
        }
        box.addView(line(message.substringBefore(": "), 14f, Color.rgb(190, 170, 255), 1))
        box.addView(line(message.substringAfter(": "), 17f, Color.WHITE, 3))
        FamilyBanner.picture?.let { image ->
            val view = ImageView(this).apply {
                setImageBitmap(image)
                adjustViewBounds = true
                maxHeight = px(190)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            box.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
        val tip = line("Press the red button to reply", 12f, Color.LTGRAY, 1)
        val reply = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(tip, LinearLayout.LayoutParams(-1, -2))
        box.addView(reply, LinearLayout.LayoutParams(-1, 0))

        val typed = EditText(this).apply {
            hint = "Type a reply"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            textSize = 16f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            background = focusable(Color.argb(40, 255, 255, 255))
            setPadding(px(16), px(8), px(16), px(8))
        }
        fun send() {
            val text = typed.text.toString().trim()
            if (text.isEmpty()) return
            val app = applicationContext
            Thread {
                val result = runCatching { FamilyChat.reply(app, text) }
                runOnUiThread {
                    Toast.makeText(app, result.fold({ "Sent" }, { "Not sent: ${it.message}" }), Toast.LENGTH_SHORT).show()
                    if (result.isSuccess) close()
                }
            }.start()
        }
        typed.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) send(); true }
        val button = Button(this).apply {
            text = "Send"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = focusable(Color.rgb(124, 98, 214))
            setOnClickListener { send() }
        }
        reply.addView(typed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        reply.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })

        // One fixed, see-through window; only the card grows inside it, and the keyboard never shifts it.
        setContentView(FrameLayout(this).apply { addView(box, FrameLayout.LayoutParams(px(340), -2)) })
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN,
        )
        window.setLayout(px(340), px(440))
        window.setGravity(Gravity.TOP or Gravity.END)
        window.attributes = window.attributes.apply { x = px(40); y = px(84) }

        val width = View.MeasureSpec.makeMeasureSpec(px(304), View.MeasureSpec.EXACTLY)
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        reply.measure(width, free)
        tip.measure(width, free)
        val replyHeight = reply.measuredHeight
        val hintHeight = tip.measuredHeight
        var shown = 0f
        fun unfold(t: Float) {
            shown = t
            reply.layoutParams = reply.layoutParams.apply { height = Math.round(replyHeight * t) }
            tip.layoutParams = tip.layoutParams.apply { height = Math.round(hintHeight * (1 - t)) }
            tip.alpha = (1 - t * 2.5f).coerceIn(0f, 1f)
            // The new controls fade in a little behind the growing card.
            val appear = ((t - 0.25f) / 0.75f).coerceIn(0f, 1f)
            reply.alpha = appear
            reply.translationY = -px(10) * (1 - appear)
        }
        fun run(from: Float, to: Float, time: Long, step: (Float) -> Unit, after: () -> Unit) =
            ValueAnimator.ofFloat(from, to).apply {
                duration = time
                interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
                addUpdateListener { step(it.animatedValue as Float) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = after()
                })
                start()
            }
        var closing = false
        close = {
            if (!closing) {
                closing = true
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(box.windowToken, 0)
                val from = shown
                // Folding and sliding away overlap, so it reads as one movement.
                run(0f, 1f, 520, { t ->
                    unfold(from * (1 - (t * 1.4f).coerceAtMost(1f)))
                    val leave = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    box.translationX = px(140) * leave
                    box.alpha = 1 - leave
                }) { finish() }
            }
        }
        unfold(0f)
        // Wait until this copy is really on screen, then take the old card away and unfold.
        box.postDelayed({
            FamilyBanner.handOff()
            if (!closing) {
                run(0f, 1f, 560, ::unfold) {
                    if (!closing && typed.requestFocus()) {
                        getSystemService(InputMethodManager::class.java).showSoftInput(typed, 0)
                    }
                }
            }
        }, 80)
    }
}
