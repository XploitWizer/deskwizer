package com.xploitwizer.deskwizer.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {
    private val layout = WindowLayout(1920, 1080, menu = 32, bar = 36, dock = 82)
    private val window = Box(100, 200, 900, 800)

    @Test fun newWindowsStayClearOfTheDock() {
        for (i in 0..40) {
            val b = layout.initial(i)
            assertTrue("$i $b", b.left >= 0 && b.right <= 1920 && b.top >= 68 && b.bottom <= 998)
        }
        assertTrue("windows opened one after the other overlap completely", layout.initial(0) != layout.initial(1))
    }

    @Test fun newWindowsFitSmallScreens() {
        val small = WindowLayout(1024, 600, menu = 32, bar = 36, dock = 82)
        for (i in 0..10) assertTrue(small.initial(i).let { it.left >= 0 && it.right <= 1024 && it.bottom <= 600 })
    }

    @Test fun movingKeepsTitleBarReachable() {
        assertEquals(Box(150, 220, 950, 820), layout.moved(window, 50, 20))
        assertEquals(68, layout.moved(window, 0, -5000).top)
        assertEquals(120, layout.moved(window, -5000, 0).right)
        assertEquals(1800, layout.moved(window, 5000, 0).left)
        assertTrue(layout.frame(layout.moved(window, 0, 5000)).top < 1080)
    }

    @Test fun resizingFollowsTheGrabbedSides() {
        assertEquals(Box(100, 200, 950, 820), layout.resized(window, Edge.RIGHT or Edge.BOTTOM, 50, 20))
        assertEquals(Box(150, 220, 900, 800), layout.resized(window, Edge.LEFT or Edge.TOP, 50, 20))
        assertEquals(Box(150, 200, 900, 800), layout.resized(window, Edge.LEFT, 50, 20))
    }

    @Test fun resizingHasLimits() {
        assertEquals(Box(100, 200, 420, 440), layout.resized(window, Edge.RIGHT or Edge.BOTTOM, -5000, -5000))
        assertEquals(Box(100, 200, 1920, 1080), layout.resized(window, Edge.RIGHT or Edge.BOTTOM, 5000, 5000))
        assertEquals(Box(580, 560, 900, 800), layout.resized(window, Edge.LEFT or Edge.TOP, 5000, 5000))
        assertEquals(Box(0, 68, 900, 800), layout.resized(window, Edge.LEFT or Edge.TOP, -5000, -5000))
    }

    @Test fun snapsAtEdges() {
        assertEquals(Box(0, 68, 960, 1080), layout.snap(0, 500))
        assertEquals(Box(960, 68, 1920, 1080), layout.snap(1919, 500))
        assertEquals(layout.maximized, layout.snap(900, 0))
        assertNull(layout.snap(900, 500))
    }

    @Test fun snapsToQuartersInCorners() {
        val corners = listOf(layout.snap(0, 40)!!, layout.snap(1919, 40)!!, layout.snap(0, 1075)!!, layout.snap(1919, 1075)!!)
        assertEquals(Box(0, 68, 960, 556), corners[0])
        assertEquals(Box(960, 592, 1920, 1080), corners[3])
        // With their title bars they fill the screen without overlapping.
        assertEquals(layout.frame(corners[2]).top, corners[0].bottom)
        corners.forEach { assertTrue(layout.isTiled(it)) }
        assertFalse(layout.isTiled(window))
    }

    @Test fun parkedWindowsShowOnlyTheStrip() {
        val parked = layout.parked(window)
        assertEquals(window.width to window.height, parked.width to parked.height)
        assertEquals(layout.strip.left to layout.strip.top, parked.left to parked.top)
    }

    @Test fun overviewFitsEveryWindowWithoutOverlap() {
        val area = Box(160, 120, 1760, 980)
        for (count in 1..9) {
            val placed = arrange(List(count) { if (it % 2 == 0) window else layout.maximized }, area, 80)
            assertEquals(count, placed.size)
            placed.forEachIndexed { i, a ->
                assertTrue("$count $a", a.left >= area.left && a.top >= area.top && a.right <= area.right && a.bottom <= area.bottom)
                placed.drop(i + 1).forEach { assertFalse("$count $a $it", a.overlaps(it)) }
            }
        }
    }
}
