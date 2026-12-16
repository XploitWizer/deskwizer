package com.xploitwizer.deskwizer.receiver

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager.LayoutParams
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Turns a TV into a screen for a phone. It lists the phones on the network and then shows the same
 * page a browser would, so pairing, encryption, picture and sound have one implementation.
 */
class ReceiverActivity : Activity() {
    private lateinit var phones: Phones
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private var desktop: WebView? = null
    private var lastBack = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(Scenery())
        phones = Phones(this, ::showPhones)
        showChoice()
    }

    override fun onStart() {
        super.onStart()
        phones.start()
        desktop?.onResume()
    }

    override fun onStop() {
        phones.stop()
        desktop?.onPause()
        super.onStop()
    }

    // Choosing a phone

    private fun showChoice(message: Int = R.string.help) {
        desktop?.destroy()
        desktop = null
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        status = text(getString(R.string.searching), 18f, 0xB3)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(72), dp(48), dp(72), dp(48))
            clipChildren = false
            addView(text(getString(R.string.title), 40f, 0xFF).apply { typeface = Typeface.DEFAULT_BOLD })
            addView(text(getString(message), 16f, 0xB3), spaced(8))
            addView(status, spaced(24))
            addView(list, spaced(16))
            addView(button(getString(R.string.type_address)) { showAddress() }, spaced(24))
            addView(button(getString(R.string.licences), 14f) { startActivity(Intent(this@ReceiverActivity, LicencesActivity::class.java)) }, spaced(12))
        }
        setContentView(page)
        showPhones(known)
    }

    private var known = emptyList<Phone>()

    private fun showPhones(phones: List<Phone>) {
        known = phones
        if (desktop != null) return
        list.removeAllViews()
        status.visibility = if (phones.isEmpty()) View.VISIBLE else View.GONE
        for (phone in phones) list.addView(button(phone.name) { open(phone.address) }, spaced(12))
        list.getChildAt(0)?.requestFocus()
    }

    private fun showAddress() {
        val field = EditText(this).apply {
            hint = getString(R.string.address_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setOnEditorActionListener { view, _, _ -> connect(view.text.toString()); true }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(72), dp(48), dp(72), dp(48))
            clipChildren = false
            addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(button(getString(R.string.connect)) { connect(field.text.toString()) }, spaced(24))
        })
        field.requestFocus()
    }

    private fun connect(typed: String) {
        val address = typed.trim().removePrefix("http://").trimEnd('/')
        // Only addresses of a phone nearby. This app is not a web browser.
        if (address.matches(Regex("""\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?"""))) open(if (':' in address) address else "$address:8787")
    }

    // Showing the desktop

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(address: String) {
        val view = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = object : WebViewClient() {
                /** Nothing may lead this page anywhere else. */
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    "${request.url.host}:${request.url.port}" != address

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showChoice(R.string.unreachable)
                }
            }
        }
        desktop = view
        setContentView(FrameLayout(this).apply { addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) })
        view.requestFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(window.decorView.windowToken, 0)
        view.loadUrl("http://$address/#tv")
        Toast.makeText(this, R.string.keys, Toast.LENGTH_LONG).show()
    }

    // The remote control

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val view = desktop ?: return super.dispatchKeyEvent(event)
        val key = KEYS[event.keyCode] ?: return super.dispatchKeyEvent(event)
        val down = event.action == KeyEvent.ACTION_DOWN
        if (key == "back" && down && event.repeatCount == 0) {
            val now = SystemClock.uptimeMillis()
            if (now - lastBack < LEAVE_MS) {
                showChoice()
                return true
            }
            lastBack = now
            Toast.makeText(this, R.string.leave, Toast.LENGTH_SHORT).show()
        }
        if (event.repeatCount == 0 || key.startsWith("scroll")) view.evaluateJavascript("window.deskwizerRemote && deskwizerRemote('$key', $down)", null)
        return true
    }

    override fun onDestroy() {
        desktop?.destroy()
        super.onDestroy()
    }

    // Views

    private fun text(content: String, size: Float, alpha: Int) = TextView(this).apply {
        text = content
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(Color.argb(alpha, 242, 245, 252))
    }

    private fun button(label: String, size: Float = 22f, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(resources.getColorStateList(R.color.button_text, theme))
        setBackgroundResource(R.drawable.button)
        setPadding(dp(24), dp(14), dp(24), dp(14))
        isFocusable = true
        isClickable = true
        pivotX = 0f
        // The button in focus comes forward, as people expect on a TV.
        setOnFocusChangeListener { view, focused -> view.animate().scaleX(if (focused) 1.05f else 1f).scaleY(if (focused) 1.05f else 1f).setDuration(120) }
        setOnClickListener { onClick() }
    }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(dp(560), WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val LEAVE_MS = 2_000L

        /** Names as in remote.ts. */
        val KEYS = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to "up", KeyEvent.KEYCODE_DPAD_DOWN to "down",
            KeyEvent.KEYCODE_DPAD_LEFT to "left", KeyEvent.KEYCODE_DPAD_RIGHT to "right",
            KeyEvent.KEYCODE_DPAD_CENTER to "ok", KeyEvent.KEYCODE_BACK to "back",
            KeyEvent.KEYCODE_CHANNEL_UP to "scrollUp", KeyEvent.KEYCODE_CHANNEL_DOWN to "scrollDown",
            KeyEvent.KEYCODE_MEDIA_REWIND to "scrollUp", KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to "scrollDown",
            KeyEvent.KEYCODE_PAGE_UP to "scrollUp", KeyEvent.KEYCODE_PAGE_DOWN to "scrollDown",
        )
    }
}
