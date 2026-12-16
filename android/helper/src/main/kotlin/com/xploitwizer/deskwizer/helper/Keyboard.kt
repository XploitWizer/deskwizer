package com.xploitwizer.deskwizer.helper

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Types on the desktop, in any language. Android has no way to send a letter to another app's text
 * field unless some key produces it. Everything else is pasted, and the clipboard is put back.
 *
 * A thread of its own keeps the order of keys and text, and lets pasting wait for slow apps without
 * holding up the mouse.
 */
@SuppressLint("DiscouragedPrivateApi")
internal class Keyboard(context: Context, private val input: InputInjector) {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    /** Built directly, because the one from getSystemService would not act as the shell. */
    private val clipboard = ClipboardManager::class.java.getDeclaredConstructor(Context::class.java, Handler::class.java)
        .apply { isAccessible = true }.newInstance(context, Handler(Looper.getMainLooper()))
    private val keys = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
    /** What the user had copied, while it is replaced. */
    private var saved: ClipData? = null
    private var borrowed = 0

    fun key(down: Boolean, modifiers: Int, keycode: Int) = run { input.key(down, modifiers, keycode) }

    fun androidKey(down: Boolean, keycode: Int, metaState: Int) = run { input.androidKey(down, keycode, metaState) }

    fun releaseAll() = run { input.releaseKeys() }

    fun type(text: String) = run {
        // Digits, spaces and English words between others are ordinary keys, which every app understands.
        for (part in PARTS.findAll(text)) {
            val events = if (part.value.length <= LONG && part.value.all(::isOnKeyboard)) keys.getEvents(part.value.toCharArray()) else null
            if (events != null) events.forEach { input.androidKey(it.action == KeyEvent.ACTION_DOWN, it.keyCode, it.metaState) }
            else paste(part.value)
        }
    }

    private fun paste(text: String) {
        if (borrowed++ == 0) saved = clipboard.primaryClip
        val clip = ClipData.newPlainText(null, text)
        clip.description.extras = PersistableBundle().apply {
            // Otherwise the phone announces every word as copied.
            putBoolean("com.android.systemui.SUPPRESS_CLIPBOARD_OVERLAY", true)
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        clipboard.setPrimaryClip(clip)
        input.shortcut(KeyEvent.KEYCODE_V, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
        // The app has handled the keys now. Browsers pass them on first and read the text a little later.
        Thread.sleep(GRACE_MS)
        worker.schedule(guarded(::giveBack), GIVE_BACK_MS, TimeUnit.MILLISECONDS)
    }

    private fun giveBack() {
        if (--borrowed > 0) return
        saved?.let(clipboard::setPrimaryClip) ?: clipboard.clearPrimaryClip()
        saved = null
    }

    private fun isOnKeyboard(c: Char) = c in ' '..'~' || c == '\n' || c == '\t'

    private fun run(action: () -> Unit) = worker.execute(guarded(action))

    private fun guarded(action: () -> Unit) = Runnable {
        try {
            action()
        } catch (e: Exception) {
            System.err.println("Keyboard: $e")
        }
    }

    private companion object {
        /** Pieces that are entirely on a US keyboard, and the others. */
        val PARTS = Regex("[\\n\\t\\x20-\\x7E]+|[^\\n\\t\\x20-\\x7E]+")
        /** From here on pasting is quicker than typing. */
        const val LONG = 60
        const val GRACE_MS = 40L
        const val GIVE_BACK_MS = 700L
    }
}
