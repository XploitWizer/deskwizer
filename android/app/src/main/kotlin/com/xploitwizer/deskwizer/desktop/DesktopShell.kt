package com.xploitwizer.deskwizer.desktop

import android.app.ActivityManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.layout.Box as ComposeBox
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.helper.DeskWindow
import com.xploitwizer.deskwizer.helper.IHelper
import com.xploitwizer.deskwizer.helper.IWindowListener
import com.xploitwizer.deskwizer.remote.Remote
import kotlin.concurrent.thread

/**
 * Puts the desktop together on the display [context] belongs to: wallpaper, window frames, top bar,
 * dock, launcher and panels.
 *
 * They are system windows, because Android hides the overlays of ordinary apps whenever a
 * sensitive app such as Settings or a bank is open, and those need title bars too.
 */
class DesktopShell(private val context: Context, private val helper: IHelper) {
    private val main = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val screen = screenSize()
    private val everything = Box(0, 0, screen.x, screen.y)
    private val layout = WindowLayout(screen.x, screen.y, px(MENU), px(TITLE_BAR), px(DockSize.HEIGHT + 2 * DockSize.MARGIN), px(48), px(32))
    private val overlays = Overlays(context, helper, IntSize(screen.x, screen.y))
    private val windows = Windows(layout, helper)
    private val desk = Desk(context, helper, windows, layout)
    private val phone = PhoneStatus(context)
    private val dock = DockState()
    private val strip = Box(0, screen.y - px(DockSize.STRIP), screen.x, screen.y)
    private val chrome = WindowChrome(context, layout, windows, ::dockPlace)
    private val cursor = Cursor(context)
    private var panel: Pair<Panel, View>? = null
    private var dismissed: Pair<Panel, Long>? = null

    /** The launcher or the overview; only one can be open. */
    private var curtain: View? = null
    private var leaving by mutableStateOf(false)

