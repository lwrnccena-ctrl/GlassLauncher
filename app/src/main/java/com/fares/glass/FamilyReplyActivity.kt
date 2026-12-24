package com.fares.glass

import android.app.Activity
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
        box.addView(TextView(this).apply {
            text = intent.getStringExtra("message")
            textSize = 16f
            maxLines = 3
        })
        val typed = EditText(this).apply {
            hint = "Type a reply"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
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
        box.addView(typed)
        box.addView(Button(this).apply { text = "Send"; setOnClickListener { send() } })
        setContentView(box)
        window.setLayout(px(340), WindowManager.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.TOP or Gravity.END)
        window.attributes = window.attributes.apply { x = px(40); y = px(84) }
        typed.requestFocus()
    }
}
