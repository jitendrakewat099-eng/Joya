package com.Lia.assistant.action

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.Lia.assistant.core.NetworkMonitorStore
import com.Lia.assistant.core.UniversalAppControlStore
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Direct-flavor Accessibility controller implementing voice touch, swipe, pinch-zoom,
 * numbering overlay data, typing/editing/selection, copy/paste, screen reading,
 * popup-close discovery, and strict safety stops (OTP/password/card/payment/stop-loop).
 */
object DirectTouchController {
    @Volatile
    private var stopRequested = false

    @Volatile
    private var lastNumberedTargets: List<Pair<String, Rect>> = emptyList()

    private var lastFailedTarget = ""
    private var lastFailedCount = 0

    fun requestStop() {
        stopRequested = true
    }

    suspend fun execute(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val target = args.optString("target").trim()
        val index = args.optInt("index", -1)
        val confirmed = args.optBoolean("confirmed", false)

        if (action == "stop" || action == "रुको") {
            stopRequested = true
            return JSONObject().put("result", "stopped").put("message_hindi", "रुक गई, स्क्रीन का हर काम तुरंत रोक दिया।")
        }
        stopRequested = false

        val svc = NovaAccessibilityService.instance
            ?: return JSONObject()
                .put("result", "accessibility_not_enabled")
                .put("message_hindi", "स्क्रीन छूने और पढ़ने के लिए एक बार Accessibility अनुमति चालू कर दीजिए।")

        if (stopRequested) {
            return JSONObject().put("result", "stopped").put("message_hindi", "रुक गई।")
        }

        val screenSnapshot = svc.readScreen(maxElements = 45, maxLabelLength = 60)
        val joinedScreen = screenSnapshot.joinToString(" ")
        val sensitive = UniversalAppControlStore.isSensitiveScreenText(joinedScreen)

        return when (action) {
            "back" -> okOrFail(svc.goBack(), "वापस आ गई।", "वापस नहीं जा सकी।")
            "home" -> okOrFail(svc.goHome(), "होम स्क्रीन खुल गई।", "होम पर नहीं जा सकी।")
            "recents" -> okOrFail(
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS),
                "हाल के ऐप दिख रहे हैं।",
                "हाल के ऐप नहीं खुल सके।"
            )
            "notifications" -> okOrFail(
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
                "नोटिफ़िकेशन खुल गए।",
                "नोटिफ़िकेशन नहीं खुल सके।"
            )
            "quick_settings" -> okOrFail(
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
                "जल्दी की सेटिंग खुल गई।",
                "जल्दी की सेटिंग नहीं खुल सकी।"
            )
            "screenshot" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                okOrFail(
                    svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
                    "स्क्रीन की तस्वीर सहेज ली।",
                    "स्क्रीन की तस्वीर नहीं ली जा सकी।"
                )
            } else {
                JSONObject().put("result", "unsupported").put("message_hindi", "इस Android संस्करण पर स्क्रीनशॉट की यह सुविधा नहीं है।")
            }

            "scroll_up" -> okOrFail(svc.scrollScreen("up") || svc.performSwipe("down"), "ऊपर सरका दिया।", "यहाँ सरकाने की जगह नहीं है।")
            "scroll_down" -> okOrFail(svc.scrollScreen("down") || svc.performSwipe("up"), "नीचे सरका दिया।", "यहाँ सरकाने की जगह नहीं है।")
            "swipe_left" -> okOrFail(svc.performSwipe("left"), "बाएँ सरका दिया।", "बाएँ नहीं सरका सकी।")
            "swipe_right" -> okOrFail(svc.performSwipe("right"), "दाएँ सरका दिया।", "दाएँ नहीं सरका सकी।")
            "zoom_in" -> okOrFail(dispatchPinch(svc, zoomIn = true), "ज़ूम कर दिया।", "ज़ूम नहीं हो सका।")
            "zoom_out" -> okOrFail(dispatchPinch(svc, zoomIn = false), "छोटा कर दिया।", "छोटा नहीं हो सका।")

            "describe_screen" -> {
                val appPkg = svc.activePackageName()
                val appLabel = resolveAppLabel(context, appPkg)
                val warnings = screenSnapshot.filter {
                    val l = it.lowercase(Locale.ROOT)
                    l.contains("error") || l.contains("warning") || l.contains("failed") || l.contains("त्रुटि") || l.contains("चेतावनी")
                }
                JSONObject()
                    .put("result", "ok")
                    .put("open_app", appLabel)
                    .put("package", appPkg)
                    .put("elements", JSONArray(screenSnapshot))
                    .put("warnings", JSONArray(warnings))
                    .put(
                        "message_hindi",
                        "अभी '$appLabel' खुला है। स्क्रीन पर ${screenSnapshot.size} मुख्य चीज़ें दिख रही हैं।" +
                            if (warnings.isNotEmpty()) " चेतावनी भी दिखी: ${warnings.first()}।" else ""
                    )
            }

