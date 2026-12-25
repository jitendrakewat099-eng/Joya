package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.AppManagerCore
import com.Lia.assistant.core.InstalledAppEntry
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import java.util.Locale

@Composable
fun AppManagerSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    val installedApps = remember { AppManagerCore.listInstalledApps(context) }
    val storage = remember { AppManagerCore.getStorageSummary() }
    val net = remember { AppManagerCore.getNetworkTransportInfo(context) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("सभी") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var pendingDownloadQuery by remember { mutableStateOf<String?>(null) }
    var pendingUninstallApp by remember { mutableStateOf<InstalledAppEntry?>(null) }
    var urlCheckInput by remember { mutableStateOf("") }

    val filteredApps = remember(installedApps, searchQuery, selectedFilter) {
        val base = when (selectedFilter) {
            "बड़े" -> installedApps.sortedByDescending { it.apkSizeBytes }
            "हाल के" -> installedApps.sortedByDescending { it.firstInstallTimeMs }
            "ज़्यादा अनुमतियाँ" -> installedApps
                .filter { it.requestedPermissionsCount >= AppManagerCore.HIGH_PERMISSION_COUNT }
                .sortedByDescending { it.requestedPermissionsCount }
            "सिस्टम" -> installedApps.filter { it.isSystemApp }
            else -> installedApps
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) base else base.filter {
            it.label.contains(q, true) || it.packageName.contains(q, true)
        }
    }

    NovaSectionHeader("फ़ोन ऐप मैनेजर असिस्टेंट")
    NovaGlassCard(elevation = 6.dp) {
        // Real telemetry summary (storage + Wi-Fi/mobile + installed count)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            TelemetryPill(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Storage,
                text = "${String.format(Locale.US, "%.1f", storage.freeGb)} GB खाली",
                isWarning = storage.isLowStorage
            )
            TelemetryPill(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Wifi,
                text = net.labelHindi,
                isWarning = !net.isConnected
            )
            TelemetryPill(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Apps,
                text = "${installedApps.size} ऐप",
                isWarning = false
            )
        }

        if (storage.isLowStorage) {
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(
                text = "फ़ोन में जगह कम है (2 GB से कम) — नए ऐप लगाने से पहले बड़े या बेकार ऐप साफ़ करना बेहतर रहेगा।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.warning
            )
        }

        // Play Store search + single-ask confirmation
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "ऐप ढूँढें, डाउनलोड करें या जानकारी देखें",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        NovaTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "ऐप का नाम लिखें (जैसे YouTube, VLC)"
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
            NovaButton(
                text = "Play Store पर खोजें",
                icon = Icons.Default.Shop,
                style = NovaButtonStyle.PRIMARY,
                onClick = {
                    val q = searchQuery.trim()
                    if (q.isEmpty()) {
                        statusMessage = "पहले ऐप का नाम लिखें।"
                        return@NovaButton
                    }
                    val blocked = AppManagerCore.isBlockedAppOrQuery(q)
                    if (blocked != null) {
                        statusMessage = blocked
                        pendingDownloadQuery = null
                    } else {
                        pendingDownloadQuery = q
                        statusMessage = null
                    }
                },
                testTag = "app_mgr_search_play_button"
            )
        }

        // Single-ask download confirmation prompt
        pendingDownloadQuery?.let { q ->
            val bankWarn = if (AppManagerCore.isBankingOrUpiQuery(q)) {
                " बैंकिंग/UPI ऐप केवल आधिकारिक Google Play Store या बैंक की वेबसाइट से ही लें।"
            } else ""
            Spacer(Modifier.height(NovaSpacing.xs))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(NovaSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
            ) {
                Text(
                    text = AppManagerCore.formatDownloadConfirmHindi(q) + bankWarn,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.testTag("app_mgr_download_confirm_text")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaButton(
                        text = "हाँ",
                        style = NovaButtonStyle.PRIMARY,
                        onClick = {
                            val ok = AppManagerCore.openPlayStoreApp(context, q)
                            statusMessage = if (ok) {
                                "Play Store खोल दिया है — अब स्क्रीन पर Install बटन दबा दीजिए।"
                            } else {
                                "Play Store नहीं खुल पाया — इंटरनेट जाँचें।"
                            }
                            pendingDownloadQuery = null
                        },
                        testTag = "app_mgr_download_yes_button"
                    )
                    NovaButton(
                        text = "नहीं",
                        style = NovaButtonStyle.SECONDARY,
                        onClick = {
                            pendingDownloadQuery = null
                            statusMessage = "ठीक है, डाउनलोड रोक दिया गया है।"
                        },
                        testTag = "app_mgr_download_no_button"
                    )
                }
            }
        }

        // Single-ask uninstall confirmation prompt (with data loss + system app warning)
        pendingUninstallApp?.let { app ->
            Spacer(Modifier.height(NovaSpacing.xs))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.warning.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(NovaSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
            ) {
                Text(
                    text = buildString {
                        if (app.isSystemApp) append("चेतावनी: यह सिस्टम ऐप है — हटाने की बजाय Disable करना बेहतर रहेगा। ")
                        append("अनइंस्टॉल करने से ${app.label} का डेटा जा सकता है (पहले बैकअप जाँच लें)। क्या आप इसे हटाना चाहते हैं, हाँ या नहीं?")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaButton(
                        text = "हाँ, हटाएँ",
                        style = NovaButtonStyle.PRIMARY,
                        onClick = {
                            val ok = AppManagerCore.openAppUninstall(context, app.packageName)
                            statusMessage = if (ok) {
                                "अब स्क्रीन पर Uninstall बटन दबा दीजिए।"
                            } else {
                                "अनइंस्टॉल स्क्रीन नहीं खुल पाई।"
                            }
                            pendingUninstallApp = null
                        },
                        testTag = "app_mgr_uninstall_yes_button"
                    )
                    NovaButton(
                        text = "नहीं",
                        style = NovaButtonStyle.SECONDARY,
                        onClick = {
                            pendingUninstallApp = null
                            statusMessage = "ठीक है, ${app.label} नहीं हटाया गया।"
                        },
                        testTag = "app_mgr_uninstall_no_button"
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent,
                modifier = Modifier.testTag("app_mgr_status_text")
            )
        }

        // Quick action shortcuts row
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            NovaButton(
                text = "अपडेट्स",
                icon = Icons.Default.SystemUpdate,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    AppManagerCore.openPlayStoreUpdates(context)
                    statusMessage = "Play Store अपडेट पेज खोल दिया है।"
                },
                testTag = "app_mgr_updates_button"
            )
            NovaButton(
                text = "डाउनलोड्स",
                icon = Icons.Default.Download,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    AppManagerCore.openDownloadsManager(context)
                    statusMessage = "डाउनलोड फ़ाइलों की सूची खोल दी है।"
                },
                testTag = "app_mgr_downloads_button"
            )
            NovaButton(
                text = "APK अनुमति",
                icon = Icons.Default.Security,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    AppManagerCore.openUnknownSourcesSettings(context)
                    statusMessage = "APK अनुमति सेटिंग खोल दी है — केवल भरोसेमंद स्रोत के लिए चालू करें।"
                },
                testTag = "app_mgr_unknown_sources_button"
            )
            NovaButton(
                text = "Play Protect",
                icon = Icons.Default.Warning,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    AppManagerCore.openPlayProtectOrSecurity(context)
                    statusMessage = "सुरक्षा / Play Protect सेटिंग खोल दी है।"
                },
                testTag = "app_mgr_play_protect_button"
            )
        }

        // Chrome URL safety checker
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "वेबसाइट / APK लिंक सुरक्षा जाँच (Chrome)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        NovaTextField(
            value = urlCheckInput,
            onValueChange = { urlCheckInput = it },
            placeholder = "https://apkmirror.com या खोज लिखें"
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        NovaButton(
            text = "सुरक्षा जाँचकर Chrome में खोलें",
            icon = Icons.Default.Language,
            style = NovaButtonStyle.SECONDARY,
            onClick = {
                val input = urlCheckInput.trim()
                if (input.isEmpty()) {
                    statusMessage = "पहले वेबसाइट लिंक या खोज लिखें।"
                    return@NovaButton
                }
                val safety = AppManagerCore.checkDownloadSafety(input, isMobileData = net.isMobile)
                if (!safety.allowed) {
                    statusMessage = safety.blockedReasonHindi
                } else {
                    val opened = AppManagerCore.openChromeSearchOrUrl(context, input)
                    val warn = safety.warningsHindi.joinToString(" ")
                    statusMessage = buildString {
                        append(if (opened) "Chrome में खोल दिया है।" else "ब्राउज़र नहीं खुल पाया।")
                        if (warn.isNotEmpty()) append(" $warn")
                    }
                }
            },
            testTag = "app_mgr_check_url_button"
        )

        // Installed apps filter chips
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "फ़ोन में इंस्टॉल किए गए ऐप",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            listOf("सभी", "बड़े", "हाल के", "ज़्यादा अनुमतियाँ", "सिस्टम").forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter) },
                    modifier = Modifier.testTag("app_mgr_filter_$filter")
                )
            }
        }

        // Top 8 real installed apps
        Spacer(Modifier.height(NovaSpacing.xs))
        Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
            filteredApps.take(8).forEach { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceRaised)
                        .padding(horizontal = NovaSpacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "v${app.versionName} · ${AppManagerCore.formatBytes(app.apkSizeBytes)} · ${app.requestedPermissionsCount} अनुमतियाँ${if (app.isSystemApp) " · सिस्टम" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (app.requestedPermissionsCount >= AppManagerCore.HIGH_PERMISSION_COUNT) {
                                colors.warning
                            } else {
                                colors.textSecondary
                            }
                        )
                    }
                    IconButton(
                        onClick = {
                            AppManagerCore.openAppInfoSettings(context, app.packageName)
                            statusMessage = "${app.label} की जानकारी खोल दी है (Permissions, कैश, डेटा, ज़बरदस्ती बंद)।"
                        },
                        modifier = Modifier.testTag("app_mgr_info_${app.packageName}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "${app.label} जानकारी और अनुमतियाँ",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { pendingUninstallApp = app },
                        modifier = Modifier.testTag("app_mgr_uninstall_${app.packageName}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "${app.label} अनइंस्टॉल करें",
                            tint = colors.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = "सीमा सूचना: Android सुरक्षा के कारण Install और Uninstall का असली सिस्टम बटन केवल आप ही दबा सकते हैं। पायरेटेड/क्रैक/जासूसी ऐप ब्लॉक रहते हैं और बैंकिंग/UPI ऐप केवल आधिकारिक Play Store या बैंक की साइट से ही खुलते हैं।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }
}

@Composable
private fun TelemetryPill(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    isWarning: Boolean
) {
    val colors = LocalNovaColors.current
    val tint = if (isWarning) colors.warning else colors.accent
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceRaised)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textPrimary,
            maxLines = 1
        )
    }
}
