package com.Lia.assistant.ui.screens.command

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.core.DeepResearchEngine
import com.Lia.assistant.core.DeviceTelemetry
import com.Lia.assistant.core.LongTermMemoryStore
import com.Lia.assistant.core.MemoryCategory
import com.Lia.assistant.core.RoutineStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt

enum class CommandTab(val label: String) {
    HUD("HUD"),
    RESEARCH("Research"),
    MEMORY("Memory"),
    ROUTINES("Routines")
}

@Composable
fun CommandCenterScreen(
    appState: NovaAppState,
    onBack: () -> Unit,
    onRunPromptInChat: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)

    var activeTab by remember { mutableStateOf(CommandTab.HUD) }
    var telemetry by remember { mutableStateOf(DeviceTelemetry.capture(context)) }
    var memories by remember { mutableStateOf(LongTermMemoryStore.load(context)) }
    var memorySearch by remember { mutableStateOf("") }
    var routines by remember { mutableStateOf(RoutineStore.load(context)) }
    var researchQuery by remember { mutableStateOf("") }
    val researchState by DeepResearchEngine.state.collectAsStateWithLifecycle()

    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var newMemoryText by remember { mutableStateOf("") }
    var newMemoryCategory by remember { mutableStateOf(MemoryCategory.NOTE) }

    var showAddRoutineDialog by remember { mutableStateOf(false) }
    var newRoutineTitle by remember { mutableStateOf("") }
    var newRoutineSchedule by remember { mutableStateOf("Daily · 9:00 AM") }
    var newRoutinePrompt by remember { mutableStateOf("") }

    val filteredMemories = remember(memories, memorySearch) {
        LongTermMemoryStore.search(memories, memorySearch)
    }

    val briefingText = remember(telemetry, memories.size, routines, appState.conversations.firstOrNull()?.title) {
        RoutineStore.buildOpeningBriefing(
            userName = appState.userName.ifBlank { "Jitendra" },
            telemetry = telemetry,
            lastConversationTitle = appState.conversations.firstOrNull()?.title,
            memoryCount = memories.size,
            activeRoutineCount = routines.count { it.enabled }
        )
    }

    val ambientTint = when (activeTab) {
        CommandTab.HUD -> colors.accent
        CommandTab.RESEARCH -> colors.lagoon
        CommandTab.MEMORY -> colors.lotus
        CommandTab.ROUTINES -> colors.accentSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientTint = ambientTint, tiltX = tilt.x, tiltY = tilt.y)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        NovaTopBar(
            title = "${appState.assistantName} Command Center",
            subtitle = "Telemetry, Deep Research, Memory & Routines",
            onBack = onBack
        )

        // Floating glass tab switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.xs)
                .clip(RoundedCornerShape(NovaRadii.pill))
                .background(colors.surfaceGlass)
                .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CommandTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(NovaRadii.pill))
                        .background(if (selected) colors.accent else colors.surfaceGlass.copy(alpha = 0f))
                        .clickable { activeTab = tab }
                        .testTag("cmd_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onAccent else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(NovaSpacing.sm))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = NovaSpacing.lg)
                .padding(bottom = NovaSpacing.xxl)
        ) {
            when (activeTab) {
                CommandTab.HUD -> HudTabContent(
                    telemetry = telemetry,
                    briefingText = briefingText,
                    onRefreshTelemetry = { telemetry = DeviceTelemetry.capture(context) },
                    onRunPromptInChat = onRunPromptInChat
                )
                CommandTab.RESEARCH -> ResearchTabContent(
                    queryDraft = researchQuery,
                    onQueryChange = { researchQuery = it },
                    researchState = researchState,
                    onStartResearch = {
                        val lang = when (appState.language.name.lowercase()) {
                            "hindi" -> "hi"
                            "english" -> "en"
                            else -> "hinglish"
                        }
                        DeepResearchEngine.start(context, researchQuery, lang)
                    },
                    onCancelResearch = { DeepResearchEngine.cancel() }
                )
                CommandTab.MEMORY -> MemoryTabContent(
                    searchQuery = memorySearch,
                    onSearchChange = { memorySearch = it },
                    memories = filteredMemories,
                    onAddClick = { showAddMemoryDialog = true },
                    onDelete = { id -> memories = LongTermMemoryStore.delete(context, id) }
                )
                CommandTab.ROUTINES -> RoutinesTabContent(
                    routines = routines,
                    onAddClick = { showAddRoutineDialog = true },
                    onToggle = { id, enabled -> routines = RoutineStore.toggle(context, id, enabled) },
                    onRun = { routine ->
                        routines = RoutineStore.markRun(context, routine.id)
                        onRunPromptInChat(routine.promptText)
                    },
                    onDelete = { id -> routines = RoutineStore.delete(context, id) }
                )
            }
        }
    }

    if (showAddMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Save Memory", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MemoryCategory.entries.forEach { cat ->
                            val selected = cat == newMemoryCategory
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(NovaRadii.pill))
                                    .background(if (selected) colors.accent else colors.surface)
                                    .clickable { newMemoryCategory = cat }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cat.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.onAccent else colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    NovaTextField(
                        value = newMemoryText,
                        onValueChange = { newMemoryText = it },
                        placeholder = "e.g. Prefer short Hinglish answers",
                        singleLine = false
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newMemoryText.isNotBlank()) {
                        memories = LongTermMemoryStore.add(context, newMemoryText, newMemoryCategory)
                        newMemoryText = ""
                        showAddMemoryDialog = false
                    }
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showAddRoutineDialog) {
        AlertDialog(
            onDismissRequest = { showAddRoutineDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("New Routine", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaTextField(
                        value = newRoutineTitle,
                        onValueChange = { newRoutineTitle = it },
                        placeholder = "Title (e.g. Workout Check-in)"
                    )
                    NovaTextField(
                        value = newRoutineSchedule,
                        onValueChange = { newRoutineSchedule = it },
                        placeholder = "Schedule (e.g. Daily · 7:00 AM)"
                    )
                    NovaTextField(
                        value = newRoutinePrompt,
                        onValueChange = { newRoutinePrompt = it },
                        placeholder = "Prompt to run in Chat",
                        singleLine = false
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newRoutineTitle.isNotBlank() && newRoutinePrompt.isNotBlank()) {
                        routines = RoutineStore.add(context, newRoutineTitle, newRoutineSchedule, newRoutinePrompt)
                        newRoutineTitle = ""
                        newRoutinePrompt = ""
                        showAddRoutineDialog = false
                    }
                }) { Text("Add", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddRoutineDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
