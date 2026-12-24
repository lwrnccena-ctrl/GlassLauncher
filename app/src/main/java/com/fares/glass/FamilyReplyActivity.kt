package com.fares.glass

import android.app.Activity
import android.widget.FrameLayout
import android.view.animation.PathInterpolator
import android.view.View
import android.graphics.drawable.ColorDrawable
import android.animation.ValueAnimator
import android.animation.AnimatorListenerAdapter
import android.animation.Animator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** A small reply box in the top right corner, over whatever is on screen. Back closes it. */
class FamilyReplyActivity : Activity() {
    private var close: () -> Unit = { finish() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = close()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(12), px(18), px(12))
        }
        // The same look as the message card: purple name, white text.
        val message = intent.getStringExtra("message").orEmpty()
        fun line(value: String, size: Float, color: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            maxLines = 3
        }
        box.addView(line(message.substringBefore(": "), 14f, Color.rgb(190, 170, 255)))
        box.addView(line(message.substringAfter(": "), 17f, Color.WHITE))
        fun pill(color: Int, outline: Int) = GradientDrawable().apply {
            setColor(color)
            cornerRadius = 22 * d
            if (outline != 0) setStroke(px(2), outline)
        }
        // A white ring shows where the remote is.
        fun focusable(color: Int) = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), pill(color, Color.WHITE))
            addState(intArrayOf(), pill(color, 0))
        }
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
            val message = typed.text.toString().trim()
            if (message.isEmpty()) return
            val app = applicationContext
            Thread {
                val result = runCatching { FamilyChat.reply(app, message) }
                runOnUiThread {
                    Toast.makeText(app, result.fold({ "Sent" }, { "Not sent: ${it.message}" }), Toast.LENGTH_SHORT).show()
                    if (result.isSuccess) close()
                }
            }.start()
        }
        typed.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) send(); true }
        // Starts as the plain card; this hint folds away while the reply part unfolds.
        val hint = line("Press the red button to reply", 12f, Color.LTGRAY)
        val reply = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(hint)
        box.addView(reply, LinearLayout.LayoutParams(-1, 0))
        reply.addView(typed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        val button = Button(this).apply {
            text = "Send"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = focusable(Color.rgb(124, 98, 214))
            setOnClickListener { send() }
        }
        reply.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        box.background = GradientDrawable().apply {
            setColor(Color.argb(235, 30, 30, 40))
            cornerRadius = 18 * d
        }
        box.clipToOutline = true
        // The window stays one size and see-through; only the card inside it grows, so nothing jumps.
        setContentView(FrameLayout(this).apply { addView(box, FrameLayout.LayoutParams(px(340), -2)) })
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        window.setLayout(px(340), px(300))
        window.setGravity(Gravity.TOP or Gravity.END)
        window.attributes = window.attributes.apply { x = px(40); y = px(84) }

        reply.measure(
            View.MeasureSpec.makeMeasureSpec(px(340 - 36), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val replyHeight = reply.measuredHeight
        hint.measure(0, 0)
        val hintHeight = hint.measuredHeight
        fun unfold(t: Float) {
            reply.layoutParams = reply.layoutParams.apply { height = (replyHeight * t).toInt() }
            reply.alpha = t
            hint.layoutParams = hint.layoutParams.apply { height = (hintHeight * (1 - t)).toInt() }
            hint.alpha = 1 - t
        }
        fun animate(from: Float, to: Float, after: () -> Unit) = ValueAnimator.ofFloat(from, to).apply {
            duration = 420
            interpolator = PathInterpolator(0.32f, 0.72f, 0f, 1f)
            addUpdateListener { unfold(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = after()
            })
            start()
        }
        // Closing folds the card back, then slides it away.
        var closing = false
        close = {
            if (!closing) {
                closing = true
                animate(1f, 0f) {
                    box.animate().alpha(0f).translationX(px(120).toFloat()).setDuration(250)
                        .withEndAction { finish() }.start()
                }
            }
        }
        animate(0f, 1f) { typed.requestFocus() }
    }
}
