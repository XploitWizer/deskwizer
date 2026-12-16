package com.xploitwizer.deskwizer.start

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.IBinder
import androidx.annotation.StringRes
import com.xploitwizer.deskwizer.R
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Asks for the pairing code in a notification. Android closes its code window as soon as the user
 * leaves it, so the code cannot be typed into the app.
 */
class PairingService : Service() {
    @Volatile private var port: Int? = null
    @Volatile private var stopped = false
    private var searching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.pair_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val code = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(CODE)?.filter(Char::isDigit)?.toString()
        if (code == null) {
            startForeground(ID, notification(R.string.pair_waiting))
            search()
        } else {
            pair(code)
        }
        return START_NOT_STICKY
    }

    /** Android allows this service a few minutes. */
    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        stopped = true
        super.onDestroy()
    }

    private fun search() {
        if (searching) return
        searching = true
        thread(name = "pairing") {
            port = DebuggingPorts.find(this, DebuggingPorts.PAIRING, SEARCH_TIME_MS) { stopped }
            searching = false
            if (!stopped) show(if (port != null) notification(R.string.pair_enter, askForCode = true) else notification(R.string.pair_not_found))
        }
    }

    private fun pair(code: String) {
        val port = port ?: return search()
        show(notification(R.string.pair_working))
        thread(name = "pairing") {
            try {
                if (code.length != 6) throw WrongCodeException("")
                Starter.pair(this, port, code)
                stopSelf()
                Starter.start(this, afterSetup = true)
            } catch (_: WrongCodeException) {
                // Android shows a new code on a new port after a mistake.
                this.port = null
                show(notification(R.string.pair_wrong_code))
                search()
            } catch (_: IOException) {
                this.port = null
                show(notification(R.string.pair_not_found))
                search()
            }
        }
    }

    private fun show(notification: Notification) = getSystemService(NotificationManager::class.java).notify(ID, notification)

    private fun notification(@StringRes text: Int, askForCode: Boolean = false): Notification {
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(text))
            .setStyle(Notification.BigTextStyle().bigText(getString(text)))
        if (askForCode) {
            val reply = PendingIntent.getForegroundService(
                this, 0, Intent(this, PairingService::class.java),
                // Android has to add the typed text to the intent.
                PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            )
            builder.addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_notification), getString(R.string.pair_enter_button), reply)
                    .addRemoteInput(RemoteInput.Builder(CODE).setLabel(getString(R.string.pair_code)).build())
                    .build(),
            )
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL = "pairing"
        private const val ID = 1
        private const val CODE = "code"
        private const val SEARCH_TIME_MS = 170_000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PairingService::class.java))
        }
    }
}
