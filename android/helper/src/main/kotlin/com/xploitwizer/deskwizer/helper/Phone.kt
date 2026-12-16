package com.xploitwizer.deskwizer.helper

import java.io.File

/** Changes to the phone's settings, and undoing them. */
internal object Phone {
    private const val WINDOWS = "enable_freeform_support"

    /** Holds the old setting, so it survives even if this process is killed. */
    private val previous = File("/data/local/tmp/deskwizer.previous")

    fun prepare() {
        if (!previous.exists()) previous.writeText(shell("settings", "get", "global", WINDOWS))
        shell("settings", "put", "global", WINDOWS, "1")
        shell("appops", "set", Main.APP, "SYSTEM_ALERT_WINDOW", "allow")
    }

    fun restore(turnOffUsbDebugging: Boolean) {
        val value = previous.readText()
        if (value == "null") shell("settings", "delete", "global", WINDOWS)
        else shell("settings", "put", "global", WINDOWS, value)
        previous.delete()
        // Last, because Android ends this process together with USB debugging.
        if (turnOffUsbDebugging) shell("settings", "put", "global", "adb_enabled", "0")
    }

    fun turnOffWirelessDebugging() {
        shell("settings", "put", "global", "adb_wifi_enabled", "0")
    }

    /** With this the app can turn debugging on for the moment it needs to start the helper. */
    fun letAppSwitchDebugging() {
        shell("pm", "grant", Main.APP, "android.permission.WRITE_SECURE_SETTINGS")
    }

    fun setDark(on: Boolean) {
        shell("cmd", "uimode", "night", if (on) "yes" else "no")
    }

    private fun shell(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        check(process.waitFor() == 0) { "${command.joinToString(" ")}: $output" }
        return output
    }
}
