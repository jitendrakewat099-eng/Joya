package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import kotlin.math.abs

@Composable
fun OrbStyleScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val styles = NovaOrbStyle.entries
    var previewState by remember { mutableStateOf(NovaOrbState.IDLE) }

    val pagerState = rememberPagerState(
        initialPage = styles.indexOf(appState.orbStyle).coerceAtLeast(0),
        pageCount = { styles.size }
    )

    LaunchedEffect(pagerState.currentPage) {
        appState.applyOrbStyle(styles[pagerState.currentPage])
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.lagoon)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NovaTopBar(title = "Orb Style", onBack = onBack)

        Spacer(Modifier.height(NovaSpacing.lg))

        // Large live preview orb
        LiaOrb3D(
            state = previewState,
            size = 210.dp,
            amplitude = if (previewState == NovaOrbState.SPEAKING) 0.52f else 0.12f,
            style = appState.orbStyle,
            assistantName = appState.assistantName
        )

        Spacer(Modifier.height(NovaSpacing.md))

        // State toggle chips
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            listOf(NovaOrbState.IDLE, NovaOrbState.LISTENING, NovaOrbState.SPEAKING).forEach { st ->
                val selected = previewState == st
                FilterChip(
                    selected = selected,
                    onClick = { previewState = st },
                    label = { Text(st.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accent.copy(alpha = 0.24f),
                        selectedLabelColor = colors.accent,
                        labelColor = colors.textSecondary
                    )
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.xl))

        // Coverflow carousel of 7 styles
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 72.dp),
            pageSpacing = NovaSpacing.md,
            modifier = Modifier.fillMaxWidth().height(210.dp)
        ) { idx ->
            val style = styles[idx]
            val pageOffset = (pagerState.currentPage - idx) + pagerState.currentPageOffsetFraction
            val absOff = abs(pageOffset).coerceIn(0f, 1f)

            NovaGlassCard(
                borderColor = if (absOff < 0.2f) colors.accent else colors.surfaceBorder,
                elevation = if (absOff < 0.2f) 10.dp else 4.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!reducedMotion) {
                            rotationY = (pageOffset * -35f).coerceIn(-35f, 35f)
                            val s = 1f - absOff * 0.14f
                            scaleX = s
                            scaleY = s
                            cameraDistance = 12f * density
                        }
                    },
                onClick = { appState.applyOrbStyle(style) }
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    LiaOrb3D(
                        state = NovaOrbState.IDLE,
                        size = 86.dp,
                        style = style,
                        assistantName = appState.assistantName
                    )
                    Spacer(Modifier.height(NovaSpacing.md))
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (absOff < 0.2f) colors.accent else colors.textPrimary
                    )
                    Text(
                        text = style.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
