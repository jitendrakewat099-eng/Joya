package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class AppLockAction {
    LOCK_APPS,
    UNLOCK_FOR_OWNER,
    GRANT_FRIEND_ACCESS,
    RESET_TO_DEFAULT_LOCK;

    companion object {
        fun fromWire(raw: String): AppLockAction? = when (raw.trim().lowercase(Locale.ROOT)) {
            "lock_apps" -> LOCK_APPS
            "unlock_for_owner" -> UNLOCK_FOR_OWNER
            "grant_friend_access" -> GRANT_FRIEND_ACCESS
            "reset_to_default_lock" -> RESET_TO_DEFAULT_LOCK
            else -> null
        }
    }
}

enum class SpeakerClaim {
    JITENDRA,
    FRIEND,
    UNKNOWN;

    companion object {
        fun fromWire(raw: String): SpeakerClaim = when (raw.trim().lowercase(Locale.ROOT)) {
            "jitendra", "owner_jitendra", "owner" -> JITENDRA
            "friend", "approved_friend" -> FRIEND
            else -> UNKNOWN
        }
    }
}

data class AppLockDecision(
    val allowed: Boolean,
    val status: String,
    val lockedPackages: Set<String>,
    val unlockedUntilMs: Long,
    val message: String,
    val authRequired: Boolean = !allowed
)

/**
 * Pure-Kotlin core logic + SharedPreferences persistence for Zoya's app-lock policy.
 *
 * Security honesty note: Matching a spoken passphrase ("मैं जितेंद्र हूँ") is NOT biometric
 * voiceprint verification. On Android, OS-level blocking of third-party apps also requires
 * Accessibility Service (Direct edition only; never used in Play edition).
 */
object AppLockPolicyEngine {
    const val DEFAULT_DURATION_MINUTES = 15
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 1440

    val DEFAULT_LOCKED_PACKAGES: Set<String> = linkedSetOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "com.facebook.orca",
        "org.telegram.messenger",
        "com.google.android.apps.messaging",
        "com.android.gallery3d",
        "com.google.android.apps.photos"
    )

    private val OWNER_PHRASES = listOf(
        "मैं जितेंद्र हूँ",
        "मैं जितेंद्र हूं",
        "main jitendra hoon",
        "main jitendra hu",
        "mein jitendra hoon",
        "i am jitendra"
    )

    fun matchesOwnerPassphrase(phrase: String?): Boolean {
        val clean = phrase?.trim()?.lowercase(Locale.ROOT)
            ?.replace(Regex("[?.,!।\"'():;]+"), " ")
            ?.replace(Regex("\\s+"), " ")
            .orEmpty()
        if (clean.isEmpty()) return false
        return OWNER_PHRASES.any { clean.contains(it) }
    }

    fun evaluate(
        currentLocked: Set<String>,
        action: AppLockAction,
        targetPackages: List<String>,
        claimedIdentity: SpeakerClaim,
        phraseUsed: String?,
        confidenceScore: Double,
        durationMinutes: Int,
        friendApproved: Boolean,
        nowMs: Long
    ): AppLockDecision {
        val safeDuration = durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        val targets = targetPackages
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()

        return when (action) {
            AppLockAction.RESET_TO_DEFAULT_LOCK -> AppLockDecision(
                allowed = true,
                status = "reset_to_default_lock",
                lockedPackages = DEFAULT_LOCKED_PACKAGES.toSet(),
                unlockedUntilMs = 0L,
                message = "सभी निजी ऐप्स डिफ़ॉल्ट लॉक पर रीसेट हो गए हैं।",
                authRequired = false
            )

            AppLockAction.LOCK_APPS -> {
                val updated = LinkedHashSet(currentLocked).apply {
                    if (targets.isEmpty()) addAll(DEFAULT_LOCKED_PACKAGES) else addAll(targets)
                }
                AppLockDecision(
                    allowed = true,
                    status = "apps_locked",
                    lockedPackages = updated,
                    unlockedUntilMs = 0L,
                    message = "चुने हुए ऐप्स लॉक कर दिए गए हैं।",
                    authRequired = false
                )
            }

            AppLockAction.UNLOCK_FOR_OWNER -> {
                val phraseOk = matchesOwnerPassphrase(phraseUsed)
                val confidenceOk = confidenceScore >= 0.65 || phraseOk
                if (claimedIdentity != SpeakerClaim.JITENDRA || !phraseOk || !confidenceOk) {
                    return AppLockDecision(
                        allowed = false,
                        status = "owner_verification_required",
                        lockedPackages = currentLocked,
                        unlockedUntilMs = 0L,
                        message = "अनलॉक करने के लिए जितेंद्र का वेरिफ़िकेशन फ़्रेज़ \"मैं जितेंद्र हूँ\" चाहिए।",
                        authRequired = true
                    )
                }
                val updated = currentLocked - targets.ifEmpty { currentLocked }
                AppLockDecision(
                    allowed = true,
                    status = "unlocked_for_owner",
                    lockedPackages = updated,
                    unlockedUntilMs = nowMs + safeDuration * 60_000L,
                    message = "पासफ़्रेज़ मिल गया, $safeDuration मिनट के लिए अनलॉक किया गया (ध्यान दें: यह वॉइसप्रिंट बायोमेट्रिक नहीं है)।",
                    authRequired = false
                )
            }

            AppLockAction.GRANT_FRIEND_ACCESS -> {
                if (claimedIdentity != SpeakerClaim.FRIEND || !friendApproved) {
                    return AppLockDecision(
                        allowed = false,
                        status = "friend_not_allowlisted",
                        lockedPackages = currentLocked,
                        unlockedUntilMs = 0L,
                        message = "यह व्यक्ति approved friend allowlist में नहीं है, इसलिए निजी ऐप्स लॉक रहेंगे।",
                        authRequired = true
                    )
                }
                val safeFriendTargets = targets - setOf("com.android.gallery3d", "com.google.android.apps.photos")
                if (safeFriendTargets.isEmpty()) {
                    return AppLockDecision(
                        allowed = false,
                        status = "friend_target_restricted",
                        lockedPackages = currentLocked,
                        unlockedUntilMs = 0L,
                        message = "दोस्त को गैलरी/निजी ऐप्स का एक्सेस नहीं दिया जा सकता।",
                        authRequired = true
                    )
                }
                AppLockDecision(
                    allowed = true,
                    status = "friend_access_granted",
                    lockedPackages = currentLocked - safeFriendTargets,
                    unlockedUntilMs = nowMs + safeDuration * 60_000L,
                    message = "Approved दोस्त को सीमित ऐप्स का $safeDuration मिनट एक्सेस मिला।",
                    authRequired = false
                )
            }
        }
    }

    fun isPackageLocked(
        packageName: String,
        lockedPackages: Set<String>,
        unlockedUntilMs: Long,
        nowMs: Long
    ): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isEmpty()) return false
        if (unlockedUntilMs in 1..nowMs) {
            return pkg in DEFAULT_LOCKED_PACKAGES || pkg in lockedPackages
        }
        return pkg in lockedPackages
    }
}

