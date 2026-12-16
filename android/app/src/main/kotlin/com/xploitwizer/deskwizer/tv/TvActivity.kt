package com.xploitwizer.deskwizer.tv

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager.LayoutParams
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.remote.Touchpad

/**
 * The desktop on the phone's own screen, for TVs that can only repeat what the phone shows, such as
 * a Chromecast. Touching the screen moves the pointer, three fingers open the
 * keyboard, and Android's back gesture leaves.
 */
class TvActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val remote = ScreenConnection.remote ?: return finish()
        window.addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        setContentView(DesktopView(this, remote))
        addContentView(Touchpad(this, remote) {}, LayoutParams())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        window.insetsController?.run {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        ScreenConnection.remote?.key(event) == true || super.dispatchKeyEvent(event)
}
