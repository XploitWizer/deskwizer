package com.xploitwizer.deskwizer.tv

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.os.Binder
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import com.xploitwizer.deskwizer.remote.Remote

/**
 * The desktop on another display, live. The phone's graphics chip draws it there directly: no video
 * is encoded, so it is as sharp and quick as the connection.
 */
@SuppressLint("ViewConstructor")
class DesktopView(context: Context, private val remote: Remote) : FrameLayout(context), SurfaceHolder.Callback {
    private val surface = SurfaceView(context)
    private val mirror = Binder()
    private var picture: SurfaceControl? = null
    /** Where the desktop is in this view. TVs are not always 16:9. */
    private var area = Rect()

    init {
        setBackgroundColor(Color.BLACK)
        surface.holder.addCallback(this)
        addView(surface, LayoutParams(1, 1, Gravity.CENTER))
        isFocusableInTouchMode = true
        // The desktop draws its own pointer.
        pointerIcon = PointerIcon.getSystemIcon(context, PointerIcon.TYPE_NULL)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val scale = minOf(width / remote.width.toFloat(), height / remote.height.toFloat())
        val w = (remote.width * scale).toInt()
        val h = (remote.height * scale).toInt()
        area = Rect((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        surface.layoutParams = LayoutParams(w, h, Gravity.CENTER)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceDestroyed(holder)
        val layer = SurfaceControl.Builder().setName("Deskwizer mirror").setParent(surface.surfaceControl).build()
        picture = layer
        // A small view needs a small picture. For a 4K TV the desktop is enlarged only at the very end.
        val w = minOf(width, remote.width)
        val h = minOf(height, remote.height)
        val change = SurfaceControl.Transaction().setLayer(layer, 1).setVisibility(layer, true)
        if (Build.VERSION.SDK_INT >= 33) change.setScale(layer, width / w.toFloat(), height / h.toFloat())
        change.apply()
        remote.startMirror(mirror, layer, w, h)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val layer = picture ?: return
        remote.endMirror(mirror)
        SurfaceControl.Transaction().reparent(layer, null).apply()
        layer.release()
        picture = null
    }

    // A mouse, keyboard or touchscreen that Android assigns to this display

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean = control(e)

    override fun dispatchTouchEvent(e: MotionEvent): Boolean = control(e)

    /** Until the phone is touched, Android sends keys to the display that was connected last. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = remote.key(event) || super.dispatchKeyEvent(event)

    companion object {
        /** Android 11 and 12 offer no way to do this that is safe for the rest of the phone. */
        val isSupported = Build.VERSION.SDK_INT >= 33
    }

    private fun control(e: MotionEvent): Boolean {
        if (area.isEmpty) return false
        val x = (e.x - area.left) * remote.width / area.width()
        val y = (e.y - area.top) * remote.height / area.height()
        if (e.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER && e.actionMasked != MotionEvent.ACTION_SCROLL) {
            remote.touch(e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL, x, y)
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> remote.moveTo(x, y)
            MotionEvent.ACTION_BUTTON_PRESS -> remote.press(e.actionButton)
            MotionEvent.ACTION_BUTTON_RELEASE -> remote.release(e.actionButton)
            MotionEvent.ACTION_SCROLL -> remote.scroll(e.getAxisValue(MotionEvent.AXIS_HSCROLL), e.getAxisValue(MotionEvent.AXIS_VSCROLL))
        }
        return true
    }
}
