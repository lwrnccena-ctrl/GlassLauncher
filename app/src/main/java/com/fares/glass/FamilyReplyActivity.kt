package com.fares.glass

import android.app.Activity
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
                    if (result.isSuccess) finish()
                }
            }.start()
        }
        typed.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) send(); true }
        box.addView(typed, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(10) })
        val button = Button(this).apply {
            text = "Send"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = focusable(Color.rgb(124, 98, 214))
            setOnClickListener { send() }
        }
        box.addView(button, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        setContentView(box)
        window.setBackgroundDrawable(GradientDrawable().apply {
            setColor(Color.argb(235, 30, 30, 40))
            cornerRadius = 18 * d
        })
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setLayout(px(340), WindowManager.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.TOP or Gravity.END)
        window.attributes = window.attributes.apply { x = px(40); y = px(84) }
        typed.requestFocus()
    }
}
