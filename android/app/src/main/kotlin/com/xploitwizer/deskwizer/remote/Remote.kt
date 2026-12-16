package com.xploitwizer.deskwizer.remote

import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceControl
import com.xploitwizer.deskwizer.helper.IHelper

/**
 * Controls the desktop from the phone itself: a mouse pointer that is moved rather than placed, and
 * keys. Needed for TVs, which bring neither mouse nor keyboard.
 */
class Remote(private val helper: IHelper, val width: Int, val height: Int) : TouchpadGestures.Mouse {
    var x = width / 2f
        private set
    var y = height / 2f
        private set
    private var buttons = 0
    private val keys = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
    private var accent = 0

    /** Draws the pointer. Other screens bring their own, so it only shows while this class is used. */
    var onPointer: (Float, Float) -> Unit = { _, _ -> }
    var onApps: () -> Unit = {}

    override fun move(dx: Float, dy: Float) = moveTo(x + dx, y + dy)

    fun moveTo(toX: Float, toY: Float) {
        x = toX.coerceIn(0f, width - 1f)
        y = toY.coerceIn(0f, height - 1f)
        send()
    }

    override fun press(button: Int) {
        buttons = buttons or button
        send()
    }

    override fun release(button: Int) {
        if (buttons and button == 0) return
        buttons = buttons and button.inv()
        send()
    }

    override fun scroll(dx: Float, dy: Float) {
        helper.scroll(x.toInt(), y.toInt(), (dx * 100).toInt(), (dy * 100).toInt())
        onPointer(x, y)
    }

    /** A finger on a TV or monitor that can be touched. It drags pages, which a mouse does not. */
    fun touch(down: Boolean, atX: Float, atY: Float) {
        helper.pointer(TOUCH or if (down) MotionEvent.BUTTON_PRIMARY else 0, atX.toInt().coerceIn(0, width - 1), atY.toInt().coerceIn(0, height - 1))
    }

    /** Passes on a key from a keyboard connected to the phone. Returns false for keys the phone keeps. */
    fun key(event: KeyEvent): Boolean {
        if (event.keyCode in PHONE_KEYS || event.action == KeyEvent.ACTION_MULTIPLE) return false
        if (!typed(event)) helper.key(event.action == KeyEvent.ACTION_DOWN, event.keyCode, event.metaState)
        return true
    }

    /**
     * The desktop knows only a US keyboard. If the one that is connected has another letter on this
     * key, the letter counts and not the key.
     */
    private fun typed(event: KeyEvent): Boolean {
        val letter = event.unicodeChar
        if (letter == 0 || event.isCtrlPressed || event.isMetaPressed) return false
        if (accent == 0 && letter == keys.get(event.keyCode, event.metaState)) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        if (letter and KeyCharacterMap.COMBINING_ACCENT != 0) {
            accent = letter and KeyCharacterMap.COMBINING_ACCENT_MASK
            return true
        }
        val combined = if (accent != 0) KeyCharacterMap.getDeadChar(accent, letter).takeIf { it != 0 } else null
        accent = 0
        type(String(Character.toChars(combined ?: letter)))
        return true
    }

    fun tap(keyCode: Int, metaState: Int = 0) {
        helper.key(true, keyCode, metaState)
        helper.key(false, keyCode, metaState)
    }

    fun erase(count: Int) = repeat(count) { tap(KeyEvent.KEYCODE_DEL) }

    /** Writes text in any language at the cursor on the desktop. */
    fun type(text: String) = helper.type(text)

    /** See IHelper. The helper may be gone already when a window closes. */
    fun startMirror(token: IBinder, layer: SurfaceControl, width: Int, height: Int) = quietly { helper.startMirror(token, layer, width, height) }

    fun endMirror(token: IBinder) = quietly { helper.endMirror(token) }

    private fun quietly(call: () -> Unit) {
        try {
            call()
        } catch (e: RemoteException) {
            Log.w("Deskwizer", "Mirror", e)
        }
    }

    private fun send() {
        helper.pointer(buttons, x.toInt(), y.toInt())
        onPointer(x, y)
    }

    private companion object {
        /** See InputInjector. */
        const val TOUCH = 8
        val PHONE_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_CAMERA,
        )
    }
}
