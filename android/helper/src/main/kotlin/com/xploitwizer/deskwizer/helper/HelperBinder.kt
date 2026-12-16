package com.xploitwizer.deskwizer.helper

import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.hardware.HardwareBuffer
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.view.SurfaceControl

/** The only way into the helper from another process. */
internal class HelperBinder(
    private val appUid: Int,
    private val windows: WindowControl,
    private val screens: Screens,
    private val mirrors: Mirrors,
    private val input: InputInjector,
    private val keyboard: Keyboard,
    private val onStop: () -> Unit,
) : IHelper.Stub() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (getCallingUid() != appUid) throw SecurityException("Only Deskwizer may control the desktop")
        return super.onTransact(code, data, reply, flags)
    }

    override fun trust(on: Boolean) = asShell {
        if (on) SystemApi.lendPermission(appUid, "android.permission.INTERNAL_SYSTEM_WINDOW") else SystemApi.endLending()
    }

    override fun trusted(window: Bundle): Bundle = window.also(SystemApi::trust)

    override fun openPairing(serviceName: String, password: String) = asShell {
        Phone.letAppSwitchDebugging()
        SystemApi.openPairing(serviceName, password)
    }

    override fun closePairing() = asShell { SystemApi.closePairing() }

    private fun asShell(block: () -> Unit) {
        val caller = clearCallingIdentity()
        try {
            block()
        } finally {
            restoreCallingIdentity(caller)
        }
    }

    override fun setWindowListener(listener: IWindowListener?) = windows.setListener(listener)
    override fun launch(app: ComponentName, bounds: Rect) = windows.launch(app, bounds)
    override fun openSettings(intent: Intent, bounds: Rect) = windows.openSettings(intent, bounds)
    override fun setBounds(windowId: Int, bounds: Rect) = windows.setBounds(windowId, bounds)
    override fun focus(windowId: Int) = windows.focus(windowId)
    override fun close(windowId: Int) = windows.close(windowId)
    override fun minimize(windowId: Int) = windows.minimize(windowId)

    override fun picture(windowId: Int): HardwareBuffer? {
        var picture: HardwareBuffer? = null
        asShell { picture = windows.picture(windowId) }
        return picture
    }

    override fun startMirror(token: IBinder, layer: SurfaceControl, width: Int, height: Int) = asShell { mirrors.start(token, layer, width, height) }
    override fun endMirror(token: IBinder) = asShell { mirrors.end(token) }

    override fun showOnPhone() = windows.showDesktopOnPhone()
    override fun pointer(buttons: Int, x: Int, y: Int) = asShell { input.pointer(buttons, x, y) }
    override fun scroll(x: Int, y: Int, dx: Int, dy: Int) = asShell { input.scroll(x, y, dx, dy) }
    override fun key(down: Boolean, keyCode: Int, metaState: Int) = keyboard.androidKey(down, keyCode, metaState)
    override fun type(text: String) = keyboard.type(text)

    override fun setDark(on: Boolean) = asShell { Phone.setDark(on) }
    override fun setScreenListener(listener: IScreenListener?) = screens.setListener(listener)
    override fun decide(requestId: Int, allow: Boolean) = Engine.decide(requestId, allow)
    override fun setSoundOnScreen(on: Boolean) = screens.setSoundOnScreen(on)
    override fun stop() = onStop()
}
