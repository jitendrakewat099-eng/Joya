package com.Lia.assistant.ui.screens.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.ClipboardAction
import com.Lia.assistant.core.ClipboardIntelHelper
import com.Lia.assistant.core.DeviceTelemetry
import com.Lia.assistant.core.DeviceTelemetrySnapshot
import com.Lia.assistant.core.MemoryEntry
import com.Lia.assistant.core.ResearchStage
import com.Lia.assistant.core.ResearchState
import com.Lia.assistant.core.RoutineEntry
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HudTabContent(
    telemetry: DeviceTelemetrySnapshot,
    briefingText: String,
    onRefreshTelemetry: () -> Unit,
    onRunPromptInChat: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NovaSectionHeader("Live Telemetry")
            IconButton(
                onClick = onRefreshTelemetry,
                modifier = Modifier.testTag("cmd_refresh_telemetry")
            ) {
                Icon(Icons.Default.Refresh, "Refresh telemetry", tint = colors.accent)
            }
        }

        NovaGlassCard(elevation = 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TelemetryArcGauge(
                    label = "RAM",
                    valueText = "${(telemetry.ramPercent * 100).toInt()}%",
                    subText = if (telemetry.ramUsedMb >= 1024L) {
                        String.format(java.util.Locale.US, "%.1fG", telemetry.ramUsedMb / 1024f)
                    } else {
                        "${telemetry.ramUsedMb}M"
                    },
                    fraction = telemetry.ramPercent,
                    color = colors.lagoon
                )
                TelemetryArcGauge(
                    label = "Storage",
                    valueText = "${(telemetry.storagePercent * 100).toInt()}%",
                    subText = DeviceTelemetry.formatGb(telemetry.storageUsedGb),
                    fraction = telemetry.storagePercent,
                    color = colors.accent
                )
                TelemetryArcGauge(
                    label = "Battery",
                    valueText = "${telemetry.batteryPercent}%",
                    subText = if (telemetry.isCharging) "Charging" else "${telemetry.batteryTempC.toInt()}°C",
                    fraction = telemetry.batteryPercent / 100f,
                    color = if (telemetry.batteryPercent <= 20) colors.error else colors.success
                )
            }
            Spacer(Modifier.height(NovaSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${telemetry.networkLabel} · ${telemetry.signalBars}/4 bars",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Text(
                    text = "Uptime ${telemetry.uptimeLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textTertiary
                )
            }
        }

        NovaSectionHeader("Opening Briefing")
        NovaGlassCard(elevation = 6.dp) {
            Text(
                text = briefingText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(NovaSpacing.md))
            NovaButton(
                text = "Start Briefing in Chat",
                onClick = {
                    onRunPromptInChat(
                        "Give me a crisp morning briefing based on this device snapshot:\n$briefingText"
                    )
                },
                icon = Icons.Default.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
                testTag = "cmd_run_briefing_button"
            )
        }

        NovaSectionHeader("Clipboard Intelligence")
        NovaGlassCard(elevation = 5.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContentPaste, null, tint = colors.lotus, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(NovaSpacing.sm))
                Text(
                    text = "Process whatever you last copied on tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.height(NovaSpacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
            ) {
                ClipboardAction.entries.forEach { action ->
                    AssistChip(
                        onClick = {
                            val copied = ClipboardIntelHelper.readCurrentText(context)
                            if (copied.isBlank()) {
                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                            } else {
                                onRunPromptInChat(ClipboardIntelHelper.buildPrompt(action, copied))
                            }
                        },
                        label = { Text(action.label, color = colors.textPrimary) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = colors.surfaceRaised),
                        border = BorderStroke(1.dp, colors.surfaceBorder)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryArcGauge(
    label: String,
    valueText: String,
    subText: String,
    fraction: Float,
    color: Color
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(if (reducedMotion) 0 else 550),
        label = "gauge_$label"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(84.dp)) {
                val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = colors.surfaceBorder,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = stroke
                )
                drawArc(
                    color = color,
                    startAngle = 140f,
                    sweepAngle = 260f * animated,
                    useCenter = false,
                    style = stroke
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textTertiary,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

@Composable
internal fun ResearchTabContent(
    queryDraft: String,
    onQueryChange: (String) -> Unit,
    researchState: ResearchState,
    onStartResearch: () -> Unit,
    onCancelResearch: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val pipelineStages = listOf(
        ResearchStage.PLAN,
        ResearchStage.INVESTIGATE,
        ResearchStage.REVIEW,
        ResearchStage.WRITE,
        ResearchStage.VERIFY
    )

    Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)) {
        NovaGlassCard(elevation = 8.dp) {
            Text(
                text = "Deep Research Engine",
                fontFamily = InstrumentSerifFamily,
                fontStyle = FontStyle.Italic,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Runs PLAN → INVESTIGATE → REVIEW → WRITE → VERIFY using live web search and Gemini synthesis.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(NovaSpacing.md))
            NovaTextField(
                value = queryDraft,
                onValueChange = onQueryChange,
                placeholder = "e.g. ISRO Gaganyaan mission timeline & status",
                singleLine = false
            )
            Spacer(Modifier.height(NovaSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                if (researchState.isRunning) {
                    NovaButton(
                        text = "Stop",
                        onClick = onCancelResearch,
                        style = NovaButtonStyle.SECONDARY,
                        icon = Icons.Default.Close,
                        modifier = Modifier.weight(1f),
                        testTag = "cmd_research_cancel_button"
                    )
                } else {
                    NovaButton(
                        text = "Start Research",
                        onClick = onStartResearch,
                        style = NovaButtonStyle.PRIMARY,
                        icon = Icons.Default.Search,
                        modifier = Modifier.weight(1f),
                        testTag = "cmd_research_start_button"
                    )
                }
            }
        }

        // Stage pipeline track
        if (researchState.stage != ResearchStage.IDLE) {
            NovaGlassCard(elevation = 5.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    pipelineStages.forEach { st ->
                        val active = researchState.stage == st
                        val done = researchState.stage.index > st.index && researchState.stage != ResearchStage.ERROR
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            done -> colors.lagoon
                                            active -> colors.accent
                                            else -> colors.surfaceBorder
                                        }
                                    )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = st.label.take(5),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active || done) colors.textPrimary else colors.textTertiary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(NovaSpacing.sm))
                val animProgress by animateFloatAsState(
                    targetValue = researchState.progress.coerceIn(0f, 1f),
                    animationSpec = tween(if (LocalNovaReducedMotion.current) 0 else 420),
                    label = "researchProgress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(NovaRadii.pill))
                        .background(colors.surfaceBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animProgress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(NovaRadii.pill))
                            .background(colors.accent)
                    )
                }
                if (researchState.logs.isNotEmpty()) {
                    Spacer(Modifier.height(NovaSpacing.sm))
                    Text(
                        text = researchState.logs.last(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (!researchState.error.isNullOrBlank()) {
            NovaGlassCard(borderColor = colors.error.copy(alpha = 0.6f)) {
                Text(researchState.error, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            }
        }

        if (researchState.report.isNotBlank()) {
            NovaGlassCard(elevation = 6.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Verified Report",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        if (researchState.confidenceLabel.isNotBlank()) {
                            Text(
                                text = "Confidence: ${researchState.confidenceLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.lagoon
                            )
                        }
                    }
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Research Report", researchState.report))
                        Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, "Copy report", tint = colors.accent)
                    }
                }
                Spacer(Modifier.height(NovaSpacing.sm))
                Text(
                    text = researchState.report,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
internal fun MemoryTabContent(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    memories: List<MemoryEntry>,
    onAddClick: () -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = LocalNovaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
        ) {
            NovaTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Search saved memories...",
                modifier = Modifier.weight(1f)
            )
            NovaButton(
                text = "Add",
                onClick = onAddClick,
                icon = Icons.Default.Add,
                testTag = "cmd_memory_add_button"
            )
        }

        if (memories.isEmpty()) {
            NovaGlassCard(elevation = 4.dp) {
                Text(
                    text = "No matching memories yet.",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Save preferences, active projects, or personal facts so Chat recalls them across sessions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        } else {
            memories.forEach { entry ->
                NovaGlassCard(
                    elevation = 5.dp,
                    contentPadding = PaddingValues(horizontal = NovaSpacing.md, vertical = NovaSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.category.displayName.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = entry.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                        }
                        IconButton(onClick = { onDelete(entry.id) }) {
                            Icon(Icons.Default.Delete, "Delete memory", tint = colors.textTertiary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RoutinesTabContent(
    routines: List<RoutineEntry>,
    onAddClick: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRun: (RoutineEntry) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = LocalNovaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NovaSectionHeader("Assistant Routines")
            NovaButton(
                text = "New",
                onClick = onAddClick,
                icon = Icons.Default.Add,
                testTag = "cmd_routine_add_button"
            )
        }

        routines.forEach { routine ->
            NovaGlassCard(elevation = 5.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = routine.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = routine.scheduleLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.lagoon
                        )
                    }
                    Switch(
                        checked = routine.enabled,
                        onCheckedChange = { onToggle(routine.id, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent
                        )
                    )
                }
                Spacer(Modifier.height(NovaSpacing.xs))
                Text(
                    text = routine.promptText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(NovaSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(NovaRadii.pill))
                            .border(BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)), RoundedCornerShape(NovaRadii.pill))
                            .background(colors.accent.copy(alpha = 0.14f))
                            .clickable { onRun(routine) }
                            .padding(horizontal = NovaSpacing.md, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, null, tint = colors.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run Now", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                        }
                    }
                    IconButton(onClick = { onDelete(routine.id) }) {
                        Icon(Icons.Default.Delete, "Delete routine", tint = colors.textTertiary)
                    }
                }
            }
        }
    }
}
