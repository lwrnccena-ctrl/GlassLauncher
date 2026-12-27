package com.fares.glass

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.ImageView
import android.widget.Toast

/** A shared photo or GIF full screen. Back or OK closes it. */
class FamilyPhotoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = ImageView(this).apply {
            setBackgroundColor(Color.BLACK)
            scaleType = ImageView.ScaleType.FIT_CENTER
            isFocusable = true
            setOnClickListener { finish() }
        }
        setContentView(view)
        view.requestFocus()
        FamilyMedia.show(this, intent.getStringExtra("media").orEmpty(), view, 1920) {
            Toast.makeText(this, "Couldn't load that picture", Toast.LENGTH_SHORT).show()
        }
    }
}
