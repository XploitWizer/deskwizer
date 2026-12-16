package com.xploitwizer.deskwizer.helper

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties

/**
 * Turns input into real Android mouse and keyboard events on the desktop display. It can come from
 * connected screens and from the phone's own touchpad at the same time.
 */
internal class InputInjector(private val displayId: Int) {
    private val pointer = arrayOf(PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
    private val coords = arrayOf(PointerCoords())
    private val setActionButton = MotionEvent::class.java.getMethod("setActionButton", Int::class.java)
    private val heldKeys = HashMap<Int, Long>()
    private val finger = arrayOf(PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER })
    private var fingerDown: Long? = null
    private var buttons = 0
    /** Time of the press that is still being held, or null. Android rejects a click whose events disagree on it. */
    private var downTime: Long? = null

    @Synchronized
    fun pointer(browserButtons: Int, x: Int, y: Int) {
        if (browserButtons and TOUCH != 0) return touch(browserButtons != TOUCH, x, y)
        val wanted = toAndroid(browserButtons)
        moveTo(x, y)
        for (button in BUTTONS) {
            val press = wanted and button != 0
            if (press == (buttons and button != 0)) continue
            if (press) press(button) else release(button)
        }
        send(if (buttons == 0) MotionEvent.ACTION_HOVER_MOVE else MotionEvent.ACTION_MOVE)
    }

    /** A finger drags pages and lists, which a mouse does not. */
    private fun touch(down: Boolean, x: Int, y: Int) {
        val now = SystemClock.uptimeMillis()
        val start = fingerDown
        val action = when {
            start == null -> if (down) MotionEvent.ACTION_DOWN else return
            down -> MotionEvent.ACTION_MOVE
            else -> MotionEvent.ACTION_UP
        }
        fingerDown = if (down) start ?: now else null
        coords[0].x = x.toFloat()
        coords[0].y = y.toFloat()
        coords[0].pressure = if (down) 1f else 0f
        val event = MotionEvent.obtain(
            start ?: now, now, action, 1, finger, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        SystemApi.inject(event, displayId)
        event.recycle()
    }

    @Synchronized
    fun scroll(x: Int, y: Int, dx: Int, dy: Int) {
        moveTo(x, y)
        coords[0].setAxisValue(MotionEvent.AXIS_HSCROLL, dx / 100f)
        coords[0].setAxisValue(MotionEvent.AXIS_VSCROLL, dy / 100f)
        send(MotionEvent.ACTION_SCROLL)
        coords[0].setAxisValue(MotionEvent.AXIS_HSCROLL, 0f)
        coords[0].setAxisValue(MotionEvent.AXIS_VSCROLL, 0f)
    }

    fun key(down: Boolean, modifiers: Int, keycode: Int) = androidKey(down, keycode, metaState(modifiers))

    @Synchronized
    fun androidKey(down: Boolean, keycode: Int, metaState: Int) {
        val now = SystemClock.uptimeMillis()
        val repeat = down && keycode in heldKeys
        val start = if (down) heldKeys.getOrPut(keycode) { now } else heldKeys.remove(keycode) ?: return
        val action = if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        SystemApi.inject(
            KeyEvent(
                start, now, action, keycode, if (repeat) 1 else 0, metaState,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
            ),
            displayId,
        )
    }

    /** Presses a key combination and returns when the app has handled it. It needs no lock, and must not hold up the mouse. */
    fun shortcut(keycode: Int, metaState: Int) {
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) SystemApi.inject(
            KeyEvent(now, now, action, keycode, 0, metaState, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD),
            displayId, wait = action == KeyEvent.ACTION_DOWN,
        )
    }

    @Synchronized
    fun releaseKeys() {
        for (keycode in heldKeys.keys.toList()) androidKey(false, keycode, 0)
    }

    /** A receiver can vanish mid-click; nothing may stay pressed. */
    @Synchronized
    fun releaseAll() {
        touch(false, coords[0].x.toInt(), coords[0].y.toInt())
        for (button in BUTTONS) if (buttons and button != 0) release(button)
    }

    private fun press(button: Int) {
        buttons = buttons or button
        if (downTime == null) {
            downTime = SystemClock.uptimeMillis()
            send(MotionEvent.ACTION_DOWN)
        }
        send(MotionEvent.ACTION_BUTTON_PRESS, button)
    }

    private fun release(button: Int) {
        buttons = buttons and button.inv()
        send(MotionEvent.ACTION_BUTTON_RELEASE, button)
        if (buttons == 0) {
            send(MotionEvent.ACTION_UP)
            downTime = null
        }
    }

    private fun moveTo(x: Int, y: Int) {
        coords[0].x = x.toFloat()
        coords[0].y = y.toFloat()
        coords[0].pressure = if (buttons != 0) 1f else 0f
    }

    private fun send(action: Int, actionButton: Int = 0) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            downTime ?: now, now, action, 1, pointer, coords,
            0, buttons, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0,
        )
        if (actionButton != 0) setActionButton.invoke(event, actionButton)
        SystemApi.inject(event, displayId)
        event.recycle()
    }

    private companion object {
        /** Marks a finger; see protocol.rs. */
        const val TOUCH = 8

        val BUTTONS = intArrayOf(MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_TERTIARY)

        /** Browsers and Android number the buttons the same way: left 1, right 2, middle 4. */
        fun toAndroid(buttons: Int) = buttons and 0b111

        fun metaState(modifiers: Int): Int {
            var meta = 0
            if (modifiers and 1 != 0) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
            if (modifiers and 2 != 0) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
            if (modifiers and 4 != 0) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
            if (modifiers and 8 != 0) meta = meta or KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON
            if (modifiers and 16 != 0) meta = meta or KeyEvent.META_CAPS_LOCK_ON
            return meta
        }
    }
}
