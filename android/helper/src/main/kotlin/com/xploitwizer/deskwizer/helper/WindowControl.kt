package com.xploitwizer.deskwizer.helper

import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.hardware.HardwareBuffer
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Display
import com.xploitwizer.deskwizer.helper.SystemApi.color
import com.xploitwizer.deskwizer.helper.SystemApi.hasFocus
import com.xploitwizer.deskwizer.helper.SystemApi.windowBounds
import com.xploitwizer.deskwizer.helper.SystemApi.windowingMode

/** Opens, moves and closes app windows on the desktop display for the Deskwizer app. */
internal class WindowControl(private val displayId: Int, private val onDesktopDied: () -> Unit) {
    private val handler = Handler(HandlerThread("windows").apply { start() }.looper)
    private val moves = LinkedHashMap<Int, Rect>()
    /**
     * Where each window belongs. Android may assign a window new bounds on its own when the app opens
     * another page, without moving the picture, so unrequested changes are undone.
     */
    private val placements = HashMap<Int, Placement>()
    /** Windows the user put away. Android has no such state; they simply lie behind the wallpaper. */
    private val minimized = HashSet<Int>()
    private var listener: IWindowListener? = null
    private var last: List<List<Any>>? = null
    private val refreshTask = Runnable { guarded(::refresh) }
    private val moveTask = Runnable { guarded(::applyMoves) }

    init {
        SystemApi.watchTasks(::scheduleRefresh)
    }

    fun setListener(listener: IWindowListener?) = run {
        this.listener = listener
        listener?.asBinder()?.linkToDeath({ run { if (this.listener === listener) { this.listener = null; onDesktopDied() } } }, 0)
        last = null
        refresh()
    }

    fun launch(app: ComponentName, bounds: Rect) = run {
        val open = SystemApi.runningTasks(displayId).find { it.baseActivity?.packageName == app.packageName }
        if (open != null) {
            show(open.taskId)
        } else {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            SystemApi.startActivity(intent, SystemApi.windowOptions(displayId, SystemApi.WINDOWING_FREEFORM, bounds))
        }
    }

