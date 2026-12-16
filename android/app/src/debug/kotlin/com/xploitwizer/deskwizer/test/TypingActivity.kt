package com.xploitwizer.deskwizer.test

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import java.io.FileDescriptor
import java.io.PrintWriter

/**
 * A text field to type into, for tests/e2e/typing.mjs. With the extra `web` it is a field in a web
 * page. `adb shell dumpsys activity` then prints what it contains, as Unicode numbers.
 */
class TypingActivity : Activity() {
    @Volatile private var text = ""
    private var edit: EditText? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, "kept"))
        val view: View = if (intent.getBooleanExtra("web", false)) WebView(this).apply {
            settings.javaScriptEnabled = true
            addJavascriptInterface(object {
                @JavascriptInterface fun changed(value: String) { text = value }
            }, "host")
            webViewClient = WebViewClient()
            loadData("<textarea id=t autofocus style='width:90%;height:80%;font-size:24px' oninput='host.changed(this.value)'></textarea><script>t.focus()</script>", "text/html", "utf-8")
        } else EditText(this).also { edit = it }
        setContentView(view)
        view.requestFocus()
    }

    override fun dump(prefix: String, fd: FileDescriptor?, writer: PrintWriter, args: Array<out String>?) {
        fun codes(s: String) = s.codePoints().toArray().joinToString(" ")
        writer.println("TYPED ${codes(edit?.text?.toString() ?: text)}.")
        val clip = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text ?: ""
        writer.println("CLIP ${codes(clip.toString())}.")
    }
}
