package com.fares.glass

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Toast
import com.fares.glass.ui.Typo
import java.io.File

/** Lets the user pick a .ttf / .otf file, keeps a private copy and reloads the launcher with it. */
class FontImportActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state != null) return
        val pick = Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
        runCatching { startActivityForResult(Intent.createChooser(pick, "Choose a font file"), 1) }
            .onFailure { say("No file picker found. Install a file manager first."); finish() }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) { finish(); return }
        val temp = File(filesDir, "font.tmp")
        val ok = runCatching {
            contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { input.copyTo(it) } }
            val head = temp.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
            val isFont = String(head, Charsets.ISO_8859_1) in listOf("\u0000\u0001\u0000\u0000", "OTTO", "true", "ttcf")
            if (isFont) Typeface.createFromFile(temp)
            isFont && temp.renameTo(Typo.imported(this))
        }.getOrDefault(false)
        temp.delete()
        if (!ok) { say("That file is not a .ttf or .otf font."); finish(); return }
        say("Font applied")
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
