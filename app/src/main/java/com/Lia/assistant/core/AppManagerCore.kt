package com.Lia.assistant.core

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class InstalledAppEntry(
    val label: String,
    val packageName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val firstInstallTimeMs: Long,
    val lastUpdateTimeMs: Long,
    val apkSizeBytes: Long,
    val requestedPermissionsCount: Int
)

data class DownloadSafetyResult(
    val allowed: Boolean,
    val blockedReasonHindi: String,
    val isHttps: Boolean,
    val isTrustedSource: Boolean,
    val isBankingOrUpi: Boolean,
    val warningsHindi: List<String>,
    val normalizedUrl: String
)

data class NetworkTransportInfo(
    val isConnected: Boolean,
    val isWifi: Boolean,
    val isMobile: Boolean,
    val labelHindi: String
)

data class StorageSummary(
    val totalGb: Double,
    val freeGb: Double,
    val usedPercent: Int,
    val isLowStorage: Boolean
)

/**
 * Real Android PackageManager, Intent, StatFs, ConnectivityManager, and safety validator
 * backing Jitendra ji's Phone App Manager Assistant (100% Google Play compliant — zero
 * restricted permissions; user always taps OS Install/Uninstall buttons).
 */
object AppManagerCore {
    const val LOW_STORAGE_THRESHOLD_GB = 2.0
    const val LARGE_MOBILE_DOWNLOAD_MB = 50.0
    const val HIGH_PERMISSION_COUNT = 12

    private val BLOCKED_KEYWORDS = listOf(
        "mod apk", "modapk", "cracked", "crack apk", "pirated", "warez",
        "free paid", "hack whatsapp", "whatsapp hack", "keylogger",
        "spy app", "spyware", "stalkerware", "stealth tracker", "hidden tracker",
        "call recorder spy", "crack version", "unlocked pro apk"
    )

    private val BANKING_UPI_KEYWORDS = listOf(
        "bank", "upi", "paytm", "phonepe", "gpay", "google pay", "bhim",
        "yono", "sbi", "hdfc", "icici", "axis", "kotak", "pnb", "canara",
        "bob world", "cred", "mobikwik", "amazon pay", "netbanking"
    )

    private val TRUSTED_HOSTS = setOf(
        "play.google.com",
        "www.play.google.com",
        "apkmirror.com",
        "www.apkmirror.com",
        "f-droid.org",
        "www.f-droid.org",
        "github.com",
        "www.github.com"
    )

    fun isBlockedAppOrQuery(text: String): String? {
        val lower = text.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        val hit = BLOCKED_KEYWORDS.firstOrNull { lower.contains(it) } ?: return null
        return when {
            hit.contains("spy") || hit.contains("stalk") || hit.contains("keylogger") ||
                hit.contains("hack") || hit.contains("tracker") ->
                "जासूसी, हैक या चोरी से ट्रैक करने वाले ऐप सुरक्षित नहीं हैं — मैं इन्हें डाउनलोड नहीं करवा सकती।"
            else ->
                "पायरेटेड या क्रैक किए हुए ऐप सुरक्षित नहीं होते और मैं इन्हें डाउनलोड नहीं करवा सकती। कृपया आधिकारिक Play Store से असली ऐप चुनें।"
        }
    }

