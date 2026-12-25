package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class AppFontScale(val labelHindi: String, val multiplier: Float) {
    SMALL("छोटा", 0.92f),
    NORMAL("मध्यम", 1.0f),
    LARGE("बड़ा", 1.14f),
    XLARGE("बहुत बड़ा", 1.28f);

    companion object {
        fun fromStored(raw: String): AppFontScale =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class AppShapeStyle(val labelHindi: String, val cornerDp: Int) {
    ROUNDED("गोल कोने", 16),
    PILL("पूरी गोल", 28),
    SQUARE("चौकोर", 4);

    companion object {
        fun fromStored(raw: String): AppShapeStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ROUNDED
    }
}

data class AppThemePalettePreset(
    val id: String,
    val nameHindi: String,
    val categoryHindi: String,
    val isDark: Boolean,
    val primaryArgb: Long,     // Main accent / primary button
    val secondaryArgb: Long,   // Supporting color (lagoon / secondary)
    val accentArgb: Long,      // Emphasis color (lotus / tertiary)
    val backgroundArgb: Long,
    val bgTopArgb: Long,
    val surfaceArgb: Long,
    val textPrimaryArgb: Long,
    val textSecondaryArgb: Long,
    val onPrimaryArgb: Long,
    val warningDistinctRedArgb: Long = 0xFFFF6B8A,
    val hasRedGreenPair: Boolean = false,
    val symbolHint: String = ""
)

data class AppThemeStudioConfig(
    val enabled: Boolean = false, // false = default Joya pearl theme
    val themeId: String = "default_pearl",
    val fontScale: AppFontScale = AppFontScale.NORMAL,
    val boldText: Boolean = false,
    val shapeStyle: AppShapeStyle = AppShapeStyle.ROUNDED,
    val readingPaperMode: Boolean = false,
    val autoDayNight: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val lastNonFestivalThemeId: String = "default_pearl"
)

/**
 * Pure-Kotlin catalog, WCAG contrast checker, safety validator, and undo history store
 * for Jitendra ji's in-app Color & Theme Studio (covering Red, Blue, Green, Yellow/Orange,
 * Purple/Pink, Black/White/Slate, Festivals/Seasons, Reading Paper, High-Contrast & Color-Blind Safe).
 */
object AppThemeStudioStore {
    const val MAX_HISTORY = 10
    const val MIN_READABLE_CONTRAST = 4.5

    val PRESETS: List<AppThemePalettePreset> = listOf(
        // Default Joya
        AppThemePalettePreset("default_pearl", "जोया पर्ल (डिफ़ॉल्ट)", "ख़ास", true, 0xFFFFB547, 0xFF3FE0D0, 0xFFFF6FA5, 0xFF070917, 0xFF171336, 0xFF111226, 0xFFF8F6FF, 0xFFC9C4E4, 0xFF171026),

        // A. Red themes
        AppThemePalettePreset("red_deep_night", "गहरा लाल (रात)", "लाल", true, 0xFFFF6B6B, 0xFFFCA5A5, 0xFFF59E0B, 0xFF1A0708, 0xFF330D10, 0xFF240C0E, 0xFFFFF5F5, 0xFFEAC7C7, 0xFF260507, 0xFFFFE066),
        AppThemePalettePreset("red_rose_day", "हल्का गुलाबी लाल (दिन)", "लाल", false, 0xFFBE123C, 0xFFE11D48, 0xFF9F1239, 0xFFFFF1F2, 0xFFFFE4E6, 0xFFFFFFFF, 0xFF2B0A12, 0xFF6B2D3B, 0xFFFFFFFF, 0xFF9A3412),
        AppThemePalettePreset("red_sindoori", "सिंदूरी लाल (त्योहार)", "लाल", true, 0xFFFF5A36, 0xFFFBBF24, 0xFFFF8C42, 0xFF1F0905, 0xFF3B1209, 0xFF290E08, 0xFFFFF7ED, 0xFFFED7AA, 0xFF260902, 0xFF38BDF8),
        AppThemePalettePreset("red_maroon_gold", "मरून और सुनहरा", "लाल", true, 0xFFFBBF24, 0xFFF43F5E, 0xFFD97706, 0xFF1F0610, 0xFF3D0C1E, 0xFF2B0B17, 0xFFFFFBEB, 0xFFFDE68A, 0xFF210710, 0xFF38BDF8),
        AppThemePalettePreset("red_white_clean", "लाल और सफ़ेद", "लाल", false, 0xFFB91C1C, 0xFF374151, 0xFFDC2626, 0xFFFFFFFF, 0xFFFEF2F2, 0xFFFAFAFA, 0xFF18181B, 0xFF52525B, 0xFFFFFFFF, 0xFF7C2D12),
        AppThemePalettePreset("red_black_bold", "लाल और काला", "लाल", true, 0xFFEF4444, 0xFFCBD5E1, 0xFFF97316, 0xFF000000, 0xFF1A0505, 0xFF0F0A0A, 0xFFFFFFFF, 0xFFD4D4D8, 0xFF0A0A0A, 0xFFFACC15),

        // B. Blue themes
        AppThemePalettePreset("blue_sky", "आसमानी नीला", "नीला", false, 0xFF0284C7, 0xFF0EA5E9, 0xFF0369A1, 0xFFF0F9FF, 0xFFE0F2FE, 0xFFFFFFFF, 0xFF0C2340, 0xFF33567D, 0xFFFFFFFF),
        AppThemePalettePreset("blue_deep_night", "गहरा नीला (रात)", "नीला", true, 0xFF60A5FA, 0xFF38BDF8, 0xFFA78BFA, 0xFF050B1C, 0xFF0E1D42, 0xFF0B142E, 0xFFF0F6FF, 0xFFBFD4F5, 0xFF061129),
        AppThemePalettePreset("blue_ocean_calm", "समुद्री नीला", "नीला", true, 0xFF2DD4BF, 0xFF38BDF8, 0xFF0EA5E9, 0xFF041A21, 0xFF09323E, 0xFF07232C, 0xFFECFEFF, 0xFFA5F3FC, 0xFF03171D),
        AppThemePalettePreset("blue_navy_office", "नेवी ब्लू और सफ़ेद", "नीला", false, 0xFF1E3A8A, 0xFF2563EB, 0xFF0F766E, 0xFFF8FAFC, 0xFFE2E8F0, 0xFFFFFFFF, 0xFF0F172A, 0xFF475569, 0xFFFFFFFF),
        AppThemePalettePreset("blue_silver_modern", "नीला और चाँदी", "नीला", true, 0xFF93C5FD, 0xFFCBD5E1, 0xFF60A5FA, 0xFF0E1420, 0xFF1E293B, 0xFF151E2E, 0xFFF8FAFC, 0xFFCBD5E1, 0xFF0B1120),
        AppThemePalettePreset("blue_yellow_contrast", "नीला और पीला (साफ़ फ़र्क़)", "नीला", true, 0xFFFACC15, 0xFF60A5FA, 0xFF38BDF8, 0xFF07132B, 0xFF0F2552, 0xFF0C1C3D, 0xFFFFFFFF, 0xFFDBEAFE, 0xFF0B132B),
        AppThemePalettePreset("blue_peacock", "मोर नीला-हरा", "नीला", true, 0xFF14B8A6, 0xFF3B82F6, 0xFFFBBF24, 0xFF041B24, 0xFF0A2E3D, 0xFF072430, 0xFFF0FDFA, 0xFF99F6E4, 0xFF041A20),

        // C. Green themes
        AppThemePalettePreset("green_fresh", "हल्का हरा (ताज़ा)", "हरा", false, 0xFF15803D, 0xFF0D9488, 0xFF16A34A, 0xFFF0FDF4, 0xFFDCFCE7, 0xFFFFFFFF, 0xFF0A2815, 0xFF2D5E40, 0xFFFFFFFF),
        AppThemePalettePreset("green_forest", "गहरा जंगल हरा", "हरा", true, 0xFF4ADE80, 0xFF2DD4BF, 0xFFA3E635, 0xFF051A0F, 0xFF0C301D, 0xFF082214, 0xFFF0FDF4, 0xFFBBF7D0, 0xFF051A0E),
        AppThemePalettePreset("green_mint", "पुदीना हरा (ठंडा)", "हरा", true, 0xFF5EEAD4, 0xFF34D399, 0xFF38BDF8, 0xFF051F1C, 0xFF0B3832, 0xFF082925, 0xFFF0FDFA, 0xFFCCFBF1, 0xFF04221F),
        AppThemePalettePreset("green_olive", "जैतून हरा", "हरा", true, 0xFFBEF264, 0xFFA3E635, 0xFFEAB308, 0xFF141907, 0xFF252E0D, 0xFF1B210A, 0xFFF7FEE7, 0xFFD9F99D, 0xFF141A04),
        AppThemePalettePreset("green_neon", "नियॉन हरा (रात)", "हरा", true, 0xFF00E676, 0xFF00F0FF, 0xFFC6FF00, 0xFF040D08, 0xFF0A2114, 0xFF07160D, 0xFFF0FFF4, 0xFFA7F3D0, 0xFF04140B),
        AppThemePalettePreset("green_earth", "हरा और भूरा (कुदरती)", "हरा", true, 0xFF86EFAC, 0xFFD6A874, 0xFF4ADE80, 0xFF14110B, 0xFF232B18, 0xFF1A1E12, 0xFFF7F5EE, 0xFFD8D3C2, 0xFF131A0B),

        // D. Yellow & Orange themes
        AppThemePalettePreset("yellow_gold", "सुनहरा पीला", "पीला/नारंगी", true, 0xFFFACC15, 0xFFF59E0B, 0xFFFB923C, 0xFF1A1403, 0xFF302406, 0xFF211A05, 0xFFFFFBEB, 0xFFFDE68A, 0xFF1A1200),
        AppThemePalettePreset("yellow_mustard", "सरसों पीला (देसी)", "पीला/नारंगी", false, 0xFFA16207, 0xFFB45309, 0xFF854D0E, 0xFFFEFCE8, 0xFFFEF9C3, 0xFFFFFFFF, 0xFF261B02, 0xFF5C4718, 0xFFFFFFFF),
        AppThemePalettePreset("orange_saffron", "केसरिया नारंगी", "पीला/नारंगी", true, 0xFFFB923C, 0xFFFBBF24, 0xFFF472B6, 0xFF1F0F04, 0xFF3B1D08, 0xFF291406, 0xFFFFF7ED, 0xFFFED7AA, 0xFF241002),
        AppThemePalettePreset("orange_blue_pair", "नारंगी और नीला", "पीला/नारंगी", true, 0xFFFB923C, 0xFF38BDF8, 0xFFFBBF24, 0xFF0A1426, 0xFF18243E, 0xFF101C32, 0xFFF8FAFC, 0xFFE2E8F0, 0xFF1A0F03),
        AppThemePalettePreset("yellow_black_bold", "पीला और काला", "पीला/नारंगी", true, 0xFFFDE047, 0xFFFACC15, 0xFFFFFFFF, 0xFF000000, 0xFF1A1600, 0xFF0F0D00, 0xFFFFFFFF, 0xFFFEF08A, 0xFF000000),

        // E. Purple & Pink themes
        AppThemePalettePreset("purple_royal", "गहरा बैंगनी (शाही)", "बैंगनी/गुलाबी", true, 0xFFC084FC, 0xFFA78BFA, 0xFFF472B6, 0xFF11071F, 0xFF240F40, 0xFF190B2D, 0xFFFAF5FF, 0xFFE9D5FF, 0xFF1A0830),
        AppThemePalettePreset("purple_lavender", "लैवेंडर (शांत)", "बैंगनी/गुलाबी", false, 0xFF6D28D9, 0xFF7C3AED, 0xFF9333EA, 0xFFF5F3FF, 0xFFEDE9FE, 0xFFFFFFFF, 0xFF1E1038, 0xFF534078, 0xFFFFFFFF),
        AppThemePalettePreset("purple_gold", "बैंगनी और सुनहरा", "बैंगनी/गुलाबी", true, 0xFFFBBF24, 0xFFC084FC, 0xFFE879F9, 0xFF140724, 0xFF290E48, 0xFF1C0A31, 0xFFFFFBEB, 0xFFE9D5FF, 0xFF1C0C30),
        AppThemePalettePreset("pink_soft", "हल्का गुलाबी", "बैंगनी/गुलाबी", false, 0xFFBE185D, 0xFFDB2777, 0xFF9D174D, 0xFFFDF2F8, 0xFFFCE7F3, 0xFFFFFFFF, 0xFF2D0A1B, 0xFF75304F, 0xFFFFFFFF),
        AppThemePalettePreset("pink_blue_candy", "गुलाबी और नीला", "बैंगनी/गुलाबी", true, 0xFFF472B6, 0xFF38BDF8, 0xFFC084FC, 0xFF170B26, 0xFF0E213D, 0xFF1D1230, 0xFFFFF5FB, 0xFFE0F2FE, 0xFF210719),

        // F. Black, White & Slate
        AppThemePalettePreset("amoled_black", "पूरा काला (AMOLED)", "काला/सफ़ेद", true, 0xFF94A3B8, 0xFF38BDF8, 0xFFE2E8F0, 0xFF000000, 0xFF000000, 0xFF0A0A0A, 0xFFFFFFFF, 0xFFCBD5E1, 0xFF000000),
        AppThemePalettePreset("matte_black", "मैट काला", "काला/सफ़ेद", true, 0xFFCBD5E1, 0xFF94A3B8, 0xFFFBBF24, 0xFF121212, 0xFF1C1C1C, 0xFF1A1A1A, 0xFFF4F4F5, 0xFFA1A1AA, 0xFF121212),
        AppThemePalettePreset("clean_white", "सफ़ेद (साफ़ लाइट)", "काला/सफ़ेद", false, 0xFF1D4ED8, 0xFF0F766E, 0xFF4338CA, 0xFFFFFFFF, 0xFFF1F5F9, 0xFFF8FAFC, 0xFF0F172A, 0xFF475569, 0xFFFFFFFF),
        AppThemePalettePreset("newspaper_bw", "अख़बार (सफ़ेद-काला)", "काला/सफ़ेद", false, 0xFF111827, 0xFF374151, 0xFF4B5563, 0xFFFAF9F5, 0xFFF3F1EA, 0xFFFFFFFF, 0xFF111827, 0xFF4B5563, 0xFFFFFFFF),
        AppThemePalettePreset("black_gold", "काला और सुनहरा", "काला/सफ़ेद", true, 0xFFFBBF24, 0xFFEAB308, 0xFFFDE68A, 0xFF08080A, 0xFF1A1508, 0xFF12110E, 0xFFFFFBEB, 0xFFD6CEB5, 0xFF171203),
        AppThemePalettePreset("slate_calm", "गहरा स्लेटी (आराम)", "काला/सफ़ेद", true, 0xFF7DD3FC, 0xFF94A3B8, 0xFFCBD5E1, 0xFF111827, 0xFF1F2937, 0xFF182232, 0xFFF9FAFB, 0xFFD1D5DB, 0xFF0B1120),
        AppThemePalettePreset("high_contrast", "ज़्यादा फ़र्क़ (कम दिखने पर)", "सुविधा", true, 0xFFFFD600, 0xFFFFFFFF, 0xFF00E5FF, 0xFF000000, 0xFF000000, 0xFF080808, 0xFFFFFFFF, 0xFFFDE047, 0xFF000000, 0xFFFF5252, symbolHint = "◆"),

        // G. Festivals & Seasons
        AppThemePalettePreset("fest_diwali", "दिवाली (दीये और सुनहरा)", "त्योहार", true, 0xFFFFB000, 0xFFFB923C, 0xFFFFE066, 0xFF1C0C03, 0xFF3B1A06, 0xFF261206, 0xFFFFFBEB, 0xFFFDE68A, 0xFF210F02, symbolHint = "🪔"),
        AppThemePalettePreset("fest_holi", "होली (रंगीन उत्सव)", "त्योहार", true, 0xFFFF2A85, 0xFF38BDF8, 0xFFFACC15, 0xFF1C0824, 0xFF0B2340, 0xFF210E2D, 0xFFFFFFFF, 0xFFF5D0FE, 0xFF1C0416, symbolHint = "✦"),
        AppThemePalettePreset("fest_eid", "ईद (हरा और सफ़ेद)", "त्योहार", true, 0xFF34D399, 0xFFF8FAFC, 0xFFFBBF24, 0xFF042117, 0xFF0A3B29, 0xFF072B1E, 0xFFF0FDF4, 0xFFD1FAE5, 0xFF042117, symbolHint = "☽"),
        AppThemePalettePreset("fest_christmas", "क्रिसमस (लाल-हरा + चिह्न)", "त्योहार", true, 0xFFFF6B6B, 0xFF4ADE80, 0xFFFBBF24, 0xFF081C12, 0xFF24090B, 0xFF0F2117, 0xFFFFFFFF, 0xFFE2E8F0, 0xFF1A0505, hasRedGreenPair = true, symbolHint = "★/▲"),
        AppThemePalettePreset("fest_ganesh", "गणेश चतुर्थी (केसरिया-लाल)", "त्योहार", true, 0xFFFF9933, 0xFFFF6B6B, 0xFFFACC15, 0xFF240C04, 0xFF3E1508, 0xFF2E1107, 0xFFFFF7ED, 0xFFFED7AA, 0xFF240C03, symbolHint = "◈"),
        AppThemePalettePreset("fest_independence", "स्वतंत्रता दिवस (तिरंगा)", "त्योहार", true, 0xFFFF9933, 0xFF22C55E, 0xFFFFFFFF, 0xFF071B10, 0xFF331804, 0xFF0D2118, 0xFFFFFFFF, 0xFFE2E8F0, 0xFF1A0D02, hasRedGreenPair = true, symbolHint = "◎"),
        AppThemePalettePreset("season_monsoon", "बरसात (नीला-स्लेटी)", "मौसम", true, 0xFF38BDF8, 0xFF94A3B8, 0xFF2DD4BF, 0xFF0D1B24, 0xFF1B2E3B, 0xFF13242F, 0xFFF0F9FF, 0xFFCBD5E1, 0xFF071824),
        AppThemePalettePreset("season_winter", "सर्दी (बर्फ़ीला सफ़ेद-नीला)", "मौसम", false, 0xFF0369A1, 0xFF0284C7, 0xFF475569, 0xFFF0F9FF, 0xFFE0F2FE, 0xFFFFFFFF, 0xFF0C1E2E, 0xFF3D5A73, 0xFFFFFFFF),
        AppThemePalettePreset("season_spring", "वसंत (पीला और हरा)", "मौसम", false, 0xFF15803D, 0xFFB45309, 0xFF0D9488, 0xFFFEFCE8, 0xFFECFCCB, 0xFFFFFFFF, 0xFF14240B, 0xFF3E5929, 0xFFFFFFFF),
        AppThemePalettePreset("season_autumn", "पतझड़ (भूरा और नारंगी)", "मौसम", true, 0xFFFB923C, 0xFFD97706, 0xFFFCD34D, 0xFF1D1108, 0xFF361F0E, 0xFF26170B, 0xFFFFF7ED, 0xFFEED3B6, 0xFF211004),
        AppThemePalettePreset("reading_paper", "पढ़ने का पीला पेपर मोड", "आराम", false, 0xFF7C4D12, 0xFF9A6A2E, 0xFF5C3A0E, 0xFFFBF3E0, 0xFFF4E6C8, 0xFFFFFBF0, 0xFF2B2112, 0xFF5E4A2C, 0xFFFFFFFF)
    )

    private val byId = PRESETS.associateBy { it.id }

    fun presetById(id: String): AppThemePalettePreset = byId[id] ?: PRESETS.first()

    fun findByQuery(query: String): AppThemePalettePreset? {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        PRESETS.firstOrNull {
            it.id.equals(q, true) || it.nameHindi.lowercase(Locale.ROOT) == q
        }?.let { return it }
        val keywordMatch = when {
            q == "लाल" || q == "red" -> byId["red_deep_night"]
            q == "नीला" || q == "नीली" || q == "blue" -> byId["blue_deep_night"]
            q == "हरा" || q == "हरी" || q == "green" -> byId["green_fresh"]
            q.contains("आसमान") || q.contains("sky") -> byId["blue_sky"]
            q.contains("समुद्र") || q.contains("ocean") -> byId["blue_ocean_calm"]
            q.contains("पुदीन") || q.contains("mint") -> byId["green_mint"]
            q.contains("जंगल") || q.contains("forest") -> byId["green_forest"]
            q.contains("सुनहर") || q.contains("gold") -> byId["yellow_gold"]
            q.contains("पील") || q.contains("yellow") -> byId["yellow_mustard"]
            q.contains("केसरिया") || q.contains("नारंग") || q.contains("orange") -> byId["orange_saffron"]
            q.contains("लैवेंडर") || q.contains("lavender") -> byId["purple_lavender"]
            q.contains("बैंगन") || q.contains("purple") -> byId["purple_royal"]
            q.contains("गुलाब") || q.contains("pink") -> byId["pink_soft"]
            q.contains("amoled") || q.contains("पूरा काला") -> byId["amoled_black"]
            q.contains("अख़बार") || q.contains("newspaper") -> byId["newspaper_bw"]
            q.contains("सफ़ेद") || q.contains("सफेद") || q.contains("white") -> byId["clean_white"]
            q.contains("स्लेटी") || q.contains("grey") || q.contains("gray") -> byId["slate_calm"]
            q.contains("काला") || q.contains("black") -> byId["matte_black"]
            q.contains("दिवाल") || q.contains("diwali") -> byId["fest_diwali"]
            q.contains("होल") || q.contains("holi") -> byId["fest_holi"]
            q.contains("ईद") || q.contains("eid") -> byId["fest_eid"]
            q.contains("क्रिसमस") || q.contains("christmas") -> byId["fest_christmas"]
            q.contains("गणेश") || q.contains("ganesh") -> byId["fest_ganesh"]
            q.contains("तिरंग") || q.contains("independence") -> byId["fest_independence"]
            q.contains("बरसात") || q.contains("monsoon") || q.contains("rain") -> byId["season_monsoon"]
            q.contains("सर्द") || q.contains("winter") -> byId["season_winter"]
            q.contains("वसंत") || q.contains("spring") -> byId["season_spring"]
            q.contains("पतझड़") || q.contains("autumn") -> byId["season_autumn"]
            q.contains("पढ़ने") || q.contains("पेपर") || q.contains("paper") -> byId["reading_paper"]
            q.contains("फ़र्क़") || q.contains("contrast") -> byId["high_contrast"]
            q.contains("लाल") || q.contains("red") -> byId["red_deep_night"]
            q.contains("नील") || q.contains("blue") -> byId["blue_deep_night"]
            q.contains("हर") || q.contains("green") -> byId["green_fresh"]
            else -> null
        }
        return keywordMatch ?: PRESETS.firstOrNull {
            it.nameHindi.lowercase(Locale.ROOT).contains(q)
        }
    }

    /** Relative luminance (WCAG 2.1) for real readability checking. */
    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFFL) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    fun readabilityWarningsHindi(preset: AppThemePalettePreset, hourIst: Int): List<String> = buildList {
        val ratio = contrastRatio(preset.textPrimaryArgb, preset.backgroundArgb)
        if (ratio < MIN_READABLE_CONTRAST) {
            add("लिखावट थोड़ी धुँधली लग सकती है (फ़र्क़ ${String.format(Locale.US, "%.1f", ratio)}:1) — ज़्यादा फ़र्क़ वाली थीम बेहतर रहेगी।")
        }
        if ((hourIst >= 22 || hourIst <= 6) && !preset.isDark) {
            add("रात में यह चमकीली थीम आँखों पर ज़ोर डाल सकती है।")
        }
        if (preset.hasRedGreenPair) {
            add("रंग-अंधता सुरक्षा के लिए इसमें रंग के साथ आकार/निशान (${preset.symbolHint}) भी जुड़े हैं।")
        }
    }

    fun previewAskOnceHindi(preset: AppThemePalettePreset, hourIst: Int): String {
        val warnings = readabilityWarningsHindi(preset, hourIst)
        val warnText = if (warnings.isNotEmpty()) " ${warnings.joinToString(" ")}" else ""
        return "नमूना तैयार है: ${preset.nameHindi}।$warnText क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?"
    }

    fun loadConfig(context: Context): AppThemeStudioConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.APP_THEME_CONFIG_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            AppThemeStudioConfig(
                enabled = o.optBoolean("enabled", false),
                themeId = o.optString("theme_id", "default_pearl").ifBlank { "default_pearl" },
                fontScale = AppFontScale.fromStored(o.optString("font_scale", "NORMAL")),
                boldText = o.optBoolean("bold_text", false),
                shapeStyle = AppShapeStyle.fromStored(o.optString("shape_style", "ROUNDED")),
                readingPaperMode = o.optBoolean("reading_paper", false),
                autoDayNight = o.optBoolean("auto_day_night", false),
                favoriteIds = jsonArrayToSet(o.optJSONArray("favs")),
                lastNonFestivalThemeId = o.optString("last_non_fest", "default_pearl")
            )
        }.getOrDefault(AppThemeStudioConfig())
    }

    fun saveConfig(context: Context, next: AppThemeStudioConfig, pushUndo: Boolean = true) {
        if (pushUndo) {
            val prev = NovaPreferences.getString(context, NovaPreferences.Keys.APP_THEME_CONFIG_JSON, "")
            if (prev.isNotBlank()) {
                val h = (listOf(prev) + loadHistory(context)).take(MAX_HISTORY)
                NovaPreferences.putString(context, NovaPreferences.Keys.APP_THEME_HISTORY_JSON, JSONArray(h).toString())
            }
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.APP_THEME_CONFIG_JSON, toJson(next).toString())
    }

    fun undo(context: Context): AppThemeStudioConfig? {
        val history = loadHistory(context)
        if (history.isEmpty()) return null
        val prev = history.first()
        NovaPreferences.putString(context, NovaPreferences.Keys.APP_THEME_HISTORY_JSON, JSONArray(history.drop(1)).toString())
        NovaPreferences.putString(context, NovaPreferences.Keys.APP_THEME_CONFIG_JSON, prev)
        return loadConfig(context)
    }

    fun resetAll(context: Context): AppThemeStudioConfig {
        val def = AppThemeStudioConfig()
        saveConfig(context, def, pushUndo = true)
        return def
    }

    fun historyCount(context: Context): Int = loadHistory(context).size

    private fun loadHistory(context: Context): List<String> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.APP_THEME_HISTORY_JSON, "[]")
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

    private fun toJson(c: AppThemeStudioConfig): JSONObject = JSONObject()
        .put("enabled", c.enabled)
        .put("theme_id", c.themeId)
        .put("font_scale", c.fontScale.name)
        .put("bold_text", c.boldText)
        .put("shape_style", c.shapeStyle.name)
        .put("reading_paper", c.readingPaperMode)
        .put("auto_day_night", c.autoDayNight)
        .put("favs", JSONArray(c.favoriteIds.toList()))
        .put("last_non_fest", c.lastNonFestivalThemeId)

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
