package com.santosh.alya.personal

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        var instance: JarvisAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    fun readScreenText(): String {
        val root = rootInActiveWindow ?: return "Screen content not available."
        val sb = StringBuilder()
        collectText(root, sb)
        val res = sb.toString().trim()
        return if (res.isEmpty()) "Screen par koi readable text nahi mila." else res.take(2500)
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (node == null) return
        val t = node.text?.toString()?.trim()
        if (!t.isNullOrEmpty()) sb.append(t).append("\n")
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), sb)
        }
    }

    fun clickByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(target)
        for (node in matches) {
            var cur: AccessibilityNodeInfo? = node
            while (cur != null) {
                if (cur.isClickable) {
                    cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return true
                }
                cur = cur.parent
            }
        }
        return false
    }

    fun findEditableNode(node: AccessibilityNodeInfo? = rootInActiveWindow): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isFocused) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i))
            if (found != null) return found
        }
        // Fallback: any editable field even if not focused yet
        return findFirstEditable(rootInActiveWindow)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    /**
     * Visibly types text chunk-by-chunk into the active input field so Santosh can watch ALYA type live!
     */
    fun typeTextVisibly(text: String, sendAfter: Boolean = false): Boolean {
        val inputNode = findEditableNode() ?: return false
        inputNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        inputNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        try { Thread.sleep(180) } catch (_: Exception) {}

        val step = if (text.length > 160) 6 else if (text.length > 50) 3 else 1
        var current = ""
        var i = 0
        while (i < text.length) {
            val end = minOf(i + step, text.length)
            current = text.substring(0, end)
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, current)
            }
            inputNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            i = end
            try { Thread.sleep(38) } catch (_: Exception) {}
        }

        if (sendAfter) {
            try { Thread.sleep(300) } catch (_: Exception) {}
            if (!clickSendButton()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    inputNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                }
            }
        }
        return true
    }

    fun clickSendButton(): Boolean {
        val labels = listOf("Send", "SEND", "भेजें", "Post", "Share", "Submit", "Done")
        for (lbl in labels) {
            if (clickByText(lbl)) return true
        }
        val root = rootInActiveWindow ?: return false
        return findAndClickSendDesc(root)
    }

    private fun findAndClickSendDesc(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (node.isClickable && (desc.contains("send") || desc.contains("submit") || desc.contains("post"))) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return true
        }
        for (i in 0 until node.childCount) {
            if (findAndClickSendDesc(node.getChild(i))) return true
        }
        return false
    }

    fun scrollScreen(scrollUp: Boolean): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = if (scrollUp) dm.heightPixels * 0.28f else dm.heightPixels * 0.78f
        val endY = if (scrollUp) dm.heightPixels * 0.80f else dm.heightPixels * 0.22f

        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 520L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)

        val root = rootInActiveWindow
        if (root != null) {
            scrollFirstScrollableNode(root, if (scrollUp) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        }
        return dispatched
    }

    private fun scrollFirstScrollableNode(node: AccessibilityNodeInfo?, action: Int): Boolean {
        if (node == null) return false
        if (node.isScrollable) {
            return node.performAction(action)
        }
        for (i in 0 until node.childCount) {
            if (scrollFirstScrollableNode(node.getChild(i), action)) return true
        }
        return false
    }

    fun tapAtRatio(xRatio: Float, yRatio: Float): Boolean {
        val dm = resources.displayMetrics
        val x = (dm.widthPixels * xRatio).coerceIn(20f, dm.widthPixels - 20f)
        val y = (dm.heightPixels * yRatio).coerceIn(100f, dm.heightPixels - 100f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 90)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun clickFirstVideoCard(random: Boolean = false): Boolean {
        val root = rootInActiveWindow
        if (root != null) {
            val candidates = mutableListOf<AccessibilityNodeInfo>()
            val dm = resources.displayMetrics
            collectVideoNodes(root, 0, dm.heightPixels, candidates)
            if (candidates.isNotEmpty()) {
                val chosen = if (random && candidates.size > 1) candidates.random() else candidates.first()
                if (chosen.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                val r = android.graphics.Rect()
                chosen.getBoundsInScreen(r)
                if (r.width() > 40 && r.height() > 40) {
                    return tapAtRatio(r.centerX().toFloat() / dm.widthPixels, r.centerY().toFloat() / dm.heightPixels)
                }
            }
        }
        return tapAtRatio(0.5f, if (random) 0.62f else 0.34f)
    }

    private fun collectVideoNodes(node: AccessibilityNodeInfo?, depth: Int, screenH: Int, out: MutableList<AccessibilityNodeInfo>) {
        if (node == null || depth > 22) return
        val cls = node.className?.toString() ?: ""
        if (node.isClickable && !cls.contains("EditText")) {
            val r = android.graphics.Rect()
            node.getBoundsInScreen(r)
            if (r.top > screenH * 0.17f && r.height() > 140 && r.width() > 260) {
                val sb = StringBuilder()
                collectText(node, sb)
                val combined = sb.toString().lowercase()
                val looksLikeVideo = combined.contains("views") || combined.contains("ago") ||
                    combined.contains("minute") || combined.contains("second") ||
                    combined.contains("watching") || combined.length > 20
                if (looksLikeVideo && !combined.contains("search youtube") && !combined.contains("voice search")) {
                    out.add(node)
                    return
                }
            }
        }
        for (i in 0 until node.childCount) {
            collectVideoNodes(node.getChild(i), depth + 1, screenH, out)
        }
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
}