    fun isBankingOrUpiQuery(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.ROOT)
        return BANKING_UPI_KEYWORDS.any { lower.contains(it) }
    }

    fun checkDownloadSafety(urlOrQuery: String, sizeMb: Double = 0.0, isMobileData: Boolean = false): DownloadSafetyResult {
        val raw = urlOrQuery.trim()
        val blocked = isBlockedAppOrQuery(raw)
        val isBanking = isBankingOrUpiQuery(raw)
        val looksLikeUrl = raw.startsWith("http://", true) || raw.startsWith("https://", true) ||
            (raw.contains(".") && !raw.contains(" "))
        val normalized = when {
            raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
            looksLikeUrl -> "https://$raw"
            else -> raw
        }
        val host = if (looksLikeUrl) {
            runCatching { URI(normalized).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        } else ""
        val isHttps = !looksLikeUrl || normalized.startsWith("https://", true)
        val isTrusted = !looksLikeUrl || host in TRUSTED_HOSTS ||
            TRUSTED_HOSTS.any { host.endsWith(".$it") }

        val warnings = buildList {
            if (!isHttps) {
                add("चेतावनी: यह वेबसाइट सुरक्षित (HTTPS) नहीं है — इस पर जानकारी या फ़ाइल जोखिम भरी हो सकती है।")
            }
            if (looksLikeUrl && !isTrusted) {
                add("यह जानी-मानी भरोसेमंद साइट ($host) नहीं है — पहले वेबसाइट और डेवलपर की जाँच करें।")
            }
            if (isBanking) {
                add("बैंकिंग और UPI ऐप हमेशा केवल आधिकारिक Google Play Store या बैंक की असली वेबसाइट से ही लें।")
            }
            if (isMobileData && sizeMb >= LARGE_MOBILE_DOWNLOAD_MB) {
                add("अभी मोबाइल डेटा चल रहा है और फ़ाइल बड़ी (${String.format(Locale.US, "%.0f", sizeMb)} MB) है — Wi-Fi से डाउनलोड करना बेहतर रहेगा।")
            }
        }

        return DownloadSafetyResult(
            allowed = blocked == null,
            blockedReasonHindi = blocked.orEmpty(),
            isHttps = isHttps,
            isTrustedSource = isTrusted,
            isBankingOrUpi = isBanking,
            warningsHindi = warnings,
            normalizedUrl = normalized
        )
    }

    fun formatDownloadConfirmHindi(
        appName: String,
        developer: String = "Play Store पर जाँचें",
        sizeText: String = "Play Store पर दिखेगा",
        ratingText: String = "Play Store पर दिखेगा"
    ): String = "$appName — डेवलपर: $developer, साइज़: $sizeText, रेटिंग: $ratingText। क्या आप इसे डाउनलोड करना चाहते हैं, हाँ या नहीं?"

    fun estimateDownloadTimeHindi(sizeMb: Double, isWifi: Boolean): String {
        if (sizeMb <= 0.0) return "फ़ाइल का साइज़ बताने पर अंदाज़ बता दूँगी।"
        val speedMbps = if (isWifi) 15.0 else 5.0
        val seconds = ((sizeMb * 8.0) / speedMbps).toInt().coerceAtLeast(1)
        return if (seconds < 60) {
            "लगभग $seconds सेकंड लग सकते हैं (${if (isWifi) "Wi-Fi" else "मोबाइल डेटा"})।"
        } else {
            val mins = (seconds + 59) / 60
            "लगभग $mins मिनट लग सकते हैं (${if (isWifi) "Wi-Fi" else "मोबाइल डेटा"})।"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "अज्ञात"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.1f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }

    fun getNetworkTransportInfo(context: Context): NetworkTransportInfo {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: return NetworkTransportInfo(false, false, false, "इंटरनेट बंद")
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            ?: return NetworkTransportInfo(false, false, false, "इंटरनेट बंद")
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isMobile = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val label = when {
            !hasInternet -> "इंटरनेट बंद"
            isWifi -> "Wi-Fi"
            isMobile -> "मोबाइल डेटा"
            else -> "कनेक्टेड"
        }
        return NetworkTransportInfo(hasInternet, isWifi, isMobile, label)
    }

    fun getStorageSummary(): StorageSummary {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val totalBytes = stat.totalBytes.coerceAtLeast(1L)
            val freeBytes = stat.availableBytes.coerceAtLeast(0L)
            val totalGb = totalBytes / 1_073_741_824.0
            val freeGb = freeBytes / 1_073_741_824.0
            val usedPct = (((totalBytes - freeBytes) * 100.0) / totalBytes).toInt().coerceIn(0, 100)
            StorageSummary(
                totalGb = totalGb,
                freeGb = freeGb,
                usedPercent = usedPct,
                isLowStorage = freeGb < LOW_STORAGE_THRESHOLD_GB
            )
        }.getOrElse {
            StorageSummary(0.0, 0.0, 0, false)
        }
    }

    @Suppress("DEPRECATION")
    fun listInstalledApps(context: Context): List<InstalledAppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())

        val seen = mutableSetOf<String>()
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (!seen.add(pkg)) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                    )
                } else {
                    pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                }
            }.getOrNull()
            val appInfo = pkgInfo?.applicationInfo ?: info.activityInfo?.applicationInfo
            val isSystem = ((appInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
            val sizeBytes = runCatching {
                val src = appInfo?.sourceDir
                if (!src.isNullOrBlank()) File(src).length().coerceAtLeast(0L) else 0L
            }.getOrDefault(0L)
            val permCount = pkgInfo?.requestedPermissions?.size ?: 0
            InstalledAppEntry(
                label = label,
                packageName = pkg,
                versionName = pkgInfo?.versionName ?: "—",
                isSystemApp = isSystem,
                firstInstallTimeMs = pkgInfo?.firstInstallTime ?: 0L,
                lastUpdateTimeMs = pkgInfo?.lastUpdateTime ?: 0L,
                apkSizeBytes = sizeBytes,
                requestedPermissionsCount = permCount
            )
        }.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun findInstalledApp(context: Context, query: String): InstalledAppEntry? {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        val apps = listInstalledApps(context)
        return apps.firstOrNull { it.packageName.equals(q, true) || it.label.equals(q, true) }
            ?: apps.firstOrNull { it.label.lowercase(Locale.ROOT).startsWith(q) }
            ?: apps.firstOrNull { it.label.lowercase(Locale.ROOT).contains(q) }
    }

    fun findDuplicateLabelApps(apps: List<InstalledAppEntry>): List<InstalledAppEntry> {
        val counts = apps.groupingBy { it.label.trim().lowercase(Locale.ROOT) }.eachCount()
        return apps.filter { (counts[it.label.trim().lowercase(Locale.ROOT)] ?: 0) > 1 }
    }

    fun openPlayStoreApp(context: Context, packageOrQuery: String): Boolean {
        val clean = packageOrQuery.trim()
        val isPackage = clean.contains(".") && !clean.contains(" ")
        val marketUri = if (isPackage) {
            Uri.parse("market://details?id=${URLEncoder.encode(clean, Charsets.UTF_8.name())}")
        } else {
            Uri.parse("market://search?q=${URLEncoder.encode(clean, Charsets.UTF_8.name())}&c=apps")
        }
        val webUri = if (isPackage) {
            Uri.parse("https://play.google.com/store/apps/details?id=${URLEncoder.encode(clean, Charsets.UTF_8.name())}")
        } else {
            Uri.parse("https://play.google.com/store/search?q=${URLEncoder.encode(clean, Charsets.UTF_8.name())}&c=apps")
        }
        return startSafe(context, Intent(Intent.ACTION_VIEW, marketUri)) ||
            startSafe(context, Intent(Intent.ACTION_VIEW, webUri))
    }

    fun openPlayStoreUpdates(context: Context): Boolean {
        return startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps"))) ||
            openPlayStoreApp(context, "com.android.vending")
    }

    fun openAppInfoSettings(context: Context, packageName: String): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(context, intent)
    }

    fun openAppUninstall(context: Context, packageName: String): Boolean {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(context, intent)
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(context, intent) ||
            startSafe(context, Intent(Settings.ACTION_SECURITY_SETTINGS))
    }

    fun openDownloadsManager(context: Context): Boolean {
        return startSafe(context, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) ||
            startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse("chrome://downloads")))
    }

    fun openPlayProtectOrSecurity(context: Context): Boolean {
        val protectIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.android.vending"))
        return startSafe(context, Intent(Settings.ACTION_SECURITY_SETTINGS)) ||
            startSafe(context, protectIntent)
    }

    fun openChromeSearchOrUrl(context: Context, queryOrUrl: String): Boolean {
        val clean = queryOrUrl.trim()
        val url = when {
            clean.startsWith("https://", true) || clean.startsWith("http://", true) -> clean
            clean.contains(".") && !clean.contains(" ") -> "https://$clean"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(clean, Charsets.UTF_8.name())}"
        }
        val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.android.chrome")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafe(context, chromeIntent) ||
            startSafe(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun curatedRecommendations(category: String): List<Pair<String, String>> {
        val c = category.trim().lowercase(Locale.ROOT)
        return when {
            c.contains("पढ़ाई") || c.contains("study") || c.contains("education") -> listOf(
                "DIKSHA" to "सरकारी पढ़ाई और हिंदी किताबें (मुफ़्त)",
                "Khan Academy" to "गणित व विज्ञान आसान भाषा में (बिना विज्ञापन)",
                "Duolingo" to "अंग्रेज़ी और नई भाषाएँ सीखें"
            )
            c.contains("बिज़नेस") || c.contains("business") || c.contains("work") -> listOf(
                "Vyapar" to "बिल, GST और हिसाब-किताब (हिंदी समर्थित)",
                "Google Docs / Sheets" to "कागज़ात और लिस्ट ऑफ़लाइन भी चलती हैं",
                "WhatsApp Business" to "ग्राहक चैट और कैटलॉग"
            )
            c.contains("मनोरंजन") || c.contains("entertainment") || c.contains("video") -> listOf(
                "YouTube" to "वीडियो, समाचार और सीखना",
                "JioCinema" to "फ़्री शो और खेल",
                "VLC Media Player" to "ऑफ़लाइन वीडियो बिना विज्ञापन"
            )
            c.contains("सेहत") || c.contains("फ़िटनेस") || c.contains("health") -> listOf(
                "Google Fit" to "कदम और रोज़ की चाल ट्रैक करें",
                "Home Workout" to "बिना उपकरण के घर पर कसरत",
                "Water Reminder" to "पानी पीने की याद दिलाए"
            )
            c.contains("बच्च") || c.contains("kid") -> listOf(
                "YouTube Kids" to "बच्चों के लिए सुरक्षित वीडियो",
                "Khan Academy Kids" to "बिना विज्ञापन सीखने वाला ऐप",
                "Google Family Link" to "माता-पिता की देखरेख और समय सीमा"
            )
            c.contains("हल्के") || c.contains("lite") || c.contains("storage") -> listOf(
                "Google Go" to "कम जगह और धीमे इंटरनेट में तेज़ खोज",
                "Maps Go" to "रास्ता देखने का हल्का ऐप",
                "Facebook Lite" to "बहुत कम स्टोरेज और डेटा"
            )
            c.contains("ऑफ़लाइन") || c.contains("offline") || c.contains("ad") -> listOf(
                "VLC" to "बिना विज्ञापन और बिना इंटरनेट वीडियो/गाने",
                "Organic Maps" to "ऑफ़लाइन नक़्शा (बिना विज्ञापन)",
                "Kiwix" to "ऑफ़लाइन जानकारी और पढ़ाई"
            )
            else -> listOf(
                "Files by Google" to "जगह साफ़ करें, बड़ी व डुप्लिकेट फ़ाइलें ढूँढें",
                "DIKSHA" to "पढ़ाई के लिए भरोसेमंद और हिंदी में",
                "VLC" to "बिना विज्ञापन हल्का मीडिया प्लेयर"
            )
        }
    }

    fun appsToJsonArray(apps: List<InstalledAppEntry>, limit: Int = 12): JSONArray {
        val arr = JSONArray()
        apps.take(limit).forEach { app ->
            arr.put(
                JSONObject()
                    .put("name", app.label)
                    .put("package", app.packageName)
                    .put("version", app.versionName)
                    .put("is_system", app.isSystemApp)
                    .put("apk_size", formatBytes(app.apkSizeBytes))
                    .put("permissions_count", app.requestedPermissionsCount)
            )
        }
        return arr
    }

    private fun startSafe(context: Context, intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.applicationContext.startActivity(intent)
        true
    }.getOrDefault(false)
}
