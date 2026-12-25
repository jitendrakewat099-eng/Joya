package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.ZoyaGlowController
import com.Lia.assistant.voice.ZoyaGlowPalette
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class OuterClockStyle(val labelHindi: String) {
    DIGITAL("डिजिटल"),
    ANALOG("गोल घड़ी"),
    STACKED("दो पंक्ति")
}

enum class OuterClockSize(val labelHindi: String) {
    SMALL("छोटा"),
    MEDIUM("मध्यम"),
    LARGE("बड़ा")
}

enum class OuterPlacement(val labelHindi: String) {
    TOP("ऊपर"),
    CENTER("बीच में"),
    BOTTOM("नीचे")
}

enum class OuterCardShape(val labelHindi: String) {
    ROUNDED("गोल कोने"),
    SQUARE("चौकोर")
}

data class OuterThemePreset(
    val id: String,
    val nameHindi: String,
    val categoryHindi: String,
    val bgTopArgb: Long,
    val bgBottomArgb: Long,
    val accentArgb: Long,
    val textArgb: Long,
    val glowColorId: Int,
    val isDark: Boolean,
    val isColorBlindSafe: Boolean = false,
    val isHighContrast: Boolean = false,
    val isBrightAtNight: Boolean = false
)

data class OuterScreenConfig(
    val themeId: String = "night_indigo",
    val clockStyle: OuterClockStyle = OuterClockStyle.DIGITAL,
    val clockSize: OuterClockSize = OuterClockSize.MEDIUM,
    val clockPlacement: OuterPlacement = OuterPlacement.TOP,
    val clockBold: Boolean = true,
    val clock24Hour: Boolean = false,
    val showSeconds: Boolean = false,
    val showHindiDate: Boolean = true,
    val showNextAlarm: Boolean = true,
    val showBatteryPct: Boolean = true,
    val cardShape: OuterCardShape = OuterCardShape.ROUNDED,
    val cardTranslucent: Boolean = true,
    val hideMessageBodyOnLock: Boolean = true,
    val groupNotificationsByApp: Boolean = true,
    val simpleBankingCards: Boolean = true,
    val statusBarShowNetworkSpeed: Boolean = false,
    val statusBarShowAlarmSilentIcons: Boolean = true,
    val quickTilesHindiLabels: Boolean = true,
    val seniorLargeMode: Boolean = false,
    val kidsSafeSimpleMode: Boolean = false,
    val oneHandLayout: Boolean = false,
    val aodDarkMode: Boolean = true,
    val aodBurnInShift: Boolean = true,
    val aodOffLowBattery: Boolean = true,
    val aodOffAtNight: Boolean = false,
    val autoRotateEnabled: Boolean = false,
    val autoRotateIntervalSec: Int = 7, // 5–10 sec default range (or 60 / 86400)
    val autoRotatePauseNight: Boolean = true,
    val reducedMotionLook: Boolean = false,
    val blueLightNightFilter: Boolean = true,
    val favoriteThemeIds: Set<String> = emptySet(),
    val dislikedThemeIds: Set<String> = emptySet()
)

/**
 * Pure-Kotlin catalog & state engine for Jitendra ji's outer-screen look studio:
 * - 28 themed palettes (color themes, festivals, seasons, tricolor, OLED, high-contrast, color-blind safe)
 * - Lock clock, background, notifications, status bar, quick settings, widget & AOD style state
 * - Preview-before-apply with single "क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?" confirmation
 * - 5–10 second automatic non-repeating rotation (skips last 5 themes, pauses at night/low battery)
 * - Full undo history + one-tap "पहले जैसा करो" rollback
 * - Hard safety rules: never hides emergency button, OTP/banking alerts, or system warnings
 */
object OuterScreenAppearanceStore {
    const val MAX_HISTORY = 10
    const val MIN_AUTO_ROTATE_SEC = 5
    const val MAX_FAST_ROTATE_SEC = 10

