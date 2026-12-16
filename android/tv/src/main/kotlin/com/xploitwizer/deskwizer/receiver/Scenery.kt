package com.xploitwizer.deskwizer.receiver

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.sin

/** Hills at night, the same family of pictures the desktop uses. Dark, because TVs are watched in dark rooms. */
class Scenery : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        paint.shader = LinearGradient(0f, 0f, w * 0.15f, h * 0.85f, intArrayOf(0xFF16264F.toInt(), 0xFF1D3468.toInt(), 0xFF2B4577.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRect(bounds, paint)
        paint.shader = RadialGradient(w * 0.74f, h * 0.32f, h * 0.6f, intArrayOf(0x44FFFFFF, 0x14FFFFFF, 0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(bounds, paint)
        for ((i, color) in HILLS.withIndex()) {
            val base = h * (0.62f + 0.085f * i)
            val swing = h * (0.035f + 0.02f * i)
            val hill = Path().apply {
                moveTo(0f, h)
                for (step in 0..STEPS) {
                    val t = step / STEPS.toFloat() * 2 * PI.toFloat()
                    lineTo(w * step / STEPS, base + swing * (sin(t * (0.55f + 0.13f * i) + 1.7f * i + 4.2f) + 0.45f * sin(t * (1.15f + 0.2f * i) + 3.9f * i)) * 0.7f)
                }
                lineTo(w, h)
                close()
            }
            paint.shader = LinearGradient(w * 0.75f, base - swing, w * 0.35f, h, lighter(color), color, Shader.TileMode.CLAMP)
            canvas.drawPath(hill, paint)
        }
    }

    private fun lighter(color: Int) = Color.rgb(
        Color.red(color) + (255 - Color.red(color)) / 9, Color.green(color) + (255 - Color.green(color)) / 9, Color.blue(color) + (255 - Color.blue(color)) / 9,
    )

    override fun onBoundsChange(bounds: Rect) = invalidateSelf()
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    private companion object {
        const val STEPS = 160
        val HILLS = intArrayOf(0xFF1C3565.toInt(), 0xFF172C56.toInt(), 0xFF122347.toInt(), 0xFF0D1A37.toInt())
    }
}
