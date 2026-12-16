package com.xploitwizer.deskwizer.desktop

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.WindowManager.LayoutParams
import android.widget.ImageView
import android.window.OnBackInvokedDispatcher

/**
 * The desktop background. It ignores clicks, which would otherwise raise it above the open windows,
 * but takes the keyboard when no app is open: Android ends an app that leaves key presses unanswered.
 */
class WallpaperActivity : Activity() {
    private var stopObserving: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_KEEP_SCREEN_ON)
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_XY }
        setContentView(image)
        // There is nothing behind the desktop to go back to.
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {}
        stopObserving = Wallpaper.observe { image.setImageBitmap(Wallpaper.picture) }
    }

    @Deprecated("Deprecated in Java")
    @SuppressLint("GestureBackNavigation", "MissingSuperCall") // for Android 11 and 12
    override fun onBackPressed() = Unit

    override fun onDestroy() {
        stopObserving?.invoke()
        super.onDestroy()
    }
}
