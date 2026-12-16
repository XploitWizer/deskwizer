package com.xploitwizer.deskwizer.desktop

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.animation.PathInterpolator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.get
import com.xploitwizer.deskwizer.helper.DeskWindow
import com.xploitwizer.deskwizer.helper.IHelper
import java.util.concurrent.Executors

fun Box.toRect() = Rect(left, top, right, bottom)

/**
 * Something drawn in place of an app for a moment: a picture of it, or a plain card with its icon.
 *
 * Android moves, resizes and opens windows a little after it is told to. A cover hides that: it
 * follows the mouse exactly while the real window gets into position below it.
 */
class Cover(var picture: Bitmap?, var rect: Box) {
    var alpha = 1f
    /** Where [rect] is heading. */
    var target = rect
    /** Keep taking new pictures, so that a video goes on playing. */
    var live = false
}

/** One app window, with or without a place on the screen. */
class DeskFrame(val id: Int, val packageName: String) {
    /** Where the app is, or will be as soon as Android has moved it. */
    var box = Box(0, 0, 0, 0)
    var cover: Cover? = null
    /** Where it appears to be. */
    val shown get() = cover?.rect ?: box
    /** Where it was before it was snapped or maximized. */
    var restore: Box? = null
    var focused = false
    var minimized = false
    var closing = false
    /** The background colour the app declares. */
    var color = 0
    /** The colour along the top edge of what it really shows, once known. */
    var seenColor = 0
    /** What it showed when it was last put away. */
    var picture: Bitmap? = null
    /** Until then, reports of any other place are out of date. */
    var movingUntil = 0L
}

/** Open windows and everything that can be done to them. */
class Windows(private val layout: WindowLayout, private val helper: IHelper) {
    private val main = Handler(Looper.getMainLooper())
    private val photographer = Executors.newSingleThreadExecutor()
    private val frames = LinkedHashMap<Int, DeskFrame>()
    private val colors = HashMap<String, Int>()
    private var latest = emptyList<DeskWindow>()
    private var started = false

    /** All windows, front to back. Replaced on every change, so panels redraw. */
    var all by mutableStateOf(emptyList<DeskFrame>())
        private set
    val visible get() = all.filter { !it.minimized && !it.closing }

    /** Windows that are about to exist, or no longer do. Drawn above the others. */
    val ghosts = mutableListOf<DeskFrame>()

    /** A window came, went or changed place. */
    var onChange: () -> Unit = {}
    /** Only the picture changed. */
    var onMove: () -> Unit = {}
    /** Show a window shrinking into the dock, or growing out of it, and call back when done. */
    var flyAway: (DeskFrame, Bitmap, started: () -> Unit) -> Unit = { _, _, started -> started() }
    var flyBack: (DeskFrame, Bitmap, landed: () -> Unit) -> Unit = { _, _, landed -> landed() }

    private val lookAtFront = Runnable { visible.firstOrNull()?.let(::look) }
    private val readAgain = Runnable { update(latest) }

    fun update(windows: List<DeskWindow>) {
        latest = windows
        val now = SystemClock.uptimeMillis()
        val next = windows.map { w ->
            val box = Box(w.bounds.left, w.bounds.top, w.bounds.right, w.bounds.bottom)
            val frame = frames[w.id] ?: DeskFrame(w.id, w.packageName).also {
                it.box = box
                it.seenColor = colors[w.packageName] ?: 0
                frames[w.id] = it
                if (started && !w.minimized) welcome(it)
            }
            if (w.id == grab?.frame?.id) {
                // While dragging, our own position is the right one.
            } else if (box == frame.box) {
                frame.movingUntil = 0
            } else if (now >= frame.movingUntil) {
                frame.box = box
            }
            frame.minimized = w.minimized
            frame.color = w.color
            frame.focused = w.focused
            if (!w.minimized) frame.picture = null
            frame
        }
        started = true
        frames.keys.retainAll(next.map { it.id }.toSet())
        // While a menu or the launcher has the keyboard, the front window still counts as the current one.
        if (next.none { it.focused }) next.firstOrNull { !it.minimized }?.focused = true
        all = next
        // Windows that apps open by themselves can land with their title bar off screen.
        for (frame in visible) {
            val reachable = layout.moved(frame.box, 0, 0)
            if (frame !== grab?.frame && frame.box != reachable) place(frame, reachable)
        }
        onChange()
        main.removeCallbacks(lookAtFront)
        // Soon for apps that are quick, and again for those that show a blank page first.
        main.postDelayed(lookAtFront, LOOK_MS)
        main.postDelayed(lookAtFront, LOOK_MS * 4)
    }