    val PRESETS: List<OuterThemePreset> = listOf(
        OuterThemePreset("night_indigo", "रात नीला (डिफ़ॉल्ट)", "शांत", 0xFF0E1328, 0xFF060914, 0xFF4F8CFF, 0xFFF4F7FF, 2, true, isColorBlindSafe = true),
        OuterThemePreset("red_royal", "लाल थीम", "रंग", 0xFF2B0A0D, 0xFF140406, 0xFFFF4D4D, 0xFFFFF5F5, 9, true),
        OuterThemePreset("blue_ocean", "नीली थीम", "रंग", 0xFF081F3A, 0xFF040D1A, 0xFF38BDF8, 0xFFF0F9FF, 8, true, isColorBlindSafe = true),
        OuterThemePreset("green_emerald", "हरी थीम", "रंग", 0xFF07281B, 0xFF03140E, 0xFF22C55E, 0xFFF0FDF4, 4, true),
        OuterThemePreset("yellow_sun", "पीली थीम", "रंग", 0xFF2B2204, 0xFF141002, 0xFFEAB308, 0xFFFEFCE8, 24, true, isBrightAtNight = true),
        OuterThemePreset("orange_marigold", "नारंगी थीम", "रंग", 0xFF2C1304, 0xFF140802, 0xFFFB923C, 0xFFFFF7ED, 19, true),
        OuterThemePreset("purple_plum", "बैंगनी थीम", "रंग", 0xFF1E0D36, 0xFF0E061A, 0xFFC084FC, 0xFFFAF5FF, 20, true),
        OuterThemePreset("pink_lotus", "गुलाबी थीम", "रंग", 0xFF2E0B22, 0xFF160510, 0xFFF472B6, 0xFFFDF2F8, 14, true),
        OuterThemePreset("oled_black", "काली थीम (OLED)", "बैटरी बचत", 0xFF000000, 0xFF000000, 0xFF94A3B8, 0xFFE2E8F0, 28, true, isColorBlindSafe = true, isHighContrast = true),
        OuterThemePreset("day_white", "सफ़ेद थीम", "दिन", 0xFFF8FAFC, 0xFFE2E8F0, 0xFF1D4ED8, 0xFF0F172A, 23, false, isColorBlindSafe = true, isBrightAtNight = true),
        OuterThemePreset("slate_grey", "स्लेटी थीम", "दफ़्तर", 0xFF1E293B, 0xFF0F172A, 0xFF94A3B8, 0xFFF8FAFC, 28, true, isColorBlindSafe = true),
        OuterThemePreset("royal_gold", "सुनहरी थीम", "ख़ास", 0xFF261C06, 0xFF120C02, 0xFFFBBF24, 0xFFFFFBEB, 3, true),
        OuterThemePreset("cool_silver", "चाँदी थीम", "दफ़्तर", 0xFF27303F, 0xFF111827, 0xFFCBD5E1, 0xFFF8FAFC, 17, true, isColorBlindSafe = true),
        OuterThemePreset("dual_blue_white", "नीला-सफ़ेद दो रंग", "मिश्रण", 0xFF0B3B8C, 0xFFE2E8F0, 0xFF38BDF8, 0xFFFFFFFF, 7, true, isColorBlindSafe = true),
        OuterThemePreset("tricolor_india", "तिरंगा (केसरिया-सफ़ेद-हरा)", "त्योहार", 0xFF431E04, 0xFF062C14, 0xFFFF9933, 0xFFFFFFFF, 11, true),
        OuterThemePreset("festival_diwali", "दिवाली विशेष", "त्योहार", 0xFF2E1203, 0xFF170804, 0xFFFFB000, 0xFFFFF8E1, 3, true),
        OuterThemePreset("festival_holi", "होली विशेष", "त्योहार", 0xFF3B0B32, 0xFF0D2847, 0xFFFF2A85, 0xFFFFFFFF, 6, true, isBrightAtNight = true),
        OuterThemePreset("season_monsoon", "बरसात नीला-स्लेटी", "मौसम", 0xFF0F2430, 0xFF071117, 0xFF14B8A6, 0xFFECFEFF, 15, true, isColorBlindSafe = true),
        OuterThemePreset("season_winter", "सर्दी गर्म रंग", "मौसम", 0xFF2A1812, 0xFF140B08, 0xFFFF9E64, 0xFFFFF7ED, 11, true),
        OuterThemePreset("nature_forest", "जंगल प्रकृति", "कुदरत", 0xFF092616, 0xFF04120B, 0xFF16A34A, 0xFFECFDF5, 25, true),
        OuterThemePreset("nature_sea", "समुद्र गहरा नीला", "कुदरत", 0xFF06262E, 0xFF031116, 0xFF0D9488, 0xFFF0FDFA, 21, true, isColorBlindSafe = true),
        OuterThemePreset("study_calm", "पढ़ाई शांत", "आराम", 0xFF111827, 0xFF090D16, 0xFF60A5FA, 0xFFE5E7EB, 15, true, isColorBlindSafe = true),
        OuterThemePreset("sport_energy", "खेल और जोश", "जोश", 0xFF1A2203, 0xFF0B0E01, 0xFFC6FF00, 0xFFF7FEE7, 13, true),
        OuterThemePreset("wedding_festive", "शादी/ख़ास अवसर", "त्योहार", 0xFF3B071C, 0xFF1F030E, 0xFFFBBF24, 0xFFFFF1F2, 22, true),
        OuterThemePreset("kids_safe", "बच्चों का सुरक्षित रूप", "सुविधा", 0xFF0A2438, 0xFF05131E, 0xFF00F0FF, 0xFFF0F9FF, 1, true, isColorBlindSafe = true),
        OuterThemePreset("senior_clear", "बुज़ुर्गों की बड़ी साफ़ थीम", "सुविधा", 0xFF000000, 0xFF0A0A0A, 0xFFFFFFFF, 0xFFFFFFFF, 17, true, isColorBlindSafe = true, isHighContrast = true),
        OuterThemePreset("high_contrast", "ज़्यादा फ़र्क़ (High Contrast)", "सुविधा", 0xFF000000, 0xFF000000, 0xFFFFD600, 0xFFFFFFFF, 24, true, isColorBlindSafe = true, isHighContrast = true),
        OuterThemePreset("colorblind_safe", "रंग-अंधता सुरक्षित (Blue/Amber)", "सुविधा", 0xFF0B132B, 0xFF060913, 0xFFFFB000, 0xFFF8FAFC, 3, true, isColorBlindSafe = true, isHighContrast = true)
    )

