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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Lia.assistant.core.AppFontScale
import com.Lia.assistant.core.AppShapeStyle
import com.Lia.assistant.core.AppThemePalettePreset
import com.Lia.assistant.core.AppThemeStudioStore
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import java.time.ZonedDateTime
import java.util.Locale

@Composable
fun AppThemeStudioSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val config = appState.appThemeConfig

    var selectedCategory by remember { mutableStateOf("सभी") }
    var stagedPreset by remember { mutableStateOf<AppThemePalettePreset?>(null) }

    val effectiveId = if (config.readingPaperMode) "reading_paper" else config.themeId
    val previewPreset = remember(effectiveId, stagedPreset) {
        stagedPreset ?: AppThemeStudioStore.presetById(effectiveId)
    }
    val hourIst = remember {
        runCatching { ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour }.getOrDefault(12)
    }
    val contrastValue = remember(previewPreset.id) {
        AppThemeStudioStore.contrastRatio(previewPreset.textPrimaryArgb, previewPreset.backgroundArgb)
    }
    val contrastLabel = remember(contrastValue) {
        String.format(Locale.US, "%.1f:1", contrastValue)
    }
    val warnings = remember(previewPreset.id, hourIst) {
        AppThemeStudioStore.readabilityWarningsHindi(previewPreset, hourIst)
    }

    val categories = remember {
        listOf("सभी", "पसंदीदा") + AppThemeStudioStore.PRESETS.map { it.categoryHindi }.distinct()
    }
    val filteredPresets = remember(selectedCategory, config.favoriteIds) {
        when (selectedCategory) {
            "सभी" -> AppThemeStudioStore.PRESETS
            "पसंदीदा" -> AppThemeStudioStore.PRESETS.filter { it.id in config.favoriteIds }
            else -> AppThemeStudioStore.PRESETS.filter { it.categoryHindi == selectedCategory }
        }
    }

    val radius = config.shapeStyle.cornerDp.dp
    val isFav = previewPreset.id in config.favoriteIds
    val hasHistory = AppThemeStudioStore.historyCount(context) > 0

    NovaSectionHeader("ऐप का रंग-रूप और थीम स्टूडियो")
    NovaGlassCard(elevation = 6.dp) {
        // Live mini preview card
        val bgTop = Color(previewPreset.bgTopArgb)
        val bgBot = Color(previewPreset.backgroundArgb)
        val surface = Color(previewPreset.surfaceArgb)
        val primary = Color(previewPreset.primaryArgb)
        val secondary = Color(previewPreset.secondaryArgb)
        val accent = Color(previewPreset.accentArgb)
        val onPrimary = Color(previewPreset.onPrimaryArgb)
        val txtPrimary = Color(previewPreset.textPrimaryArgb)
        val txtSecondary = Color(previewPreset.textSecondaryArgb)
        val warningRed = Color(previewPreset.warningDistinctRedArgb)
        val previewWeight = if (config.boldText) FontWeight.Bold else FontWeight.Medium
        val titleSp = (15f * config.fontScale.multiplier).sp
        val bodySp = (12f * config.fontScale.multiplier).sp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(radius))
                .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
                .border(1.5.dp, primary.copy(alpha = 0.7f), RoundedCornerShape(radius))
                .padding(NovaSpacing.md)
                .testTag("app_theme_live_preview")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            if (previewPreset.symbolHint.isNotEmpty()) append("${previewPreset.symbolHint} ")
                            append(previewPreset.nameHindi)
                            if (stagedPreset != null) append(" (नमूना)")
                        },
                        fontSize = titleSp,
                        fontWeight = previewWeight,
                        color = txtPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(surface)
                            .border(1.dp, secondary.copy(alpha = 0.7f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "फ़र्क़ $contrastLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "नमस्ते जितेंद्र जी, यह आपके ऐप के अंदर के रंग, अक्षर और कोनों का लाइव नमूना है।",
                    fontSize = bodySp,
                    fontWeight = if (config.boldText) FontWeight.SemiBold else FontWeight.Normal,
                    color = txtSecondary
                )

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(radius))
                            .background(primary)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("मुख्य बटन", fontSize = bodySp, fontWeight = FontWeight.SemiBold, color = onPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(radius))
                            .background(surface)
                            .border(1.dp, secondary, RoundedCornerShape(radius))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("द्वितीय", fontSize = bodySp, color = secondary)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(radius))
                            .background(accent.copy(alpha = 0.2f))
                            .border(1.dp, accent, RoundedCornerShape(radius))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("ख़ास", fontSize = bodySp, color = txtPrimary)
                    }
                }

                // Always-distinct warning cue (never blends into red themes!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "सुरक्षा चेतावनी हमेशा अलग दिखती है",
                        tint = warningRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (previewPreset.hasRedGreenPair) {
                            "सुरक्षा चेतावनी अलग रंग में · चिह्न: ${previewPreset.symbolHint}"
                        } else {
                            "सुरक्षा और त्रुटि चेतावनी हमेशा अलग रंग में साफ़ रहती है"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = warningRed
                    )
                }
            }
        }

        // Single preview confirmation prompt ("क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?")
        stagedPreset?.let { preview ->
            Spacer(Modifier.height(NovaSpacing.sm))
            Text(
                text = AppThemeStudioStore.previewAskOnceHindi(preview, hourIst),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.testTag("app_theme_confirm_prompt")
            )
            Spacer(Modifier.height(NovaSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                NovaButton(
                    text = "हाँ, लगाएँ",
                    style = NovaButtonStyle.PRIMARY,
                    onClick = {
                        val isFest = preview.categoryHindi == "त्योहार"
                        appState.applyAppThemeConfig(
                            config.copy(
                                enabled = true,
                                themeId = preview.id,
                                readingPaperMode = preview.id == "reading_paper",
                                lastNonFestivalThemeId = if (isFest) config.lastNonFestivalThemeId else preview.id
                            ),
                            pushUndo = true
                        )
                        stagedPreset = null
                    },
                    testTag = "app_theme_yes_button"
                )
                NovaButton(
                    text = "नहीं",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = { stagedPreset = null },
                    testTag = "app_theme_no_button"
                )
            }
        } ?: run {
            if (warnings.isNotEmpty()) {
                Spacer(Modifier.height(NovaSpacing.xs))
                Text(
                    text = warnings.joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning
                )
            }
        }

        // Undo / Reset / Favorite row
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            if (hasHistory || config.enabled) {
                NovaButton(
                    text = "पहले जैसा करो",
                    icon = Icons.AutoMirrored.Filled.Undo,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        appState.undoAppTheme()
                        stagedPreset = null
                    },
                    testTag = "app_theme_undo_button"
                )
            }
            NovaButton(
                text = "रीसेट",
                icon = Icons.Default.RestartAlt,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    appState.resetAppTheme()
                    stagedPreset = null
                },
                testTag = "app_theme_reset_button"
            )
            IconButton(
                onClick = {
                    val id = previewPreset.id
                    val nextFavs = if (id in config.favoriteIds) config.favoriteIds - id else config.favoriteIds + id
                    appState.applyAppThemeConfig(config.copy(favoriteIds = nextFavs), pushUndo = false)
                },
                modifier = Modifier.testTag("app_theme_favorite_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = if (isFav) "पसंदीदा से हटाएँ" else "पसंदीदा में जोड़ें",
                    tint = if (isFav) colors.accent else colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Category filter chips
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "श्रेणी चुनें (टैप करने पर पहले नमूना दिखेगा)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    modifier = Modifier.testTag("app_theme_cat_$cat")
                )
            }
        }

        // Theme chips
        if (filteredPresets.isEmpty()) {
            Text(
                text = "अभी कोई पसंदीदा थीम नहीं जोड़ी गई है — दिल वाले बटन से जोड़ें।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                filteredPresets.forEach { preset ->
                    FilterChip(
                        selected = preset.id == previewPreset.id,
                        onClick = { stagedPreset = preset },
                        leadingIcon = {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.primaryArgb))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.secondaryArgb))
                                )
                            }
                        },
                        label = {
                            val prefix = if (preset.symbolHint.isNotEmpty()) "${preset.symbolHint} " else ""
                            Text("$prefix${preset.nameHindi}")
                        },
                        modifier = Modifier.testTag("app_theme_chip_${preset.id}")
                    )
                }
            }
        }

        // Font scale chips
        Spacer(Modifier.height(NovaSpacing.xs))
        Text("अक्षरों का आकार", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            AppFontScale.entries.forEach { scale ->
                FilterChip(
                    selected = config.fontScale == scale,
                    onClick = { appState.applyAppThemeConfig(config.copy(enabled = true, fontScale = scale)) },
                    label = { Text(scale.labelHindi) },
                    modifier = Modifier.testTag("app_font_scale_${scale.name.lowercase()}")
                )
            }
        }

        // Card / button shape chips
        Spacer(Modifier.height(NovaSpacing.xs))
        Text("बटन और कार्ड का आकार", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            AppShapeStyle.entries.forEach { shape ->
                FilterChip(
                    selected = config.shapeStyle == shape,
                    onClick = { appState.applyAppThemeConfig(config.copy(enabled = true, shapeStyle = shape)) },
                    label = { Text(shape.labelHindi) },
                    modifier = Modifier.testTag("app_shape_style_${shape.name.lowercase()}")
                )
            }
        }

        // Toggles
        NovaSettingsRow(
            icon = Icons.Default.FormatBold,
            title = "मोटे अक्षर (Bold)",
            subtitle = "पढ़ने में और साफ़ दिखेगा",
            checked = config.boldText,
            onCheckedChange = { appState.applyAppThemeConfig(config.copy(enabled = true, boldText = it)) }
        )
        NovaSettingsRow(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = "पढ़ने का पीला पेपर मोड",
            subtitle = "लंबे समय पढ़ने पर आँखों को आराम देगा",
            checked = config.readingPaperMode,
            onCheckedChange = { appState.applyAppThemeConfig(config.copy(readingPaperMode = it)) }
        )
        NovaSettingsRow(
            icon = Icons.Default.NightlightRound,
            title = "दिन-रात की सलाह याद रखें",
            subtitle = "रात (22:00–06:00) में चमकीली थीम पर हल्की चेतावनी देगा",
            checked = config.autoDayNight,
            onCheckedChange = { appState.applyAppThemeConfig(config.copy(autoDayNight = it), pushUndo = false) }
        )
        NovaSettingsRow(
            icon = Icons.Default.Animation,
            title = "कम एनिमेशन (बैटरी बचत)",
            subtitle = "चमकते प्रभाव और गतिविधि कम रखें",
            checked = appState.reducedMotion,
            onCheckedChange = { appState.applyReducedMotion(it) }
        )

        // Honest limits note
        Text(
            text = "सीमा सूचना: ऐप के अंदर के रंग, अक्षर, मोटाई, कार्ड का आकार और पेपर मोड तुरंत बदलते हैं। फ़ोन की रिंगटोन, सिस्टम वॉलपेपर और होम स्क्रीन लॉन्चर ग्रिड बदलने के लिए फ़ोन की सेटिंग की अनुमति लगती है। सुरक्षा चेतावनियाँ कभी नहीं छिपतीं और किसी बैंक या कंपनी की नक़ली थीम नहीं बनाई जाती।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }
}
