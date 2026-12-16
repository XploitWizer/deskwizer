package com.xploitwizer.deskwizer.desktop

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Date

/** What the top bar shows about the phone. Android reports changes, so nothing here polls. */
class PhoneStatus(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    var battery by mutableIntStateOf(100)
        private set
    var charging by mutableStateOf(false)
        private set
    var wifi by mutableStateOf(false)
        private set
    var volume by mutableFloatStateOf(readVolume())
        private set
    var now by mutableStateOf(Date())
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = when (intent.action) {
            Intent.ACTION_BATTERY_CHANGED -> {
                battery = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
            VOLUME_CHANGED -> volume = readVolume()
            else -> now = Date()
        }
    }

    init {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        for (action in listOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, VOLUME_CHANGED)) filter.addAction(action)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                wifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }
            override fun onLost(network: Network) { wifi = false }
        }, main)
    }

    fun changeVolume(share: Float) {
        volume = share
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(share * loudest()), 0)
    }

    private fun readVolume() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / loudest().toFloat()

    private fun loudest() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private companion object {
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
