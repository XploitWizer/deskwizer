package com.xploitwizer.deskwizer.helper

import java.nio.ByteBuffer

/** The Rust engine (engine/android). */
internal object Engine {
    const val POINTER = 1
    const val SCROLL = 2
    const val KEY = 3
    const val KEYFRAME_NEEDED = 4
    const val RECEIVER_LEFT = 5
    const val RECEIVERS = 6
    const val APPROVAL_NEEDED = 7
    const val APPROVAL_CLOSED = 8
    const val BITRATE = 9
    const val TEXT = 10

    @JvmStatic external fun start(port: Int, token: String, width: Int, height: Int)

    /** Returns true when the encoder should produce a keyframe. */
    @JvmStatic external fun pushVideo(buffer: ByteBuffer, offset: Int, size: Int, flags: Int, ptsUs: Long): Boolean

    /** One Opus packet. */
    @JvmStatic external fun pushSound(buffer: ByteBuffer, offset: Int, size: Int, ptsUs: Long)

    /** Serves exactly these comma-separated networks, like 192.168.1.5%wlan0. Returns the addresses that work. */
    @JvmStatic external fun setWifiNetworks(networks: String): String

    @JvmStatic external fun decide(requestId: Int, allow: Boolean)

    /** Blocks until something happens. Returns false when the engine has stopped. */
    @JvmStatic external fun nextEvent(out: IntArray): Boolean

    /** What to write, right after [nextEvent] reported [TEXT]. */
    @JvmStatic external fun text(): String
}
