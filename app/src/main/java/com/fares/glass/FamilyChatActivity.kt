package com.fares.glass

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class FamilyChatActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(96, 48, 96, 48)
        }
        val status = TextView(this).apply {
            textSize = 18f
            text = FamilyChat.prefs(context).getString("me", null)?.let { "Signed in as $it" } ?: "Sign in with the TV's account"
        }
        fun field(label: String, type: Int) = EditText(this).apply {
            hint = label
            inputType = type
            isSingleLine = true
            box.addView(this)
        }
        box.addView(status)
        fun send(message: String) {
            if (message.isBlank()) return
            status.text = "Sending..."
            Thread {
                val result = runCatching { FamilyChat.reply(applicationContext, message.trim()) }
                runOnUiThread { status.text = result.fold({ "Sent: $message" }, { "Not sent: ${it.message}" }) }
            }.start()
        }
        // Replies come first, so the remote lands on them straight away.
        if (FamilyChat.prefs(this).getString("token", null) != null) {
            for (quick in listOf("OK", "Coming!", "Wait 5 minutes", "Call me")) {
                box.addView(Button(this).apply { text = quick; setOnClickListener { send(quick) } })
            }
            val typed = EditText(this).apply { hint = "Type a reply"; isSingleLine = true }
            box.addView(typed)
            box.addView(Button(this).apply { text = "Send"; setOnClickListener { send(typed.text.toString()) } })
        }
        val server = field("Server", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        server.setText("matrix.org")
        val user = field("Username", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        val password = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        fun button(label: String, action: () -> Unit) = box.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        button("Sign in") {
            status.text = "Signing in..."
            val s = server.text.toString()
            val u = user.text.toString()
            val pw = password.text.toString()
            Thread {
                val result = runCatching { FamilyChat.login(applicationContext, s, u, pw) }
                runOnUiThread {
                    status.text = result.fold({ "Signed in. New messages will show on the TV." }, { "Could not sign in: ${it.message}" })
                }
            }.start()
        }
        button("Test pop-up") { FamilyBanner.show(this, "Family chat", "This is how a message will look.") }
        button("Allow pop-up over other apps") {
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }.onFailure { status.text = "This TV has no setting for it. Use the adb command." }
        }
        button("Sign out") {
            FamilyChat.signOut(this)
            status.text = "Signed out"
        }
        setContentView(ScrollView(this).apply { addView(box) })
    }
}
