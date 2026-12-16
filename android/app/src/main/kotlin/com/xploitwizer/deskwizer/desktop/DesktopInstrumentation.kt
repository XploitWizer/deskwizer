package com.xploitwizer.deskwizer.desktop

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import com.xploitwizer.deskwizer.HelperLink
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.helper.IHelper
import com.xploitwizer.deskwizer.helper.Main
import com.xploitwizer.deskwizer.tv.Tvs

/** Entry point of the desktop inside the app's own process. Only the helper starts it. */
class DesktopInstrumentation : Instrumentation() {
    private var helper: IBinder? = null
    private lateinit var context: Context

    override fun onCreate(arguments: Bundle) {
        helper = arguments.getBinder(Main.EXTRA_HELPER)
        helper?.let { claimSystemWindows(HelperLink.to(it), arguments.getInt(Main.EXTRA_DISPLAY, -1)) }
        start()
    }

    /**
     * Settings and bank apps hide the overlays of ordinary apps. Android decides once, when a process
     * opens its first window, whether it is ordinary, so that has to happen while the helper lends
     * its right. Here, no activity of this app can have opened one yet; any later, one might.
     */
    private fun claimSystemWindows(helper: IHelper, displayId: Int) {
        val display = targetContext.getSystemService(DisplayManager::class.java).getDisplay(displayId)
        context = targetContext.createDisplayContext(display).createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        val manager = context.getSystemService(WindowManager::class.java)
        val first = View(context)
        helper.trust(true)
        manager.addView(first, LayoutParams(1, 1, LayoutParams.TYPE_APPLICATION_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT))
        helper.trust(false)
        manager.removeView(first)
    }

    override fun onStart() {
        val binder = helper ?: return finish(Activity.RESULT_CANCELED, Bundle())
        // Without the helper there is no desktop to draw.
        binder.linkToDeath({ finish(Activity.RESULT_OK, Bundle()) }, 0)
        val helper = HelperLink.to(binder)
        runOnMainSync {
            ScreenConnection.attach(targetContext, helper)
            DesktopShell(context, helper).start()
            ScreenConnection.remote?.let { Tvs.watch(targetContext, helper, it, context.display!!.displayId) }
        }
    }
}