            "list_buttons" -> {
                val buttons = collectInteractiveNodes(svc).map { it.first }
                JSONObject()
                    .put("result", "ok")
                    .put("buttons", JSONArray(buttons))
                    .put(
                        "message_hindi",
                        if (buttons.isEmpty()) "यहाँ कोई बटन नाम के साथ नहीं मिला।"
                        else "ये बटन दिखे: ${buttons.take(8).joinToString(", ")}"
                    )
            }

            "label_numbers" -> {
                val nodes = collectInteractiveNodes(svc).take(25)
                lastNumberedTargets = nodes.map { (lbl, node) ->
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    lbl to r
                }
                val numbered = lastNumberedTargets.mapIndexed { i, pair -> "${i + 1}: ${pair.first}" }
                JSONObject()
                    .put("result", "ok")
                    .put("items", JSONArray(numbered))
                    .put("message_hindi", "स्क्रीन पर ${numbered.size} बटन नंबर से तैयार हैं। नंबर बोलिए।")
            }

            "tap_number" -> {
                val list = lastNumberedTargets.ifEmpty {
                    collectInteractiveNodes(svc).take(25).map { (lbl, node) ->
                        val r = Rect()
                        node.getBoundsInScreen(r)
                        lbl to r
                    }.also { lastNumberedTargets = it }
                }
                if (index !in 1..list.size) {
                    return JSONObject()
                        .put("result", "invalid_number")
                        .put("message_hindi", "नंबर $index नहीं मिला। अभी 1 से ${list.size} तक बटन हैं।")
                }
                if (stopRequested) {
                    return JSONObject().put("result", "stopped").put("message_hindi", "रुक गई।")
                }
                val (label, savedRect) = list[index - 1]
                if (!confirmed && NetworkMonitorStore.isPaymentOrDeleteText(label)) {
                    return JSONObject()
                        .put("result", "needs_confirmation")
                        .put("label", label)
                        .put("message_hindi", "'$label' पैसे, भेजने या मिटाने वाला बटन लग रहा है — दबाऊँ, हाँ या नहीं?")
                }
                val liveNode = svc.findNodeByText(label)
                val tapped = if (liveNode != null) {
                    tapNodeOrCenter(svc, liveNode)
                } else if (!savedRect.isEmpty) {
                    svc.gestureTap(savedRect.exactCenterX(), savedRect.exactCenterY())
                } else false
                okOrFail(tapped, "$index नंबर ('$label') दबा दिया।", "'$label' नहीं दब सका।")
            }

            "tap_text" -> {
                if (target.isEmpty()) return JSONObject().put("result", "missing_target").put("message_hindi", "कौन-सा बटन दबाना है, नाम बताइए।")
                if (!confirmed && NetworkMonitorStore.isPaymentOrDeleteText(target)) {
                    return JSONObject()
                        .put("result", "needs_confirmation")
                        .put("message_hindi", "'$target' पैसे, भेजने या मिटाने वाला काम है — पहले बताइए, हाँ या नहीं?")
                }
                val before = joinedScreen
                var found = svc.findNodeByText(target)
                if (found == null) {
                    svc.scrollScreen("down")
                    delay(450L)
                    found = svc.findNodeByText(target)
                }
                if (found == null) {
                    val buttons = collectInteractiveNodes(svc).map { it.first }.take(6)
                    recordFailure(target)
                    return JSONObject()
                        .put("result", "not_found")
                        .put("available_buttons", JSONArray(buttons))
                        .put(
                            "message_hindi",
                            "'$target' नहीं मिला। स्क्रीन पर ये दिखे: ${buttons.joinToString(", ")} — इनमें से कौन-सा दबाऊँ?"
                        )
                }
                if (isStuckLoop(target)) {
                    return JSONObject()
                        .put("result", "stopped_loop_guard")
                        .put("message_hindi", "एक ही बटन बार-बार नहीं दब रहा — रुक गई हूँ, आप एक बार देख लीजिए।")
                }
                val ok = tapNodeOrCenter(svc, found)
                delay(400L)
                val changed = svc.readScreen(maxElements = 20, maxLabelLength = 40).joinToString(" ") != before
                if (ok) {
                    resetFailure()
                    JSONObject()
                        .put("result", if (changed) "tapped_changed" else "tapped_no_change")
                        .put("message_hindi", if (changed) "'$target' दबा दिया, स्क्रीन बदल गई।" else "'$target' दबाया, पर स्क्रीन बदली नहीं।")
                } else {
                    recordFailure(target)
                    JSONObject().put("result", "tap_failed").put("message_hindi", "'$target' नहीं दब सका।")
                }
            }

