package com.xploitwizer.deskwizer.desktop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.xploitwizer.deskwizer.helper.IHelper

/** A place in the dock: an app that is kept there, is open, or both. */
class DockItem(val app: AppEntry, val window: DeskFrame?, val launching: Boolean)

/** What the dock, the launcher and the top bar know and can do. */
class Desk(private val context: Context, private val helper: IHelper, val windows: Windows, private val layout: WindowLayout) {
    private val main = Handler(Looper.getMainLooper())
    private val preferences = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)
    private val launching = mutableStateListOf<String>()
    private var pinned by mutableStateOf(emptyList<String>())
    var catalog by mutableStateOf(AppCatalog.EMPTY)
        private set

    val current: DeskFrame? get() = windows.all.find { it.focused && !it.minimized }
    val dock: List<DockItem> get() {
        val open = windows.all.sortedBy { it.id }
        val packages = (pinned + open.map { it.packageName } + launching).distinct()
        return packages.mapNotNull { name ->
            catalog[name]?.let { app -> DockItem(app, open.find { it.packageName == name }, name in launching) }
        }
    }

    fun onCatalogLoaded(loaded: AppCatalog) {
        catalog = loaded
        pinned = preferences.getString("dock", null)?.split(',')?.filter { it.isNotEmpty() } ?: loaded.suggested(context).take(7)
    }

    fun isPinned(app: AppEntry) = app.packageName in pinned

    fun pin(app: AppEntry, on: Boolean) {
        pinned = if (on) pinned + app.packageName else pinned - app.packageName
        preferences.edit { putString("dock", pinned.joinToString(",")) }
    }

    /** [from] is the icon that was clicked. */
    fun open(app: AppEntry, from: Box? = null) {
        val window = windows.all.find { it.packageName == app.packageName }
        if (window != null) return windows.focus(window)
        open(app.component, from)
    }

    /** Like a click in the dock: the app in front goes away, any other comes forward. */
    fun toggle(app: AppEntry, from: Box?) {
        val window = windows.all.find { it.packageName == app.packageName }
        if (window != null && window === current) windows.minimize(window) else open(app, from)
    }

    fun openSettings(action: String = Settings.ACTION_SETTINGS) = open(Intent(action))

    fun openDetails(app: AppEntry) = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))

    private fun open(intent: Intent) {
        helper.openSettings(intent, layout.initial(windows.visible.size).toRect())
    }

    private fun open(component: ComponentName, from: Box?) {
        val name = component.packageName
        val box = layout.initial(windows.visible.size)
        helper.launch(component, box.toRect())
        if (name in launching) return
        windows.announce(name, from, box)
        launching += name
        main.postDelayed({ launching -= name }, PATIENCE_MS)
    }

    /** Apps that have a window are no longer starting. */
    fun onWindowsChanged() {
        launching.removeAll { name -> windows.all.any { it.packageName == name } }
    }

    fun setDark(on: Boolean) = helper.setDark(on)

    private companion object {
        const val PATIENCE_MS = 8_000L
    }
}