    fun start() {
        Wallpaper.start(context, screen.x, screen.y, isDark())
        windows.flyAway = chrome::flyAway
        windows.flyBack = chrome::flyBack
        val low = context.getSystemService(ActivityManager::class.java).isLowRamDevice

        val top = Box(0, 0, screen.x, px(MENU))
        val topView = overlays.compose(top) {
            // Everything that is not Compose follows light, dark and the accent colour from here.
            val look = LocalLook.current
            SideEffect { if (chrome.look !== look) { if (chrome.look.dark != look.dark) windows.onLightChanged(); chrome.look = look; Wallpaper.onLightChanged(screen.x, screen.y, look.dark) } }
            TopBar(desk, phone, ::toggle)
        }
        lateinit var touch: TouchArea
        val dockView = overlays.compose(strip) { Dock(desk, dock, touch, lively = !low, ::iconPlace, ::toggleLauncher, ::toggleOverview) }
        touch = TouchArea(dockView)
        dockView.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) dock.menuFor = null
            false
        }
        helper.trust(true)
        overlays.show(chrome, everything, trusted = true)
        overlays.show(topView, top, trusted = true)
        overlays.show(dockView, strip, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, trusted = true)
        helper.trust(false)
        overlays.keepOnTop(cursor, everything)
        ScreenConnection.remote = Remote(helper, screen.x, screen.y).apply {
            onPointer = cursor::moveTo
            onApps = ::toggleLauncher
        }

        thread(name = "apps") {
            val loaded = AppCatalog.load(context, px(96))
            main.post {
                desk.onCatalogLoaded(loaded)
                chrome.catalog = loaded
                main.postDelayed(::warmUp, WARM_UP_MS)
            }
        }
        helper.setWindowListener(object : IWindowListener.Stub() {
            override fun onWindowsChanged(list: List<DeskWindow>) {
                main.post {
                    windows.update(list)
                    desk.onWindowsChanged()
                    dock.covered = desk.current?.let { layout.frame(it.box).overlaps(dockBox()) } == true
                }
            }
        })
    }

    private fun dockBox(): Box {
        val half = maxOf(screen.x / 8, dock.places.values.maxOfOrNull { (it.right - screen.x / 2).toInt() } ?: 0)
        return Box(screen.x / 2 - half, screen.y - px(DockSize.HEIGHT + DockSize.MARGIN), screen.x / 2 + half, screen.y)
    }

    private fun iconPlace(packageName: String): Box? = dock.places[packageName]?.let {
        Box(it.left.toInt(), it.top.toInt() + strip.top, it.right.toInt(), it.bottom.toInt() + strip.top)
    }

    private fun dockPlace(frame: DeskFrame): RectF {
        val icon = iconPlace(frame.packageName) ?: return RectF(screen.x / 2f, screen.y - 40f, screen.x / 2f + 40, screen.y.toFloat())
        return RectF(icon.toRect())
    }

    // Panels that hang from the top bar

    private fun toggle(which: Panel) {
        // The click that opened this method may just have closed the panel, as a click outside it.
        val closed = dismissed
        dismissed = null
        if (closed != null && closed.first == which && SystemClock.uptimeMillis() - closed.second < REOPEN_MS) return
        closePanel()
        val width = px(400)
        val left = if (which == Panel.MENU) 0 else screen.x - width
        val box = Box(left, px(MENU), left + width, px(MENU + 560))
        lateinit var touch: TouchArea
        val view = overlays.compose(box) {
            ComposeBox(Modifier.fillMaxSize()) {
                val place = Modifier.align(if (which == Panel.MENU) Alignment.TopStart else Alignment.TopEnd).padding(8.dp)
                ComposeBox(place.onGloballyPositioned { touch[which] = it.boundsInRoot() }) {
                    when (which) {
                        Panel.MENU -> MainMenu(::toggleLauncher, ::toggleOverview, { desk.openSettings(Settings.ACTION_SETTINGS) }, ::closePanel)
                        Panel.CONTROLS -> Controls(desk, phone, { Wallpaper.choose(context, it, screen.x, screen.y, isDark()) }, ::closePanel)
                        Panel.CALENDAR -> Month(phone)
                    }
                }
            }
        }
        touch = TouchArea(view)
        view.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) view.post {
                dismissed = which to SystemClock.uptimeMillis()
                closePanel()
            }
            false
        }
        panel = which to view
        overlays.show(view, box, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
    }

    private fun closePanel() {
        panel?.let { overlays.hide(it.second) }
        panel = null
    }

    // Full-screen views

    private fun toggleLauncher() {
        if (curtain != null) return closeLauncher()
        leaving = false
        raise(overlays.compose(everything) { Launcher(desk, leaving, ::closeLauncher) })
    }

    /** Draws the launcher once, unseen. The first time is slow, and people start typing at once. */
    private fun warmUp() {
        if (curtain != null) return
        val view = overlays.compose(everything) { Launcher(desk, leaving = true) {} }
        overlays.show(view, everything, LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE)
        main.postDelayed({ overlays.hide(view) }, WARM_UP_MS)
    }

    private fun closeLauncher() {
        if (leaving) return
        leaving = true
        val view = curtain
        main.postDelayed({ drop(view) }, LAUNCHER_MS.toLong())
    }

    private fun toggleOverview() {
        if (curtain != null) return
        val open = windows.all
        val pictures = HashMap<Int, android.graphics.Bitmap?>()
        fun show() {
            if (curtain != null) return
            val items = open.map { OverviewItem(it, desk.catalog[it.packageName], pictures[it.id]) }
            lateinit var view: View
            view = overlays.compose(everything) { Overview(items, layout.bar, windows::raise, windows::close) { drop(view) } }
            raise(view)
        }
        if (open.isEmpty()) return show()
        for (window in open) windows.photograph(window) {
            pictures[window.id] = it
            if (pictures.size == open.size) show()
        }
    }

    private fun raise(view: View) {
        curtain = view
        overlays.show(view, everything, flags = 0)
    }

    private fun drop(view: View?) {
        view?.let(overlays::hide)
        if (curtain === view) curtain = null
        leaving = false
    }

    private fun isDark() = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun px(dp: Int) = (dp * density).toInt()

    @Suppress("DEPRECATION")
    private fun screenSize() = Point().also { context.display!!.getRealSize(it) }

    private companion object {
        const val MENU = 32
        const val TITLE_BAR = 36
        const val REOPEN_MS = 300
        const val WARM_UP_MS = 600L
    }
}
