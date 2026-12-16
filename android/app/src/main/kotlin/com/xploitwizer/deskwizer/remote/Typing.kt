package com.xploitwizer.deskwizer.remote

import android.text.Editable
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection

/**
 * Receives what the phone's keyboard writes and repeats it on the desktop. Keyboards do not send
 * keys: they write words and change them again while one types. So this keeps a copy of what the
 * desktop was sent and only passes on the difference.
 */
class Typing(view: View, private val remote: Remote) : BaseInputConnection(view, true) {
    private val written: Editable get() = editable!!
    private val sync = TypingSync(remote::erase, remote::type)

    override fun setComposingText(text: CharSequence, newCursorPosition: Int) = super.setComposingText(text, newCursorPosition).also { pass() }

    override fun commitText(text: CharSequence, newCursorPosition: Int) = super.commitText(text, newCursorPosition).also { pass() }

    override fun finishComposingText() = super.finishComposingText().also { pass() }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        if (written.isEmpty() && beforeLength > 0) remote.erase(beforeLength)
        return super.deleteSurroundingText(beforeLength, afterLength).also { pass() }
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int) = deleteSurroundingText(beforeLength, afterLength)

    override fun performEditorAction(actionCode: Int): Boolean {
        remote.tap(KeyEvent.KEYCODE_ENTER)
        return true
    }

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        // What was typed before a key like Enter no longer changes.
        if (event.action == KeyEvent.ACTION_DOWN) {
            written.clear()
            sync.forget()
        }
        return remote.key(event)
    }

    private fun pass() {
        val unfinished = getComposingSpanStart(written) >= 0
        sync.update(written.toString(), unfinished)
        if (!unfinished && written.length > LONG) {
            written.clear()
            sync.forget()
        }
    }

    private companion object {
        const val LONG = 200
    }
}

/** Works out what to erase and write so that the desktop has the same text as the phone's keyboard. */
class TypingSync(private val erase: (Int) -> Unit, private val write: (String) -> Unit) {
    private var sent = ""

    fun update(text: String, unfinished: Boolean) {
        val same = sent.commonPrefixWith(text).length
        // Scripts such as Devanagari combine letters, so they are sent as whole words. Erasing part of
        // a combined letter would depend on the app.
        if (unfinished && !(isPlain(text.substring(same)) && isPlain(sent.substring(same)))) return
        if (same < sent.length) erase(sent.length - same)
        if (same < text.length) write(text.substring(same))
        sent = text
    }

    fun forget() {
        sent = ""
    }

    private fun isPlain(text: String) = text.all { it in ' '..'~' }
}
