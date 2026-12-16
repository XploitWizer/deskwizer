package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.app.ActivityManager.RunningTaskInfo
import android.app.ActivityOptions
import android.app.TaskInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.HardwareBuffer
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.view.InputEvent
import android.view.Surface
import android.view.WindowManager.LayoutParams
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Every hidden Android call Deskwizer makes, in one place. Signatures change between Android
 * versions and brands, so methods are looked up by name and adapted by parameter count.
 */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi")
internal object SystemApi {
    const val WINDOWING_FULLSCREEN = 1
    const val WINDOWING_FREEFORM = 5
    private const val RESIZE_USER = 1
    private const val IME_HIDE = 2
    private const val WAIT_FOR_FINISH = 2

    /** INSTR_FLAG_DISABLE_HIDDEN_API_CHECKS is deliberately left out; the app uses public APIs only. */
    private const val INSTRUMENT_FLAGS = 0

    private val activities by lazy { service("activity", "android.app.IActivityManager") }
    private val tasks by lazy { service("activity_task", "android.app.IActivityTaskManager") }
    private val windows by lazy { service("window", "android.view.IWindowManager") }
    private val debugging by lazy { service("adb", "android.debug.IAdbManager") }
    private val input by lazy { service("input", "android.hardware.input.IInputManager") }

    fun runningTasks(displayId: Int): List<RunningTaskInfo> {
        val m = method(tasks, "getTasks")
        val result = when (m.parameterCount) {
            1 -> call(tasks, m, MAX_TASKS)
            3 -> call(tasks, m, MAX_TASKS, false, false)
            else -> call(tasks, m, MAX_TASKS, false, false, displayId)
        }
        return (result as List<*>).filterIsInstance<RunningTaskInfo>().filter { it.display == displayId }
    }

    /**
     * Where the windows on a display really are, by task. Each task also carries bounds of its own,
     * but after an app opens another page those can describe a place where the window is not.
     */
    fun windowPlaces(displayId: Int): Map<Int, Rect> {
        val m = tasks.javaClass.methods.find { it.name == "getAllRootTaskInfosOnDisplay" } ?: method(tasks, "getAllStackInfosOnDisplay")
        val places = HashMap<Int, Rect>()
        for (root in call(tasks, m, displayId) as List<*>) {
            val type = root!!.javaClass
            val ids = (type.fields.find { it.name == "childTaskIds" } ?: type.getField("taskIds")).get(root) as IntArray
            @Suppress("UNCHECKED_CAST")
            val bounds = (type.fields.find { it.name == "childTaskBounds" } ?: type.getField("taskBounds")).get(root) as Array<Rect>
            ids.forEachIndexed { i, id -> places[id] = bounds[i] }
        }
        return places
    }

    fun resizeTask(id: Int, bounds: Rect) {
        call(tasks, method(tasks, "resizeTask"), id, bounds, RESIZE_USER)
    }

    fun focusTask(id: Int) {
        call(tasks, method(tasks, "setFocusedTask"), id)
    }

    fun removeTask(id: Int) {
        call(tasks, method(tasks, "removeTask"), id)
    }

    /** Puts a task behind all others on its display, where Android stops it. */
    fun sendToBack(task: TaskInfo) {
        val type = Class.forName("android.window.WindowContainerTransaction")
        val token = field("token").get(task)
        val change = type.getConstructor().newInstance()
        type.methods.first { it.name == "reorder" && it.parameterCount == 2 }.invoke(change, token, false)
        val organizer = call(tasks, method(tasks, "getWindowOrganizerController"))!!
        call(organizer, method(organizer, "applyTransaction"), change)
    }

    /** What a task shows right now. Where to ask has moved several times between Android versions. */
    fun picture(id: Int): HardwareBuffer? {
        val source = tasks.javaClass.methods.find { it.name == "getTaskSnapshotManager" }?.let { call(tasks, it)!! } ?: tasks
        val take = source.javaClass.methods.filter { it.name == "takeTaskSnapshot" }.minByOrNull { it.parameterCount }
            ?: method(source, "getTaskSnapshot")
        val options = take.parameterTypes.drop(1).map<Class<*>, Any> { if (it == Boolean::class.java) false else 0 }
        val snapshot = call(source, take, id, *options.toTypedArray()) ?: return null
        val type = snapshot.javaClass
        // Android 17 still has the older method, but it returns nothing.
        val wrap = type.methods.find { it.name == "wrapToBitmap" && it.parameterCount == 0 }
        if (wrap != null && Build.VERSION.SDK_INT >= 31) return (wrap.invoke(snapshot) as Bitmap?)?.hardwareBuffer
        return type.methods.find { it.name == "getHardwareBuffer" }?.invoke(snapshot) as HardwareBuffer?
    }

    /** See IHelper.trusted. */
    fun trust(window: Bundle) {
        @Suppress("DEPRECATION")
        val params = window.getParcelable<LayoutParams>("window") ?: return
        val flags = LayoutParams::class.java.getField("privateFlags")
        val trusted = LayoutParams::class.java.getField("PRIVATE_FLAG_TRUSTED_OVERLAY").getInt(null)
        flags.setInt(params, flags.getInt(params) or trusted)
    }

    fun startActivity(intent: Intent, options: Bundle) {
        val result = call(
            tasks, method(tasks, "startActivityAsUser"),
            null, ShellContext.PACKAGE, null, intent, null, null, null, 0, 0, null, options, CURRENT_USER,
        ) as Int
        if (result < 0) throw IllegalStateException("Android refused to open ${intent.component} ($result)")
    }