    fun focus(frame: DeskFrame) {
        val picture = frame.picture
        if (!frame.minimized || picture == null) return helper.focus(frame.id)
        flyBack(frame, picture) {
            helper.focus(frame.id)
            uncover(frame, Cover(picture, frame.box).also { frame.cover = it }, after = OPEN_MS)
        }
    }

    /** Brings a window forward without showing where it comes from. */
    fun raise(frame: DeskFrame) = helper.focus(frame.id)

    fun close(frame: DeskFrame) {
        if (frame.minimized) return helper.close(frame.id)
        photograph(frame) { picture ->
            helper.close(frame.id)
            if (picture == null) return@photograph
            frame.closing = true
            main.postDelayed({ frame.closing = false; onChange() }, GIVE_UP_MS)
            val ghost = DeskFrame(GHOST, frame.packageName).apply { box = frame.box; focused = true; seenColor = frame.seenColor; color = frame.color }
            val cover = Cover(picture, frame.box)
            ghost.cover = cover
            ghosts += ghost
            val box = frame.box
            animate(CLOSE_MS, { t ->
                cover.alpha = 1 - t
                val dx = (box.width * 0.04f * t).toInt()
                val dy = (box.height * 0.04f * t).toInt()
                cover.rect = Box(box.left + dx, box.top + dy, box.right - dx, box.bottom - dy)
            }) { ghosts -= ghost }
        }
    }

    fun minimize(frame: DeskFrame) = photograph(frame) { picture ->
        if (frame.id !in frames || frame.minimized) return@photograph
        if (picture == null) return@photograph helper.minimize(frame.id)
        frame.picture = picture
        flyAway(frame, picture) { helper.minimize(frame.id) }
    }

    // Opening

    /** Shows at once that [packageName] is opening: a card grows from its icon to where its window will be. */
    fun announce(packageName: String, from: Box?, to: Box) {
        ghosts.removeAll { it.packageName == packageName }
        val start = Box(0, 0, to.width * 3 / 10, to.height * 3 / 10).let {
            it.offset((from?.let { f -> (f.left + f.right) / 2 } ?: ((to.left + to.right) / 2)) - it.width / 2, (from?.let { f -> (f.top + f.bottom) / 2 } ?: ((to.top + to.bottom) / 2)) - it.height / 2)
        }
        val ghost = DeskFrame(GHOST, packageName).apply { box = to; focused = true; seenColor = colors[packageName] ?: 0 }
        val cover = Cover(null, start).apply { target = to; alpha = 0f }
        ghost.cover = cover
        ghosts += ghost
        animate(GROW_MS, { t -> cover.rect = start.towards(cover.target, t); cover.alpha = (t * 3).coerceAtMost(1f) }) {}
        main.postDelayed({ if (ghosts.remove(ghost)) onMove() }, PATIENCE_MS)
    }

    /** Hides a new window behind its card until the app has had time to draw. */
    private fun welcome(frame: DeskFrame) {
        val ghost = ghosts.find { it.packageName == frame.packageName && it.cover?.picture == null }
        ghosts.remove(ghost)
        val cover = ghost?.cover ?: Cover(null, frame.box)
        cover.target = frame.box
        if (cover.rect == ghost?.box) cover.rect = frame.box
        frame.cover = cover
        uncover(frame, cover, after = OPEN_MS)
    }