object AppLockPolicyController {
    private const val KEY_LOCK_POLICY = "zoya_app_lock_policy_json"

    @Volatile
    private var cachedLocked: Set<String> = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES

    @Volatile
    private var cachedUnlockedUntilMs: Long = 0L

    @Volatile
    private var cachedOwnerSessionActive: Boolean = false

    @Volatile
    private var cachedEnforcementActive: Boolean = false

    @Volatile
    private var cachedApprovedFriends: Set<String> = emptySet()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = NovaPreferences.getString(context, KEY_LOCK_POLICY, "")
        if (raw.isNotBlank()) {
            runCatching {
                val obj = JSONObject(raw)
                val lockedArr = obj.optJSONArray("locked")
                if (lockedArr != null) {
                    cachedLocked = buildSet {
                        for (i in 0 until lockedArr.length()) {
                            val pkg = lockedArr.optString(i).trim().lowercase(Locale.ROOT)
                            if (pkg.isNotEmpty()) add(pkg)
                        }
                    }
                }
                cachedUnlockedUntilMs = obj.optLong("unlocked_until_ms", 0L)
                cachedOwnerSessionActive = obj.optBoolean("owner_session_active", false)
                cachedEnforcementActive = obj.optBoolean("enforcement_active", false)
                val friendsArr = obj.optJSONArray("approved_friends")
                if (friendsArr != null) {
                    cachedApprovedFriends = buildSet {
                        for (i in 0 until friendsArr.length()) {
                            val f = friendsArr.optString(i).trim()
                            if (f.isNotEmpty()) add(f)
                        }
                    }
                }
            }
        }
        loaded = true
    }

    private fun persist(context: Context) {
        val obj = JSONObject()
            .put("locked", JSONArray(cachedLocked.toList()))
            .put("unlocked_until_ms", cachedUnlockedUntilMs)
            .put("owner_session_active", cachedOwnerSessionActive)
            .put("enforcement_active", cachedEnforcementActive)
            .put("approved_friends", JSONArray(cachedApprovedFriends.toList()))
        NovaPreferences.putString(context, KEY_LOCK_POLICY, obj.toString())
    }

    fun isOwnerSessionUnlocked(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        ensureLoaded(context)
        if (!cachedOwnerSessionActive) return false
        if (cachedUnlockedUntilMs in 1..nowMs) {
            cachedOwnerSessionActive = false
            cachedLocked = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES
            persist(context)
            return false
        }
        return true
    }

    fun isPackageCurrentlyLocked(context: Context, packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        ensureLoaded(context)
        if (!cachedEnforcementActive) return false
        if (packageName.equals(context.packageName, ignoreCase = true)) return false
        val locked = AppLockPolicyEngine.isPackageLocked(packageName, cachedLocked, cachedUnlockedUntilMs, nowMs)
        if (cachedUnlockedUntilMs in 1..nowMs) {
            cachedLocked = AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES
            cachedUnlockedUntilMs = 0L
            cachedOwnerSessionActive = false
            persist(context)
        }
        return locked
    }

    fun applyFromTool(context: Context, args: JSONObject, nowMs: Long = System.currentTimeMillis()): JSONObject {
        ensureLoaded(context)
        val action = AppLockAction.fromWire(args.optString("action"))
            ?: return JSONObject()
                .put("result", "invalid_action")
                .put("allowed", false)

        val pkgArr = args.optJSONArray("target_packages") ?: JSONArray()
        val packages = buildList {
            for (i in 0 until pkgArr.length()) {
                val p = pkgArr.optString(i).trim()
                if (p.isNotEmpty()) add(p)
            }
        }
        val verification = args.optJSONObject("speaker_verification") ?: JSONObject()
        val claim = SpeakerClaim.fromWire(verification.optString("claimed_identity"))
        val phrase = verification.optString("phrase_used")
        val confidence = verification.optDouble("confidence_score", 0.0).coerceIn(0.0, 1.0)
        val duration = args.optInt("duration_minutes", AppLockPolicyEngine.DEFAULT_DURATION_MINUTES)

        val friendApproved = cachedApprovedFriends.isNotEmpty()
        val decision = AppLockPolicyEngine.evaluate(
            currentLocked = cachedLocked,
            action = action,
            targetPackages = packages,
            claimedIdentity = claim,
            phraseUsed = phrase,
            confidenceScore = confidence,
            durationMinutes = duration,
            friendApproved = friendApproved,
            nowMs = nowMs
        )

        if (decision.allowed) {
            cachedLocked = decision.lockedPackages
            cachedUnlockedUntilMs = decision.unlockedUntilMs
            cachedOwnerSessionActive = action == AppLockAction.UNLOCK_FOR_OWNER
            if (action == AppLockAction.LOCK_APPS || action == AppLockAction.RESET_TO_DEFAULT_LOCK) {
                cachedEnforcementActive = true
            }
            persist(context)
        }

        return JSONObject()
            .put("result", decision.status)
            .put("allowed", decision.allowed)
            .put("message", decision.message)
            .put("locked_count", decision.lockedPackages.size)
            .put("locked_packages", JSONArray(decision.lockedPackages.toList()))
            .put("unlocked_until_ms", decision.unlockedUntilMs)
            .put(
                "honesty_note",
                "Passphrase matching is not biometric voiceprint authentication. Cross-app locking requires Accessibility Service in Direct edition."
            )
            .put(
                "action_block",
                JSONObject()
                    .put("app", "DeviceSecurity")
                    .put("intent", action.name.lowercase(Locale.ROOT))
                    .put("target", packages.joinToString(", ").ifBlank { "default_private_apps" })
                    .put("auth_required", decision.authRequired)
                    .put("fallback_if_offline", "stored_locally_in_policy")
            )
    }

    fun lockedCount(context: Context): Int {
        ensureLoaded(context)
        return cachedLocked.size
    }

    fun isSensitiveLockActive(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        ensureLoaded(context)
        if (isOwnerSessionUnlocked(context, nowMs)) return false
        return cachedLocked.isNotEmpty()
    }

    fun statusNote(context: Context, nowMs: Long = System.currentTimeMillis()): String {
        ensureLoaded(context)
        val activeLockCount = if (cachedUnlockedUntilMs in 1..nowMs) {
            AppLockPolicyEngine.DEFAULT_LOCKED_PACKAGES.size
        } else {
            cachedLocked.size
        }
        return "App-lock state: $activeLockCount sensitive apps currently locked."
    }
}
