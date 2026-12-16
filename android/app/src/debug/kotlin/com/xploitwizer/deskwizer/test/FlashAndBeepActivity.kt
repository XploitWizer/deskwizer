package com.xploitwizer.deskwizer.test

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.VideoView
import com.xploitwizer.deskwizer.R
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Flashes white and beeps at the same moment, at uneven intervals, so that a late beep cannot be
 * mistaken for the next one. Normally it plays a video, like most
 * apps. With the extra `drawn` it draws by Android's sound clock instead, which leaves out the player.
 */
class FlashAndBeepActivity : Activity() {
    private var track: AudioTrack? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.hasExtra("drawn")) {
            setContentView(Flash(this, beeps()))
            return
        }
        val video = VideoView(this)
        setContentView(video)
        video.setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.flash_and_beep}"))
        video.setOnCompletionListener { finishAndRemoveTask() }
        video.start()
    }

    override fun onDestroy() {
        track?.release()
        super.onDestroy()
    }

    private fun beeps(): AudioTrack {
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setBufferSizeInBytes(RATE / 5 * 2).build()
        this.track = track
        track.play()
        thread {
            val block = ShortArray(RATE / 50)
            var frame = 0L
            do {
                for (i in block.indices) {
                    val at = frame++
                    block[i] = if (isBeep(at)) (12_000 * sin(2 * PI * 1000 * at / RATE)).toInt().toShort() else 0
                }
            } while (track.write(block, 0, block.size) > 0)
        }
        return track
    }

    private class Flash(context: Context, private val track: AudioTrack) : View(context) {
        private val time = AudioTimestamp()

        override fun onDraw(canvas: Canvas) {
            val known = track.getTimestamp(time)
            val playing = time.framePosition + (System.nanoTime() - time.nanoTime) * RATE / 1_000_000_000
            canvas.drawColor(if (known && isBeep(playing)) Color.WHITE else Color.BLACK)
            invalidate()
        }
    }

    private companion object {
        const val RATE = 48_000
        const val BEEP = RATE / 10L

        /** Seconds within each 10-second round; tests/e2e/sync.mjs knows the same pattern. */
        val BEEPS = doubleArrayOf(0.0, 2.0, 4.5, 8.0).map { (it * RATE).toLong() }

        fun isBeep(frame: Long) = (frame % (RATE * 10L)).let { at -> BEEPS.any { at - it in 0 until BEEP } }
    }
}