    private val byId = PRESETS.associateBy { it.id }

    fun presetById(id: String): OuterThemePreset = byId[id] ?: PRESETS.first()

    fun findPresetByQuery(query: String): OuterThemePreset? {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        return PRESETS.firstOrNull {
            it.id.equals(q, ignoreCase = true) ||
                it.nameHindi.lowercase(Locale.ROOT).contains(q) ||
                it.id.replace('_', ' ').contains(q)
        } ?: when {
            q.contains("लाल") || q.contains("red") -> byId["red_royal"]
            q.contains("नील") || q.contains("blue") -> byId["blue_ocean"]
            q.contains("हर") || q.contains("green") -> byId["green_emerald"]
            q.contains("पील") || q.contains("yellow") -> byId["yellow_sun"]
            q.contains("नारंग") || q.contains("orange") -> byId["orange_marigold"]
            q.contains("बैंगन") || q.contains("purple") -> byId["purple_plum"]
            q.contains("गुलाब") || q.contains("pink") -> byId["pink_lotus"]
            q.contains("काल") || q.contains("black") || q.contains("oled") || q.contains("डार्क") -> byId["oled_black"]
            q.contains("सफ़ेद") || q.contains("सफेद") || q.contains("white") -> byId["day_white"]
            q.contains("स्लेटी") || q.contains("grey") || q.contains("gray") -> byId["slate_grey"]
            q.contains("सुनहर") || q.contains("gold") -> byId["royal_gold"]
            q.contains("चाँदी") || q.contains("silver") -> byId["cool_silver"]
            q.contains("तिरंग") || q.contains("tricolor") -> byId["tricolor_india"]
            q.contains("दिवाल") || q.contains("diwali") -> byId["festival_diwali"]
            q.contains("होल") || q.contains("holi") -> byId["festival_holi"]
            q.contains("बरसात") || q.contains("rain") || q.contains("monsoon") -> byId["season_monsoon"]
            q.contains("सर्द") || q.contains("winter") -> byId["season_winter"]
            q.contains("जंगल") || q.contains("forest") -> byId["nature_forest"]
            q.contains("समुद्र") || q.contains("sea") || q.contains("ocean") -> byId["nature_sea"]
            q.contains("बुज़ुर्ग") || q.contains("बुजुर्ग") || q.contains("senior") -> byId["senior_clear"]
            q.contains("बच्च") || q.contains("kid") -> byId["kids_safe"]
            q.contains("अंधता") || q.contains("colorblind") -> byId["colorblind_safe"]
            q.contains("फ़र्क़") || q.contains("contrast") -> byId["high_contrast"]
            else -> null
        }
    }

