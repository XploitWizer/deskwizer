package com.xploitwizer.deskwizer.desktop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * A background drawn by the phone itself, so it fits any screen, follows light and dark, and adds
 * nothing to the download. [sky] runs from top to bottom, [hills] from far to near.
 */
enum class Scene(val accent: Long, val sky: List<Long>, val glow: Long, val hills: List<Long>, val calm: Float) {
    MONSOON(0xFF0E8F9C, listOf(0xFF8FD9DE, 0xFFD8F3EA, 0xFFFDF3DA), 0xFFFFF6D6, listOf(0xFF9BD3D0, 0xFF5FB4B8, 0xFF2F8F9F, 0xFF1C6A83, 0xFF134A66), 1f),
    SAFFRON(0xFFE0612F, listOf(0xFF7A5BA8, 0xFFE98A86, 0xFFFFC98B), 0xFFFFE7B0, listOf(0xFFF2A07C, 0xFFD9706F, 0xFFA94E73, 0xFF6F3A6E, 0xFF40285A), 1.15f),
    HIMALAYA(0xFF3B6FE0, listOf(0xFF6FA3EE, 0xFFB5D3FA, 0xFFF1F5FC), 0xFFFFFFFF, listOf(0xFFB4CBEE, 0xFF86A8DF, 0xFF5780C8, 0xFF345CA6, 0xFF1F3E7C), 0.75f),
    BLOSSOM(0xFFC2457F, listOf(0xFFB59AE8, 0xFFF0B7D8, 0xFFFFE3DC), 0xFFFFF1EC, listOf(0xFFEDB2D3, 0xFFD98BC0, 0xFFB365AC, 0xFF7D4A97, 0xFF4E3579), 1.3f),
}

/** The current background, and a blurred copy that panels use to look like frosted glass. */
object Wallpaper {
    private const val BLUR_SCALE = 16
    private val main = Handler(Looper.getMainLooper())
    private val observers = mutableListOf<() -> Unit>()
    private var wanted: Any? = null

    var scene by mutableStateOf(Scene.MONSOON)
        private set
    var picture by mutableStateOf<Bitmap?>(null)
        private set
    var blurred by mutableStateOf<Bitmap?>(null)
        private set

    /** The scene the user chose last. Without a desktop, only its colours are needed. */
    fun recallScene(context: Context) {
        val saved = preferences(context).getString("scene", null)
        scene = Scene.entries.find { it.name == saved } ?: Scene.MONSOON
    }

    fun start(context: Context, width: Int, height: Int, dark: Boolean) {
        recallScene(context)
        draw(scene, width, height, dark)
    }

    fun onLightChanged(width: Int, height: Int, dark: Boolean) = draw(scene, width, height, dark)

    fun choose(context: Context, scene: Scene, width: Int, height: Int, dark: Boolean) {
        preferences(context).edit { putString("scene", scene.name) }
        draw(scene, width, height, dark)
    }

    /** Calls [onChange] on the main thread now, if there is a picture, and after every change. */
    fun observe(onChange: () -> Unit): () -> Unit {
        observers += onChange
        if (picture != null) onChange()
        return { observers -= onChange }
    }

    private fun draw(scene: Scene, width: Int, height: Int, dark: Boolean) {
        val request = listOf(scene, width, height, dark)
        if (wanted == request) return
        wanted = request
        thread(name = "wallpaper") {
            val sharp = paint(scene, width, height, dark)
            val soft = blur(sharp.scale(width / BLUR_SCALE, height / BLUR_SCALE))
            main.post {
                if (wanted != request) return@post
                this.scene = scene
                picture = sharp
                blurred = soft
                observers.toList().forEach { it() }
            }
        }
    }

    fun paint(scene: Scene, width: Int, height: Int, dark: Boolean): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
        fun tone(color: Long, depth: Float = 0f): Int {
            if (!dark) return color.toInt()
            // Night keeps the colours and takes away the light.
            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(color.toInt(), it) }
            hsl[1] = (hsl[1] * 0.8f).coerceAtMost(0.5f)
            hsl[2] = (0.10f + hsl[2] * 0.26f) * (1f - 0.45f * depth)
            return ColorUtils.blendARGB(ColorUtils.HSLToColor(hsl), NIGHT, 0.42f)
        }

        paint.shader = LinearGradient(0f, 0f, w * 0.15f, h * 0.85f, scene.sky.map { tone(it, 0.4f) }.toIntArray(), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)

        val sun = scene.glow.toInt()
        val shine = if (dark) 0.16f else 0.95f
        paint.shader = RadialGradient(
            w * 0.70f, h * 0.36f, h * 0.62f,
            intArrayOf(faded(sun, shine), faded(sun, shine * 0.35f), faded(sun, 0f)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        scene.hills.forEachIndexed { i, color ->
            val far = 1f - i / (scene.hills.size - 1f)
            val base = h * (0.94f - 0.40f * far)
            val swing = h * (0.050f + 0.030f * i) * scene.calm
            val shift = 1.7f * i + scene.ordinal * 2.1f
            fun crest(x: Float): Float {
                val t = x / w * 2 * PI.toFloat()
                return base + swing * (sin(t * (0.55f + 0.13f * i) + shift) + 0.45f * sin(t * (1.15f + 0.2f * i) + shift * 2.3f)) * 0.7f
            }
            val hill = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w) { lineTo(x, crest(x)); x += w / 240 }
                lineTo(w, crest(w))
                lineTo(w, h)
                close()
            }
            val lit = ColorUtils.blendARGB(tone(color, i / 4f), tone(scene.glow), if (dark) 0.22f else 0.26f)
            paint.shader = LinearGradient(w * 0.75f, base - swing, w * 0.35f, h * 1.05f, lit, tone(color, i / 4f), Shader.TileMode.CLAMP)
            canvas.drawPath(hill, paint)
        }
        return bitmap
    }

    private fun faded(color: Int, alpha: Float) = ColorUtils.setAlphaComponent(color, (alpha * 255).toInt())

    /** Three passes of a moving average look like real blur, and take milliseconds at this size. */
    private fun blur(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        var from = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
        var to = IntArray(w * h)
        repeat(3) {
            average(from, to, count = h, length = w, step = 1, next = w)
            average(to, from, count = w, length = h, step = w, next = 1)
        }
        return createBitmap(w, h).apply { setPixels(from, 0, w, 0, 0, w, h) }
    }

    private fun average(from: IntArray, to: IntArray, count: Int, length: Int, step: Int, next: Int) {
        val size = 2 * RADIUS + 1
        for (line in 0 until count) {
            fun at(i: Int) = from[line * next + i.coerceIn(0, length - 1) * step]
            for (i in 0 until length) {
                var r = 0; var g = 0; var b = 0
                for (j in -RADIUS..RADIUS) {
                    val c = at(i + j)
                    r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
                }
                to[line * next + i * step] = -0x1000000 or (r / size shl 16) or (g / size shl 8) or b / size
            }
        }
    }

    private fun preferences(context: Context) = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)

    private const val RADIUS = 3
    private const val NIGHT = 0xFF10163A.toInt()
}
