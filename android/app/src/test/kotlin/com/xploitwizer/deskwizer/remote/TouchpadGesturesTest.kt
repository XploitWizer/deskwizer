package com.xploitwizer.deskwizer.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGesturesTest {
    private val seen = mutableListOf<String>()
    private var distance = 0f
    private var pending: (() -> Unit)? = null
    private val pad = TouchpadGestures(
        object : TouchpadGestures.Mouse {
            override fun move(dx: Float, dy: Float) { distance += dx; if (seen.lastOrNull() != "move") seen += "move" }
            override fun press(button: Int) { seen += "press $button" }
            override fun release(button: Int) { seen += "release $button" }
            override fun scroll(dx: Float, dy: Float) { if (seen.lastOrNull() != "scroll") seen += "scroll" }
            override fun extra() { seen += "extra" }
        },
        object : TouchpadGestures.Later {
            override fun run(delay: Long, action: () -> Unit) { pending = action }
            override fun cancel() { pending = null }
        },
    )

    private fun wait() = pending?.also { pending = null }?.invoke()

    private fun tap(at: Long, fingers: Int = 1) {
        repeat(fingers) { pad.down(at) }
        repeat(fingers) { pad.up(at + 60) }
    }

    private fun slide(at: Long, fingers: Int = 1, step: Float = 10f) {
        repeat(fingers) { pad.down(at) }
        for (i in 1L..10) pad.move(step, 0f, at + i * 16)
        repeat(fingers) { pad.up(at + 200) }
    }

    @Test fun tapClicks() {
        tap(0)
        wait()
        assertEquals(listOf("press 1", "release 1"), seen)
    }

    @Test fun twoTapsAreADoubleClick() {
        tap(0)
        tap(120)
        wait()
        assertEquals(listOf("press 1", "release 1", "press 1", "release 1"), seen)
    }

    @Test fun tapThenSlideDrags() {
        tap(0)
        slide(120)
        assertEquals(listOf("press 1", "move", "release 1"), seen)
    }

    @Test fun slideOnlyMoves() {
        slide(0)
        wait()
        assertEquals(listOf("move"), seen)
    }

    @Test fun fastSlidesGoFurther() {
        slide(0, step = 5f)
        val slow = distance / 5
        distance = 0f
        slide(1_000, step = 25f)
        assertTrue("slow $slow fast ${distance / 25}", distance / 25 > slow * 1.5)
    }

    @Test fun twoFingersScrollAndRightClick() {
        slide(0, fingers = 2)
        tap(1_000, fingers = 2)
        assertEquals(listOf("scroll", "press 2", "release 2"), seen)
    }

    @Test fun liftingOneFingerDoesNotMoveThePointer() {
        pad.down(0)
        pad.down(5)
        for (i in 1L..5) pad.move(0f, 10f, i * 16)
        pad.up(100)
        for (i in 7L..10) pad.move(10f, 0f, i * 16)
        pad.up(200)
        assertEquals(listOf("scroll"), seen)
    }

    @Test fun threeFingersDoSomethingExtra() {
        tap(0, fingers = 3)
        assertEquals(listOf("extra"), seen)
    }

    @Test fun nothingStaysPressedAfterCancel() {
        tap(0)
        pad.cancel()
        assertEquals(listOf("press 1", "release 1"), seen)
    }
}