            "long_press" -> {
                val node = if (target.isNotEmpty()) svc.findNodeByText(target) else null
                val ok = node?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) == true ||
                    (node != null && dispatchPointGesture(svc, node, durationMs = 700L))
                okOrFail(ok, "देर तक दबाए रखा।", "देर तक नहीं दबा सकी।")
            }

            "double_tap" -> {
                val node = if (target.isNotEmpty()) svc.findNodeByText(target) else null
                val ok = if (node != null) {
                    dispatchDoubleTap(svc, node)
                } else {
                    val w = svc.resources.displayMetrics.widthPixels * 0.5f
                    val h = svc.resources.displayMetrics.heightPixels * 0.5f
                    dispatchDoubleTapCoords(svc, w, h)
                }
                okOrFail(ok, "दो बार जल्दी दबा दिया।", "दो बार दबा नहीं सकी।")
            }

            "type_text" -> {
                val editable = findActiveEditable(svc)
                if (editable?.isPassword == true || sensitive) {
                    return JSONObject()
                        .put("result", "blocked_sensitive_field")
                        .put("message_hindi", "यह पासवर्ड, OTP या कार्ड वाली स्क्रीन है — सुरक्षा के लिए यह आप खुद लिखिए।")
                }
                val ok = svc.typeText(target)
                okOrFail(ok, "लिख दिया: \"$target\"। क्या सही है?", "लिखने की जगह नहीं मिली।")
            }

            "delete_last_word" -> {
                val editable = findActiveEditable(svc) ?: return JSONObject().put("result", "no_input").put("message_hindi", "कोई लिखने की जगह नहीं मिली।")
                if (editable.isPassword || sensitive) {
                    return JSONObject().put("result", "blocked_sensitive_field").put("message_hindi", "सुरक्षित जगह में बदलाव नहीं करूँगी।")
                }
                val cur = editable.text?.toString().orEmpty().trimEnd()
                val next = cur.substringBeforeLast(' ', "")
                val ok = setNodeText(editable, next)
                okOrFail(ok, "आख़िरी शब्द मिटा दिया।", "मिटा नहीं सकी।")
            }

            "clear_text" -> {
                val editable = findActiveEditable(svc) ?: return JSONObject().put("result", "no_input").put("message_hindi", "कोई लिखने की जगह नहीं मिली।")
                if (editable.isPassword || sensitive) {
                    return JSONObject().put("result", "blocked_sensitive_field").put("message_hindi", "सुरक्षित जगह में बदलाव नहीं करूँगी।")
                }
                okOrFail(setNodeText(editable, ""), "सब मिटा दिया।", "मिटा नहीं सकी।")
            }

            "select_copy" -> {
                val editable = findActiveEditable(svc)
                val ok = editable?.let {
                    val textLen = it.text?.length ?: 0
                    val selArgs = Bundle().apply {
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, textLen)
                    }
                    it.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
                    it.performAction(AccessibilityNodeInfo.ACTION_COPY)
                } == true
                okOrFail(ok, "कॉपी हो गया।", "कॉपी नहीं हो सका।")
            }

            "paste" -> {
                val editable = findActiveEditable(svc)
                val ok = editable?.performAction(AccessibilityNodeInfo.ACTION_PASTE) == true
                okOrFail(ok, "चिपका दिया।", "चिपका नहीं सकी।")
            }

            "search_submit" -> {
                val editable = findActiveEditable(svc)
                if (editable != null && target.isNotEmpty()) setNodeText(editable, target)
                val submitted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && editable != null) {
                    editable.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                } else false
                val ok = submitted || svc.tapText("Search") || svc.tapText("खोजें")
                okOrFail(ok, "'$target' खोज दिया।", "खोज बटन नहीं मिला।")
            }

            "toggle_switch" -> {
                val node = if (target.isNotEmpty()) svc.findNodeByText(target) else null
                val ok = node != null && tapNodeOrCenter(svc, node)
                okOrFail(ok, "'$target' बदल दिया।", "स्विच/चेकबॉक्स नहीं मिला।")
            }

            "close_popup" -> {
                val closeBtn = listOf("Close", "Dismiss", "Skip", "×", "X", "बंद करें", "बंद", "नहीं").firstNotNullOfOrNull { svc.findNodeByText(it) }
                if (closeBtn == null) {
                    return JSONObject().put("result", "no_popup_close").put("message_hindi", "पॉप-अप बंद करने का बटन नहीं मिला।")
                }
                if (!confirmed) {
                    return JSONObject().put("result", "needs_confirmation").put("message_hindi", "पॉप-अप/विज्ञापन बंद करने का बटन मिला — बंद करूँ?")
                }
                okOrFail(tapNodeOrCenter(svc, closeBtn), "बंद कर दिया।", "बंद नहीं हो सका।")
            }

            else -> JSONObject().put("result", "unknown_action").put("message_hindi", "यह स्क्रीन काम अभी उपलब्ध नहीं है।")
        }
    }

    private fun okOrFail(ok: Boolean, okMsg: String, failMsg: String): JSONObject =
        JSONObject().put("result", if (ok) "ok" else "failed").put("message_hindi", if (ok) okMsg else failMsg)

    private fun recordFailure(target: String) {
        if (lastFailedTarget.equals(target, true)) lastFailedCount++
        else {
            lastFailedTarget = target
            lastFailedCount = 1
        }
    }

    private fun resetFailure() {
        lastFailedTarget = ""
        lastFailedCount = 0
    }

    private fun isStuckLoop(target: String): Boolean =
        lastFailedTarget.equals(target, true) && lastFailedCount >= 3

    private fun resolveAppLabel(context: Context, pkg: String): String {
        if (pkg.isBlank()) return "अज्ञात ऐप"
        return runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)
    }

    private fun collectInteractiveNodes(svc: NovaAccessibilityService): List<Pair<String, AccessibilityNodeInfo>> {
        val root = svc.rootInActiveWindow ?: return emptyList()
        val out = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        val seen = mutableSetOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        while (queue.isNotEmpty() && out.size < 40) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && (node.isClickable || node.isCheckable || node.isEditable)) {
                val lbl = (node.text?.toString() ?: node.contentDescription?.toString())?.trim()?.take(36).orEmpty()
                if (lbl.isNotEmpty() && seen.add(lbl.lowercase(Locale.ROOT))) {
                    out.add(lbl to node)
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
        }
        return out
    }

    private fun findActiveEditable(svc: NovaAccessibilityService): AccessibilityNodeInfo? {
        val root = svc.rootInActiveWindow ?: return null
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }?.let { return it }
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.addLast(root)
        while (q.isNotEmpty()) {
            val n = q.removeFirst()
            if (n.isEditable && n.isVisibleToUser) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { q.addLast(it) }
        }
        return null
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun tapNodeOrCenter(svc: NovaAccessibilityService, node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        repeat(4) {
            if (cur?.isClickable == true && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur?.parent
        }
        return dispatchPointGesture(svc, node, durationMs = 60L)
    }

    private fun dispatchPointGesture(svc: NovaAccessibilityService, node: AccessibilityNodeInfo, durationMs: Long): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        val path = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        return svc.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchDoubleTap(svc: NovaAccessibilityService, node: AccessibilityNodeInfo): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return false
        return dispatchDoubleTapCoords(svc, rect.exactCenterX(), rect.exactCenterY())
    }

    private fun dispatchDoubleTapCoords(svc: NovaAccessibilityService, x: Float, y: Float): Boolean {
        val p1 = Path().apply { moveTo(x, y) }
        val p2 = Path().apply { moveTo(x, y) }
        val s1 = GestureDescription.StrokeDescription(p1, 0, 50)
        val s2 = GestureDescription.StrokeDescription(p2, 110, 50)
        return svc.dispatchGesture(GestureDescription.Builder().addStroke(s1).addStroke(s2).build(), null, null)
    }

    private fun dispatchPinch(svc: NovaAccessibilityService, zoomIn: Boolean): Boolean {
        val dm = svc.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val cy = dm.heightPixels * 0.5f
        val inner = dm.widthPixels * 0.09f
        val outer = dm.widthPixels * 0.36f
        val leftStart = if (zoomIn) cx - inner else cx - outer
        val leftEnd = if (zoomIn) cx - outer else cx - inner
        val rightStart = if (zoomIn) cx + inner else cx + outer
        val rightEnd = if (zoomIn) cx + outer else cx + inner
        val p1 = Path().apply { moveTo(leftStart, cy); lineTo(leftEnd, cy) }
        val p2 = Path().apply { moveTo(rightStart, cy); lineTo(rightEnd, cy) }
        val s1 = GestureDescription.StrokeDescription(p1, 0, 260)
        val s2 = GestureDescription.StrokeDescription(p2, 0, 260)
        return svc.dispatchGesture(GestureDescription.Builder().addStroke(s1).addStroke(s2).build(), null, null)
    }
}
