package com.xploitwizer.deskwizer

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.xploitwizer.deskwizer.helper.IHelper
import com.xploitwizer.deskwizer.helper.IScreenListener
import com.xploitwizer.deskwizer.helper.ScreenState
import com.xploitwizer.deskwizer.remote.Remote
import com.xploitwizer.deskwizer.tv.Announcer

/** The running desktop as seen by the phone's own screen. [state] is null when none is running. */
object ScreenConnection {
    private val main = Handler(Looper.getMainLooper())
    private var helper: IHelper? = null
    var state by mutableStateOf<ScreenState?>(null)
        private set
    /** Mouse and keys from this phone to the desktop. */
    var remote by mutableStateOf<Remote?>(null)

    fun attach(context: Context, helper: IHelper) {
        this.helper = helper
        val announcer = Announcer(context)
        helper.setSoundOnScreen(preferences(context).getBoolean("on_screen", true))
        helper.setScreenListener(object : IScreenListener.Stub() {
            override fun onScreensChanged(state: ScreenState) {
                main.post {
                    this@ScreenConnection.state = state
                    announcer.update(state.addresses.firstOrNull())
                }
            }
        })
    }

    /** Shows the desktop on the phone's own screen, for TVs that repeat that one. */
    fun showOnPhone() = helper?.showOnPhone()

    /** Opens Android's pairing service for this app; see IHelper. */
    fun openPairing(serviceName: String, password: String) = checkNotNull(helper).openPairing(serviceName, password)

    fun closePairing() = helper?.closePairing()

    fun decide(requestId: Int, allow: Boolean) = helper?.decide(requestId, allow)

    /** Remembered for the next start. */
    fun setSoundOnScreen(context: Context, on: Boolean) {
        preferences(context).edit { putBoolean("on_screen", on) }
        helper?.setSoundOnScreen(on)
    }

    private fun preferences(context: Context) = context.getSharedPreferences("sound", Context.MODE_PRIVATE)

    fun stop() = helper?.stop()
}