    // Moving

    /** A window held by the mouse. Its picture is taken when it is pressed, so it is ready when it moves. */
    private class Grab(val frame: DeskFrame) {
        var ready = false
        var picture: Bitmap? = null
        var wanted: Box? = null
    }

    private var grab: Grab? = null

    /** What belongs where a strip of the parked window shows: a piece of another window, or of the wallpaper. */
    class Patch(val window: DeskFrame?, val picture: Bitmap?)

    var patch: Patch? = null
        private set

    fun press(frame: DeskFrame) {
        val held = Grab(frame)
        grab = held
        photograph(frame) { picture ->
            held.picture = picture
            held.ready = true
            if (grab === held) held.wanted?.let { carry(held, it) }
        }
    }

    fun drag(frame: DeskFrame, start: Box, dx: Int, dy: Int) {
        val held = grab ?: return
        val box = layout.moved(start, dx, dy)
        held.wanted = box
        if (held.ready) carry(held, box)
    }

    private fun carry(held: Grab, box: Box) {
        val frame = held.frame
        frame.box = box
        val picture = held.picture ?: return place(frame, box)
        val cover = frame.cover
        if (cover?.picture != null && cover.alpha == 1f) {
            cover.rect = box
            cover.target = box
        } else {
            val moving = Cover(picture, box).apply { live = true }
            frame.cover = moving
            // The real window waits out of sight, except for a strip that is painted over.
            val below = visible.find { it !== frame && it.box.overlaps(layout.strip) }
            fun park() {
                patch = Patch(below, null)
                afterDrawing { if (grab === held) helper.setBounds(frame.id, layout.parked(box).toRect()) }
            }
            if (below == null) park() else photograph(below) {
                park()
                patch = Patch(below, it)
            }
            refresh(frame, moving)
        }
        onMove()
    }

    private fun refresh(frame: DeskFrame, cover: Cover) {
        main.postDelayed({
            if (frame.cover === cover && cover.live) photograph(frame) { picture ->
                if (picture != null && cover.live) {
                    cover.picture = picture
                    onMove()
                    refresh(frame, cover)
                }
            }
        }, REFRESH_MS)
    }

    /** Ends what [press] began. [target] is where the window snaps to, or null to leave it where it is. */
    fun release(frame: DeskFrame, target: Box?) {
        val held = grab ?: return
        grab = null
        val box = target ?: held.wanted ?: return
        if (frame.cover == null || held.picture == null) return place(frame, box)
        glide(frame, box)
    }

    /** Moves a window to [box] in one smooth motion. */
    fun moveTo(frame: DeskFrame, box: Box) = photograph(frame) { picture ->
        if (picture != null) frame.cover = Cover(picture, frame.box)
        glide(frame, box)
    }

    private fun glide(frame: DeskFrame, box: Box) {
        val cover = frame.cover ?: return place(frame, box)
        val from = cover.rect
        cover.target = box
        frame.box = box
        afterDrawing { place(frame, box) }
        // A shrinking cover would uncover the old window, so that gets a head start.
        val shrinks = box.width < from.width || box.height < from.height
        if (from != box) animate(GLIDE_MS, wait = if (shrinks) HEAD_START_MS else 0, step = { t -> cover.rect = from.towards(cover.target, t) }, end = { onChange() })
        main.postDelayed({ if (grab == null) { patch = null; onMove() } }, MOVE_MS)
        // Pictures of an app that is changing size would show it half done.
        if (from.width != box.width || from.height != box.height) cover.live = false
        uncover(frame, cover, after = MOVE_MS)
    }

    fun toggleMaximize(frame: DeskFrame) {
        if (frame.box == layout.maximized) {
            moveTo(frame, frame.restore ?: layout.initial(0))
            frame.restore = null
        } else {
            if (!layout.isTiled(frame.box)) frame.restore = frame.box
            moveTo(frame, layout.maximized)
        }
    }

