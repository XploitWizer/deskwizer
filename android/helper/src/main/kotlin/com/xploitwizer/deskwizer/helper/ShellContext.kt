package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Application
import android.app.Instrumentation
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Process

/**
 * A context that identifies as the Android shell, which is the identity this process runs under.
 * A process started with app_process has no application, so one is put together by hand.
 */
internal class ShellContext private constructor(base: Context) : ContextWrapper(base) {
    override fun getPackageName() = PACKAGE
    override fun getOpPackageName() = PACKAGE
    override fun getApplicationContext(): Context = this
    override fun createPackageContext(packageName: String?, flags: Int): Context = this

    @TargetApi(Build.VERSION_CODES.S)
    override fun getAttributionSource(): AttributionSource =
        AttributionSource.Builder(Process.SHELL_UID).setPackageName(PACKAGE).build()

    companion object {
        const val PACKAGE = "com.android.shell"

        @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
        fun create(): Context {
            val type = Class.forName("android.app.ActivityThread")
            val thread = type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            type.getDeclaredField("sCurrentActivityThread").apply { isAccessible = true }.set(null, thread)
            type.getDeclaredField("mSystemThread").apply { isAccessible = true }.setBoolean(thread, true)
            val system = type.getDeclaredMethod("getSystemContext").apply { isAccessible = true }.invoke(thread)
            val context = ShellContext(system as Context)
            // Some brands, like vivo, ask the process for its application when recording sound.
            val application = Instrumentation.newApplication(Application::class.java, context)
            type.getDeclaredField("mInitialApplication").apply { isAccessible = true }.set(thread, application)
            return context
        }
    }
}
