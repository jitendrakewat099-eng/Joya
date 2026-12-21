package com.Lia.assistant.agent.core

import com.Lia.assistant.action.NovaAccessibilityService

data class UiBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class UiElement(
    val id: String,
    val text: String,
    val contentDesc: String = "",
    val viewId: String = "",
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val isScrollable: Boolean = false,
    val bounds: UiBounds = UiBounds(0, 0, 100, 48)
) {
    val label: String get() = text.ifBlank { contentDesc }
}

data class CapturedScreen(
    val packageName: String,
    val windowClass: String,
    val elements: List<UiElement>,
    val widthPx: Int,
    val heightPx: Int,
    val windowStamp: Long
)

data class ScreenObservation(
    val observationId: Long,
    val packageName: String,
    val windowClass: String,
    val elements: List<UiElement>,
    val widthPx: Int,
    val heightPx: Int,
    val windowStamp: Long
)

enum class ExecPhase {
    OBSERVING,
    RESOLVING,
    EXECUTING,
    VERIFYING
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
    CLICK_FAILED,
    INPUT_FAILED,
    VERIFY_FAILED,
    UNSUPPORTED
}

enum class DriverResult {
    OK,
    FAILED,
    STALE,
    NOT_FOUND,
    UNSUPPORTED
}

sealed class ActionResult {
    data class Success(val method: ActionMethod) : ActionResult()
    data class Failed(val reason: FailureReason, val detail: String = "") : ActionResult()
    data class Blocked(val blocker: Blocker) : ActionResult()
}

data class TargetSpec(
    val labels: List<String>,
    val requireClickable: Boolean = false,
    val requireEditable: Boolean = false
)

interface ScreenDriver {
    fun capture(): CapturedScreen?
    fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult
    fun gestureTap(x: Float, y: Float): DriverResult
    fun setText(obs: ScreenObservation, text: String): DriverResult
    fun scroll(direction: String): DriverResult
    fun back(): DriverResult
    fun home(): DriverResult
}

class ScreenObserver(private val driver: ScreenDriver) {
    private var seq = 0L

    @Synchronized
    fun latestId(): Long = seq

    @Synchronized
    fun observe(): ScreenObservation? {
        val captured = driver.capture() ?: return null
        seq++
        return ScreenObservation(
            observationId = seq,
            packageName = captured.packageName,
            windowClass = captured.windowClass,
            elements = captured.elements,
            widthPx = captured.widthPx,
            heightPx = captured.heightPx,
            windowStamp = captured.windowStamp
        )
    }

    @Synchronized
    fun isLatest(obs: ScreenObservation): Boolean = obs.observationId == seq
}

object TargetResolver {
    fun resolve(obs: ScreenObservation, spec: TargetSpec): UiElement? {
        val normalizedLabels = spec.labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val pool = obs.elements.filter { el ->
            (!spec.requireClickable || el.isClickable) && (!spec.requireEditable || el.isEditable)
        }
        for (target in normalizedLabels) {
            pool.firstOrNull { it.label.trim().lowercase() == target }?.let { return it }
        }
        for (target in normalizedLabels) {
            pool.firstOrNull { it.label.trim().lowercase().startsWith(target) }?.let { return it }
        }
        for (target in normalizedLabels) {
            pool.firstOrNull { it.label.trim().lowercase().contains(target) }?.let { return it }
        }
        return null
    }
}

class UiActionExecutor(
    private val driver: ScreenDriver,
    private val observer: ScreenObserver
) {
    fun tapTarget(
        obs: ScreenObservation,
        spec: TargetSpec,
        expectGoneAfter: Boolean = false
    ): ActionResult {
        if (!observer.isLatest(obs)) {
            return ActionResult.Failed(FailureReason.STALE_OBSERVATION, "Observation is stale")
        }
        val el = TargetResolver.resolve(obs, spec)
            ?: return ActionResult.Failed(FailureReason.TARGET_NOT_FOUND, spec.labels.joinToString())

        val clickRes = driver.clickElement(obs, el)
        if (clickRes == DriverResult.STALE) {
            return ActionResult.Failed(FailureReason.STALE_OBSERVATION)
        }
        val method = if (clickRes == DriverResult.OK) {
            ActionMethod.ACCESSIBILITY_CLICK
        } else {
            val tapRes = driver.gestureTap(el.bounds.centerX, el.bounds.centerY)
            if (tapRes != DriverResult.OK) {
                return ActionResult.Failed(FailureReason.CLICK_FAILED)
            }
            ActionMethod.GESTURE_ON_ELEMENT_BOUNDS
        }

        if (expectGoneAfter) {
            val after = observer.observe()
            if (after != null && TargetResolver.resolve(after, spec) != null) {
                return ActionResult.Failed(FailureReason.VERIFY_FAILED, "Target still visible after tap")
            }
        }
        return ActionResult.Success(method)
    }
}

class TextInputExecutor(
    private val driver: ScreenDriver,
    private val observer: ScreenObserver
) {
    fun enterText(obs: ScreenObservation, text: String): ActionResult {
        if (!observer.isLatest(obs)) {
            return ActionResult.Failed(FailureReason.STALE_OBSERVATION)
        }
        val res = driver.setText(obs, text)
        if (res == DriverResult.STALE) return ActionResult.Failed(FailureReason.STALE_OBSERVATION)
        if (res != DriverResult.OK) return ActionResult.Failed(FailureReason.INPUT_FAILED)
        val verify = observer.observe()
        val present = verify == null || verify.elements.any {
            it.isEditable && it.text.contains(text, ignoreCase = true)
        }
        return if (present) {
            ActionResult.Success(ActionMethod.SET_TEXT)
        } else {
            ActionResult.Failed(FailureReason.VERIFY_FAILED, "Entered text not verified")
        }
    }
}

class AccessibilityScreenDriver : ScreenDriver {
    override fun capture(): CapturedScreen? {
        val svc = NovaAccessibilityService.instance ?: return null
        val lines = svc.readScreen(maxElements = 40, maxLabelLength = 60)
        val elements = lines.mapIndexed { idx, line ->
            val isInput = line.startsWith("[input]")
            val isBtn = line.startsWith("[button]")
            val label = line.substringAfter("] ").trim()
            UiElement(
                id = "el_$idx",
                text = label,
                isClickable = isBtn,
                isEditable = isInput
            )
        }
        return CapturedScreen(
            packageName = svc.rootInActiveWindow?.packageName?.toString().orEmpty(),
            windowClass = svc.rootInActiveWindow?.className?.toString().orEmpty(),
            elements = elements,
            widthPx = svc.resources.displayMetrics.widthPixels,
            heightPx = svc.resources.displayMetrics.heightPixels,
            windowStamp = System.currentTimeMillis()
        )
    }

    override fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.tapText(element.label)) DriverResult.OK else DriverResult.NOT_FOUND
    }

    override fun gestureTap(x: Float, y: Float): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.gestureTap(x, y)) DriverResult.OK else DriverResult.FAILED
    }

    override fun setText(obs: ScreenObservation, text: String): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.typeText(text)) DriverResult.OK else DriverResult.FAILED
    }

    override fun scroll(direction: String): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.scrollScreen(direction)) DriverResult.OK else DriverResult.FAILED
    }

    override fun back(): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.goBack()) DriverResult.OK else DriverResult.FAILED
    }

    override fun home(): DriverResult {
        val svc = NovaAccessibilityService.instance ?: return DriverResult.UNSUPPORTED
        return if (svc.goHome()) DriverResult.OK else DriverResult.FAILED
    }
}
