package com.xploitwizer.deskwizer.desktop

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun towards(o: Box, t: Float): Box {
        fun mix(a: Int, b: Int) = (a + (b - a) * t).roundToInt()
        return Box(mix(left, o.left), mix(top, o.top), mix(right, o.right), mix(bottom, o.bottom))
    }
    fun offset(dx: Int, dy: Int) = Box(left + dx, top + dy, right + dx, bottom + dy)
    fun overlaps(o: Box) = left < o.right && right > o.left && top < o.bottom && bottom > o.top
    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom
}

/** Which sides of a window the mouse is pulling. */
object Edge {
    const val LEFT = 1
    const val TOP = 2
    const val RIGHT = 4
    const val BOTTOM = 8
}

/**
 * Pure window arithmetic for one screen. A window's box is its app; the title bar of height [bar]
 * sits on top of it. [menu] is the height of the bar along the top of the screen, [dock] the space
 * new windows leave free for the dock.
 */
class WindowLayout(
    private val width: Int, private val height: Int, private val menu: Int, val bar: Int, private val dock: Int,
    /** Width and height of what Android keeps on the screen of a window, 48 by 32 dp. */
    keptWidth: Int = 48, keptHeight: Int = 32,
) {
    val strip = Box(width - keptWidth, height - keptHeight, width, height)
    private val top = menu + bar
    val maximized = Box(0, top, width, height)

    /** Window and title bar together. */
    fun frame(box: Box) = box.copy(top = box.top - bar)

    /** Where the [index]th new window opens: near the middle, each a step further down and right. */
    fun initial(index: Int): Box {
        val gap = bar / 3
        val free = height - dock - top - 2 * gap
        val w = width * 52 / 100
        val h = free * 84 / 100
        val slots = max(1, min((width - w) / bar, (free - h) / bar) + 1)
        val slot = index % slots
        return Box(0, 0, w, h).offset((width - w) / 2 + (slot * 2 - slots + 1) * bar / 2, top + gap + slot * bar)
    }

    /** Keeps the title bar reachable so a window can never be lost. */
    fun moved(start: Box, dx: Int, dy: Int): Box {
        val left = (start.left + dx).coerceIn(GRAB - start.width, width - GRAB)
        val top = (start.top + dy).coerceIn(top, height - bar / 2)
        return start.offset(left - start.left, top - start.top)
    }

    fun resized(start: Box, edges: Int, dx: Int, dy: Int): Box {
        fun pulled(edge: Int) = edges and edge != 0
        return Box(
            left = if (pulled(Edge.LEFT)) (start.left + dx).coerceIn(min(0, start.left), start.right - MIN_WIDTH) else start.left,
            top = if (pulled(Edge.TOP)) (start.top + dy).coerceIn(top, max(top, start.bottom - MIN_HEIGHT)) else start.top,
            right = if (pulled(Edge.RIGHT)) (start.right + dx).coerceIn(start.left + MIN_WIDTH, max(width, start.left + MIN_WIDTH)) else start.right,
            bottom = if (pulled(Edge.BOTTOM)) (start.bottom + dy).coerceIn(start.top + MIN_HEIGHT, max(height, start.top + MIN_HEIGHT)) else start.bottom,
        )
    }

    /** Where a window goes when dropped with the mouse at an edge: half, quarter or all of the screen. */
    fun snap(x: Int, y: Int): Box? {
        val left = x <= EDGE
        if (!left && x < width - 1 - EDGE) return if (y < menu) maximized else null
        val half = if (left) maximized.copy(right = width / 2) else maximized.copy(left = width / 2)
        val middle = (menu + height) / 2
        val corner = (height - menu) / 5
        return when {
            y < menu + corner -> half.copy(bottom = middle)
            y > height - corner -> half.copy(top = middle + bar)
            else -> half
        }
    }

    /**
     * As far out of sight as Android allows: beyond the lower right corner. It insists on keeping
     * [strip] of every window on the screen.
     */
    fun parked(box: Box) = box.offset(strip.left - box.left, strip.top - box.top)

    /** Fills its part of the screen exactly, so it needs no rounded corners. */
    fun isTiled(box: Box): Boolean {
        val middle = (menu + height) / 2
        return (box.left == 0 || box.left == width / 2) && (box.right == width || box.right == width / 2) &&
            (box.top == top || box.top == middle + bar) && (box.bottom == height || box.bottom == middle)
    }

    private companion object {
        const val MIN_WIDTH = 320
        const val MIN_HEIGHT = 240
        const val GRAB = 120
        const val EDGE = 6
    }
}
