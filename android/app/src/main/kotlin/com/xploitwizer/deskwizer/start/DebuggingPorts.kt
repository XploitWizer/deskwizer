package com.xploitwizer.deskwizer.start

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.NetworkInterface
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Android picks a new port each time and announces it on the network, also to the phone itself. */
internal object DebuggingPorts {
    const val CONNECT = "_adb-tls-connect._tcp"
    const val PAIRING = "_adb-tls-pairing._tcp"

    /** Waits for this phone's service of the given [type], optionally with a certain [name]. Null if none appears. */
    fun find(context: Context, type: String, timeoutMs: Long, name: String? = null, cancelled: () -> Boolean = { false }): Int? {
        val nsd = context.getSystemService(NsdManager::class.java)
        val found = LinkedBlockingQueue<NsdServiceInfo>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) {
                if (name == null || service.serviceName == name) found.add(service)
            }
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, error: Int) = Unit
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            val end = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < end && !cancelled()) {
                val service = found.poll(250, TimeUnit.MILLISECONDS) ?: continue
                resolve(nsd, service)?.let { return it }
            }
            return null
        } finally {
            nsd.stopServiceDiscovery(listener)
        }
    }

    /** The port, if the service really runs on this phone and not on another one nearby. */
    @Suppress("DEPRECATION")
    private fun resolve(nsd: NsdManager, service: NsdServiceInfo): Int? {
        val answer = LinkedBlockingQueue<Int>()
        nsd.resolveService(service, object : NsdManager.ResolveListener {
            override fun onServiceResolved(info: NsdServiceInfo) {
                answer.add(if (info.host != null && NetworkInterface.getByInetAddress(info.host) != null) info.port else 0)
            }
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                answer.add(0)
            }
        })
        return answer.poll(5, TimeUnit.SECONDS)?.takeIf { it > 0 }
    }
}