    fun isTooBrightForNight(preset: OuterThemePreset, hourIst: Int): Boolean =
        (hourIst >= 22 || hourIst <= 6) && (preset.isBrightAtNight || !preset.isDark)

    fun pickNextAutoRotateTheme(
        currentId: String,
        recentIds: List<String>,
        favorites: Set<String>,
        disliked: Set<String>,
        lowBattery: Boolean,
        seedIndex: Int = 0
    ): OuterThemePreset {
        if (lowBattery) return presetById("oled_black")
        val skip = (recentIds.take(5) + currentId).toSet()
        val eligible = PRESETS.filter { it.id !in disliked && it.id !in skip }
            .ifEmpty { PRESETS.filter { it.id !in disliked && it.id != currentId } }
            .ifEmpty { PRESETS }
        val favEligible = eligible.filter { it.id in favorites }
        val pool = if (favEligible.isNotEmpty() && seedIndex % 2 == 0) favEligible else eligible
        val idx = ((seedIndex % pool.size) + pool.size) % pool.size
        return pool[idx]
    }

    fun previewQuestionHindi(preset: OuterThemePreset, isNightNow: Boolean = false): String {
        val warn = if (isNightNow && (preset.isBrightAtNight || !preset.isDark)) {
            " रात में यह रंग थोड़ा तेज़ है।"
        } else ""
        return "नमूना तैयार है: ${preset.nameHindi}।$warn क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?"
    }

    fun syncGlow(preset: OuterThemePreset) {
        ZoyaGlowController.setGlow(
            glow = ZoyaGlowPalette.byId(preset.glowColorId),
            label = preset.nameHindi.take(20),
            holdMs = 4_000L,
            playChime = false
        )
    }

