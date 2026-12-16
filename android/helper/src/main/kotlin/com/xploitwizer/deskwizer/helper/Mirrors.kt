package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.RemoteException
import android.view.SurfaceControl

/**
 * Live copies of the desktop, for TVs and for the monitor in the app. Android draws each one into
 * pictures that belong to this process, and they are handed on to the app's window without copying.
 *
 * The detour is what keeps the phone safe when the desktop ends suddenly. Two shorter ways froze or
 * crashed all of Android:
 *
 * * The desktop's own layers inside the app's window. Android may move that window into the desktop
 *   for its closing animation. The copy then contains itself, and the graphics service aborts.
 * * Drawing straight into a surface of the app. To let go of it the graphics service waits for the
 *   app, which may be waiting for Android, which waits for the graphics service.
 */
internal class Mirrors(private val displayId: Int) {
    private class Mirror(val copy: Copy, val death: IBinder.DeathRecipient)

    private val running = HashMap<IBinder, Mirror>()
    private val pictures = Handler(HandlerThread("mirrors").apply { start() }.looper)

    /** Shows the desktop in [layer] until [end] is called or the owner of [token] is gone. */
    @Synchronized
    fun start(token: IBinder, layer: SurfaceControl, width: Int, height: Int) {
        end(token)
        if (Build.VERSION.SDK_INT < 33) return // see docs/tv.md
        val copy = Copy(layer, width, height)
        val death = IBinder.DeathRecipient { end(token) }
        running[token] = Mirror(copy, death)
        try {
            token.linkToDeath(death, 0)
        } catch (_: RemoteException) {
            end(token)
        }
    }

    @Synchronized
    fun end(token: IBinder) {
        val mirror = running.remove(token) ?: return
        token.unlinkToDeath(mirror.death, 0)
        mirror.copy.end()
    }

    /** Everything in here runs on the thread of [pictures]. */
    @TargetApi(33)
    @SuppressLint("WrongConstant") // the format of a display
    private inner class Copy(private val layer: SurfaceControl, width: Int, height: Int) {
        private val reader = ImageReader.newInstance(
            width, height, PixelFormat.RGBA_8888, PICTURES,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_COMPOSER_OVERLAY,
        )
        private val endDisplay: () -> Unit
        private var held = 0
        private var missed = false
        private var ended = false

        init {
            reader.setOnImageAvailableListener({ showLatest() }, pictures)
            endDisplay = SystemApi.mirror(displayId, reader.surface, width, height)
        }

        private fun showLatest() {
            // While its window is hidden or the phone is busy, the graphics service returns pictures
            // late. Asking for more than there are would end the whole desktop.
            missed = held == PICTURES
            if (ended || missed) return
            val image = reader.acquireLatestImage() ?: return
            held++
            val buffer = image.hardwareBuffer ?: return giveBack(image)
            SurfaceControl.Transaction().setBuffer(layer, buffer, image.fence) { released ->
                // The graphics service has moved on to the next picture.
                pictures.post {
                    if (!ended) image.setFence(released)
                    giveBack(image)
                }
            }.apply()
            buffer.close()
        }

        private fun giveBack(image: Image) {
            image.close()
            held--
            if (missed) showLatest()
        }

        fun end() {
            endDisplay()
            pictures.post {
                ended = true
                reader.close()
            }
        }
    }

    private companion object {
        /** One on the screen, one on its way there, one being drawn, and one to spare. */
        const val PICTURES = 4
    }
}
