package com.santosh.alya.personal

import android.content.Intent
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

class AlyaKeyboardService : InputMethodService() {

    companion object {
        var activeInstance: AlyaKeyboardService? = null
            private set

        fun typeViaKeyboard(text: String, sendAfter: Boolean = false): Boolean {
            val kb = activeInstance ?: return false
            val ic = kb.currentInputConnection ?: return false
            for (ch in text) {
                ic.commitText(ch.toString(), 1)
                try { Thread.sleep(28) } catch (_: Exception) {}
            }
            if (sendAfter) {
                ic.performEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND)
            }
            return true
        }
    }

    override fun onCreateInputView(): View {
        activeInstance = this
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#080D1C"))
            setPadding(20, 22, 20, 26)
        }

        val title = TextView(this).apply {
            text = "ALYA AI KEYBOARD • SANTOSH PERSONAL"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 14)
        }
        root.addView(title)

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row1.addView(makeKeyButton("Open ALYA Mic", "#7C3AED") {
            val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("start_voice", true)
            }
            if (launch != null) startActivity(launch)
        })
        row1.addView(makeKeyButton("Send / Enter", "#0EA5E9") {
            currentInputConnection?.performEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND)
        })
        row1.addView(makeKeyButton("Backspace", "#334155") {
            currentInputConnection?.deleteSurroundingText(1, 0)
        })
        root.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 0)
        }
        row2.addView(makeKeyButton("Space", "#1E293B") {
            currentInputConnection?.commitText(" ", 1)
        })
        row2.addView(makeKeyButton("Switch Keyboard", "#475569") {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(row2)

        return root
    }

    private fun makeKeyButton(label: String, bgHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor(bgHex))
            setPadding(24, 22, 24, 22)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(6, 0, 6, 0)
            }
            setOnClickListener { onClick() }
        }
    }

    override fun onDestroy() {
        activeInstance = null
        super.onDestroy()
    }
}