    fun showDesktopOnPhone() = run {
        val page = Intent().setComponent(ComponentName(Main.APP, "${Main.APP}.tv.TvActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        SystemApi.startActivity(page, SystemApi.windowOptions(Display.DEFAULT_DISPLAY, SystemApi.WINDOWING_FULLSCREEN))
    }

    fun openSettings(intent: Intent, bounds: Rect) = run {
        // This starts with the rights of the shell, so it must not become a way to start just anything.
        require(intent.action?.startsWith("android.settings.") == true) { "Not a settings page: ${intent.action}" }
        intent.component = null
        intent.selector = null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        SystemApi.startActivity(intent, SystemApi.windowOptions(displayId, SystemApi.WINDOWING_FREEFORM, bounds))
    }

    fun setBounds(windowId: Int, bounds: Rect) {
        // While dragging only the newest position matters.
        val first = synchronized(moves) { moves.put(windowId, bounds) == null }
        if (first) handler.post(moveTask)
    }

    fun focus(windowId: Int) = run { show(windowId) }

    fun minimize(windowId: Int) = run {
        openWindows().find { it.taskId == windowId }?.let {
            SystemApi.sendToBack(it)
            minimized += windowId
            scheduleRefresh()
        }
    }

    /** Only windows on the desktop; the phone's own screen is none of the app's business. */
    fun picture(windowId: Int): HardwareBuffer? = try {
        if (openWindows().any { it.taskId == windowId }) SystemApi.picture(windowId) else null
    } catch (e: Exception) {
        System.err.println("No picture of window $windowId: $e")
        null
    }

    private fun show(windowId: Int) {
        minimized -= windowId
        SystemApi.focusTask(windowId)
        scheduleRefresh()
    }

    fun close(windowId: Int) = run { SystemApi.removeTask(windowId) }

    /** Puts app windows back above a wallpaper that was just opened, keeping their order. */
    fun raiseWindows() = run { openWindows().reversed().forEach { SystemApi.focusTask(it.taskId) } }

    private fun applyMoves() {
        // Android queues moves and shows every one of them. Sending them faster than it keeps up with
        // would leave windows trailing behind for seconds, so wait for the last one to arrive.
        val shown = SystemApi.windowPlaces(displayId)
        val now = SystemClock.uptimeMillis()
        var waiting = false
        val batch = synchronized(moves) {
            val ready = moves.filterKeys { id ->
                val last = placements[id]
                last == null || shown[id] == null || now - last.time >= SETTLE_MS ||
                    (shown[id] == last.bounds && now - last.time >= MOVE_INTERVAL_MS)
            }
            moves.keys.removeAll(ready.keys)
            waiting = moves.isNotEmpty()
            ready
        }
        for ((id, bounds) in batch) if (id in shown) place(id, bounds)
        if (waiting) {
            handler.removeCallbacks(moveTask)
            handler.postDelayed(moveTask, MOVE_CHECK_MS)
        }
        scheduleRefresh()
    }

    private fun place(id: Int, bounds: Rect) {
        placements[id] = Placement(bounds, SystemClock.uptimeMillis())
        SystemApi.resizeTask(id, bounds)
    }

    /** Where a window belongs, given where Android says it is. */
    private fun settle(id: Int, actual: Rect): Rect {
        val placement = placements.getOrPut(id) { Placement(actual, 0) }
        if (actual == placement.bounds) {
            placement.corrections = 0
        } else if (actual == placement.refused) {
            // Our correction did arrive, only after we had given up on it.
            placements[id] = Placement(actual, 0)
        } else if (SystemClock.uptimeMillis() - placement.time < SETTLE_MS) {
            // Android applies moves in its own time; look again once it has had the chance.
            handler.postDelayed(refreshTask, SETTLE_MS)
        } else if (placement.corrections < MAX_CORRECTIONS) {
            val corrections = placement.corrections + 1
            place(id, placement.bounds)
            placements.getValue(id).corrections = corrections
            handler.postDelayed(refreshTask, SETTLE_MS)
        } else {
            // The app insists, for example on a minimum size. Fighting it would never end. Look once
            // more, though: the title bar must never be drawn where the window is not.
            placements[id] = Placement(actual, 0, refused = placement.bounds)
            handler.postDelayed(refreshTask, SETTLE_MS * 2)
        }
        return placements.getValue(id).bounds
    }

    private fun openWindows() = SystemApi.runningTasks(displayId)
        .filter { it.windowingMode == SystemApi.WINDOWING_FREEFORM && it.baseActivity != null }

    private fun scheduleRefresh() {
        handler.removeCallbacks(refreshTask)
        handler.postDelayed(refreshTask, 30)
    }

    private fun refresh() {
        val target = listener ?: return
        val tasks = openWindows()
        val places = SystemApi.windowPlaces(displayId)
        placements.keys.retainAll(tasks.map { it.taskId }.toSet())
        minimized.retainAll(placements.keys)
        // Apps can bring themselves back, for example when a link opens in them.
        minimized.removeAll(tasks.filter { it.hasFocus }.map { it.taskId }.toSet())
        val windows = tasks.map { task ->
            DeskWindow().apply {
                id = task.taskId
                packageName = task.baseActivity!!.packageName
                bounds = settle(task.taskId, places[task.taskId] ?: task.windowBounds)
                focused = task.hasFocus
                minimized = task.taskId in this@WindowControl.minimized
                color = task.color
            }
        }
        val state = windows.map { listOf(it.id, it.bounds, it.focused, it.minimized, it.color) }
        if (state != last) {
            last = state
            target.onWindowsChanged(windows)
        }
    }

    private fun run(block: () -> Unit) {
        handler.post { guarded(block) }
    }

    /** One misbehaving app must not take the whole desktop down. */
    private fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            System.err.println("Window control: $e")
        }
    }

    private class Placement(val bounds: Rect, val time: Long, val refused: Rect? = null) {
        var corrections = 0
    }

    private companion object {
        const val SETTLE_MS = 400L
        const val MAX_CORRECTIONS = 4
        const val MOVE_INTERVAL_MS = 32L
        const val MOVE_CHECK_MS = 8L
    }
}
