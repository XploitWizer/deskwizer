package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Sends what the phone plays to the connected screens. While it records, Android keeps the phone's
 * own speaker silent, so it runs only when a screen is there to play the sound.
 */
internal class Sound(private val context: Context) {
    @Volatile private var wanted = false
    private var worker: Thread? = null
    private var screens = 0

    /** Off means the phone plays sound itself, on its speaker or headphones. */
    var onScreen = true
        @Synchronized set(value) {
            field = value
            update()
        }

    @Synchronized
    fun setScreens(count: Int) {
        screens = count
        update()
    }

    private fun update() {
        val on = onScreen && screens > 0
        if (on == wanted) return
        wanted = on
        if (on) {
            val previous = worker
            worker = thread(name = "sound") {
                previous?.join()
                try {
                    stream()
                } catch (e: Exception) {
                    // The desktop is useful without sound too.
                    System.err.println("No sound: $e")
                }
            }
        }
    }

    private fun stream() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val recorder = createRecorder()
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
        try {
            codec.configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, CHANNELS).apply {
                    setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, PACKET_BYTES)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            codec.start()
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Android did not start recording" }
            useFullVolume()
            encode(recorder, codec)
        } finally {
            recorder.release()
            codec.release()
        }
    }

    /**
     * Android has a volume of its own for each output. The one we record from starts out low, while
     * the screen has its own volume control. Speaker and headphones must never be turned up by this,
     * so it is done only when recording is certain to be the current output.
     */
    private fun useFullVolume() {
        val audio = context.getSystemService(AudioManager::class.java)
        repeat(10) {
            if (SystemApi.outputOfMusic(audio) == DEVICE_REMOTE_SUBMIX) {
                val loudest = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, loudest, 0)
                return
            }
            Thread.sleep(50)
        }
    }

    private fun encode(recorder: AudioRecord, codec: MediaCodec) {
        val packet = ByteBuffer.allocateDirect(PACKET_BYTES).order(ByteOrder.nativeOrder())
        val info = MediaCodec.BufferInfo()
        // Encoders number packets as if there were no pauses, so the real times are kept here.
        val times = ArrayDeque<Long>()
        var start = now()
        var packets = 0L
        var silent = 0
        // Whatever was recorded while starting up is old already.
        while (recorder.read(packet, PACKET_BYTES, AudioRecord.READ_NON_BLOCKING) > 0) start = now()
        while (wanted) {
            // Recorded sound waits to be read. Once we are late, for whatever reason, we would stay
            // late forever, and sound would trail behind the picture. So skip to the present.
            if (now() - start - packets * PACKET_US > LATE_US) {
                val before = now()
                read(recorder, packet)
                packets++
                // Having to wait means nothing was left over: our clock and Android's only drifted apart.
                if (now() - before > PACKET_US / 2) start = now() - packets * PACKET_US
                continue
            }
            if (!read(recorder, packet)) continue
            val time = start + packets++ * PACKET_US
            // A silent phone costs hardly any bandwidth and no battery for encoding. Browsers must be
            // told, though: after an unexplained gap they play everything that follows too late.
            silent = if (isSilent(packet)) silent + 1 else 0
            if (silent > SILENT_PACKETS) {
                forward(codec, info, times, 0)
                if ((silent - SILENT_PACKETS) % MARKER_PACKETS == 1) Engine.pushSound(SILENCE, 0, SILENCE.capacity(), time)
                continue
            }

            val input = codec.dequeueInputBuffer(PACKET_US)
            if (input < 0) continue // the encoder is too busy; skipping beats falling behind
            codec.getInputBuffer(input)!!.put(packet)
            times.addLast(time)
            codec.queueInputBuffer(input, 0, PACKET_BYTES, time, 0)

            forward(codec, info, times, PACKET_US / 4)
        }
    }

    /** Sends on whatever the encoder has finished. */
    private fun forward(codec: MediaCodec, info: MediaCodec.BufferInfo, times: ArrayDeque<Long>, waitUs: Long) {
        var output = codec.dequeueOutputBuffer(info, waitUs)
        while (output >= 0) {
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                val at = times.removeFirstOrNull() ?: info.presentationTimeUs
                Engine.pushSound(codec.getOutputBuffer(output)!!, info.offset, info.size, at)
            }
            codec.releaseOutputBuffer(output, false)
            output = codec.dequeueOutputBuffer(info, 0)
        }
    }

    private fun read(recorder: AudioRecord, packet: ByteBuffer): Boolean {
        packet.clear()
        val read = recorder.read(packet, PACKET_BYTES)
        check(read >= 0) { "recording failed ($read)" }
        return read == PACKET_BYTES
    }

    private fun now() = System.nanoTime() / 1000

    private fun isSilent(packet: ByteBuffer): Boolean {
        for (i in 0 until PACKET_BYTES step Long.SIZE_BYTES) if (packet.getLong(i) != 0L) return false
        return true
    }

    @SuppressLint("MissingPermission") // the shell identity has it
    private fun createRecorder(): AudioRecord {
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val smallest = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val builder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.REMOTE_SUBMIX)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(smallest, PACKET_BYTES) * 4)
        if (Build.VERSION.SDK_INT >= 31) builder.setContext(context)
        return builder.build().also { check(it.state == AudioRecord.STATE_INITIALIZED) { "Android refused to record its own sound" } }
    }

    private companion object {
        /** AudioSystem.DEVICE_OUT_REMOTE_SUBMIX */
        const val DEVICE_REMOTE_SUBMIX = 0x8000
        const val RATE = 48_000
        const val CHANNELS = 2
        const val BIT_RATE = 96_000
        const val PACKET_US = 20_000L
        const val PACKET_BYTES = RATE / 50 * CHANNELS * 2

        /** Recording comes in blocks, so being a little late is normal. */
        const val LATE_US = 70_000L

        /** Lets quiet endings fade out before the stream pauses. */
        const val SILENT_PACKETS = 15

        /**
         * Opus' own sign for silence: a packet with only the header byte (20 ms, stereo, full range),
         * repeated every 400 ms, as Opus encoders do themselves in speech mode.
         */
        val SILENCE: ByteBuffer = ByteBuffer.allocateDirect(1).put(0, 0xFC.toByte())
        const val MARKER_PACKETS = 20
    }
}
