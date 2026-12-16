package com.xploitwizer.deskwizer.tv

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xploitwizer.deskwizer.desktop.TopWindow
import com.xploitwizer.deskwizer.helper.IHelper
import com.xploitwizer.deskwizer.remote.Remote

/**
 * TVs, monitors and projectors that Android itself drives: on a USB-C to HDMI cable, over Miracast,
 * or through a dock. Android treats them all as displays of the phone, so one way fits all.
 */
object Tvs {
    /** Their names by display id. */
    var connected by mutableStateOf(emptyMap<Int, String>())
        private set

    private val windows = HashMap<Int, Pair<WindowManager, View>>()

    /** Shows the desktop on every TV there is and on every one that appears. */
    fun watch(context: Context, helper: IHelper, remote: Remote, desktopId: Int) {
        if (!DesktopView.isSupported) return
        val displays = context.getSystemService(DisplayManager::class.java)
        fun refresh() {
            val now = displays.displays.filter { it.displayId != desktopId && isTv(it) }.associateBy { it.displayId }
            for (id in windows.keys - now.keys) windows.remove(id)?.let { (manager, view) ->
                // Android has often removed it together with the display.
                runCatching { manager.removeViewImmediate(view) }
            }
            for ((id, display) in now) if (id !in windows) try {
                windows[id] = open(context, display, helper, remote)
            } catch (e: RuntimeException) {
                Log.e("Deskwizer", "Cannot show the desktop on ${display.name}", e)
            }
            connected = now.filterKeys { it in windows }.mapValues { it.value.name }
        }
        displays.registerDisplayListener(object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = refresh()
            override fun onDisplayRemoved(id: Int) = refresh()
            override fun onDisplayChanged(id: Int) = Unit
        }, Handler(Looper.getMainLooper()))
        refresh()
    }

    /**
     * A window above everything else there. As an ordinary app the desktop would get a title bar and
     * a taskbar from Android, which has a simple desktop of its own for TVs on newer phones.
     */
    private fun open(context: Context, display: Display, helper: IHelper, remote: Remote): Pair<WindowManager, View> {
        val there = context.createDisplayContext(display)
        val manager = there.getSystemService(WindowManager::class.java)
        val view = DesktopView(there, remote)
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, TopWindow.ABOVE_ALL,
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or LayoutParams.FLAG_KEEP_SCREEN_ON or LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "Deskwizer TV"
        }
        TopWindow.add(manager, view, params, helper)
        return manager to view
    }

    /** Android marks displays that are meant to show something else than the phone. */
    private fun isTv(display: Display) =
        display.displayId != Display.DEFAULT_DISPLAY && !display.name.startsWith("Deskwizer") && display.flags and Display.FLAG_PRESENTATION != 0
}
