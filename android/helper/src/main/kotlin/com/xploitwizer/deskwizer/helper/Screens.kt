package com.xploitwizer.deskwizer.helper

import android.os.RemoteException
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.concurrent.thread

/** Keeps the phone reachable on its current networks and tells the app about connected screens. */
internal class Screens(private val port: Int, private val token: String, private val sound: Sound) {
    private var listener: IScreenListener? = null
    private var addresses = emptyList<String>()
    private var connected = 0
    private var requestId = 0
    private var code = 0

    fun followNetworks() = thread(name = "networks", isDaemon = true) {
        // Android announces Wi-Fi changes but not the phone's own hotspot, so look regularly.
        while (true) {
            val working = Engine.setWifiNetworks(localNetworks().joinToString(","))
                .split(',').filter(String::isNotEmpty).map { "$it:$port" }
            change { addresses = working }
            Thread.sleep(POLL_MS)
        }
    }

    @Synchronized
    fun setListener(listener: IScreenListener?) {
        this.listener = listener
        publish()
    }

    fun onConnected(count: Int) = change { connected = count }

    fun setSoundOnScreen(on: Boolean) {
        sound.onScreen = on
        publish()
    }

    fun onApprovalNeeded(id: Int, code: Int) = change {
        requestId = id
        this.code = code
    }

    fun onApprovalClosed(id: Int) = change { if (requestId == id) requestId = 0 }

    @Synchronized
    private fun change(update: () -> Unit) {
        val before = listOf(addresses, connected, requestId)
        update()
        if (listOf(addresses, connected, requestId) != before) publish()
    }

    @Synchronized
    private fun publish() {
        val state = ScreenState().also {
            it.addresses = addresses
            it.token = token
            it.connected = connected
            it.requestId = requestId
            it.code = code
            it.soundOnScreen = sound.onScreen
        }
        try {
            listener?.onScreensChanged(state)
        } catch (_: RemoteException) {
            listener = null // the app restarts and registers again
        }
    }

    /** Wi-Fi, hotspot, USB and cable networks. Never mobile data or a VPN. */
    private fun localNetworks(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
            .filter { network -> NOT_LOCAL.none { network.name.startsWith(it) } }
            .sortedBy { network -> PREFERRED.indexOfFirst { network.name.startsWith(it) }.let { if (it < 0) PREFERRED.size else it } }
            .flatMap { network ->
                network.inetAddresses.asSequence().filterIsInstance<Inet4Address>()
                    .filter { it.isSiteLocalAddress }.map { "${it.hostAddress}%${network.name}" }
            }
            .toList()
    } catch (_: java.net.SocketException) {
        emptyList() // networks are changing right now
    }

    private companion object {
        const val POLL_MS = 3_000L
        val PREFERRED = listOf("wlan", "swlan", "ap", "softap")
        val NOT_LOCAL = listOf("rmnet", "ccmni", "pdp", "v4-", "clat", "tun", "ppp", "dummy")
    }
}
