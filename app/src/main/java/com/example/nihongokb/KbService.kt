package com.example.nihongokb

import android.annotation.SuppressLint
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.JavascriptInterface
import android.webkit.WebView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class KbService : InputMethodService() {
    private var web: WebView? = null
    private val ui = Handler(Looper.getMainLooper())

    override fun onEvaluateFullscreenMode() = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateInputView(): View {
        val d = resources.displayMetrics.density
        val w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.overScrollMode = View.OVER_SCROLL_NEVER
        w.setBackgroundColor(0)
        w.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (330 * d).toInt())
        w.addJavascriptInterface(Bridge(), "NativeKB")
        w.loadUrl("file:///android_asset/keyboard.html")
        web = w
        return w
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        web?.evaluateJavascript("window.resetKb&&resetKb()", null)
    }

    inner class Bridge {
        @JavascriptInterface fun commit(t: String) { ui.post { currentInputConnection?.commitText(t, 1) } }
        @JavascriptInterface fun backspace() { ui.post { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) } }
        @JavascriptInterface fun replaceLast(t: String) {
            ui.post {
                val ic = currentInputConnection ?: return@post
                ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(t, 1); ic.endBatchEdit()
            }
        }
        @JavascriptInterface fun before(): String {
            var r = ""
            val l = CountDownLatch(1)
            ui.post { r = currentInputConnection?.getTextBeforeCursor(1, 0)?.toString() ?: ""; l.countDown() }
            l.await(300, TimeUnit.MILLISECONDS)
            return r
        }
        @JavascriptInterface fun enter() {
            ui.post {
                val ei = currentInputEditorInfo
                val a = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
                val multi = ((ei?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
                val noAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
                if (multi || noAction || a == EditorInfo.IME_ACTION_NONE || a == EditorInfo.IME_ACTION_UNSPECIFIED)
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                else currentInputConnection?.performEditorAction(a)
            }
        }
        @JavascriptInterface fun vibrate(ms: Int) {
            @Suppress("DEPRECATION")
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
        }
        @JavascriptInterface fun setHeight(cssPx: Int) {
            ui.post {
                val w = web ?: return@post
                w.layoutParams.height = (cssPx * resources.displayMetrics.density).toInt()
                w.requestLayout()
            }
        }
    }
}
