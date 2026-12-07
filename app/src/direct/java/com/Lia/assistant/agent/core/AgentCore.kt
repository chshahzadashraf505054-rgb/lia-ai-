package com.Lia.assistant.agent.core

import java.util.concurrent.atomic.AtomicLong

enum class ExecPhase {
    OPENING,
    OBSERVING,
    RESOLVING,
    EXECUTING,
    VERIFYING,
    COMPLETED,
    BLOCKED,
    FAILED
}

enum class ActionMethod {
    ACCESSIBILITY_CLICK,
    GESTURE_ON_ELEMENT_BOUNDS,
    VISION_TAP,
    SET_TEXT
}

enum class Blocker {
    LOGIN,
    CAPTCHA,
    TWO_FACTOR,
    SECURITY_CHECK,
    PERMISSION_PROMPT
}

enum class FailureReason {
    ACCESSIBILITY_UNAVAILABLE,
    STALE_OBSERVATION,
    TARGET_NOT_FOUND,
    EXECUTION_FAILED,
    VERIFICATION_FAILED,
    UNSUPPORTED,
    INVALID_REQUEST,
    UNVERIFIED_SUBMISSION
}

enum class DriverResult {
    OK,
    FAILED,
    STALE,
    NOT_FOUND,
    UNSUPPORTED
}

data class RectBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val isValid: Boolean get() = right > left && bottom > top
}

data class UiElement(
    val id: String,
    val text: String = "",
    val contentDescription: String = "",
    val className: String = "",
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val isScrollable: Boolean = false,
    val isFocused: Boolean = false,
    val bounds: RectBounds = RectBounds(0, 0, 0, 0)
) {
    val primaryLabel: String
        get() = text.ifBlank { contentDescription }
}

data class CapturedScreen(
    val packageName: String,
    val windowClass: String,
    val elements: List<UiElement>,
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val windowStamp: Long = System.currentTimeMillis()
)

data class ScreenObservation(
    val observationId: Long,
    val packageName: String,
    val windowClass: String,
    val elements: List<UiElement>,
    val screenWidth: Int,
    val screenHeight: Int,
    val windowStamp: Long
)

class ScreenObserver {
    private val seq = AtomicLong(0L)

    fun observe(captured: CapturedScreen): ScreenObservation {
        return ScreenObservation(
            observationId = seq.incrementAndGet(),
            packageName = captured.packageName,
            windowClass = captured.windowClass,
            elements = captured.elements,
            screenWidth = captured.screenWidth,
            screenHeight = captured.screenHeight,
            windowStamp = captured.windowStamp
        )
    }
}

interface ScreenDriver {
    suspend fun capture(): ScreenObservation?
    suspend fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult
    suspend fun gestureTap(x: Int, y: Int): DriverResult
    suspend fun setText(obs: ScreenObservation, element: UiElement?, text: String): DriverResult
    suspend fun scroll(forward: Boolean = true): DriverResult
    suspend fun back(): DriverResult
    suspend fun home(): DriverResult
}

data class TargetSpec(
    val labels: List<String>,
    val editableOnly: Boolean = false,
    val clickableOnly: Boolean = false,
    val classNameHint: String? = null
)

object TargetResolver {
    fun resolve(obs: ScreenObservation, spec: TargetSpec): UiElement? {
        val filtered = obs.elements.filter { el ->
            (!spec.editableOnly || el.isEditable) &&
                (!spec.clickableOnly || el.isClickable) &&
                (spec.classNameHint == null || el.className.contains(spec.classNameHint, ignoreCase = true))
        }
        if (spec.labels.isEmpty()) {
            return filtered.firstOrNull()
        }

        val normalizedLabels = spec.labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        for (label in normalizedLabels) {
            filtered.firstOrNull {
                it.text.trim().equals(label, ignoreCase = true) ||
                    it.contentDescription.trim().equals(label, ignoreCase = true)
            }?.let { return it }
        }
        for (label in normalizedLabels) {
            filtered.firstOrNull {
                it.text.trim().lowercase().contains(label) ||
                    it.contentDescription.trim().lowercase().contains(label)
            }?.let { return it }
        }
        return null
    }
}

sealed class ActionExpectation {
    data class TargetGone(val labels: List<String>) : ActionExpectation()
    data class TextPresent(val text: String) : ActionExpectation()
    data class PackageChanged(val expectedPackage: String) : ActionExpectation()
    object WindowChanged : ActionExpectation()
    object None : ActionExpectation()
}

sealed class ActionResult {
    data class Success(val method: ActionMethod, val observation: ScreenObservation?) : ActionResult()
    data class Failed(val reason: FailureReason, val detail: String) : ActionResult()
    data class Blocked(val blocker: Blocker, val detail: String) : ActionResult()
}

