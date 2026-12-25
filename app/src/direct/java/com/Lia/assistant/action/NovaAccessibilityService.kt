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
import org.json.JSONObject
import java.util.Locale

class NovaAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: NovaAccessibilityService? = null
            private set

        private val SEND_VIEW_IDS = listOf(
            "com.whatsapp:id/send",
            "com.whatsapp.w4b:id/send",
            "com.instagram.android:id/row_thread_composer_button_send",
            "com.instagram.android:id/row_thread_composer_send_button_container",
            "com.facebook.orca:id/composer_send_button",
            "com.facebook.orca:id/send_button",
            "org.telegram.messenger:id/chat_send_button",
            "com.google.android.apps.messaging:id/send_message_button_icon",
            "com.google.android.apps.messaging:id/send_message_button_container"
        )

        private val SEND_LABELS = listOf(
            "send message", "send sms", "send", "भेजें", "भेजो", "सेंड"
        )

        private val NON_SEND_HINTS = listOf(
            "voice", "audio", "mic", "microphone", "record", "camera", "emoji",
            "sticker", "gif", "attach", "gallery", "photo", "plus", "more", "call", "video"
        )

        private val STATUS_HINTS = listOf(
            "sent", "delivered", "read", "seen", "pending", "sending", "clock",
            "tick", "double check", "check", "भेजा", "डिलीवर", "पढ़ा", "घड़ी", "टिक"
        )

        private val ERROR_HINTS = listOf(
            "failed", "not sent", "couldn't send", "could not send", "tap to retry",
            "retry", "error", "red", "नहीं भेजा", "विफल", "दोबारा प्रयास"
        )

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, NovaAccessibilityService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isEmpty() || pkg == packageName) return
        if (com.Lia.assistant.voice.AppLockPolicyController.isPackageCurrentlyLocked(this, pkg) &&
            !com.Lia.assistant.voice.AppLockPolicyController.isOwnerSessionUnlocked(this)
        ) {
            // Best-effort block when another user opens a locked sensitive app.
            // Ignore system launchers/settings/permission controllers automatically because they are not in lockedPackages.
            performGlobalAction(GLOBAL_ACTION_HOME)
            com.Lia.assistant.voice.AppGuardController.logEvent(
                context = this,
                triggerSource = com.Lia.assistant.voice.GuardTriggerSource.FOREGROUND_APP_CHANGE,
                authStatus = com.Lia.assistant.voice.GuardAuthStatus.UNVERIFIED,
                target = "protected_app",
                status = "home_redirected_and_locked",
                snapshotRequested = false
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun activePackageName(): String =
        rootInActiveWindow?.packageName?.toString().orEmpty()

    fun readScreen(maxElements: Int = 40, maxLabelLength: Int = 40): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val lines = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty() && lines.size < maxElements) {
            val node = queue.removeFirst()
            val rawLabel = (node.text?.toString() ?: node.contentDescription?.toString())
                ?.trim()
                ?.replace(Regex("\\s+"), " ")
                .orEmpty()
            if (rawLabel.isNotEmpty()) {
                val truncated = rawLabel.take(maxLabelLength)
                val role = when {
                    node.isEditable -> "[input]"
                    node.isClickable -> "[button]"
                    else -> "[text]"
                }
                lines.add("$role $truncated")
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return lines.toList()
    }

    fun findNodeByText(target: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val q = target.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var containsMatch: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (text == q || desc == q) return node
            if (containsMatch == null && (text.contains(q) || desc.contains(q))) {
                containsMatch = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return containsMatch
    }

    /**
     * Finds the actual Send button beside the message input box across WhatsApp, Instagram,
     * Facebook Messenger, Telegram, and SMS — never pressing keyboard Enter.
     */
    fun findSendButtonNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null

        // 1. Known view resource IDs
        for (id in SEND_VIEW_IDS) {
            val matches = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val node = matches?.firstOrNull { it.isVisibleToUser && it.isEnabled }
            if (node != null) return node
        }

        // 2. View ID suffix or exact/contains Send labels (excluding mic/voice/attach)
        val allNodes = collectNodes(root)
        val labeled = allNodes.firstOrNull { node ->
            if (!node.isVisibleToUser || !node.isEnabled || node.isEditable) return@firstOrNull false
            val resId = node.viewIdResourceName?.lowercase(Locale.ROOT).orEmpty()
            val text = node.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val combined = "$text $desc"
            if (NON_SEND_HINTS.any { combined.contains(it) }) return@firstOrNull false
            (resId.endsWith(":id/send") || resId.contains("send_button") || resId.contains("send_message_button")) ||
                SEND_LABELS.any { label -> text == label || desc == label || desc.startsWith("$label ") }
        }
        if (labeled != null) return labeled

        // 3. Spatial fallback: clickable button right next to the editable input field on the same row
        val input = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: allNodes.lastOrNull { it.isEditable && it.isVisibleToUser }
            ?: return null
        val inputRect = Rect()
        input.getBoundsInScreen(inputRect)
        if (inputRect.isEmpty) return null

        return allNodes
            .filter { node ->
                if (!node.isVisibleToUser || !node.isClickable || !node.isEnabled || node.isEditable) {
                    return@filter false
                }
                val combined = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}"
                    .lowercase(Locale.ROOT)
                if (NON_SEND_HINTS.any { combined.contains(it) }) return@filter false
                val r = Rect()
                node.getBoundsInScreen(r)
                if (r.isEmpty) return@filter false
                val sameRow = r.centerY() in (inputRect.top - 48)..(inputRect.bottom + 48)
                val toRight = r.left >= inputRect.right - 24
                sameRow && toRight
            }
            .minByOrNull { node ->
                val r = Rect()
                node.getBoundsInScreen(r)
                r.left
            }
    }

    /**
     * Taps the Send button (never keyboard Enter) and runs all 4 verification checks:
     * 1. Input box is empty.
     * 2. Message appears near the bottom of the chat.
     * 3. Clock/tick/status indicator appears beside/near the message.
     * 4. Still present 2 seconds later with no red/error/failed indicator.
     * Retries finding and tapping the Send button up to maxRetries times until verified.
     */
    suspend fun tapSendAndVerify(expectedMessage: String, maxRetries: Int = 2): JSONObject {
        val needle = expectedMessage.trim()
        var lastInputEmpty = false
        var lastVisibleBottom = false
        var lastStatusSeen = false
        var lastPersistedOk = false
        var tappedAny = false

        for (attempt in 0..maxRetries) {
            val sendBtn = findSendButtonNode()
            if (sendBtn != null) {
                tappedAny = clickNodeOrParent(sendBtn) || tappedAny
            } else if (!tappedAny) {
                return JSONObject()
                    .put("result", "send_button_not_found")
                    .put("verified_sent", false)
                    .put("attempt", attempt + 1)
            }

            delay(450L)
            lastInputEmpty = isInputFieldEmpty()
            lastVisibleBottom = isMessageVisibleNearBottom(needle)
            lastStatusSeen = hasStatusIndicatorNearMessage(needle)

            // Wait 2 seconds to verify message persisted without any failed/error mark
            delay(2_000L)
            val stillVisible = isMessageVisibleNearBottom(needle)
            val hasError = hasErrorIndicatorNearMessage(needle)
            lastPersistedOk = stillVisible && !hasError

            if (lastInputEmpty && lastVisibleBottom && lastPersistedOk) {
                return JSONObject()
                    .put("result", if (lastStatusSeen) "verified_sent" else "sent_no_tick_exposed")
                    .put("verified_sent", lastStatusSeen)
                    .put("input_empty", lastInputEmpty)
                    .put("visible_at_bottom", lastVisibleBottom)
                    .put("status_indicator_seen", lastStatusSeen)
                    .put("persisted_after_2s_no_error", lastPersistedOk)
                    .put("attempts", attempt + 1)
            }
        }

        return JSONObject()
            .put("result", "send_verification_incomplete")
            .put("verified_sent", false)
            .put("input_empty", lastInputEmpty)
            .put("visible_at_bottom", lastVisibleBottom)
            .put("status_indicator_seen", lastStatusSeen)
            .put("persisted_after_2s_no_error", lastPersistedOk)
    }

    private fun isInputFieldEmpty(): Boolean {
        val root = rootInActiveWindow ?: return false
        val input = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: findFirstEditable(root)
            ?: return true
        val txt = input.text?.toString()?.trim().orEmpty()
        val hint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            input.hintText?.toString()?.trim().orEmpty()
        } else ""
        return txt.isEmpty() || (hint.isNotEmpty() && txt.equals(hint, ignoreCase = true))
    }

    private fun isMessageVisibleNearBottom(needle: String): Boolean {
        if (needle.isEmpty()) return false
        val root = rootInActiveWindow ?: return false
        val rootRect = Rect()
        root.getBoundsInScreen(rootRect)
        val bottomThreshold = if (rootRect.isEmpty) 0 else rootRect.top + (rootRect.height() * 0.35f).toInt()
        val lowerNeedle = needle.lowercase(Locale.ROOT)
        return collectNodes(root).any { node ->
            if (node.isEditable || !node.isVisibleToUser) return@any false
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (!txt.contains(lowerNeedle)) return@any false
            val r = Rect()
            node.getBoundsInScreen(r)
            r.bottom >= bottomThreshold
        }
    }

    private fun hasStatusIndicatorNearMessage(needle: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val all = collectNodes(root)
        val lowerNeedle = needle.lowercase(Locale.ROOT)
        val msgNode = all.lastOrNull {
            !it.isEditable && it.isVisibleToUser &&
                it.text?.toString()?.trim()?.lowercase(Locale.ROOT)?.contains(lowerNeedle) == true
        } ?: return false
        val msgRect = Rect()
        msgNode.getBoundsInScreen(msgRect)
        return all.any { node ->
            if (!node.isVisibleToUser) return@any false
            val desc = "${node.contentDescription?.toString().orEmpty()} ${node.text?.toString().orEmpty()}"
                .lowercase(Locale.ROOT)
            if (STATUS_HINTS.none { desc.contains(it) }) return@any false
            val r = Rect()
            node.getBoundsInScreen(r)
            r.centerY() in (msgRect.top - 96)..(msgRect.bottom + 120)
        }
    }

    private fun hasErrorIndicatorNearMessage(needle: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val all = collectNodes(root)
        val lowerNeedle = needle.lowercase(Locale.ROOT)
        val msgNode = all.lastOrNull {
            !it.isEditable && it.isVisibleToUser &&
                it.text?.toString()?.trim()?.lowercase(Locale.ROOT)?.contains(lowerNeedle) == true
        } ?: return false
        val msgRect = Rect()
        msgNode.getBoundsInScreen(msgRect)
        return all.any { node ->
            if (!node.isVisibleToUser) return@any false
            val desc = "${node.contentDescription?.toString().orEmpty()} ${node.text?.toString().orEmpty()}"
                .lowercase(Locale.ROOT)
            if (ERROR_HINTS.none { desc.contains(it) }) return@any false
            val r = Rect()
            node.getBoundsInScreen(r)
            r.centerY() in (msgRect.top - 96)..(msgRect.bottom + 140)
        }
    }

    private fun collectNodes(root: AccessibilityNodeInfo, maxNodes: Int = 220): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty() && list.size < maxNodes) {
            val n = queue.removeFirst()
            list.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addLast(it) }
        }
        return list
    }

    fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur.isClickable) {
                if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            cur = cur.parent
            depth++
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        return gestureTap(rect.exactCenterX(), rect.exactCenterY())
    }

    fun tapText(target: String): Boolean {
        val node = findNodeByText(target) ?: return false
        return clickNodeOrParent(node)
    }

    fun gestureTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            if (n.isEditable) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addLast(it) }
        }
        return null
    }

    fun scrollScreen(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = if (direction.equals("up", ignoreCase = true) || direction.equals("backward", ignoreCase = true)) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isScrollable) {
                return node.performAction(action)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
        }
        return false
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    /**
     * Locks the device screen using the official Accessibility global action (Android 9+).
     * Note: unlocking still requires the device's own Face/Fingerprint/PIN.
     */
    fun lockScreenNow(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }

    /**
     * Finds a UI node strictly by configured resource IDs or visible labels/content descriptions.
     * Never guesses arbitrary screen coordinates.
     */
    fun findNodeBySelector(spec: com.Lia.assistant.core.SelectorSpec): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        for (id in spec.resourceIds) {
            val matches = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val visible = matches?.firstOrNull { it.isVisibleToUser && it.isEnabled }
            if (visible != null) return visible
        }
        for (label in spec.contentLabels) {
            val found = findNodeByText(label)
            if (found != null && found.isVisibleToUser) return found
        }
        return null
    }

    fun isAnyLabelVisible(labels: List<String>): Boolean =
        labels.any { lbl -> findNodeByText(lbl)?.isVisibleToUser == true }

    /**
     * Dispatches a clean directional swipe gesture using actual display bounds
     * (e.g. "next_reel" / "up" scrolls to the next reel; "down" scrolls back).
     */
    fun performSwipe(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(300f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(400f)
        val cx = w * 0.5f
        val (sx, sy, ex, ey) = when (direction.trim().lowercase(Locale.ROOT)) {
            "up", "next", "next_reel" -> listOf(cx, h * 0.78f, cx, h * 0.22f)
            "down", "prev", "previous_reel" -> listOf(cx, h * 0.25f, cx, h * 0.78f)
            "left" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            "right" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            else -> listOf(cx, h * 0.78f, cx, h * 0.22f)
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 260)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
