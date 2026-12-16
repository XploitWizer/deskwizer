package com.xploitwizer.deskwizer.receiver

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

/** Our licence and those of the work by others inside the app. The arrows of the remote control scroll. */
class LicencesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(Scenery())
        val side = (72 * resources.displayMetrics.density).toInt()
        val text = TextView(this).apply {
            // Written by scripts/licences.mjs.
            text = assets.open("licences.txt").bufferedReader().use { it.readText() }
            textSize = 16f
            setTextColor(Color.argb(0xD9, 242, 245, 252))
            setPadding(side, side / 2, side, side / 2)
        }
        setContentView(ScrollView(this).apply { addView(text); isFocusable = true; requestFocus() })
    }
}
