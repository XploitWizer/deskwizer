package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import kotlin.concurrent.thread

/** The desktop display and the hardware encoder it draws into. Pictures never pass through app memory. */
internal class Desktop(context: Context, val width: Int, val height: Int, density: Int) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val surface: Surface
    private val virtualDisplay: VirtualDisplay
    private val refresher = Handler(HandlerThread("refresh").apply { start() }.looper)
    @Volatile private var lastKeyframe = 0L
    val display: Display get() = virtualDisplay.display
    val displayId: Int get() = display.displayId

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_BITRATE_MODE, EncoderCapabilities.BITRATE_MODE_VBR)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            // Keyframes are requested when a receiver needs one; regular ones only waste bandwidth.
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 3600)
            // Sharpens the last picture after motion stops, then the stream goes quiet.
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
            setInteger(MediaFormat.KEY_PRIORITY, 0)
            // Asking for more than needed keeps the encoder chip out of its slow power-saving mode.
            setInteger(MediaFormat.KEY_OPERATING_RATE, FPS * 2)
            setInteger(MediaFormat.KEY_LATENCY, 0)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        // Without this, browsers guess the colour format and some show the desktop too pale.
        val exactColors = MediaFormat(format).apply {
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, COLOR_TRANSFER_SRGB)
        }
        try {
            codec.configure(exactColors, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (e: Exception) {
            System.err.println("This encoder cannot mark colours: $e")
            codec.reset()
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        surface = codec.createInputSurface()
        codec.start()

        // Building DisplayManager directly keeps the shell identity; getSystemService would not.
        @SuppressLint("DiscouragedPrivateApi")
        val manager = DisplayManager::class.java.getDeclaredConstructor(Context::class.java)
            .apply { isAccessible = true }.newInstance(context)
        virtualDisplay = manager.createVirtualDisplay("Deskwizer", width, height, density, surface, displayFlags())
            ?: throw IllegalStateException("Android refused to create the desktop display")
    }

    fun startStreaming() {
        thread(name = "encoder", priority = Thread.MAX_PRIORITY) {
            val info = MediaCodec.BufferInfo()
            while (true) {
                val index = codec.dequeueOutputBuffer(info, -1)
                if (index < 0) continue
                val buffer = codec.getOutputBuffer(index)
                if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) lastKeyframe = SystemClock.uptimeMillis()
                val needsKeyframe = buffer != null && info.size > 0 &&
                    Engine.pushVideo(buffer, info.offset, info.size, info.flags, info.presentationTimeUs)
                codec.releaseOutputBuffer(index, false)
                if (needsKeyframe) requestKeyframe()
            }
        }
    }

    /**
     * Produces a fresh picture even if nothing on the desktop changes. Reattaching the surface makes
     * Android draw again, but some phones ignore it when it happens too fast, so this checks that a
     * picture really came out and otherwise tries again more slowly.
     */
    fun requestKeyframe() {
        refresher.removeCallbacksAndMessages(null)
        refresher.post {
            val asked = SystemClock.uptimeMillis()
            for (pause in REFRESH_PAUSES_MS) {
                codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
                virtualDisplay.surface = null
                if (pause > 0) Thread.sleep(pause)
                virtualDisplay.surface = surface
                val end = SystemClock.uptimeMillis() + REFRESH_WAIT_MS
                while (SystemClock.uptimeMillis() < end) {
                    if (lastKeyframe >= asked) return@post
                    Thread.sleep(10)
                }
            }
            System.err.println("The encoder did not deliver a fresh picture")
        }
    }

    /** Without a connected screen nobody sees the video, for example when only a TV on a cable is used. */
    fun setWatched(on: Boolean) =
        codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, if (on) 0 else 1) })

    fun setBitrate(bitsPerSecond: Int) =
        codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bitsPerSecond) })

    fun release() = virtualDisplay.release()

    private fun displayFlags(): Int {
        var flags = PUBLIC or OWN_CONTENT_ONLY or SUPPORTS_TOUCH
        if (Build.VERSION.SDK_INT >= 33) flags = flags or TRUSTED or OWN_DISPLAY_GROUP or ALWAYS_UNLOCKED
        if (Build.VERSION.SDK_INT >= 34) flags = flags or OWN_FOCUS
        return flags
    }

    private companion object {
        val REFRESH_PAUSES_MS = longArrayOf(0, 50, 150, 400)
        const val REFRESH_WAIT_MS = 250
        const val FPS = 60
        const val BIT_RATE = 8_000_000

        /** Hidden in MediaFormat. The picture is a computer screen, not a film. */
        const val COLOR_TRANSFER_SRGB = 2

        // DisplayManager.VIRTUAL_DISPLAY_FLAG_*, most of them hidden.
        const val PUBLIC = 1 shl 0
        const val OWN_CONTENT_ONLY = 1 shl 3
        const val SUPPORTS_TOUCH = 1 shl 6
        const val TRUSTED = 1 shl 10
        const val OWN_DISPLAY_GROUP = 1 shl 11
        const val ALWAYS_UNLOCKED = 1 shl 12
        const val OWN_FOCUS = 1 shl 14
    }
}
