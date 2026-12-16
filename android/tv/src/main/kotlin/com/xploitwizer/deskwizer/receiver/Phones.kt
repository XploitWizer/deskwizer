package com.xploitwizer.deskwizer.receiver

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

class Phone(val name: String, val address: String)

/** Finds phones on the same network that run Deskwizer. They announce themselves, see Announcer in the phone app. */
class Phones(context: Context, private val onChange: (List<Phone>) -> Unit) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val found = LinkedHashMap<String, Phone>()
    private val waiting = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var search: NsdManager.DiscoveryListener? = null

    fun start() {
        if (search != null) return
        search = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) { main.post { waiting += service; resolveNext() } }
            override fun onServiceLost(service: NsdServiceInfo) { main.post { if (found.remove(service.serviceName) != null) publish() } }
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, error: Int) { search = null }
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        }.also { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, it) }
    }

    fun stop() {
        search?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        search = null
    }

    /** Older Android versions can only look up one address at a time. */
    private fun resolveNext() {
        if (resolving) return
        val service = waiting.removeFirstOrNull() ?: return
        resolving = true
        @Suppress("DEPRECATION")
        nsd.resolveService(service, object : NsdManager.ResolveListener {
            override fun onServiceResolved(info: NsdServiceInfo) = done(info)
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) = done(null)
        })
    }

    private fun done(info: NsdServiceInfo?) {
        main.post {
            resolving = false
            @Suppress("DEPRECATION")
            val host = info?.host as? Inet4Address
            if (info != null && host != null) {
                found[info.serviceName] = Phone(info.serviceName, "${host.hostAddress}:${info.port}")
                publish()
            }
            resolveNext()
        }
    }

    private fun publish() = onChange(found.values.toList())

    private companion object {
        const val SERVICE = "_deskwizer._tcp"
    }
}
