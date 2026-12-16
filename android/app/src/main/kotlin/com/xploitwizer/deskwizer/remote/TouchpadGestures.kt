package com.xploitwizer.deskwizer.remote

import android.view.MotionEvent.BUTTON_PRIMARY
import android.view.MotionEvent.BUTTON_SECONDARY
import kotlin.math.hypot

/**
 * Turns fingers on the phone into what a laptop's touchpad would do. Distances are in dp and times
 * in milliseconds, so it feels the same on every phone.
 *
 * One finger moves the pointer, a tap clicks, two fingers scroll, a tap with two fingers is a right
 * click, and a tap followed by a slide drags.
 */
class TouchpadGestures(private val mouse: Mouse, private val later: Later) {
    interface Mouse {
        fun move(dx: Float, dy: Float)
        fun press(button: Int)
        fun release(button: Int)
        /** In wheel notches. */
        fun scroll(dx: Float, dy: Float)
        /** Three fingers: a place for something extra. */
        fun extra() = Unit
    }

    /** Runs one action after a delay, or never if it is replaced or cancelled first. */
    interface Later {
        fun run(delay: Long, action: () -> Unit)
        fun cancel()
    }

    private var fingers = 0
    private var mostFingers = 0
    private var began = 0L
    private var lastMove = 0L
    private var travelled = 0f
    private var moving = false
    /** A tap has pressed the button. It is let go a little later, unless the finger returns to drag. */
    private var tapHeld = false

    fun down(time: Long) {
        if (fingers++ == 0) {
            began = time
            lastMove = time
            mostFingers = 0
            travelled = 0f
            moving = false
            later.cancel()
        }
        mostFingers = maxOf(mostFingers, fingers)
    }

    /** [dx] and [dy] are the average of all fingers. */
    fun move(dx: Float, dy: Float, time: Long) {
        if (fingers == 0) return
        travelled += hypot(dx, dy)
        val elapsed = (time - lastMove).coerceIn(1, 100)
        lastMove = time
        if (!moving) {
            if (travelled < SLOP) return
            moving = true
        }
        when {
            mostFingers == 1 -> gain(hypot(dx, dy) / elapsed).let { mouse.move(dx * it, dy * it) }
            // Lifting one finger after scrolling must not make the pointer jump.
            fingers == 2 -> mouse.scroll(dx / NOTCH, dy / NOTCH)
        }
    }

    fun up(time: Long) {
        if (fingers == 0 || --fingers > 0) return
        val tap = !moving && time - began < TAP_MS
        if (tapHeld) {
            mouse.release(BUTTON_PRIMARY)
            tapHeld = false
            // The second tap of a double click.
            if (tap && mostFingers == 1) click(BUTTON_PRIMARY)
        } else if (tap) when (mostFingers) {
            1 -> {
                mouse.press(BUTTON_PRIMARY)
                tapHeld = true
                later.run(DRAG_MS) {
                    tapHeld = false
                    mouse.release(BUTTON_PRIMARY)
                }
            }
            2 -> click(BUTTON_SECONDARY)
            3 -> mouse.extra()
        }
    }

    fun cancel() {
        later.cancel()
        if (tapHeld) mouse.release(BUTTON_PRIMARY)
        tapHeld = false
        fingers = 0
    }

    private fun click(button: Int) {
        mouse.press(button)
        mouse.release(button)
    }

    /** Slow fingers aim, fast ones cross the screen. */
    private fun gain(speed: Float) = 1.3f + 2.6f * ((speed - 0.15f) / 1.1f).coerceIn(0f, 1f)

    private companion object {
        const val SLOP = 4f
        const val TAP_MS = 220
        const val DRAG_MS = 160L
        const val NOTCH = 28f
    }
}
