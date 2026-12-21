package com.Lia.assistant.license

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.Lia.assistant.BuildConfig
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Properties
import java.util.concurrent.TimeUnit

data class LicenseInfo(
    val active: Boolean = false,
    val plan: String = "Unlicensed",
    val expiresAtMs: Long? = null,
    val statusText: String = "Licensing not configured",
    val blocked: Boolean = false,
    val hasRememberedKey: Boolean = false
)

data class LicenseGateResult(
    val allowed: Boolean,
    val message: String = ""
)

object AccessKeyRules {
    fun evaluate(
        plan: String?,
        expiresAtMs: Long?,
        blocked: Boolean,
        nowMs: Long
    ): LicenseInfo {
        val cleanPlan = plan?.trim()?.takeIf { it.isNotEmpty() } ?: "Standard"
        if (blocked) {
            return LicenseInfo(
                active = false,
                plan = cleanPlan,
                expiresAtMs = expiresAtMs,
                statusText = "Key blocked by administrator",
                blocked = true,
                hasRememberedKey = true
            )
        }
        if (expiresAtMs != null && expiresAtMs <= nowMs) {
            return LicenseInfo(
                active = false,
                plan = cleanPlan,
                expiresAtMs = expiresAtMs,
                statusText = "Access key expired",
                blocked = false,
                hasRememberedKey = true
            )
        }
        return LicenseInfo(
            active = true,
            plan = cleanPlan,
            expiresAtMs = expiresAtMs,
            statusText = "Active ($cleanPlan)",
            blocked = false,
            hasRememberedKey = true
        )
    }

    fun gateDecision(
        bypassEnabled: Boolean,
        endpointConfigured: Boolean,
        info: LicenseInfo
    ): LicenseGateResult {
        if (bypassEnabled) {
            return LicenseGateResult(allowed = true)
        }
        if (!endpointConfigured) {
            return LicenseGateResult(
                allowed = false,
                message = "Licensing not configured in this direct build."
            )
        }
        return if (info.active && !info.blocked) {
            LicenseGateResult(allowed = true)
        } else {
            LicenseGateResult(
                allowed = false,
                message = info.statusText.ifBlank { "Activate an access key in Profile first." }
            )
        }
    }
}

object AccessKeyManager {
    private const val PREFS_NAME = "lia_access_key"
    private const val KEY_VALUE = "key"
    private const val KEY_PLAN = "plan"
    private const val KEY_EXPIRES = "expires_at"
    private const val KEY_ACTIVE = "active"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_LAST_CHECK = "last_remote_check"
    private const val CHECK_INTERVAL_MS = 3L * 60L * 60L * 1000L

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val _info = MutableStateFlow(LicenseInfo())
    val info: StateFlow<LicenseInfo> = _info.asStateFlow()

    private fun readEndpoint(context: Context): String? = runCatching {
        context.assets.open("lia-license-config.properties").use { stream ->
            Properties().apply { load(stream) }.getProperty("license_endpoint")?.trim()
        }
    }.getOrNull()?.takeIf { it.startsWith("https://") }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun refreshInfo(context: Context) {
        if (BuildConfig.LICENSE_BYPASS) {
            _info.value = LicenseInfo(
                active = true,
                plan = "Debug Bypass",
                statusText = "Debug bypass enabled",
                blocked = false,
                hasRememberedKey = false
            )
            return
        }
        val p = prefs(context)
        val storedKey = p.getString(KEY_VALUE, "").orEmpty()
        if (storedKey.isBlank()) {
            val endpoint = readEndpoint(context)
            _info.value = LicenseInfo(
                active = false,
                plan = "None",
                statusText = if (endpoint == null) "Licensing not configured" else "Access key required",
                blocked = false,
                hasRememberedKey = false
            )
            return
        }
        val expiresRaw = p.getLong(KEY_EXPIRES, 0L)
        val evaluated = AccessKeyRules.evaluate(
            plan = p.getString(KEY_PLAN, "Standard"),
            expiresAtMs = expiresRaw.takeIf { it > 0L },
            blocked = p.getBoolean(KEY_BLOCKED, false),
            nowMs = System.currentTimeMillis()
        )
        val activeFlag = p.getBoolean(KEY_ACTIVE, evaluated.active) && evaluated.active
        _info.value = evaluated.copy(active = activeFlag)
    }

    fun canUseAssistant(context: Context): LicenseGateResult {
        if (BuildConfig.LICENSE_BYPASS) {
            return AccessKeyRules.gateDecision(
                bypassEnabled = true,
                endpointConfigured = false,
                info = _info.value
            )
        }
        val endpointConfigured = readEndpoint(context) != null
        if (endpointConfigured) {
            refreshInfo(context)
        }
        return AccessKeyRules.gateDecision(
            bypassEnabled = false,
            endpointConfigured = endpointConfigured,
            info = _info.value
        )
    }

