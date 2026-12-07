package com.Lia.assistant.action

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay

class NovaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: NovaAccessibilityService? = null
            private set

        fun isEnabled(ctx: Context): Boolean {
            val expected = ComponentName(ctx, NovaAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen observation is pulled on demand to minimize overhead
    }

    override fun onInterrupt() {
        // Nothing to tear down
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun readScreen(maxElements: Int = 40, maxLabelLength: Int = 40): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val lines = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty() && lines.size < maxElements) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val rawLabel = text.ifEmpty { desc }
            if (rawLabel.isNotEmpty()) {
                val clean = rawLabel.replace('\n', ' ').take(maxLabelLength)
                val tag = when {
                    node.isEditable -> "input"
                    node.isClickable -> "button"
                    node.isScrollable -> "list"
                    else -> "text"
                }
                lines.add("[$tag] $clean")
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return lines.toList()
    }

    fun tapText(query: String): String {
        val q = query.trim()
        if (q.isEmpty()) return "element_not_found"
        val root = rootInActiveWindow ?: return "element_not_found"
        val match = findBestMatchingNode(root, q) ?: return "element_not_found"
        return if (clickNodeOrBounds(match)) "tapped" else "element_not_found"
    }

    fun typeText(text: String): String {
        val root = rootInActiveWindow ?: return "no_focused_field"
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return "no_focused_field"
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            "typed"
        } else {
            "no_focused_field"
        }
    }

    fun scrollScreen(direction: String): String {
        val root = rootInActiveWindow ?: return "nothing_scrollable"
        val scrollable = findFirstScrollable(root) ?: return "nothing_scrollable"
        val action = if (direction.equals("up", ignoreCase = true) ||
            direction.equals("backward", ignoreCase = true)
        ) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        return if (scrollable.performAction(action)) "scrolled" else "nothing_scrollable"
    }

    fun goBackAction(): String =
        if (performGlobalAction(GLOBAL_ACTION_BACK)) "done" else "failed"

    fun goHomeAction(): String =
        if (performGlobalAction(GLOBAL_ACTION_HOME)) "done" else "failed"

    suspend fun autoTapSend(isWhatsApp: Boolean): String {
        repeat(12) {
            delay(400L)
            val root = rootInActiveWindow
            if (root != null) {
                if (isWhatsApp) {
                    val continueNode = findBestMatchingNode(root, "Continue to chat")
                    if (continueNode != null) {
                        clickNodeOrBounds(continueNode)
                        delay(400L)
                    }
                }
                val latestRoot = rootInActiveWindow ?: root
                val sendNode = findBestMatchingNode(latestRoot, "Send")
                if (sendNode != null && clickNodeOrBounds(sendNode)) {
                    return "sent"
                }
            }
        }
        return "composer_opened_send_not_found"
    }

    fun clickNodeOrBounds(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return false
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun findBestMatchingNode(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val q = query.lowercase()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var containsMatch: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (text == q || desc == q) return node
            if (containsMatch == null && (text.contains(q) || desc.contains(q))) {
                containsMatch = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return containsMatch
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findFirstScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }
}
