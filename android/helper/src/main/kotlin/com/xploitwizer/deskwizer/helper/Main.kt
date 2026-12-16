package com.xploitwizer.deskwizer.helper

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import java.security.SecureRandom
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * The privileged helper. It runs under the Android shell identity, started with app_process,
 * until the user stops it, then puts the phone back as it was. Without `--detached` it also stops
 * when its standard input closes, which happens when the USB connection ends.
 */
object Main {
    const val EXTRA_HELPER = "helper"
    const val EXTRA_DISPLAY = "display"

    /** Keep running when the connection that started us ends. */
    const val OPTION_DETACHED = "--detached"

    /** The app turned these on only to start us, so turn them off again: at once, and at the end. */
    const val OPTION_WIFI_WAS_OFF = "--wireless-debugging-was-off"
    const val OPTION_USB_WAS_OFF = "--usb-debugging-was-off"
    const val APP = "com.xploitwizer.deskwizer"
    private const val MIN_LIFETIME_MS = 5_000

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            run(port = args.firstOrNull()?.toInt() ?: 8787, options = args.toSet())
        } catch (e: Throwable) {
            System.err.println("Deskwizer could not start: $e")
            e.printStackTrace()
            exitProcess(1)
        }
    }

    private fun run(port: Int, options: Set<String>) {
        Looper.prepareMainLooper()
        val context = ShellContext.create()
        val app = context.packageManager.getApplicationInfo(APP, 0)
        System.load("${app.nativeLibraryDir}/libdeskwizer.so")

        Phone.prepare()
        val desktop = Desktop(context, width = 1920, height = 1080, density = 160)
        Runtime.getRuntime().addShutdownHook(Thread {
            desktop.release()
            Phone.restore(turnOffUsbDebugging = OPTION_USB_WAS_OFF in options)
        })

        SystemApi.prepareDisplay(desktop.displayId)
        val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        Engine.start(port, token, desktop.width, desktop.height)
        desktop.startStreaming()
        val sound = Sound(context)
        val screens = Screens(port, token, sound)
        val input = InputInjector(desktop.displayId)
        val keyboard = Keyboard(context, input)
        val mirrors = Mirrors(desktop.displayId)
        openDesktop(desktop.displayId, app.uid, screens, input, keyboard, mirrors)
        showOnPhone()
        thread(name = "events", priority = Thread.MAX_PRIORITY) { handleEvents(desktop, screens, sound, input, keyboard) }
        screens.followNetworks()

        println("READY http://localhost:$port/#token=$token")
        System.out.flush()
        if (OPTION_WIFI_WAS_OFF in options) Phone.turnOffWirelessDebugging()
        if (OPTION_DETACHED !in options) thread(name = "lifetime") {
            while (System.`in`.read() >= 0) Unit
            exitProcess(0)
        }
        Looper.loop()
    }

    /** Starts the visible desktop, and starts it again if it dies. Open apps are not affected. */
    private fun openDesktop(displayId: Int, appUid: Int, screens: Screens, input: InputInjector, keyboard: Keyboard, mirrors: Mirrors) {
        val opened = SystemClock.uptimeMillis()
        val windows = WindowControl(displayId) {
            System.err.println("The desktop stopped; opening it again")
            if (SystemClock.uptimeMillis() - opened < MIN_LIFETIME_MS) {
                System.err.println("It stopped too soon to try again")
                exitProcess(1)
            }
            openDesktop(displayId, appUid, screens, input, keyboard, mirrors)
        }
        SystemApi.startInstrumentation(
            ComponentName(APP, "$APP.desktop.DesktopInstrumentation"),
            Bundle().apply {
                putBinder(EXTRA_HELPER, HelperBinder(appUid, windows, screens, mirrors, input, keyboard) { exitProcess(0) })
                putInt(EXTRA_DISPLAY, displayId)
            },
        )
        SystemApi.startActivity(
            Intent().setComponent(ComponentName(APP, "$APP.desktop.WallpaperActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            SystemApi.windowOptions(displayId, SystemApi.WINDOWING_FULLSCREEN),
        )
        windows.raiseWindows()
    }

    /** Brings the app's connection screen to the front of the phone's own display. */
    private fun showOnPhone() = SystemApi.startActivity(
        Intent().setComponent(ComponentName(APP, "$APP.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        SystemApi.windowOptions(Display.DEFAULT_DISPLAY, SystemApi.WINDOWING_FULLSCREEN),
    )

    private fun handleEvents(desktop: Desktop, screens: Screens, sound: Sound, input: InputInjector, keyboard: Keyboard) {
        val e = IntArray(5)
        while (Engine.nextEvent(e)) {
            try {
                when (e[0]) {
                    Engine.POINTER -> input.pointer(e[2], e[3], e[4])
                    Engine.SCROLL -> input.scroll(e[1], e[2], e[3], e[4])
                    Engine.KEY -> keyboard.key(e[1] != 0, e[2], e[3])
                    Engine.TEXT -> keyboard.type(Engine.text())
                    Engine.KEYFRAME_NEEDED -> desktop.requestKeyframe()
                    Engine.RECEIVER_LEFT -> {
                        input.releaseAll()
                        keyboard.releaseAll()
                    }
                    Engine.RECEIVERS -> {
                        screens.onConnected(e[1])
                        sound.setScreens(e[1])
                        desktop.setWatched(e[1] > 0)
                    }
                    Engine.APPROVAL_NEEDED -> {
                        screens.onApprovalNeeded(id = e[1], code = e[2])
                        showOnPhone()
                    }
                    Engine.APPROVAL_CLOSED -> screens.onApprovalClosed(e[1])
                    Engine.BITRATE -> desktop.setBitrate(e[1])
                }
            } catch (ex: Exception) {
                System.err.println("Input: $ex")
            }
        }
    }
}
