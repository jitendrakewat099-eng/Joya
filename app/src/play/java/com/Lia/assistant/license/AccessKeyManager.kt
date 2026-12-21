package com.Lia.assistant.license

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LicenseInfo(
    val active: Boolean = true,
    val plan: String = "Play Edition",
    val expiresAtMs: Long? = null,
    val statusText: String = "Included",
    val blocked: Boolean = false,
    val hasRememberedKey: Boolean = false
)

data class LicenseGateResult(
    val allowed: Boolean,
    val message: String = ""
)

object AccessKeyManager {
    private val _info = MutableStateFlow(LicenseInfo())
    val info: StateFlow<LicenseInfo> = _info.asStateFlow()

    fun canUseAssistant(context: Context): LicenseGateResult = LicenseGateResult(allowed = true)
    fun refreshInfo(context: Context) { /* No-op in Play flavor */ }
    suspend fun activate(context: Context, key: String): LicenseGateResult =
        LicenseGateResult(allowed = true, message = "No access key required in Play edition.")
    suspend fun liveCheck(context: Context): Boolean = true
    fun clear(context: Context) { /* No-op in Play flavor */ }
}

@Composable
fun AccessKeyBanner(onNavigateToProfile: () -> Unit) {
    // No licensing banner in Play flavor.
}

@Composable
fun AccessKeySection() {
    // No licensing section in Play flavor.
}