    private fun place(frame: DeskFrame, box: Box) {
        frame.box = box
        frame.movingUntil = SystemClock.uptimeMillis() + SETTLE_MS
        helper.setBounds(frame.id, box.toRect())
        // If the app refuses the new size, what Android reported in the meantime was right after all.
        main.removeCallbacks(readAgain)
        main.postDelayed(readAgain, SETTLE_MS + 50)
        onChange()
    }

    private fun uncover(frame: DeskFrame, cover: Cover, after: Long) {
        main.postDelayed({
            if (frame.cover !== cover || grab?.frame === frame) return@postDelayed
            cover.live = false
            animate(FADE_MS, { t -> cover.alpha = 1 - t }) {
                if (frame.cover === cover) frame.cover = null
                onChange()
            }
        }, after)
    }

    // Pictures

    /** Fetches a picture of the window without holding up the screen. */
    fun photograph(frame: DeskFrame, onReady: (Bitmap?) -> Unit) {
        if (frame.minimized) return onReady(frame.picture)
        photographer.execute {
            val picture = runCatching {
                helper.picture(frame.id)?.use { Bitmap.wrapHardwareBuffer(it, null) }
            }.onFailure { Log.w("Deskwizer", "No picture of ${frame.packageName}", it) }.getOrNull()
            main.post { onReady(picture) }
        }
    }

    /** Between light and dark, every app changes its colours. */
    fun onLightChanged() {
        colors.clear()
        all.forEach { it.seenColor = 0 }
        main.postDelayed({ visible.forEach(::look) }, LOOK_MS * 2)
    }

    /** Apps often colour their header differently from what they declare, so look at it. */
    private fun look(frame: DeskFrame) = photograph(frame) { picture ->
        if (picture == null) return@photograph
        photographer.execute {
            val color = headerColor(picture)
            main.post {
                if (color != 0 && color != frame.seenColor) {
                    frame.seenColor = color
                    colors[frame.packageName] = color
                    onMove()
                }
            }
        }
    }

    /** The colour most of the top edge has, or 0 if it has many. */
    private fun headerColor(picture: Bitmap): Int {
        val readable = picture.copy(Bitmap.Config.ARGB_8888, false) ?: return 0
        val colors = List(SAMPLES) { readable[(readable.width * (it + 0.5f) / SAMPLES).toInt(), 2] }
        readable.recycle()
        val (color, count) = colors.groupingBy { it }.eachCount().maxBy { it.value }
        return if (count >= SAMPLES * 2 / 3) color or 0xFF000000.toInt() else 0
    }

    private fun animate(duration: Long, step: (Float) -> Unit, wait: Long = 0, end: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            startDelay = wait
            interpolator = SMOOTH
            addUpdateListener { step(it.animatedValue as Float); onMove() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { end(); onMove() }
            })
            start()
        }
        onMove()
    }

    /** Runs [action] once what was just changed is on the screen. */
    private fun afterDrawing(action: () -> Unit) {
        Choreographer.getInstance().postFrameCallback { Choreographer.getInstance().postFrameCallback { action() } }
    }

    private companion object {
        const val GHOST = -1
        const val SAMPLES = 24

        /** Long enough for a page to have finished sliding in. */
        const val LOOK_MS = 700L
        const val SETTLE_MS = 1_000L
        const val GROW_MS = 240L
        const val GLIDE_MS = 220L
        const val HEAD_START_MS = 80L
        const val CLOSE_MS = 160L
        const val FADE_MS = 140L
        /** Android usually moves a window within a tenth of this, but a busy app can hold it up. */
        const val MOVE_MS = 600L
        const val OPEN_MS = 480L
        const val REFRESH_MS = 80L
        const val GIVE_UP_MS = 1_500L
        const val PATIENCE_MS = 6_000L
        val SMOOTH = PathInterpolator(0.2f, 0f, 0.1f, 1f)
    }
}
