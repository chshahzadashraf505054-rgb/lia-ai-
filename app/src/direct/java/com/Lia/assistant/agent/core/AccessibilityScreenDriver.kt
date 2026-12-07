package com.Lia.assistant.agent.core

import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.Lia.assistant.action.NovaAccessibilityService

class AccessibilityScreenDriver : ScreenDriver {
    private val observer = ScreenObserver()
    @Volatile
    private var latestObservationId: Long = 0L

    override suspend fun capture(): ScreenObservation? {
        val service = NovaAccessibilityService.instance ?: return null
        val root = service.rootInActiveWindow ?: return null
        val elements = mutableListOf<UiElement>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var idx = 0
        while (queue.isNotEmpty() && elements.size < 80) {
            val node = queue.removeFirst()
            val rect = Rect()
            node.getBoundsInScreen(rect)
            elements += UiElement(
                id = "node_${idx++}",
                text = node.text?.toString().orEmpty(),
                contentDescription = node.contentDescription?.toString().orEmpty(),
                className = node.className?.toString().orEmpty(),
                isClickable = node.isClickable,
                isEditable = node.isEditable,
                isScrollable = node.isScrollable,
                isFocused = node.isFocused,
                bounds = RectBounds(rect.left, rect.top, rect.right, rect.bottom)
            )
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        val obs = observer.observe(
            CapturedScreen(
                packageName = root.packageName?.toString().orEmpty(),
                windowClass = root.className?.toString().orEmpty(),
                elements = elements
            )
        )
        latestObservationId = obs.observationId
        return obs
    }

    override suspend fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult {
        if (obs.observationId != latestObservationId) return DriverResult.STALE
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        if (!element.bounds.isValid) return DriverResult.NOT_FOUND
        val tapped = service.tapCoordinates(
            element.bounds.centerX.toFloat(),
            element.bounds.centerY.toFloat()
        )
        return if (tapped) DriverResult.OK else DriverResult.FAILED
    }

    override suspend fun gestureTap(x: Int, y: Int): DriverResult {
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        return if (service.tapCoordinates(x.toFloat(), y.toFloat())) DriverResult.OK else DriverResult.FAILED
    }

    override suspend fun setText(obs: ScreenObservation, element: UiElement?, text: String): DriverResult {
        if (obs.observationId != latestObservationId) return DriverResult.STALE
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        val root = service.rootInActiveWindow ?: return DriverResult.NOT_FOUND
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return DriverResult.NOT_FOUND
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            DriverResult.OK
        } else {
            DriverResult.FAILED
        }
    }

    override suspend fun scroll(forward: Boolean): DriverResult {
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        val res = service.scrollScreen(if (forward) "down" else "up")
        return if (res == "scrolled") DriverResult.OK else DriverResult.NOT_FOUND
    }

    override suspend fun back(): DriverResult {
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        return if (service.goBackAction() == "done") DriverResult.OK else DriverResult.FAILED
    }

    override suspend fun home(): DriverResult {
        val service = NovaAccessibilityService.instance ?: return DriverResult.FAILED
        return if (service.goHomeAction() == "done") DriverResult.OK else DriverResult.FAILED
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
}
