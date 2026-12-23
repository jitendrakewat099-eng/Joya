package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class GuardTriggerSource {
    TOUCH_WAKE,
    ACCELEROMETER_MOTION,
    CAMERA_INTRUSION,
    FOREGROUND_APP_CHANGE;

    companion object {
        fun fromWire(raw: String): GuardTriggerSource = when (raw.trim().lowercase(Locale.ROOT)) {
            "touch_wake" -> TOUCH_WAKE
            "accelerometer_motion" -> ACCELEROMETER_MOTION
            "camera_intrusion" -> CAMERA_INTRUSION
            "foreground_app_change" -> FOREGROUND_APP_CHANGE
            else -> FOREGROUND_APP_CHANGE
        }
    }
}

enum class GuardAction {
    FORCE_CLOSE_AND_LOCK,
    RETURN_HOME_AND_LOCK,
    ALLOW_OWNER,
    ALLOW_FRIEND_SUBSET;

    companion object {
        fun fromWire(raw: String): GuardAction = when (raw.trim().lowercase(Locale.ROOT)) {
            "force_close_and_lock" -> FORCE_CLOSE_AND_LOCK
            "return_home_and_lock" -> RETURN_HOME_AND_LOCK
            "allow_owner" -> ALLOW_OWNER
            "allow_friend_subset" -> ALLOW_FRIEND_SUBSET
            else -> FORCE_CLOSE_AND_LOCK
        }
    }
}

enum class GuardAuthStatus {
    VERIFIED_JITENDRA,
    APPROVED_FRIEND,
    UNVERIFIED;

    companion object {
        fun fromWire(raw: String): GuardAuthStatus = when (raw.trim().lowercase(Locale.ROOT)) {
            "verified_jitendra", "owner_jitendra", "jitendra" -> VERIFIED_JITENDRA
            "approved_friend", "friend" -> APPROVED_FRIEND
            else -> UNVERIFIED
        }
    }
}

data class AppGuardDecision(
    val allowed: Boolean,
    val status: String,
    val enforceHome: Boolean,
    val redactMetadata: Boolean,
    val shouldCaptureSnapshot: Boolean,
    val displayTarget: String,
    val message: String,
    val honestyNote: String
)

/**
 * Pure-Kotlin decision logic for Zoya's `enforce_app_guard` tool.
 *
 * Security & OS honesty notes:
 * - Android does NOT allow non-root/non-device-owner apps to force-stop/kill another app's process.
 *   Direct edition redirects immediately to Home via Accessibility Service (`GLOBAL_ACTION_HOME`).
 * - Front-camera snapshots ONLY run when explicit OS CAMERA permission AND active intrusion policy
 *   are both enabled. Never claim silent/covert capture without permission and policy.
 */
object AppGuardEngine {
    val SENSITIVE_PACKAGES: Set<String> = linkedSetOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "com.facebook.orca",
        "org.telegram.messenger",
        "com.google.android.apps.messaging",
        "com.android.gallery3d",
        "com.google.android.apps.photos",
        "com.android.settings",
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp"
    )

    private val FRIEND_BLOCKED_PACKAGES: Set<String> = setOf(
        "com.android.gallery3d",
        "com.google.android.apps.photos",
        "com.android.settings",
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp"
    )

    fun isProtectedPackage(pkg: String?): Boolean {
        val clean = pkg?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (clean.isEmpty()) return false
        return clean in SENSITIVE_PACKAGES ||
            clean.contains("bank") ||
            clean.contains("upi") ||
            clean.contains("pay") ||
            clean.contains("wallet")
    }

    fun evaluate(
        triggerSource: GuardTriggerSource,
        action: GuardAction,
        foregroundPackage: String?,
        hideAppMetadata: Boolean,
        captureIntruderSnapshot: Boolean,
        authStatus: GuardAuthStatus,
        cameraPermissionGranted: Boolean,
        intrusionPolicyEnabled: Boolean
    ): AppGuardDecision {
        val cleanPkg = foregroundPackage?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val redact = hideAppMetadata && authStatus == GuardAuthStatus.UNVERIFIED
        val displayTarget = if (redact) "protected_app" else cleanPkg.ifBlank { "device_guard" }

        val allowSnapshot = captureIntruderSnapshot &&
            authStatus == GuardAuthStatus.UNVERIFIED &&
            cameraPermissionGranted &&
            intrusionPolicyEnabled

        val honestyNote = buildString {
            append("Android does not allow normal apps to force-stop third-party apps; Direct edition returns to Home immediately via Accessibility. ")
            if (captureIntruderSnapshot && !allowSnapshot) {
                when {
                    authStatus != GuardAuthStatus.UNVERIFIED ->
                        append("Snapshot skipped because speaker is authorized.")
                    !intrusionPolicyEnabled ->
                        append("Snapshot skipped because intrusion policy is disabled.")
                    !cameraPermissionGranted ->
                        append("Snapshot skipped because OS CAMERA permission is not granted.")
                }
            }
        }.trim()

        return when {
            authStatus == GuardAuthStatus.VERIFIED_JITENDRA && action == GuardAction.ALLOW_OWNER ->
                AppGuardDecision(
                    allowed = true,
                    status = "owner_allowed",
                    enforceHome = false,
                    redactMetadata = false,
                    shouldCaptureSnapshot = false,
                    displayTarget = cleanPkg.ifBlank { "device" },
                    message = "जितेंद्र वेरिफ़ाइड हैं, पूरा एक्सेस खुला है।",
                    honestyNote = honestyNote
                )

            authStatus == GuardAuthStatus.APPROVED_FRIEND && action == GuardAction.ALLOW_FRIEND_SUBSET -> {
                val blockedForFriend = cleanPkg in FRIEND_BLOCKED_PACKAGES || isProtectedPackage(cleanPkg) &&
                    cleanPkg !in setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging")
                if (blockedForFriend) {
                    AppGuardDecision(
                        allowed = false,
                        status = "friend_subset_blocked",
                        enforceHome = true,
                        redactMetadata = true,
                        shouldCaptureSnapshot = false,
                        displayTarget = "restricted_app",
                        message = "दोस्त के लिए यह निजी या बैंकिंग ऐप लॉक है।",
                        honestyNote = honestyNote
                    )
                } else {
                    AppGuardDecision(
                        allowed = true,
                        status = "friend_subset_allowed",
                        enforceHome = false,
                        redactMetadata = false,
                        shouldCaptureSnapshot = false,
                        displayTarget = displayTarget,
                        message = "Approved दोस्त को सीमित ऐप की अनुमति मिली।",
                        honestyNote = honestyNote
                    )
                }
            }

            else -> {
                val statusLabel = if (action == GuardAction.RETURN_HOME_AND_LOCK) {
                    "returned_home_and_locked"
                } else {
                    "home_redirected_and_locked"
                }
                AppGuardDecision(
                    allowed = false,
                    status = statusLabel,
                    enforceHome = true,
                    redactMetadata = redact,
                    shouldCaptureSnapshot = allowSnapshot,
                    displayTarget = displayTarget,
                    message = "अनधिकृत एक्सेस रोका गया। होम स्क्रीन पर लौटाकर लॉक सुरक्षित रखा गया है।",
                    honestyNote = honestyNote
                )
            }
        }
    }
}

