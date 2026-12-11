package com.hatcorp.dnstestbrowser

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

/**
 * A deliberately small WebView browser for testing DNS filtering on an Android TV emulator.
 * Not part of ControlD Companion; it only exists so there is something on the TV that loads web pages.
 */
class BrowserActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText

    private val shortcuts = listOf(
        "Ad block test" to "https://adblock-tester.com",
        "News (ads)" to "https://www.cnn.com",
        "Wikipedia" to "https://en.wikipedia.org",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (12 * resources.displayMetrics.density).toInt()

        address = EditText(this).apply {
            setSingleLine()
            hint = "Type a web address and press Enter"
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setOnEditorActionListener { _, _, _ -> load(text.toString()); true }
            background = focusBackground()
            setPadding(pad, pad, pad, pad)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.rgb(20, 24, 48))
            addView(address, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            for ((label, url) in shortcuts) {
                addView(Button(this@BrowserActivity).apply {
                    text = label
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    background = focusBackground()
                    setPadding(pad * 2, pad, pad * 2, pad)
                    setOnClickListener { load(url) }
                }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = pad })
            }
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    address.setText(url)
                }
            }
            webChromeClient = WebChromeClient()
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(web, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })

        load(intent?.dataString ?: shortcuts.first().second)
    }

    /** Grey normally, bright violet when focused, so the remote's position is always visible. */
    private fun focusBackground(): StateListDrawable {
        val radius = 8 * resources.displayMetrics.density
        fun box(color: Int, stroke: Int) = GradientDrawable().apply {
            cornerRadius = radius
            setColor(color)
            if (stroke != 0) setStroke((3 * resources.displayMetrics.density).toInt(), stroke)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), box(Color.rgb(124, 92, 246), Color.WHITE))
            addState(intArrayOf(), box(Color.rgb(48, 54, 92), 0))
        }
    }

    private fun load(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val url = when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            ' ' !in text && '.' in text -> "https://$text"
            else -> "https://duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(text, "UTF-8")
        }
        web.loadUrl(url)
        web.requestFocus()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && web.canGoBack()) {
            web.goBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