object BlockerClassifier {
    fun detect(obs: ScreenObservation): Blocker? {
        val allText = obs.elements.joinToString(" ") {
            "${it.text} ${it.contentDescription}"
        }.lowercase()

        return when {
            listOf("captcha", "i am not a robot", "verify you're human", "puzzle").any { allText.contains(it) } ->
                Blocker.CAPTCHA
            listOf("two-factor", "2fa", "verification code", "enter otp", "authenticator").any { allText.contains(it) } ->
                Blocker.TWO_FACTOR
            listOf("security check", "suspicious activity", "confirm your identity", "account locked").any { allText.contains(it) } ->
                Blocker.SECURITY_CHECK
            listOf("log in", "sign in", "create new account", "forgot password").any { allText.contains(it) } ->
                Blocker.LOGIN
            listOf("allow ", "while using the app", "only this time", "permission").any { allText.contains(it) } ->
                Blocker.PERMISSION_PROMPT
            else -> null
        }
    }
}

class UiActionExecutor(private val driver: ScreenDriver) {
    suspend fun clickAndVerify(
        obs: ScreenObservation,
        element: UiElement,
        expectation: ActionExpectation
    ): ActionResult {
        val res = driver.clickElement(obs, element)
        val method = when (res) {
            DriverResult.OK -> ActionMethod.ACCESSIBILITY_CLICK
            DriverResult.STALE -> return ActionResult.Failed(FailureReason.STALE_OBSERVATION, "Observation stale")
            DriverResult.NOT_FOUND -> return ActionResult.Failed(FailureReason.TARGET_NOT_FOUND, "Element missing")
            DriverResult.UNSUPPORTED -> {
                if (element.bounds.isValid) {
                    val gRes = driver.gestureTap(element.bounds.centerX, element.bounds.centerY)
                    if (gRes != DriverResult.OK) {
                        return ActionResult.Failed(FailureReason.EXECUTION_FAILED, "Gesture tap failed")
                    }
                    ActionMethod.GESTURE_ON_ELEMENT_BOUNDS
                } else {
                    return ActionResult.Failed(FailureReason.UNSUPPORTED, "Click unsupported")
                }
            }
            DriverResult.FAILED -> return ActionResult.Failed(FailureReason.EXECUTION_FAILED, "Click failed")
        }

        val after = driver.capture()
        if (after != null) {
            BlockerClassifier.detect(after)?.let { blocker ->
                return ActionResult.Blocked(blocker, "Blocked by $blocker")
            }
        }
        return if (verifyExpectation(obs, after, expectation)) {
            ActionResult.Success(method, after)
        } else {
            ActionResult.Failed(FailureReason.VERIFICATION_FAILED, "Expectation not met after click")
        }
    }

    private fun verifyExpectation(
        before: ScreenObservation,
        after: ScreenObservation?,
        expectation: ActionExpectation
    ): Boolean {
        if (expectation == ActionExpectation.None) return true
        val next = after ?: return false
        return when (expectation) {
            is ActionExpectation.TargetGone -> {
                val stillPresent = TargetResolver.resolve(
                    next,
                    TargetSpec(labels = expectation.labels)
                )
                stillPresent == null
            }
            is ActionExpectation.TextPresent -> {
                next.elements.any {
                    it.text.contains(expectation.text, ignoreCase = true) ||
                        it.contentDescription.contains(expectation.text, ignoreCase = true)
                }
            }
            is ActionExpectation.PackageChanged -> next.packageName == expectation.expectedPackage
            ActionExpectation.WindowChanged -> next.windowStamp != before.windowStamp || next.windowClass != before.windowClass
            ActionExpectation.None -> true
        }
    }
}

class TextInputExecutor(private val driver: ScreenDriver) {
    suspend fun inputAndVerify(
        obs: ScreenObservation,
        element: UiElement?,
        text: String
    ): ActionResult {
        val res = driver.setText(obs, element, text)
        when (res) {
            DriverResult.STALE -> return ActionResult.Failed(FailureReason.STALE_OBSERVATION, "Observation stale")
            DriverResult.NOT_FOUND -> return ActionResult.Failed(FailureReason.TARGET_NOT_FOUND, "Input field missing")
            DriverResult.UNSUPPORTED -> return ActionResult.Failed(FailureReason.UNSUPPORTED, "Input unsupported")
            DriverResult.FAILED -> return ActionResult.Failed(FailureReason.EXECUTION_FAILED, "Set text failed")
            DriverResult.OK -> Unit
        }
        val after = driver.capture()
        if (after != null) {
            BlockerClassifier.detect(after)?.let { blocker ->
                return ActionResult.Blocked(blocker, "Blocked by $blocker")
            }
            val verified = after.elements.any {
                it.text.contains(text, ignoreCase = true)
            }
            if (!verified) {
                return ActionResult.Failed(FailureReason.VERIFICATION_FAILED, "Typed text not visible")
            }
        }
        return ActionResult.Success(ActionMethod.SET_TEXT, after)
    }
}
