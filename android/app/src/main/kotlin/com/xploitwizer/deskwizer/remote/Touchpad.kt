package com.xploitwizer.deskwizer.remote

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager

/**
 * The area that fingers use as a touchpad. A mouse connected to the phone works here too, and the
 * phone's keyboard writes into it.
 */
@SuppressLint("ViewConstructor")
class Touchpad(context: Context, private val remote: Remote, private val onUse: () -> Unit) : View(context) {
    private val density = resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private val input = context.getSystemService(InputMethodManager::class.java)
    private val mouse = object : TouchpadGestures.Mouse by remote {
        override fun extra() = toggleKeyboard()
    }
    private val gestures = TouchpadGestures(mouse, object : TouchpadGestures.Later {
        override fun run(delay: Long, action: () -> Unit) { main.postDelayed(action, delay) }
        override fun cancel() = main.removeCallbacksAndMessages(null)
    })
    private var lastX = 0f
    private var lastY = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        onUse()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                gestures.down(e.eventTime)
                remember(e, lifted = -1)
            }
            MotionEvent.ACTION_MOVE -> {
                val (oldX, oldY) = lastX to lastY
                remember(e, lifted = -1)
                gestures.move((lastX - oldX) / density, (lastY - oldY) / density, e.eventTime)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                gestures.up(e.eventTime)
                remember(e, lifted = e.actionIndex)
            }
            MotionEvent.ACTION_UP -> gestures.up(e.eventTime)
            MotionEvent.ACTION_CANCEL -> gestures.cancel()
        }
        return true
    }

    /** Keeps the middle of all fingers, because that is what moves when two of them scroll. */
    private fun remember(e: MotionEvent, lifted: Int) {
        var x = 0f
        var y = 0f
        for (i in 0 until e.pointerCount) if (i != lifted) { x += e.getX(i); y += e.getY(i) }
        val count = e.pointerCount - if (lifted >= 0) 1 else 0
        lastX = x / count
        lastY = y / count
    }

    // Typing

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(info: EditorInfo): InputConnection {
        info.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        // With an action on the Enter key, keyboards close after using it.
        info.imeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return Typing(this, remote)
    }

    fun toggleKeyboard() {
        requestFocus()
        // A fresh start, because the cursor on the desktop may be somewhere else by now.
        input.restartInput(this)
        if (rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true) input.hideSoftInputFromWindow(windowToken, 0)
        else input.showSoftInput(this, 0)
    }

    // A mouse on Bluetooth or USB

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && hasMouse()) {
            requestFocus()
            requestPointerCapture()
        }
    }

    override fun onCapturedPointerEvent(e: MotionEvent): Boolean {
        if (!e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) return false
        onUse()
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                var dx = e.x
                var dy = e.y
                for (i in 0 until e.historySize) { dx += e.getHistoricalX(i); dy += e.getHistoricalY(i) }
                remote.move(dx, dy)
            }
            MotionEvent.ACTION_BUTTON_PRESS -> remote.press(e.actionButton)
            MotionEvent.ACTION_BUTTON_RELEASE -> remote.release(e.actionButton)
            MotionEvent.ACTION_SCROLL -> remote.scroll(e.getAxisValue(MotionEvent.AXIS_HSCROLL), e.getAxisValue(MotionEvent.AXIS_VSCROLL))
        }
        return true
    }

    private fun hasMouse() = InputDevice.getDeviceIds().any { id ->
        InputDevice.getDevice(id)?.let { it.isExternal && it.supportsSource(InputDevice.SOURCE_MOUSE) } == true
    }
}