    fun loadConfig(context: Context): OuterScreenConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.OUTER_SCREEN_CONFIG_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            OuterScreenConfig(
                themeId = o.optString("theme_id", "night_indigo").ifBlank { "night_indigo" },
                clockStyle = runCatching { OuterClockStyle.valueOf(o.optString("clock_style", "DIGITAL")) }.getOrDefault(OuterClockStyle.DIGITAL),
                clockSize = runCatching { OuterClockSize.valueOf(o.optString("clock_size", "MEDIUM")) }.getOrDefault(OuterClockSize.MEDIUM),
                clockPlacement = runCatching { OuterPlacement.valueOf(o.optString("clock_placement", "TOP")) }.getOrDefault(OuterPlacement.TOP),
                clockBold = o.optBoolean("clock_bold", true),
                clock24Hour = o.optBoolean("clock_24", false),
                showSeconds = o.optBoolean("show_seconds", false),
                showHindiDate = o.optBoolean("show_hindi_date", true),
                showNextAlarm = o.optBoolean("show_next_alarm", true),
                showBatteryPct = o.optBoolean("show_battery_pct", true),
                cardShape = runCatching { OuterCardShape.valueOf(o.optString("card_shape", "ROUNDED")) }.getOrDefault(OuterCardShape.ROUNDED),
                cardTranslucent = o.optBoolean("card_translucent", true),
                hideMessageBodyOnLock = o.optBoolean("hide_msg_on_lock", true),
                groupNotificationsByApp = o.optBoolean("group_notifs", true),
                simpleBankingCards = o.optBoolean("simple_bank", true),
                statusBarShowNetworkSpeed = o.optBoolean("net_speed", false),
                statusBarShowAlarmSilentIcons = o.optBoolean("sb_alarm_silent", true),
                quickTilesHindiLabels = o.optBoolean("qs_hindi", true),
                seniorLargeMode = o.optBoolean("senior_mode", false),
                kidsSafeSimpleMode = o.optBoolean("kids_mode", false),
                oneHandLayout = o.optBoolean("one_hand", false),
                aodDarkMode = o.optBoolean("aod_dark", true),
                aodBurnInShift = o.optBoolean("aod_shift", true),
                aodOffLowBattery = o.optBoolean("aod_low_bat_off", true),
                aodOffAtNight = o.optBoolean("aod_night_off", false),
                autoRotateEnabled = o.optBoolean("auto_rotate", false),
                autoRotateIntervalSec = o.optInt("auto_rotate_sec", 7).coerceIn(MIN_AUTO_ROTATE_SEC, 86_400),
                autoRotatePauseNight = o.optBoolean("auto_rotate_night_pause", true),
                reducedMotionLook = o.optBoolean("reduced_motion_look", false),
                blueLightNightFilter = o.optBoolean("blue_light_filter", true),
                favoriteThemeIds = jsonArrayToSet(o.optJSONArray("favs")),
                dislikedThemeIds = jsonArrayToSet(o.optJSONArray("disliked"))
            )
        }.getOrDefault(OuterScreenConfig())
    }

    fun saveConfig(context: Context, next: OuterScreenConfig, pushUndoHistory: Boolean = true) {
        if (pushUndoHistory) {
            val prevJson = NovaPreferences.getString(context, NovaPreferences.Keys.OUTER_SCREEN_CONFIG_JSON, "")
            if (prevJson.isNotBlank()) {
                val history = loadHistoryRaw(context)
                val updatedHistory = (listOf(prevJson) + history).take(MAX_HISTORY)
                NovaPreferences.putString(
                    context,
                    NovaPreferences.Keys.OUTER_SCREEN_HISTORY_JSON,
                    JSONArray(updatedHistory).toString()
                )
            }
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.OUTER_SCREEN_CONFIG_JSON, toJson(next).toString())
        syncGlow(presetById(next.themeId))
    }

    fun undoLast(context: Context): OuterScreenConfig? {
        val history = loadHistoryRaw(context)
        if (history.isEmpty()) return null
        val prevRaw = history.first()
        val remaining = history.drop(1)
        NovaPreferences.putString(
            context,
            NovaPreferences.Keys.OUTER_SCREEN_HISTORY_JSON,
            JSONArray(remaining).toString()
        )
        NovaPreferences.putString(context, NovaPreferences.Keys.OUTER_SCREEN_CONFIG_JSON, prevRaw)
        val restored = loadConfig(context)
        syncGlow(presetById(restored.themeId))
        return restored
    }

    fun resetToDefault(context: Context): OuterScreenConfig {
        val def = OuterScreenConfig()
        saveConfig(context, def, pushUndoHistory = true)
        return def
    }

    fun historyCount(context: Context): Int = loadHistoryRaw(context).size

    private fun loadHistoryRaw(context: Context): List<String> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.OUTER_SCREEN_HISTORY_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun toJson(c: OuterScreenConfig): JSONObject = JSONObject()
        .put("theme_id", c.themeId)
        .put("clock_style", c.clockStyle.name)
        .put("clock_size", c.clockSize.name)
        .put("clock_placement", c.clockPlacement.name)
        .put("clock_bold", c.clockBold)
        .put("clock_24", c.clock24Hour)
        .put("show_seconds", c.showSeconds)
        .put("show_hindi_date", c.showHindiDate)
        .put("show_next_alarm", c.showNextAlarm)
        .put("show_battery_pct", c.showBatteryPct)
        .put("card_shape", c.cardShape.name)
        .put("card_translucent", c.cardTranslucent)
        .put("hide_msg_on_lock", c.hideMessageBodyOnLock)
        .put("group_notifs", c.groupNotificationsByApp)
        .put("simple_bank", c.simpleBankingCards)
        .put("net_speed", c.statusBarShowNetworkSpeed)
        .put("sb_alarm_silent", c.statusBarShowAlarmSilentIcons)
        .put("qs_hindi", c.quickTilesHindiLabels)
        .put("senior_mode", c.seniorLargeMode)
        .put("kids_mode", c.kidsSafeSimpleMode)
        .put("one_hand", c.oneHandLayout)
        .put("aod_dark", c.aodDarkMode)
        .put("aod_shift", c.aodBurnInShift)
        .put("aod_low_bat_off", c.aodOffLowBattery)
        .put("aod_night_off", c.aodOffAtNight)
        .put("auto_rotate", c.autoRotateEnabled)
        .put("auto_rotate_sec", c.autoRotateIntervalSec)
        .put("auto_rotate_night_pause", c.autoRotatePauseNight)
        .put("reduced_motion_look", c.reducedMotionLook)
        .put("blue_light_filter", c.blueLightNightFilter)
        .put("favs", JSONArray(c.favoriteThemeIds.toList()))
        .put("disliked", JSONArray(c.dislikedThemeIds.toList()))

    private fun jsonArrayToSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }
}
