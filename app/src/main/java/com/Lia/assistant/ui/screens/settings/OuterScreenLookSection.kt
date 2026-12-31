package com.Lia.assistant.ui.screens.settings

import android.app.WallpaperManager
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import android.widget.Toast
import com.Lia.assistant.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.OuterCardShape
import com.Lia.assistant.core.OuterClockSize
import com.Lia.assistant.core.OuterClockStyle
import com.Lia.assistant.core.OuterScreenAppearanceStore
import com.Lia.assistant.core.OuterScreenConfig
import com.Lia.assistant.core.OuterThemePreset
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OuterScreenLookSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var config by remember { mutableStateOf(OuterScreenAppearanceStore.loadConfig(context)) }
    var stagedPreset by remember { mutableStateOf<OuterThemePreset?>(null) }
    var recentThemeIds by remember { mutableStateOf(listOf(config.themeId)) }
    var rotateSeed by remember { mutableIntStateOf(0) }
    var showTenSecUndo by remember { mutableStateOf(false) }

    val activePreset = remember(config.themeId, stagedPreset) {
        stagedPreset ?: OuterScreenAppearanceStore.presetById(config.themeId)
    }

    fun applyConfig(next: OuterScreenConfig, pushUndo: Boolean = true) {
        config = next
        OuterScreenAppearanceStore.saveConfig(context, next, pushUndoHistory = pushUndo)
    }

    // Automatic 5–10 second non-repeating theme rotation (runs without asking every turn once enabled)
    LaunchedEffect(config.autoRotateEnabled, config.autoRotateIntervalSec, config.autoRotatePauseNight) {
        if (!config.autoRotateEnabled) return@LaunchedEffect
        val intervalMs = config.autoRotateIntervalSec.coerceIn(5, 86_400) * 1_000L
        while (config.autoRotateEnabled) {
            delay(intervalMs)
            val hour = runCatching { ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour }.getOrDefault(12)
            val isNight = hour >= 22 || hour <= 6
            if (config.autoRotatePauseNight && isNight) continue
            val bm = context.getSystemService(BatteryManager::class.java)
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            val nextPreset = OuterScreenAppearanceStore.pickNextAutoRotateTheme(
                currentId = config.themeId,
                recentIds = recentThemeIds,
                favorites = config.favoriteThemeIds,
                disliked = config.dislikedThemeIds,
                lowBattery = pct in 1..15,
                seedIndex = rotateSeed++
            )
            recentThemeIds = (listOf(nextPreset.id) + recentThemeIds).take(5)
            applyConfig(config.copy(themeId = nextPreset.id), pushUndo = true)
            showTenSecUndo = true
        }
    }

    LaunchedEffect(showTenSecUndo, config.themeId) {
        if (showTenSecUndo) {
            delay(10_000L)
            showTenSecUndo = false
        }
    }

    val hourIst = remember { runCatching { ZonedDateTime.now(IstTimeHelper.IST_ZONE).hour }.getOrDefault(12) }
    val timeLabel = remember(config.clock24Hour, config.showSeconds) {
        val now = runCatching { ZonedDateTime.now(IstTimeHelper.IST_ZONE) }.getOrNull()
        val h = if (now == null) 9 else if (config.clock24Hour) now.hour else ((now.hour % 12).let { if (it == 0) 12 else it })
        val m = now?.minute ?: 42
        val s = now?.second ?: 15
        val base = String.format(java.util.Locale.US, "%02d:%02d", h, m)
        if (config.showSeconds) "$base:${String.format(java.util.Locale.US, "%02d", s)}" else base
    }

    NovaSectionHeader("बाहरी स्क्रीन का रंग-रूप (लॉक, AOD, विजेट)")
    NovaGlassCard(elevation = 6.dp) {
        // Live mini outer-screen preview (status bar + clock + private notif + emergency button)
        val topColor = Color(activePreset.bgTopArgb)
        val botColor = Color(activePreset.bgBottomArgb)
        val accentColor = Color(activePreset.accentArgb)
        val txtColor = Color(activePreset.textArgb)
        val cardRadius = if (config.cardShape == OuterCardShape.ROUNDED) 14.dp else 4.dp
        val clockSp = when {
            config.seniorLargeMode -> 42.sp
            config.clockSize == OuterClockSize.LARGE -> 38.sp
            config.clockSize == OuterClockSize.SMALL -> 24.sp
            else -> 32.sp
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(topColor, botColor)))
                .border(1.5.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                .padding(NovaSpacing.md)
                .testTag("outer_screen_live_preview")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
            ) {
                // Status bar preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (config.statusBarShowNetworkSpeed) "4G · 1.2 MB/s" else "Joya · 4G",
                        style = MaterialTheme.typography.labelSmall,
                        color = txtColor.copy(alpha = 0.85f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (config.statusBarShowAlarmSilentIcons) {
                            Icon(Icons.Default.Alarm, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
                        }
                        if (config.showBatteryPct) {
                            Text("84%", style = MaterialTheme.typography.labelSmall, color = txtColor.copy(alpha = 0.9f))
                        }
                        Icon(Icons.Default.BatteryStd, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Clock preview (Digital / Analog / Two-line Stacked)
                when (config.clockStyle) {
                    OuterClockStyle.ANALOG -> AnalogClockPreview(accent = accentColor, tick = txtColor, sizeDp = 64.dp)
                    OuterClockStyle.STACKED -> {
                        val parts = timeLabel.split(":")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(parts.getOrElse(0) { "09" }, fontSize = clockSp, fontWeight = if (config.clockBold) FontWeight.Bold else FontWeight.Light, color = txtColor)
                            Text(parts.getOrElse(1) { "42" }, fontSize = clockSp, fontWeight = if (config.clockBold) FontWeight.Bold else FontWeight.Light, color = accentColor)
                        }
                    }
                    OuterClockStyle.DIGITAL -> {
                        Text(
                            text = timeLabel,
                            fontSize = clockSp,
                            fontWeight = if (config.clockBold) FontWeight.Bold else FontWeight.Light,
                            color = txtColor
                        )
                    }
                }

                if (config.showHindiDate) {
                    Text(
                        text = "शुक्रवार, 25 दिसंबर${if (config.showNextAlarm) " · अलार्म 6:00 AM" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = txtColor.copy(alpha = 0.82f)
                    )
                }

                // Notification card preview (privacy-safe)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(cardRadius))
                        .background(txtColor.copy(alpha = if (config.cardTranslucent) 0.14f else 0.24f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (config.hideMessageBodyOnLock) "WhatsApp · नया संदेश (अनलॉक करके पढ़ें)"
                        else "WhatsApp · नमस्ते जितेंद्र जी",
                        style = MaterialTheme.typography.labelSmall,
                        color = txtColor
                    )
                }

                // Always-visible emergency call cue (never hidden by theme!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activePreset.nameHindi}${if (stagedPreset != null) " (नमूना)" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Call, contentDescription = "Emergency button always visible", tint = txtColor, modifier = Modifier.size(13.dp))
                        Text("आपातकालीन", style = MaterialTheme.typography.labelSmall, color = txtColor.copy(alpha = 0.9f))
                    }
                }
            }
        }

        // Single preview confirmation prompt ("क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?")
        stagedPreset?.let { preview ->
            Spacer(Modifier.height(NovaSpacing.sm))
            Text(
                text = OuterScreenAppearanceStore.previewQuestionHindi(
                    preview,
                    OuterScreenAppearanceStore.isTooBrightForNight(preview, hourIst)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.testTag("outer_preview_confirm_prompt")
            )
            Spacer(Modifier.height(NovaSpacing.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                NovaButton(
                    text = "हाँ, लगाएँ",
                    style = NovaButtonStyle.PRIMARY,
                    onClick = {
                        applyConfig(config.copy(themeId = preview.id), pushUndo = true)
                        recentThemeIds = (listOf(preview.id) + recentThemeIds).take(5)
                        stagedPreset = null
                        showTenSecUndo = true
                    },
                    testTag = "outer_preview_yes_button"
                )
                NovaButton(
                    text = "नहीं",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = { stagedPreset = null },
                    testTag = "outer_preview_no_button"
                )
            }
        }

        // Instant Undo ("पहले जैसा करो")
        if (showTenSecUndo || OuterScreenAppearanceStore.historyCount(context) > 0) {
            Spacer(Modifier.height(NovaSpacing.xs))
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NovaButton(
                    text = "पहले जैसा करो",
                    icon = Icons.AutoMirrored.Filled.Undo,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val restored = OuterScreenAppearanceStore.undoLast(context)
                            ?: OuterScreenAppearanceStore.resetToDefault(context)
                        config = restored
                        stagedPreset = null
                        showTenSecUndo = false
                    },
                    testTag = "outer_undo_button"
                )
                IconButton(
                    onClick = {
                        val id = activePreset.id
                        val nextFavs = if (id in config.favoriteThemeIds) config.favoriteThemeIds - id
                        else config.favoriteThemeIds + id
                        applyConfig(config.copy(favoriteThemeIds = nextFavs), pushUndo = false)
                    },
                    modifier = Modifier.testTag("outer_fav_theme_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Favorite theme",
                        tint = if (activePreset.id in config.favoriteThemeIds) colors.accent else colors.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "थीम चुनें (टैप करने पर पहले नमूना दिखेगा)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp)
        ) {
            OuterScreenAppearanceStore.PRESETS.forEach { preset ->
                val isSelected = preset.id == activePreset.id
                FilterChip(
                    selected = isSelected,
                    onClick = { stagedPreset = preset },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(preset.accentArgb))
                        )
                    },
                    label = { Text(preset.nameHindi) },
                    modifier = Modifier.testTag("outer_theme_chip_${preset.id}")
                )
            }
        }

        // 5–10 second automatic non-repeating rotation
        NovaSettingsRow(
            icon = Icons.Default.AutoAwesome,
            title = "हर 5–10 सेकंड में अपने आप रंग बदलें",
            subtitle = "एक बार चालू करने के बाद बिना पूछे नई थीम लगती रहेगी (पिछली 5 दोहराई नहीं जाएँगी)",
            checked = config.autoRotateEnabled,
            onCheckedChange = { applyConfig(config.copy(autoRotateEnabled = it), pushUndo = true) }
        )
        if (config.autoRotateEnabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                listOf(5, 7, 10, 60).forEach { sec ->
                    FilterChip(
                        selected = config.autoRotateIntervalSec == sec,
                        onClick = { applyConfig(config.copy(autoRotateIntervalSec = sec), pushUndo = false) },
                        label = { Text(if (sec < 60) "$sec सेकंड" else "1 मिनट") },
                        modifier = Modifier.testTag("outer_rotate_${sec}s_chip")
                    )
                }
            }
        }

        // Clock style & layout chips
        Spacer(Modifier.height(NovaSpacing.xs))
        Text("घड़ी और कार्ड का रूप", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            OuterClockStyle.entries.forEach { st ->
                FilterChip(
                    selected = config.clockStyle == st,
                    onClick = { applyConfig(config.copy(clockStyle = st)) },
                    label = { Text(st.labelHindi) }
                )
            }
            OuterClockSize.entries.forEach { sz ->
                FilterChip(
                    selected = config.clockSize == sz,
                    onClick = { applyConfig(config.copy(clockSize = sz)) },
                    label = { Text(sz.labelHindi) }
                )
            }
            OuterCardShape.entries.forEach { sh ->
                FilterChip(
                    selected = config.cardShape == sh,
                    onClick = { applyConfig(config.copy(cardShape = sh)) },
                    label = { Text(sh.labelHindi) }
                )
            }
        }

        NovaSettingsRow(
            icon = Icons.Default.VisibilityOff,
            title = "लॉक स्क्रीन पर संदेश का पूरा पाठ छिपाएँ",
            subtitle = "निजी संदेश और OTP केवल अनलॉक करने पर ही पूरे दिखेंगे",
            checked = config.hideMessageBodyOnLock,
            onCheckedChange = { applyConfig(config.copy(hideMessageBodyOnLock = it)) }
        )
        NovaSettingsRow(
            icon = Icons.Default.Palette,
            title = "बुज़ुर्गों के लिए बड़ी और साफ़ स्क्रीन",
            subtitle = "बड़े अक्षर, मोटी घड़ी और ज़्यादा रंग-फ़र्क़",
            checked = config.seniorLargeMode,
            onCheckedChange = { applyConfig(config.copy(seniorLargeMode = it)) }
        )

        // One-tap apply owner photo to Android Home & Lock screen wallpaper
        Spacer(Modifier.height(NovaSpacing.xs))
        NovaButton(
            text = "मेरी फ़ोटो बाहर स्क्रीन (Wallpaper) पर लगाओ",
            icon = Icons.Default.Wallpaper,
            style = NovaButtonStyle.PRIMARY,
            onClick = {
                val ok = runCatching {
                    val wm = WallpaperManager.getInstance(context)
                    wm.setResource(
                        R.drawable.owner_jitendra,
                        WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    )
                }.isSuccess
                Toast.makeText(
                    context,
                    if (ok) "बॉस, आपकी फ़ोटो बाहर स्क्रीन (Home + Lock) पर लग गई!" else "वॉलपेपर सेट नहीं हो पाया, नीचे Wallpaper बटन से लगाएँ।",
                    Toast.LENGTH_SHORT
                ).show()
            },
            modifier = Modifier.fillMaxWidth(),
            testTag = "apply_owner_wallpaper_button"
        )

        // Direct Android OS Display / Wallpaper shortcuts
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            NovaButton(
                text = "Display",
                icon = Icons.Default.Settings,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                testTag = "open_android_display_settings"
            )
            NovaButton(
                text = "Wallpaper",
                icon = Icons.Default.Wallpaper,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                testTag = "open_android_wallpaper_picker"
            )
        }

        Text(
            text = "सीमा सूचना: यह स्टूडियो जोया के लाइव एज-ग्लो, थीम प्रीव्यू और इन-ऐप रूप को तुरंत बदलता है। Android की असली सिस्टम लॉक स्क्रीन, स्टेटस बार और क्विक सेटिंग्स के लिए ऊपर से फ़ोन की सेटिंग खोलनी पड़ती है; आपातकालीन कॉल और सिस्टम सुरक्षा चेतावनियाँ थीम से कभी नहीं छिपतीं।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }
}

@Composable
private fun AnalogClockPreview(accent: Color, tick: Color, sizeDp: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(sizeDp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = accent.copy(alpha = 0.85f), radius = r - 2f, center = c, style = Stroke(width = 3f))
        for (i in 0 until 12) {
            val angle = Math.toRadians((i * 30 - 90).toDouble())
            val sx = c.x + (r - 10f) * cos(angle).toFloat()
            val sy = c.y + (r - 10f) * sin(angle).toFloat()
            val ex = c.x + (r - 4f) * cos(angle).toFloat()
            val ey = c.y + (r - 4f) * sin(angle).toFloat()
            drawLine(tick.copy(alpha = 0.7f), Offset(sx, sy), Offset(ex, ey), strokeWidth = 2f)
        }
        drawLine(tick, c, Offset(c.x + r * 0.42f, c.y - r * 0.25f), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(accent, c, Offset(c.x, c.y - r * 0.65f), strokeWidth = 3f, cap = StrokeCap.Round)
        drawCircle(accent, radius = 4f, center = c)
    }
}
