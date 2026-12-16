package com.xploitwizer.deskwizer.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.FrameLayout

/**
 * The mouse pointer for the phone's touchpad. Android draws none for a display like ours. It is part
 * of the desktop, so every TV and every connected screen shows it.
 */
@SuppressLint("ViewConstructor")
class Cursor(context: Context) : FrameLayout(context) {
    private val arrow = Arrow(context)
    private val hide = Runnable { visibility = GONE }

    init {
        val size = (SIZE * resources.displayMetrics.density).toInt()
        addView(arrow, LayoutParams(size, size))
        // While hidden the overlay has no surface at all and costs nothing.
        visibility = GONE
    }

    fun moveTo(x: Float, y: Float) {
        arrow.translationX = x
        arrow.translationY = y
        visibility = VISIBLE
        removeCallbacks(hide)
        postDelayed(hide, HIDE_AFTER_MS)
    }

    private class Arrow(context: Context) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
        private val shape = Path()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            val s = w / 24f
            shape.reset()
            // The tip is the exact spot that is clicked.
            shape.moveTo(s, s)
            for ((x, y) in listOf(1f to 18f, 5.3f to 14.2f, 8.1f to 20.8f, 11.2f to 19.5f, 8.4f to 13f, 14f to 12.6f)) shape.lineTo(x * s, y * s)
            shape.close()
            edge.strokeWidth = 2.6f * s
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawPath(shape, edge)
            canvas.drawPath(shape, fill)
        }
    }

    private companion object {
        const val SIZE = 30
        /** A pointer in the middle of a film is a nuisance. */
        const val HIDE_AFTER_MS = 4_000L
    }
}
