package com.xploitwizer.deskwizer.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.xploitwizer.deskwizer.helper.IHelper
import java.lang.reflect.Proxy

/** Shell parts that float above app windows. They are never tasks, so using them cannot reorder apps. */
class Overlays(val context: Context, private val helper: IHelper, private val screen: IntSize) : SavedStateRegistryOwner {
    private val manager = context.getSystemService(WindowManager::class.java)
    private var top: Pair<View, Box>? = null
    private val views = mutableSetOf<View>()
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this).apply { performRestore(null) }
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = savedState.savedStateRegistry

    init {
        registry.currentState = Lifecycle.State.RESUMED
    }

    /**
     * Shows [view] above everything shown before it. Overlays that stay open over apps must be
     * [trusted], which Android only accepts while the helper lends its right to this app.
     */
    fun show(view: View, box: Box, flags: Int = LayoutParams.FLAG_NOT_FOCUSABLE, trusted: Boolean = false) {
        val params = LayoutParams(
            box.width, box.height, box.left, box.top,
            LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags or LayoutParams.FLAG_NOT_TOUCH_MODAL or LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            windowAnimations = 0
            title = "Deskwizer ${view.javaClass.simpleName}"
        }
        if (!views.add(view)) return
        manager.addView(view, if (trusted) TopWindow.trusted(params, helper) else params)
        // Android orders overlays by when they were opened.
        top?.takeIf { it.first !== view }?.let { raise(it.first, it.second) }
    }

    /**
     * Keeps [view] above all others and lets clicks through. Android has places higher up, but leaves
     * them out when a display is mirrored on a TV.
     */
    fun keepOnTop(view: View, box: Box) {
        top = view to box
        raise(view, box)
    }

    private fun raise(view: View, box: Box) {
        hide(view)
        helper.trust(true)
        try {
            show(view, box, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE, trusted = true)
        } finally {
            helper.trust(false)
        }
    }

    fun hide(view: View) {
        if (views.remove(view)) manager.removeViewImmediate(view)
    }

    fun compose(box: Box, content: @Composable () -> Unit) = ComposeView(context).apply {
        setViewTreeLifecycleOwner(this@Overlays as LifecycleOwner)
        setViewTreeSavedStateRegistryOwner(this@Overlays)
        setContent { DeskTheme(Place(box.left, box.top, screen), content) }
    }
}

/**
 * Which parts of a mostly empty overlay take the mouse. Everywhere else, clicks go to whatever
 * lies below. Without any part, the overlay takes nothing.
 */
class TouchArea(private val view: View) {
    private val parts = HashMap<Any, Region>()
    private val area = Region()

    init {
        if (Build.VERSION.SDK_INT >= 33) {
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = apply()
                override fun onViewDetachedFromWindow(v: View) = Unit
            })
        } else {
            limitOnOldAndroid()
        }
    }

    operator fun set(part: Any, region: Region?) {
        if (parts[part] == region) return
        if (region == null) parts.remove(part) else parts[part] = region
        area.setEmpty()
        parts.values.forEach { area.op(it, Region.Op.UNION) }
        if (Build.VERSION.SDK_INT >= 33) apply() else view.requestLayout()
    }

    operator fun set(part: Any, rect: ComposeRect?) {
        this[part] = rect?.let { Region(Rect(it.left.toInt(), it.top.toInt(), it.right.toInt() + 1, it.bottom.toInt() + 1)) }
    }

    private fun apply() {
        if (Build.VERSION.SDK_INT < 33) return
        // Android reads an empty region as "no limit".
        view.rootSurfaceControl?.setTouchableRegion(if (area.isEmpty) Region(-1, -1, 0, 0) else area)
    }

    /** Android 11 and 12 can do this too, but only system apps were told how. */
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
    private fun limitOnOldAndroid() {
        val listenerType = Class.forName("android.view.ViewTreeObserver\$OnComputeInternalInsetsListener")
        val insetsType = Class.forName("android.view.ViewTreeObserver\$InternalInsetsInfo")
        val listener = Proxy.newProxyInstance(listenerType.classLoader, arrayOf(listenerType)) { proxy, method, args ->
            when (method.name) {
                "onComputeInternalInsets" -> {
                    insetsType.getMethod("setTouchableInsets", Int::class.java).invoke(args[0], TOUCHABLE_REGION)
                    (insetsType.getField("touchableRegion").get(args[0]) as Region).set(area)
                    null
                }
                "equals" -> proxy === args[0]
                "hashCode" -> System.identityHashCode(proxy)
                else -> null
            }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewTreeObserver::class.java.getMethod("addOnComputeInternalInsetsListener", listenerType).invoke(v.viewTreeObserver, listener)
            }
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }

    private companion object {
        const val TOUCHABLE_REGION = 3
    }
}
