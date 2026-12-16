package com.xploitwizer.deskwizer.start

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.helper.Main
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.security.SecureRandom
import java.util.concurrent.Executors

/** Starts the desktop from the phone, through Android's wireless debugging. */
object Starter {
    sealed interface State {
        data object Idle : State
        data class Busy(@param:StringRes val step: Int) : State
        data class Failed(@param:StringRes val reason: Int, val detail: String? = null) : State
    }

    private const val PORT = 8787
    private const val USB_DEBUGGING = "adb_enabled"
    private const val WIRELESS_DEBUGGING = "adb_wifi_enabled"
    private const val SERVICE_TIME_MS = 45_000L

    /** The first time on each Wi-Fi, the user has to answer a question from Android. */
    private const val ALLOW_TIME_MS = 90_000L
    private const val ANSWER_TIME_MS = 3_000L

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var resumedAt = 0L
    var state by mutableStateOf<State>(State.Idle)
        private set

    /** Whether Android trusts this app's key, as far as we know. */
    fun isPaired(context: Context) = preferences(context).getBoolean("paired", false)

    fun onWifi(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") // the default network may be mobile data while Wi-Fi is connected too
        return manager.allNetworks.any { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    /** [afterSetup] means the user turned wireless debugging on only for our setup. */
    fun start(context: Context, afterSetup: Boolean = false) = work(context, R.string.start_working) { app ->
        if (!onWifi(app)) throw Problem(R.string.start_needs_wifi)
        if (!maySwitchDebugging(app)) {
            // The first start of a phone that never met a computer. From then on the app can do it alone.
            if (!setting(app, WIRELESS_DEBUGGING)) throw Problem(R.string.start_needs_debugging)
            runAsShell(app, "pm grant ${app.packageName} $WRITE_SECURE_SETTINGS")
        }
        val usbWasOff = !setting(app, USB_DEBUGGING)
        val wirelessWasOff = afterSetup || !setting(app, WIRELESS_DEBUGGING)
        try {
            // Android ends the helper together with debugging, so USB debugging has to stay on meanwhile.
            turnOn(app, USB_DEBUGGING)
            turnOn(app, WIRELESS_DEBUGGING)
            // On success Android restarts this app as part of the desktop, so nothing after this line matters.
            runAsShell(app, command(app, usbWasOff, wirelessWasOff))
        } catch (e: Exception) {
            // Debugging must not stay open because of a failed attempt. On success the helper closes it.
            if (wirelessWasOff) turnOff(app, WIRELESS_DEBUGGING)
            if (usbWasOff) turnOff(app, USB_DEBUGGING)
            throw e
        }
    }

    /** Tells us that Android's question, which covers the app, is gone. */
    fun onAppResumed() {
        resumedAt = System.currentTimeMillis()
    }

    private fun runAsShell(context: Context, command: String): String {
        val begin = System.currentTimeMillis()
        val end = begin + ALLOW_TIME_MS
        // Some phones, like vivo, report "off" until the user has answered. So "off" only means
        // "refused" once the question has closed.
        val refused = {
            !setting(context, WIRELESS_DEBUGGING) && resumedAt > begin && System.currentTimeMillis() - resumedAt > ANSWER_TIME_MS
        }
        while (true) {
            val left = end - System.currentTimeMillis()
            val port = DebuggingPorts.find(context, DebuggingPorts.CONNECT, left, cancelled = refused)
                ?: throw Problem(if (setting(context, WIRELESS_DEBUGGING)) R.string.start_no_answer else R.string.start_not_allowed)
            try {
                return DebuggingClient.run(keyFile(context), port, command)
            } catch (_: ConnectException) {
                // Android restarts the service when a debugging setting changes, and moves to another port.
                Thread.sleep(1_000)
            }
        }
    }

    /** Pairs without any typing, with the help of a running desktop. */
    fun pairWithHelper(context: Context) = work(context, R.string.pair_working) { app ->
        if (!onWifi(app)) throw Problem(R.string.start_needs_wifi)
        val random = { ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) } }
        val name = "deskwizer-${random()}"
        val password = random() + random()
        ScreenConnection.openPairing(name, password)
        try {
            val port = DebuggingPorts.find(app, DebuggingPorts.PAIRING, SERVICE_TIME_MS, name) ?: throw Problem(R.string.start_no_answer)
            pair(app, port, password)
        } finally {
            ScreenConnection.closePairing()
        }
    }

    /** Pairs with the code Android shows. Blocks. */
    internal fun pair(context: Context, port: Int, code: String) {
        DebuggingClient.pair(keyFile(context), port, code)
        preferences(context).edit(commit = true) { putBoolean("paired", true) }
    }

    private class Problem(@param:StringRes val reason: Int) : Exception()

    private fun work(context: Context, @StringRes step: Int, block: (Context) -> Unit) {
        if (state is State.Busy) return
        state = State.Busy(step)
        val app = context.applicationContext
        worker.execute {
            val result = try {
                block(app)
                State.Idle
            } catch (e: Problem) {
                State.Failed(e.reason)
            } catch (_: NotPairedException) {
                preferences(app).edit(commit = true) { putBoolean("paired", false) }
                State.Failed(R.string.start_not_paired)
            } catch (e: IOException) {
                State.Failed(R.string.start_failed, e.message)
            } catch (e: RuntimeException) {
                State.Failed(R.string.start_failed, e.toString())
            }
            main.post { state = result }
        }
    }

    /** Same as scripts/run.sh --unplug. Fails with the helper's own message if it does not come up. */
    private fun command(context: Context, usbWasOff: Boolean, wirelessWasOff: Boolean): String {
        val log = "/data/local/tmp/deskwizer.log"
        val options = listOfNotNull(
            Main.OPTION_DETACHED,
            Main.OPTION_USB_WAS_OFF.takeIf { usbWasOff },
            Main.OPTION_WIFI_WAS_OFF.takeIf { wirelessWasOff },
        ).joinToString(" ")
        val helper = "CLASSPATH=${context.applicationInfo.sourceDir} exec app_process / ${Main::class.java.name} $PORT $options"
        return """
            pkill -f '^app_process / ${Main.APP}'
            rm -f $log
            umask 077
            nohup setsid sh -c '$helper' >$log 2>&1 </dev/null &
            for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
                grep -q READY $log && exit 0
                grep -q 'could not start' $log && break
                sleep 1
            done
            head -5 $log
            exit 1
        """.trimIndent()
    }

    private fun maySwitchDebugging(context: Context) =
        context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun turnOn(context: Context, name: String) {
        if (!setting(context, name)) Settings.Global.putInt(context.contentResolver, name, 1)
    }

    private fun turnOff(context: Context, name: String) {
        if (maySwitchDebugging(context)) Settings.Global.putInt(context.contentResolver, name, 0)
    }

    private fun setting(context: Context, name: String) = Settings.Global.getInt(context.contentResolver, name, 0) == 1

    private fun keyFile(context: Context) = File(context.noBackupFilesDir, "debugging-key.pem").path

    private fun preferences(context: Context) = context.getSharedPreferences("start", Context.MODE_PRIVATE)
}
