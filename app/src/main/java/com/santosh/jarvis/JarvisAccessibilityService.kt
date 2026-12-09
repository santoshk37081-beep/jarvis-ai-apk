package com.santosh.jarvis

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {
    companion object { var instance: JarvisAccessibilityService? = null }
    override fun onServiceConnected() { super.onServiceConnected(); instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { super.onDestroy(); instance = null }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    private fun allRoots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { list.add(it) }
        try { for (w in windows) w.root?.let { if (!list.contains(it)) list.add(it) } } catch (_: Exception) {}
        return list
    }

    fun clickByText(targetText: String): Boolean {
        val target = targetText.trim().lowercase()
        for (root in allRoots()) {
            for (node in root.findAccessibilityNodeInfosByText(targetText)) if (clickNodeOrParent(node)) return true
            val descMatch = findByTextOrDesc(root, target)
            if (descMatch != null && clickNodeOrParent(descMatch)) return true
        }
        return false
    }

    private fun findByTextOrDesc(node: AccessibilityNodeInfo?, target: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val t = node.text?.toString()?.lowercase() ?: ""
        val d = node.contentDescription?.toString()?.lowercase() ?: ""
        if ((t == target || d == target || t.contains(target) || d.contains(target)) && (node.isClickable || node.parent?.isClickable == true)) return node
        for (i in 0 until node.childCount) findByTextOrDesc(node.getChild(i), target)?.let { return it }
        return null
    }

    fun typeText(text: String): Boolean {
        for (root in allRoots()) {
            val editable = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
            if (editable != null) {
                editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                // Visible progressive typing so user watches Alya type on screen
                val step = if (text.length > 40) 3 else 1
                var i = step
                var ok = false
                while (i <= text.length) {
                    val part = text.substring(0, kotlin.math.min(i, text.length))
                    val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, part) }
                    ok = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                    if (!ok) break
                    try { Thread.sleep(35) } catch (_: Exception) {}
                    if (i == text.length) break
                    i = kotlin.math.min(i + step, text.length)
                }
                if (ok) return true
                try {
                    val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("Alya Input", text))
                    if (editable.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true
                } catch (_: Exception) {}
            }
        }
        return false
    }

    fun typeAndSend(text: String): Boolean {
        if (!typeText(text)) return false
        try { Thread.sleep(220) } catch (_: Exception) {}
        for (label in listOf("send", "भेजें", "submit", "ask", "post", "search")) if (clickByText(label)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (root in allRoots()) {
                val editable = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
                if (editable != null && editable.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) return true
            }
        }
        return false
    }

    fun swipeScreen(direction: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels / 2f
        val path = Path()
        when (direction.lowercase()) {
            "down" -> { path.moveTo(cx, dm.heightPixels * 0.72f); path.lineTo(cx, dm.heightPixels * 0.25f) }
            "up" -> { path.moveTo(cx, dm.heightPixels * 0.28f); path.lineTo(cx, dm.heightPixels * 0.75f) }
            "left" -> { path.moveTo(dm.widthPixels * 0.8f, cy); path.lineTo(dm.widthPixels * 0.2f, cy) }
            else -> { path.moveTo(dm.widthPixels * 0.2f, cy); path.lineTo(dm.widthPixels * 0.8f, cy) }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 320))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        if (!dispatched) {
            return scrollScreen(direction.lowercase() == "down")
        }
        return true
    }

    fun tapPoint(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun clickFirstYouTubeResult(): Boolean {
        val dm = resources.displayMetrics
        // Tap top video card area on YouTube search results
        return tapPoint(dm.widthPixels * 0.45f, dm.heightPixels * 0.34f)
    }

    fun scrollScreen(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        return scrollNode(root, if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    fun readScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        collectText(root, sb)
        return sb.toString().take(1200)
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (node == null || sb.length >= 1200) return
        if (!node.text.isNullOrBlank()) sb.append(node.text).append(" | ")
        for (i in 0 until node.childCount) collectText(node.getChild(i), sb)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) findFirstEditable(node.getChild(i))?.let { return it }
        return null
    }

    private fun scrollNode(node: AccessibilityNodeInfo?, action: Int): Boolean {
        if (node == null) return false
        if (node.isScrollable && node.performAction(action)) return true
        for (i in 0 until node.childCount) if (scrollNode(node.getChild(i), action)) return true
        return false
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        while (current != null) {
            if (current.isClickable) return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            current = current.parent
        }
        return false
    }
}
