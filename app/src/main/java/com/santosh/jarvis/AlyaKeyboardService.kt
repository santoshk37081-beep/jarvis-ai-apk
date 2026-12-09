package com.santosh.jarvis

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class AlyaKeyboardService : InputMethodService() {

    companion object {
        var instance: AlyaKeyboardService? = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#090714"))
            setPadding(20, 18, 20, 18)
            gravity = Gravity.CENTER_VERTICAL
        }
        val label = TextView(this).apply {
            text = "ALYA AI Keyboard Active"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnSend = Button(this).apply {
            text = "Send"
            setOnClickListener { sendDefaultEditorAction(true) }
        }
        val btnSwitch = Button(this).apply {
            text = "Switch KB"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        bar.addView(label)
        bar.addView(btnSend)
        bar.addView(btnSwitch)
        return bar
    }

    fun typeDirect(text: String, pressSend: Boolean): Boolean {
        val ic = currentInputConnection ?: return false
        ic.commitText(text, 1)
        if (pressSend) {
            sendDefaultEditorAction(true)
        }
        return true
    }
}