    /**
     * Runs the app as an instrumentation, which is what allows the shell to lend it a permission.
     * Android ends the app by itself when this process dies.
     */
    fun startInstrumentation(component: ComponentName, arguments: Bundle) {
        val connection = Class.forName("android.app.UiAutomationConnection").getDeclaredConstructor()
            .apply { isAccessible = true }.newInstance()
        val watcherType = "android.app.IInstrumentationWatcher"
        val watcher = Class.forName("$watcherType\$Stub").getMethod("asInterface", IBinder::class.java)
            .invoke(null, object : Binder() {
                override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                    if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
                    reply?.writeNoException()
                    return true
                }
            })
        val started = call(
            activities, method(activities, "startInstrumentation"),
            component, null, INSTRUMENT_FLAGS, arguments, watcher, connection, 0, null,
        ) as Boolean
        check(started) { "Android refused to start the desktop" }
    }

    fun lendPermission(uid: Int, permission: String) {
        call(activities, method(activities, "startDelegateShellPermissionIdentity"), uid, arrayOf(permission))
    }

    /** The output device music goes to right now, or 0 if Android does not say. */
    fun outputOfMusic(audio: AudioManager): Int = runCatching {
        AudioManager::class.java.getMethod("getDevicesForStream", Int::class.java).invoke(audio, AudioManager.STREAM_MUSIC) as Int
    }.getOrDefault(0)

    /** Meant for pairing by QR code, which is why the caller may choose name and password. */
    fun openPairing(serviceName: String, password: String) {
        call(debugging, method(debugging, "enablePairingByQrCode"), serviceName, password)
    }

    fun closePairing() {
        call(debugging, method(debugging, "disablePairing"))
    }

    fun endLending() {
        call(activities, method(activities, "stopDelegateShellPermissionIdentity"))
    }

    fun windowOptions(displayId: Int, windowingMode: Int, bounds: Rect? = null): Bundle {
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
        bounds?.let { options.launchBounds = it }
        ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.java).invoke(options, windowingMode)
        return options.toBundle()
    }

    /** Calls [onChange] whenever any task opens, closes, moves or gains focus. */
    fun watchTasks(onChange: () -> Unit) {
        val descriptor = "android.app.ITaskStackListener"
        val listener = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
                onChange()
                return true
            }
        }
        val proxy = Class.forName("$descriptor\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, listener)
        call(tasks, method(tasks, "registerTaskStackListener"), proxy)
    }

    fun prepareDisplay(displayId: Int) {
        call(windows, method(windows, "setWindowingMode"), displayId, WINDOWING_FREEFORM)
        // It would only cover the desktop. Connected screens bring a keyboard, and so does the phone.
        windows.javaClass.methods.find { it.name == "setDisplayImePolicy" }?.let { call(windows, it, displayId, IME_HIDE) }
    }

    /** Draws a live copy of a display into [surface]. Returns what ends it. */
    fun mirror(displayId: Int, surface: Surface, width: Int, height: Int): () -> Unit {
        val create = DisplayManager::class.java.methods.first { m ->
            m.name == "createVirtualDisplay" && Modifier.isStatic(m.modifiers) && m.parameterCount == 5
        }
        val mirror = create.invoke(null, MIRROR, width, height, displayId, surface) as VirtualDisplay
        return { mirror.release() }
    }

    /** With [wait] this returns only when the app has handled the event. */
    fun inject(event: InputEvent, displayId: Int, wait: Boolean = false) {
        setDisplayId.invoke(event, displayId)
        call(input, injectEvent, event, if (wait) WAIT_FOR_FINISH else 0)
    }

    val TaskInfo.display: Int get() = field("displayId").getInt(this)
    val TaskInfo.hasFocus: Boolean get() = runCatching { field("isFocused").getBoolean(this) }.getOrDefault(false)
    val TaskInfo.windowingMode: Int get() = windowConfiguration(this).let { it.javaClass.getMethod("getWindowingMode").invoke(it) as Int }
    val TaskInfo.windowBounds: Rect get() = windowConfiguration(this).let { it.javaClass.getMethod("getBounds").invoke(it) as Rect }

    /** The background colour the app declares for itself. */
    val TaskInfo.color: Int get() = runCatching {
        taskDescription!!.let { it.javaClass.getMethod("getBackgroundColor").invoke(it) as Int }
    }.getOrDefault(0)

    /** The app leaves out displays of this name when it looks for TVs. */
    private const val MIRROR = "Deskwizer mirror"
    private const val MAX_TASKS = 100
    private const val CURRENT_USER = -2
    private val setDisplayId = InputEvent::class.java.getMethod("setDisplayId", Int::class.java)
    private val injectEvent by lazy { method(input, "injectInputEvent") }
    private val configuration = TaskInfo::class.java.getField("configuration")

    private fun windowConfiguration(task: TaskInfo): Any =
        configuration.get(task)!!.let { it.javaClass.getField("windowConfiguration").get(it)!! }

    private fun field(name: String) = TaskInfo::class.java.getField(name)

    private fun service(name: String, type: String): Any {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name)
        return Class.forName("$type\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private fun method(target: Any, name: String): Method =
        target.javaClass.methods.firstOrNull { it.name == name }
            ?: throw UnsupportedOperationException("This Android version has no $name")

    private fun call(target: Any, method: Method, vararg args: Any?): Any? =
        try {
            method.invoke(target, *args)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
}