object AppGuardController {
    private const val KEY_INTRUSION_POLICY = "zoya_intrusion_policy_enabled"
    private const val KEY_AUDIT_LOG = "zoya_intrusion_audit_log"
    private const val MAX_AUDIT_ENTRIES = 30

    fun isIntrusionPolicyEnabled(context: Context): Boolean =
        NovaPreferences.getBoolean(context, KEY_INTRUSION_POLICY, false)

    fun setIntrusionPolicyEnabled(context: Context, enabled: Boolean) {
        NovaPreferences.putBoolean(context, KEY_INTRUSION_POLICY, enabled)
    }

    fun logEvent(
        context: Context,
        triggerSource: GuardTriggerSource,
        authStatus: GuardAuthStatus,
        target: String,
        status: String,
        snapshotRequested: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val raw = NovaPreferences.getString(context, KEY_AUDIT_LOG, "")
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: JSONArray()
        arr.put(
            JSONObject()
                .put("ts", nowMs)
                .put("trigger", triggerSource.name.lowercase(Locale.ROOT))
                .put("auth", authStatus.name.lowercase(Locale.ROOT))
                .put("target", target)
                .put("status", status)
                .put("snapshot", snapshotRequested)
        )
        val trimmed = JSONArray()
        val start = (arr.length() - MAX_AUDIT_ENTRIES).coerceAtLeast(0)
        for (i in start until arr.length()) {
            trimmed.put(arr.get(i))
        }
        NovaPreferences.putString(context, KEY_AUDIT_LOG, trimmed.toString())
    }

    fun recentAuditCount(context: Context): Int {
        val raw = NovaPreferences.getString(context, KEY_AUDIT_LOG, "")
        return runCatching { JSONArray(raw).length() }.getOrDefault(0)
    }

    fun executeFromTool(
        context: Context,
        args: JSONObject,
        cameraPermissionGranted: Boolean,
        onReturnHome: () -> Boolean,
        onCaptureSnapshot: () -> Unit
    ): JSONObject {
        val trigger = GuardTriggerSource.fromWire(args.optString("trigger_source"))
        val action = GuardAction.fromWire(args.optString("action", "force_close_and_lock"))
        val fgPkg = args.optString("foreground_package")
        val hideMetadata = args.optBoolean("hide_app_metadata", true)
        val captureSnapshot = args.optBoolean("capture_intruder_snapshot", true)
        val authStatus = GuardAuthStatus.fromWire(args.optString("auth_status"))

        val policyEnabled = isIntrusionPolicyEnabled(context)
        val decision = AppGuardEngine.evaluate(
            triggerSource = trigger,
            action = action,
            foregroundPackage = fgPkg,
            hideAppMetadata = hideMetadata,
            captureIntruderSnapshot = captureSnapshot,
            authStatus = authStatus,
            cameraPermissionGranted = cameraPermissionGranted,
            intrusionPolicyEnabled = policyEnabled
        )

        val homeTriggered = if (decision.enforceHome) onReturnHome() else false
        var snapshotTriggered = false
        if (decision.shouldCaptureSnapshot) {
            snapshotTriggered = true
            onCaptureSnapshot()
        }

        logEvent(
            context = context,
            triggerSource = trigger,
            authStatus = authStatus,
            target = decision.displayTarget,
            status = decision.status,
            snapshotRequested = snapshotTriggered
        )

        val actionBlock = ZoyaCallHelper.buildActionBlock(
            app = "AppGuard",
            intent = "enforce_app_guard:${action.name.lowercase(Locale.ROOT)}",
            target = decision.displayTarget,
            authRequired = !decision.allowed,
            fallbackIfOffline = "local_lock_and_audit_log"
        )

        return JSONObject()
            .put("result", decision.status)
            .put("allowed", decision.allowed)
            .put("metadata_hidden", decision.redactMetadata)
            .put("home_redirect_executed", homeTriggered)
            .put("snapshot_triggered", snapshotTriggered)
            .put("intrusion_policy_enabled", policyEnabled)
            .put("message", decision.message)
            .put("honesty_note", decision.honestyNote)
            .put("action_block", actionBlock)
    }
}
