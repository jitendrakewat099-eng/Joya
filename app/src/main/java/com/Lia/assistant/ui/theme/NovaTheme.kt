package com.Lia.assistant.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.Lia.assistant.data.ThemeMode

val LocalNovaColors = staticCompositionLocalOf { DarkNovaColors }
val LocalNovaReducedMotion = staticCompositionLocalOf { false }
val LocalBottomBarInset = staticCompositionLocalOf { 0.dp }

object NovaTheme {
    val colors: NovaColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalNovaColors.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalNovaReducedMotion.current
}

@Composable
fun NovaTheme(
    mode: ThemeMode = ThemeMode.DARK,
    reducedMotion: Boolean = false,
    appThemeConfig: com.Lia.assistant.core.AppThemeStudioConfig = com.Lia.assistant.core.AppThemeStudioConfig(),
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectivePreset = when {
        appThemeConfig.readingPaperMode ->
            com.Lia.assistant.core.AppThemeStudioStore.presetById("reading_paper")
        appThemeConfig.enabled ->
            com.Lia.assistant.core.AppThemeStudioStore.presetById(appThemeConfig.themeId)
        else -> null
    }
    val useDark = when {
        effectivePreset != null -> effectivePreset.isDark
        mode == ThemeMode.DARK -> true
        mode == ThemeMode.LIGHT -> false
        else -> systemDark
    }
    val baseColors = if (useDark) DarkNovaColors else LightNovaColors
    val novaColors = if (effectivePreset == null) {
        baseColors
    } else {
        val bg = androidx.compose.ui.graphics.Color(effectivePreset.backgroundArgb)
        val top = androidx.compose.ui.graphics.Color(effectivePreset.bgTopArgb)
        val surf = androidx.compose.ui.graphics.Color(effectivePreset.surfaceArgb)
        val pri = androidx.compose.ui.graphics.Color(effectivePreset.primaryArgb)
        val sec = androidx.compose.ui.graphics.Color(effectivePreset.secondaryArgb)
        val acc = androidx.compose.ui.graphics.Color(effectivePreset.accentArgb)
        val txt1 = androidx.compose.ui.graphics.Color(effectivePreset.textPrimaryArgb)
        val txt2 = androidx.compose.ui.graphics.Color(effectivePreset.textSecondaryArgb)
        val onPri = androidx.compose.ui.graphics.Color(effectivePreset.onPrimaryArgb)
        val distinctErr = androidx.compose.ui.graphics.Color(effectivePreset.warningDistinctRedArgb)
        baseColors.copy(
            isDark = effectivePreset.isDark,
            background = bg,
            backgroundGradientTop = top,
            surface = surf,
            surfaceGlass = surf.copy(alpha = if (effectivePreset.isDark) 0.84f else 0.90f),
            surfaceBorder = txt1.copy(alpha = if (effectivePreset.isDark) 0.20f else 0.14f),
            surfaceRaised = surf,
            accent = pri,
            accentSecondary = sec,
            accentGlow = pri.copy(alpha = 0.36f),
            onAccent = onPri,
            textPrimary = txt1,
            textSecondary = txt2,
            textTertiary = txt2.copy(alpha = 0.72f),
            error = distinctErr,
            lagoon = sec,
            lotus = acc,
            userBubble = pri.copy(alpha = if (effectivePreset.isDark) 0.24f else 0.16f),
            assistantBubble = surf.copy(alpha = 0.92f)
        )
    }

    val scale = appThemeConfig.fontScale.multiplier
    val bold = appThemeConfig.boldText
    val baseTypo = NovaTypography
    val scaledTypo = if (scale == 1.0f && !bold) {
        baseTypo
    } else {
        fun androidx.compose.ui.text.TextStyle.adapt() = copy(
            fontSize = fontSize * scale,
            lineHeight = lineHeight * scale,
            fontWeight = if (bold && fontWeight != null) androidx.compose.ui.text.font.FontWeight.Bold else fontWeight
        )
        baseTypo.copy(
            displayLarge = baseTypo.displayLarge.adapt(),
            displayMedium = baseTypo.displayMedium.adapt(),
            headlineMedium = baseTypo.headlineMedium.adapt(),
            titleLarge = baseTypo.titleLarge.adapt(),
            titleMedium = baseTypo.titleMedium.adapt(),
            titleSmall = baseTypo.titleSmall.adapt(),
            bodyLarge = baseTypo.bodyLarge.adapt(),
            bodyMedium = baseTypo.bodyMedium.adapt(),
            bodySmall = baseTypo.bodySmall.adapt(),
            labelLarge = baseTypo.labelLarge.adapt(),
            labelMedium = baseTypo.labelMedium.adapt(),
            labelSmall = baseTypo.labelSmall.adapt()
        )
    }

    val r = appThemeConfig.shapeStyle.cornerDp
    val dynamicShapes = NovaShapes.copy(
        small = androidx.compose.foundation.shape.RoundedCornerShape((r * 0.6f).dp),
        medium = androidx.compose.foundation.shape.RoundedCornerShape(r.dp),
        large = androidx.compose.foundation.shape.RoundedCornerShape((r * 1.25f).dp)
    )

    val materialScheme = if (useDark) {
        darkColorScheme(
            primary = novaColors.accent,
            onPrimary = novaColors.onAccent,
            secondary = novaColors.lagoon,
            tertiary = novaColors.lotus,
            background = novaColors.background,
            onBackground = novaColors.textPrimary,
            surface = novaColors.surface,
            onSurface = novaColors.textPrimary,
            surfaceVariant = novaColors.surfaceRaised,
            onSurfaceVariant = novaColors.textSecondary,
            error = novaColors.error,
            outline = novaColors.surfaceBorder
        )
    } else {
        lightColorScheme(
            primary = novaColors.accent,
            onPrimary = novaColors.onAccent,
            secondary = novaColors.lagoon,
            tertiary = novaColors.lotus,
            background = novaColors.background,
            onBackground = novaColors.textPrimary,
            surface = novaColors.surface,
            onSurface = novaColors.textPrimary,
            surfaceVariant = novaColors.surfaceRaised,
            onSurfaceVariant = novaColors.textSecondary,
            error = novaColors.error,
            outline = novaColors.surfaceBorder
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalNovaColors provides novaColors,
        LocalNovaReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = scaledTypo,
            shapes = dynamicShapes,
            content = content
        )
    }
}
