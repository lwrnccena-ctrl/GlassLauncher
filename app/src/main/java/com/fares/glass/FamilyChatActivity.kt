package com.fares.glass

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.fares.glass.ui.Typo

/** Family chat settings, drawn like the launcher's Settings page: title on the left, rows on the right. */
class FamilyChatActivity : Activity() {
    private val d by lazy { resources.displayMetrics.density }
    private val face by lazy {
        runCatching { Typo.imported(this).takeIf { it.exists() }?.let { Typeface.createFromFile(it) } }.getOrNull()
            ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private lateinit var rows: LinearLayout
    private lateinit var status: TextView

    private fun px(v: Int) = (v * d).toInt()

    // White text on glass; the selected row turns solid white with dark text.
    private val textColors = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
        intArrayOf(Color.rgb(20, 20, 28), Color.WHITE),
    )

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * d
    }

    private fun rowBackground() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE, 22))
        addState(intArrayOf(), shape(Color.argb(30, 255, 255, 255), 22))
    }

    private fun label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = face
    }

    private fun add(view: android.view.View) =
        rows.addView(view, LinearLayout.LayoutParams(-1, px(52)).apply { bottomMargin = px(6) })

    private fun row(title: String, value: String, action: () -> Unit) {
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), 0, px(20), 0)
            background = rowBackground()
            isFocusable = true
            isClickable = true
            setOnClickListener { action() }
        }
        fun part(s: String) = label(s, 16f).apply {
            setTextColor(textColors)
            isDuplicateParentStateEnabled = true
        }
        line.addView(part(title), LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(part(value))
        add(line)
    }

    private fun field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        inputType = type
        isSingleLine = true
        typeface = face
        textSize = 16f
        setTextColor(textColors)
        setHintTextColor(Color.GRAY)
        background = rowBackground()
        setPadding(px(20), 0, px(20), 0)
        add(this)
    }

    private fun work(busy: String, done: String, job: () -> Unit, after: () -> Unit = {}) {
        status.text = busy
        Thread {
            val result = runCatching(job)
            runOnUiThread {
                status.text = result.fold({ done }, { "Didn't work: ${it.message}" })
                if (result.isSuccess) after()
            }
        }.start()
    }

    private fun build() {
        rows.removeAllViews()
        val me = FamilyChat.prefs(this).getString("me", null)
        if (me == null) {
            val server = field("Server", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
            server.setText("matrix.org")
            val user = field("Username", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
            val password = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            row("Sign in", "OK") {
                val s = server.text.toString()
                val u = user.text.toString()
                val pw = password.text.toString()
                work("Signing in...", "Signed in", { FamilyChat.login(applicationContext, s, u, pw) }) { build() }
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            row("Pop-up over other apps", "Allow") {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }.onFailure { status.text = "This TV has no setting for it. Use ADB." }
            }
        }
        if (me != null) {
            row("Sign out", "OK") {
                FamilyChat.signOut(this)
                status.text = "Signed out"
                build()
            }
        }
        rows.getChildAt(0)?.requestFocus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        status = label(
            FamilyChat.prefs(this).getString("me", null)?.let { "Signed in as $it" } ?: "Sign in with the TV's account",
            14f, Color.argb(165, 255, 255, 255),
        )
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Family chat", 30f))
            addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
        val panel = LinearLayout(this).apply {
            setPadding(px(48), px(40), px(48), px(40))
            setBackgroundColor(Color.argb(238, 18, 18, 26))
            addView(left, LinearLayout.LayoutParams(0, -1, 2f).apply { marginEnd = px(32) })
            addView(ScrollView(context).apply { addView(rows) }, LinearLayout.LayoutParams(0, -1, 3f))
        }
        setContentView(panel)
        build()
    }
}
