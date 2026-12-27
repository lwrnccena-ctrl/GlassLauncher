package com.fares.glass

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import com.fares.glass.sys.AdbController
import kotlinx.coroutines.*

/** A small box with this TV's IP already filled in. ADB uses port 5555. */
class AdbIpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = EditText(android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_DONE
            isSingleLine = true
            setText(AdbController.localIp() ?: AdbController.lastHost.orEmpty())
            setSelection(text.length)
        }
        fun connect() {
            val ip = box.text.toString().trim()
            val app = applicationContext
            Toast.makeText(app, "Connecting\u2026 accept the USB debugging prompt", Toast.LENGTH_LONG).show()
            CoroutineScope(Dispatchers.Main).launch {
                val r = AdbController.connect(app, ip)
                Toast.makeText(app, if (r.ok) "Connected" else r.output, Toast.LENGTH_LONG).show()
            }
            finish()
        }
        box.setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_DONE) connect(); true }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("TV IP address (port 5555)")
            .setView(box)
            .setPositiveButton("Connect") { _, _ -> connect() }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }
}
