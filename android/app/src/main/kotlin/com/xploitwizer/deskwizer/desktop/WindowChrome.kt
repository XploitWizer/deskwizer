package com.xploitwizer.deskwizer.desktop

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import kotlin.math.abs

/**
 * Title bars, shadows, rounded corners and window animations.
 *
 * One plain View draws all of it, for every window. Android gives apps no way to sort overlays
 * between other apps' windows, so this draws above all of them and leaves out what a window further
 * in front should cover. A single picture can also never fall apart while windows move.
 */
@SuppressLint("ViewConstructor")
class WindowChrome(
    context: Context,
    private val layout: WindowLayout,
    private val windows: Windows,
    /** The icon a window shrinks into. */
    private val dockPlace: (DeskFrame) -> RectF,
) : View(context) {
    var catalog = AppCatalog.EMPTY
        set(value) { field = value; invalidate() }
    var look = Look(false, androidx.compose.ui.graphics.Color.Blue)
        set(value) { field = value; invalidate() }

    private val dp = resources.displayMetrics.density
    private val bar = layout.bar.toFloat()
    private val radius = 12 * dp
    private val touch = TouchArea(this)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wallpaper = Paint()
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hairline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13 * dp
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val shadow = Shadow(blur = 44 * dp, radius = radius)
    private val flights = mutableListOf<Flight>()

    init {
        windows.onChange = ::onWindowsChanged
        windows.onMove = ::invalidate
        Wallpaper.observe {
            wallpaper.shader = Wallpaper.picture?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            invalidate()
        }
    }

    // Drawing

    override fun onDraw(canvas: Canvas) {
        val shown = windows.ghosts + windows.visible.filter { f -> flights.none { it.hides(f) } }
        val shapes = shown.mapIndexed { i, f -> shapeOf(f, behind = shown.subList(i + 1, shown.size)) }
        windows.patch?.let { drawPatch(canvas, it) }
        val held = gesture?.takeIf { it.preview != null }
        for (i in shown.indices.reversed()) canvas.withSave {
            // Below the window that is being dropped, but above all others.
            if (shown[i] === held?.target?.frame && held.target.edges == 0) drawPreview(this, held.preview!!, around = shapes[i])
            for (j in 0 until i) if (near(shown[i], shown[j])) clipOutPath(shapes[j].path)
            drawFrame(this, shown[i], shapes[i])
        }
        if (held != null && held.target.edges != 0) drawPreview(canvas, held.preview!!, around = null)
        flights.forEach { it.draw(canvas) }
    }

    /** The outline of a window with its title bar, and which of the lower corners may be rounded. */
    private class Shape(val rect: RectF, val path: Path, val tiled: Boolean, val roundLeft: Boolean, val roundRight: Boolean)

    private fun shapeOf(f: DeskFrame, behind: List<DeskFrame>): Shape {
        val b = layout.frame(f.shown)
        val rect = RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val tiled = layout.isTiled(f.shown)
        // The app itself has square corners. They can only be painted over with what is known to
        // lie behind, and that is the wallpaper.
        val r = radius.toInt()
        fun onWallpaper(left: Int) = !tiled && Box(left, b.bottom - r, left + r, b.bottom).let { corner -> (f.cover != null || behind.none { layout.frame(it.shown).overlaps(corner) }) }
        val roundLeft = onWallpaper(b.left)
        val roundRight = onWallpaper(b.right - r)
        val top = if (tiled) 0f else radius
        val bl = if (roundLeft) radius else 0f
        val br = if (roundRight) radius else 0f
        val path = Path().apply { addRoundRect(rect, floatArrayOf(top, top, top, top, br, br, bl, bl), Path.Direction.CW) }
        return Shape(rect, path, tiled, roundLeft, roundRight)
    }

    private fun near(a: DeskFrame, b: DeskFrame): Boolean {
        val reach = (shadow.reach + 8 * dp).toInt()
        val box = layout.frame(a.shown)
        return Box(box.left - reach, box.top - reach, box.right + reach, box.bottom + reach).overlaps(layout.frame(b.shown))
    }

    private fun drawPatch(canvas: Canvas, patch: Windows.Patch) {
        val area = layout.strip.toRect()
        val window = patch.window
        val picture = patch.picture
        if (window == null || picture == null) return canvas.drawRect(area, wallpaper)
        canvas.withClip(area) {
            if (!layout.strip.let { window.box.contains(it.left, it.top) && window.box.contains(it.right - 1, it.bottom - 1) }) drawRect(area, wallpaper)
            image.alpha = 255
            drawBitmap(picture, null, window.box.toRect(), image)
        }
    }

    private fun drawFrame(canvas: Canvas, f: DeskFrame, shape: Shape) {
        val rect = shape.rect
        val cover = f.cover
        // Without a window below, the frame comes and goes with its cover.
        val ghost = f in windows.ghosts && cover != null && cover.alpha < 1f
        if (ghost) canvas.saveLayerAlpha(rect.left - shadow.reach, rect.top - shadow.reach, rect.right + shadow.reach, rect.bottom + shadow.reach * 1.5f, (cover.alpha * 255).toInt())
        if (!shape.tiled) canvas.withSave {
            clipOutPath(shape.path)
            if (cover == null && shape.roundLeft) drawRect(rect.left, rect.bottom - radius, rect.left + radius, rect.bottom, wallpaper)
            if (cover == null && shape.roundRight) drawRect(rect.right - radius, rect.bottom - radius, rect.right, rect.bottom, wallpaper)
            shadow.draw(this, rect, if (f.focused) 0.50f else 0.28f)
        }

        val color = barColor(f)
        if (cover != null) drawCover(canvas, f, cover, shape, if (ghost) 1f else cover.alpha)
        val ink = if (ColorUtils.calculateLuminance(color) > 0.4) INK_DARK else INK_LIGHT
        fill.color = color
        canvas.withClip(rect.left, rect.top, rect.right, rect.top + bar) { drawPath(shape.path, fill) }
        drawTitle(canvas, f, rect, ink)
        if (!shape.tiled) {
            hairline.color = if (look.dark) Color.argb(46, 255, 255, 255) else Color.argb(34, 0, 0, 0)
            canvas.drawPath(shape.path, hairline)
        }
        val hot = hover
        if (hot != null && hot.frame === f && hot.edges != 0) drawEdges(canvas, rect, hot.edges)
        if (ghost) canvas.restore()
    }

    private fun drawCover(canvas: Canvas, f: DeskFrame, cover: Cover, shape: Shape, alpha: Float) = canvas.withClip(shape.path) {
        val area = RectF(shape.rect.left, shape.rect.top + bar, shape.rect.right, shape.rect.bottom)
        val picture = cover.picture
        image.alpha = (alpha * 255).toInt()
        if (picture != null) return@withClip drawBitmap(picture, null, area, image)
        // The same colour and icon as the app's own start screen, which takes over below.
        fill.color = if (Color.alpha(f.color) == 255) f.color else plainBar
        fill.alpha = (alpha * 255).toInt()
        drawRect(area, fill)
        val size = 88 * dp
        catalog[f.packageName]?.let { drawBitmap(it.bitmap, null, RectF(area.centerX() - size / 2, area.centerY() - size / 2, area.centerX() + size / 2, area.centerY() + size / 2), image) }
    }

    private val plainBar get() = if (look.dark) BAR_DARK else BAR_LIGHT

    /** The title bar takes the app's own colour, so both look like one window. */
    private fun barColor(f: DeskFrame): Int {
        val own = if (f.seenColor != 0) f.seenColor else if (Color.alpha(f.color) == 255) f.color else plainBar
        return if (f.focused) own else ColorUtils.blendARGB(own, Color.GRAY, 0.10f)
    }

    private fun drawTitle(canvas: Canvas, f: DeskFrame, rect: RectF, ink: Int) {
        val strength = if (f.focused) 235 else 130
        val middle = rect.top + bar / 2
        val app = catalog[f.packageName]
        val label = app?.label ?: f.packageName
        val iconSize = 20 * dp
        val room = rect.width() - 2 * (BUTTONS * buttonWidth + 14 * dp) - iconSize - 8 * dp
        text.color = ColorUtils.setAlphaComponent(ink, strength)
        image.alpha = if (f.focused) 255 else 170
        val title = TextUtils.ellipsize(label, text, room.coerceAtLeast(0f), TextUtils.TruncateAt.END)
        val width = iconSize + 8 * dp + text.measureText(title, 0, title.length)
        val x = rect.centerX() - width / 2
        app?.let { canvas.drawBitmap(it.bitmap, null, RectF(x, middle - iconSize / 2, x + iconSize, middle + iconSize / 2), image) }
        canvas.drawText(title, 0, title.length, x + iconSize + 8 * dp, middle - (text.ascent() + text.descent()) / 2, text)

        for (button in 0 until BUTTONS) {
            val cx = buttonCenter(rect, button)
            val hot = hover?.let { it.frame === f && it.button == button } == true
            if (hot) {
                fill.color = if (button == CLOSE) Danger.toArgb() else ColorUtils.setAlphaComponent(ink, if (gesture != null) 60 else 34)
                canvas.drawCircle(cx, middle, 13 * dp, fill)
            }
            glyph.color = if (hot && button == CLOSE) Color.WHITE else ColorUtils.setAlphaComponent(ink, strength)
            val r = 4.5f * dp
            when (button) {
                MINIMIZE -> canvas.drawLine(cx - r, middle + r * 0.1f, cx + r, middle + r * 0.1f, glyph)
                MAXIMIZE -> if (f.box == layout.maximized) {
                    val s = r * 0.75f
                    canvas.drawRoundRect(cx - r, middle - r + (r - s), cx - r + 2 * s, middle + r, 1.5f * dp, 1.5f * dp, glyph)
                    canvas.drawLine(cx - r + 2 * (r - s) + dp, middle - r, cx + r, middle - r, glyph)
                    canvas.drawLine(cx + r, middle - r, cx + r, middle + s - 2 * (r - s), glyph)
                } else {
                    canvas.drawRoundRect(cx - r, middle - r, cx + r, middle + r, 2 * dp, 2 * dp, glyph)
                }
                CLOSE -> {
                    canvas.drawLine(cx - r, middle - r, cx + r, middle + r, glyph)
                    canvas.drawLine(cx - r, middle + r, cx + r, middle - r, glyph)
                }
            }
        }
    }

    private fun drawEdges(canvas: Canvas, r: RectF, edges: Int) {
        fill.color = look.accent.toArgb()
        val t = 1.5f * dp
        val inset = radius
        if (edges and Edge.LEFT != 0) canvas.drawRoundRect(r.left - t, r.top + inset, r.left + t, r.bottom - inset, t, t, fill)
        if (edges and Edge.RIGHT != 0) canvas.drawRoundRect(r.right - t, r.top + inset, r.right + t, r.bottom - inset, t, t, fill)
        if (edges and Edge.TOP != 0) canvas.drawRoundRect(r.left + inset, r.top - t, r.right - inset, r.top + t, t, t, fill)
        if (edges and Edge.BOTTOM != 0) canvas.drawRoundRect(r.left + inset, r.bottom - t, r.right - inset, r.bottom + t, t, t, fill)
    }

    /** Where the window will be once the mouse button is released. */
    private fun drawPreview(canvas: Canvas, box: Box, around: Shape?) = canvas.withSave {
        around?.let { clipOutPath(it.path) }
        val f = layout.frame(box)
        val inset = 5 * dp
        val rect = RectF(f.left + inset, f.top + inset, f.right - inset, f.bottom - inset)
        val color = look.accent.toArgb()
        fill.color = ColorUtils.setAlphaComponent(color, 56)
        canvas.drawRoundRect(rect, radius, radius, fill)
        hairline.color = ColorUtils.setAlphaComponent(color, 210)
        hairline.strokeWidth = 2 * dp
        canvas.drawRoundRect(rect, radius, radius, hairline)
        hairline.strokeWidth = dp
    }

    // Mouse and touch

    private class Target(val frame: DeskFrame, val button: Int = NONE, val edges: Int = 0) {
        fun same(o: Target?) = o != null && frame === o.frame && button == o.button && edges == o.edges
    }

    private class Gesture(val target: Target, var box: Box, val x: Float, val y: Float) {
        var moving = false
        var preview: Box? = null
    }

    private var hover: Target? = null
        set(value) { if (value?.same(field) != true && value !== field) { field = value; invalidate() } }
    private var gesture: Gesture? = null

    private val doubleClick = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            targetAt(e.x, e.y)?.takeIf { it.button == NONE && it.edges == 0 }?.let { windows.toggleMaximize(it.frame) }
            return true
        }
    })

    private fun targetAt(x: Float, y: Float): Target? {
        for (f in windows.visible) {
            val b = layout.frame(f.shown)
            if (b.contains(x.toInt(), y.toInt())) {
                if (y >= f.shown.top) return null
                val rect = RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
                val button = (0 until BUTTONS).find { abs(x - buttonCenter(rect, it)) < buttonWidth / 2 } ?: NONE
                return Target(f, button)
            }
            if (layout.isTiled(f.shown)) continue
            val grip = grip.toInt()
            if (!Box(b.left - grip, b.top - grip, b.right + grip, b.bottom + grip).contains(x.toInt(), y.toInt())) continue
            // Near a corner, both sides follow the mouse.
            val near = 18 * dp
            var edges = 0
            if (x < b.left + near && (x < b.left || y < b.top || y >= b.bottom)) edges = edges or Edge.LEFT
            if (x >= b.right - near && (x >= b.right || y < b.top || y >= b.bottom)) edges = edges or Edge.RIGHT
            if (y < b.top + near && (y < b.top || x < b.left || x >= b.right)) edges = edges or Edge.TOP
            if (y >= b.bottom - near && (y >= b.bottom || x < b.left || x >= b.right)) edges = edges or Edge.BOTTOM
            return Target(f, edges = edges)
        }
        return null
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        hover = if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) null else targetAt(event.x, event.y)
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val target = targetAt(e.x, e.y) ?: return false
                hover = target
                gesture = Gesture(target, target.frame.box, e.x, e.y)
                if (target.button == NONE) windows.press(target.frame)
                if (!target.frame.focused) windows.focus(target.frame)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> gesture?.let { g ->
                val dx = (e.x - g.x).toInt()
                val dy = (e.y - g.y).toInt()
                if (g.target.button != NONE) hover = targetAt(e.x, e.y)
                else if (g.moving || dx * dx + dy * dy > SLOP * SLOP * dp * dp) follow(g, e, dx, dy)
            }
            MotionEvent.ACTION_UP -> gesture?.let { g ->
                gesture = null
                val f = g.target.frame
                // Earlier positions may be predictions; this one is exact.
                val dx = (e.x - g.x).toInt()
                val dy = (e.y - g.y).toInt()
                when {
                    g.target.button != NONE -> if (targetAt(e.x, e.y)?.same(g.target) == true) when (g.target.button) {
                        MINIMIZE -> windows.minimize(f)
                        MAXIMIZE -> windows.toggleMaximize(f)
                        CLOSE -> windows.close(f)
                    }
                    !g.moving -> windows.release(f, null)
                    g.target.edges != 0 -> {
                        windows.release(f, null)
                        windows.moveTo(f, layout.resized(g.box, g.target.edges, dx, dy))
                    }
                    else -> {
                        windows.drag(f, g.box, dx, dy)
                        val target = layout.snap(e.x.toInt(), e.y.toInt())
                        if (target != null && f.restore == null) f.restore = g.box
                        windows.release(f, target)
                    }
                }
                hover = null
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> gesture?.let { g ->
                gesture = null
                if (g.target.button == NONE) windows.release(g.target.frame, null)
                invalidate()
            }
        }
        if (gesture?.moving != true) doubleClick.onTouchEvent(e)
        return true
    }

    private fun follow(g: Gesture, e: MotionEvent, dx: Int, dy: Int) {
        val f = g.target.frame
        if (!g.moving) {
            g.moving = true
            val old = f.restore
            if (g.target.edges == 0 && layout.isTiled(g.box) && old != null) {
                // Pulled loose: back to the old size, with the mouse at the same spot along the title bar.
                val share = (g.x - g.box.left) / g.box.width
                val left = (g.x - share * old.width).toInt()
                g.box = old.offset(left - old.left, g.box.top - old.top)
                f.restore = null
            }
        }
        if (g.target.edges != 0) {
            // The app itself is resized once, on release, which keeps slow phones smooth.
            g.preview = layout.resized(g.box, g.target.edges, dx, dy)
            invalidate()
        } else {
            windows.drag(f, g.box, dx, dy)
            g.preview = layout.snap(e.x.toInt(), e.y.toInt())
        }
    }

    private val buttonWidth get() = 32 * dp
    private val grip get() = 6 * dp
    private fun buttonCenter(rect: RectF, button: Int) = rect.right - 6 * dp - (BUTTONS - button - 0.5f) * buttonWidth

    private fun onWindowsChanged() {
        flights.removeAll { it.landed && !it.frame.minimized }
        // The window under a drag keeps getting the mouse wherever it goes.
        if (gesture?.moving != true) touch[this] = touchable()
        invalidate()
    }

    private fun touchable(): Region {
        val region = Region()
        for (f in windows.visible.reversed()) {
            val b = layout.frame(f.shown)
            val g = if (layout.isTiled(f.shown)) 0 else grip.toInt()
            region.op(Rect(b.left - g, b.top - g, b.right + g, b.bottom + g), Region.Op.UNION)
            region.op(f.shown.toRect(), Region.Op.DIFFERENCE)
        }
        return region
    }

    // Windows on their way into the dock and back

    fun flyAway(frame: DeskFrame, picture: Bitmap, started: () -> Unit) {
        start(Flight(frame, portrait(frame, picture), away = true))
        // The window may only disappear once its picture covers it.
        postOnAnimation { postOnAnimation(started) }
    }

    fun flyBack(frame: DeskFrame, picture: Bitmap, landed: () -> Unit) = start(Flight(frame, portrait(frame, picture), away = false, landed))

    /** The app together with its title bar, as one picture. */
    private fun portrait(frame: DeskFrame, picture: Bitmap): Bitmap {
        val box = layout.frame(frame.box)
        val rect = RectF(0f, 0f, box.width.toFloat(), box.height.toFloat())
        val path = Path().apply { if (layout.isTiled(frame.box)) addRect(rect, Path.Direction.CW) else addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val shape = Shape(rect, path, tiled = true, roundLeft = false, roundRight = false)
        val whole = Picture()
        val canvas = whole.beginRecording(box.width, box.height)
        val cover = Cover(picture, frame.box)
        drawCover(canvas, frame, cover, shape, 1f)
        val color = barColor(frame)
        fill.color = color
        canvas.withClip(0f, 0f, rect.right, bar) { drawPath(path, fill) }
        drawTitle(canvas, frame, rect, if (ColorUtils.calculateLuminance(color) > 0.4) INK_DARK else INK_LIGHT)
        whole.endRecording()
        return Bitmap.createBitmap(whole, box.width, box.height, Bitmap.Config.HARDWARE)
    }

    private fun start(flight: Flight) {
        flights.removeAll { it.frame === flight.frame }
        flights += flight
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FLIGHT_MS
            interpolator = PathInterpolator(0.3f, 0f, 0.25f, 1f)
            addUpdateListener { flight.progress = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    flight.landed = true
                    flight.onLanded()
                    if (flight.away) flights -= flight
                    invalidate()
                }
            })
            start()
        }
        invalidate()
    }

    /** A picture of a window that is sucked into its dock icon, row by row, or the other way round. */
    private inner class Flight(val frame: DeskFrame, val picture: Bitmap, val away: Boolean, val onLanded: () -> Unit = {}) {
        var progress = 0f
        var landed = false
        private val from = layout.frame(frame.box)
        private val to = dockPlace(frame)
        private val mesh = FloatArray((ROWS + 1) * 4)

        fun hides(f: DeskFrame) = f === frame

        fun draw(canvas: Canvas) {
            val p = if (away) progress else 1 - progress
            val squeeze = smooth(p / 0.45f)
            for (row in 0..ROWS) {
                val v = row / ROWS.toFloat()
                val start = from.top + v * from.height
                val y = mix(start, to.top + v * to.height(), smooth((p - 0.28f * (1 - v)) / 0.72f))
                val narrow = squeeze * smooth((y - from.top) / (to.top - from.top).coerceAtLeast(1f))
                mesh[row * 4] = mix(from.left.toFloat(), to.left, narrow)
                mesh[row * 4 + 1] = y
                mesh[row * 4 + 2] = mix(from.right.toFloat(), to.right, narrow)
                mesh[row * 4 + 3] = y
            }
            image.alpha = (255 * (1 - smooth((p - 0.8f) / 0.2f))).toInt()
            canvas.drawBitmapMesh(picture, 1, ROWS, mesh, 0, null, 0, image)
        }
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** A soft shadow, blurred once and then stretched around every window. */
    private class Shadow(blur: Float, private val radius: Float) {
        val reach = blur * 1.2f
        private val corner = (reach + radius + blur * 0.6f).toInt()
        private val size = corner * 2 + 1
        private val drop = blur * 0.35f
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val picture = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; maskFilter = BlurMaskFilter(blur * 0.5f, BlurMaskFilter.Blur.NORMAL) }
            Canvas(it).drawRoundRect(reach, reach, size - reach, size - reach, radius, radius, soft)
        }

        fun draw(canvas: Canvas, r: RectF, strength: Float) {
            paint.alpha = (255 * strength).toInt()
            val x = floatArrayOf(r.left - reach, r.left - reach + corner, r.right + reach - corner, r.right + reach)
            val y = floatArrayOf(r.top - reach + drop, r.top - reach + drop + corner, r.bottom + reach - corner + drop, r.bottom + reach + drop)
            val s = intArrayOf(0, corner, corner + 1, size)
            for (i in 0..2) for (j in 0..2) if (i != 1 || j != 1) {
                canvas.drawBitmap(picture, Rect(s[i], s[j], s[i + 1], s[j + 1]), RectF(x[i], y[j], x[i + 1], y[j + 1]), paint)
            }
        }
    }

    private companion object {
        const val NONE = -1
        const val MINIMIZE = 0
        const val MAXIMIZE = 1
        const val CLOSE = 2
        const val BUTTONS = 3
        const val SLOP = 4
        const val ROWS = 24
        const val FLIGHT_MS = 300L
        val INK_DARK = Color.rgb(24, 27, 34)
        val INK_LIGHT = Color.rgb(244, 245, 248)
        val BAR_DARK = Color.rgb(32, 35, 43)
        val BAR_LIGHT = Color.rgb(246, 247, 250)
    }
}