    suspend fun activate(context: Context, key: String): LicenseGateResult = withContext(Dispatchers.IO) {
        val cleanKey = key.trim()
        if (cleanKey.isEmpty()) {
            return@withContext LicenseGateResult(false, "Please enter an access key.")
        }
        val endpoint = readEndpoint(context)
            ?: return@withContext LicenseGateResult(false, "Licensing not configured.")

        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            .orEmpty()
        val body = JSONObject()
            .put("key", cleanKey)
            .put("deviceId", deviceId)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val req = Request.Builder().url(endpoint).post(body).build()
        try {
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext LicenseGateResult(false, "Invalid or rejected access key.")
                }
                val json = JSONObject(raw)
                val plan = json.optString("plan", "Standard")
                val expiresAt = json.optLong("expiresAt", 0L).takeIf { it > 0L }
                val blocked = json.optBoolean("blocked", false)
                val evaluated = AccessKeyRules.evaluate(plan, expiresAt, blocked, System.currentTimeMillis())

                prefs(context).edit()
                    .putString(KEY_VALUE, cleanKey)
                    .putString(KEY_PLAN, evaluated.plan)
                    .putLong(KEY_EXPIRES, expiresAt ?: 0L)
                    .putBoolean(KEY_ACTIVE, evaluated.active)
                    .putBoolean(KEY_BLOCKED, evaluated.blocked)
                    .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                    .apply()
                _info.value = evaluated
                LicenseGateResult(evaluated.active, evaluated.statusText)
            }
        } catch (_: IOException) {
            LicenseGateResult(false, "Could not verify access key. Check your internet connection.")
        }
    }

    suspend fun liveCheck(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (BuildConfig.LICENSE_BYPASS) return@withContext true
        val endpoint = readEndpoint(context) ?: return@withContext true
        val p = prefs(context)
        val storedKey = p.getString(KEY_VALUE, "").orEmpty()
        if (storedKey.isBlank()) return@withContext false
        val lastCheck = p.getLong(KEY_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - lastCheck < CHECK_INTERVAL_MS) {
            refreshInfo(context)
            return@withContext _info.value.active && !_info.value.blocked
        }

        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            .orEmpty()
        val body = JSONObject()
            .put("key", storedKey)
            .put("deviceId", deviceId)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(endpoint).post(body).build()
        try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    // Fail open on unexpected server errors
                    return@withContext _info.value.active
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val blocked = json.optBoolean("blocked", false)
                val plan = json.optString("plan", p.getString(KEY_PLAN, "Standard") ?: "Standard")
                val expiresAt = json.optLong("expiresAt", p.getLong(KEY_EXPIRES, 0L)).takeIf { it > 0L }
                val evaluated = AccessKeyRules.evaluate(plan, expiresAt, blocked, System.currentTimeMillis())
                p.edit()
                    .putString(KEY_PLAN, evaluated.plan)
                    .putLong(KEY_EXPIRES, expiresAt ?: 0L)
                    .putBoolean(KEY_ACTIVE, evaluated.active)
                    .putBoolean(KEY_BLOCKED, evaluated.blocked)
                    .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
                    .apply()
                _info.value = evaluated
                evaluated.active && !evaluated.blocked
            }
        } catch (_: IOException) {
            // Fail open on network errors so cached valid state keeps working offline
            refreshInfo(context)
            _info.value.active && !_info.value.blocked
        }
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        refreshInfo(context)
    }
}

@Composable
fun AccessKeyBanner(onNavigateToProfile: () -> Unit) {
    val info by AccessKeyManager.info.collectAsState()
    val colors = LocalNovaColors.current
    if (info.active) return
    NovaGlassCard(
        borderColor = colors.warning.copy(alpha = 0.6f),
        onClick = onNavigateToProfile,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = info.statusText,
            style = MaterialTheme.typography.labelLarge,
            color = colors.warning
        )
        Text(
            text = "Tap to open Profile & licensing",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun AccessKeySection() {
    val context = LocalContext.current
    val info by AccessKeyManager.info.collectAsState()
    val colors = LocalNovaColors.current
    val scope = rememberCoroutineScope()
    var keyDraft by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    NovaGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            Text("Direct Access Key", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(
                text = "Status: ${info.statusText}",
                style = MaterialTheme.typography.bodySmall,
                color = if (info.active) colors.success else colors.warning
            )
            NovaTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                placeholder = "Enter access key",
                isPassword = true
            )
            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Spacer(Modifier.height(NovaSpacing.xs))
            NovaButton(
                text = "Activate Key",
                onClick = {
                    scope.launch {
                        val res = AccessKeyManager.activate(context, keyDraft)
                        feedback = res.message
                    }
                },
                icon = Icons.Default.VpnKey,
                style = NovaButtonStyle.PRIMARY,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
