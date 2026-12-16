package com.xploitwizer.deskwizer.tv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log

/**
 * Lets the Deskwizer TV app find this phone while the desktop runs. It tells the network the phone's
 * model and where to connect, nothing else. Connecting still needs the user's permission.
 */
class Announcer(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private var current: Pair<Int, NsdManager.RegistrationListener>? = null

    /** [address] is like 192.168.1.5:8787, or null without a network. */
    fun update(address: String?) {
        val port = address?.substringAfterLast(':')?.toIntOrNull()
        if (port == current?.first) return
        current?.let { runCatching { nsd.unregisterService(it.second) } }
        current = null
        if (port == null) return
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) { Log.w("Deskwizer", "TVs cannot find this phone ($error)") }
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
        val service = NsdServiceInfo().apply {
            serviceName = Build.MODEL
            serviceType = "_deskwizer._tcp"
            this.port = port
        }
        nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, listener)
        current = port to listener
    }
}
