package com.Lia.assistant.ui.screens.forge

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeStage
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun ForgeScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current

    val state by ForgeController.state.collectAsStateWithLifecycle()
    val lowRam = remember(context) {
        val am = context.getSystemService(ActivityManager::class.java)
        am?.isLowRamDevice == true
    }

    var useFallbackScene by remember(lowRam) { mutableStateOf(lowRam) }
    var revealCompleted by remember(state.buildId) { mutableStateOf(false) }
    var showToolbar by remember { mutableStateOf(true) }
    var showSavedSheet by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var editInput by remember { mutableStateOf("") }
    var promptDraft by remember { mutableStateOf("") }
    var startMessage by remember { mutableStateOf<String?>(null) }

    // Track visibility so ForgeController posts notification only when away
    DisposableEffect(Unit) {
        ForgeController.isScreenVisible = true
        onDispose { ForgeController.isScreenVisible = false }
    }

    // Immersive mode while BUILDING
    LaunchedEffect(state.phase) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (state.phase == ForgePhase.BUILDING) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val window = (view.context as? Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Haptic tick on stage transition
    LaunchedEffect(state.stage) {
        if (state.phase == ForgePhase.BUILDING) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Auto-reveal fallback after max 2.5s if reveal callback did not fire
    LaunchedEffect(state.phase, state.buildId) {
        if (state.phase == ForgePhase.DONE && !revealCompleted) {
            delay(2500L)
            revealCompleted = true
        }
    }

    // Auto-hide floating result toolbar after 4s
    LaunchedEffect(showToolbar, state.phase, revealCompleted) {
        if (showToolbar && state.phase == ForgePhase.DONE && revealCompleted) {
            delay(4000L)
            showToolbar = false
        }
    }

    val saveDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val html = state.finalHtml ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(html.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val shareFile: () -> Unit = {
        val file = state.file
        if (file != null && file.exists()) {
            val authority = "${context.packageName}.forge.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Website"))
        }
    }

    val openInBrowser: () -> Unit = {
        val file = state.file
        if (file != null && file.exists()) {
            val authority = "${context.packageName}.forge.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "text/html")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    val showResultViewer = state.phase == ForgePhase.DONE &&
        !state.finalHtml.isNullOrBlank() &&
        revealCompleted

    Box(modifier = Modifier.fillMaxSize().nightSky(colors.lotus)) {
        when {
            showResultViewer -> {
                GeneratedSiteView(
                    html = state.finalHtml.orEmpty(),
                    modifier = Modifier.fillMaxSize()
                )

                // Auto-hiding floating glass pill toolbar
                AnimatedVisibility(
                    visible = showToolbar,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = NovaSpacing.md, vertical = NovaSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(NovaRadii.pill))
                            .background(colors.surface.copy(alpha = 0.88f))
                            .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                            .padding(horizontal = NovaSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                        }
                        IconButton(onClick = shareFile) {
                            Icon(Icons.Default.Share, "Share website", tint = colors.textPrimary)
                        }
                        IconButton(onClick = {
                            saveDocLauncher.launch(state.file?.name ?: "joya_website.html")
                        }) {
                            Icon(Icons.Default.Save, "Save HTML", tint = colors.textPrimary)
                        }
                        IconButton(onClick = openInBrowser) {
                            Icon(Icons.Default.OpenInBrowser, "Open in browser", tint = colors.textPrimary)
                        }
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, "Edit website", tint = colors.accent)
                        }
                        IconButton(onClick = {
                            revealCompleted = false
                            ForgeController.retry(context)
                        }) {
                            Icon(Icons.Default.Refresh, "Rebuild", tint = colors.textPrimary)
                        }
                        IconButton(onClick = { showSavedSheet = true }) {
                            Icon(Icons.Default.FolderOpen, "Saved websites", tint = colors.textPrimary)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, "Delete website", tint = colors.error)
                        }
                    }
                }

                // Always-visible bottom-right menu handle
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(NovaSpacing.lg)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.86f))
                        .border(BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f)), CircleShape)
                        .clickable { showToolbar = !showToolbar }
                        .testTag("forge_toolbar_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showToolbar) Icons.Default.Close else Icons.Default.Menu,
                        contentDescription = "Toggle Forge toolbar",
                        tint = colors.accent
                    )
                }
            }

            state.phase == ForgePhase.BUILDING || (state.phase == ForgePhase.DONE && !revealCompleted) -> {
                if (useFallbackScene) {
                    ForgeFallbackScene(state = state, modifier = Modifier.fillMaxSize())
                } else {
                    ForgeWebGlScene(
                        state = state,
                        lowRam = lowRam,
                        onRevealFinished = { revealCompleted = true },
                        onSceneFailed = { useFallbackScene = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Minimal quiet HUD: top prompt chip + bottom status card
                ForgeHud(
                    state = state,
                    reducedMotion = reducedMotion,
                    onCancel = { ForgeController.cancel() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                // IDLE / FAILED / CANCELLED launcher screen
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(NovaSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(NovaSpacing.lg)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                        }
                        Spacer(Modifier.width(NovaSpacing.sm))
                        Text(
                            text = "Website Forge",
                            fontFamily = InstrumentSerifFamily,
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showSavedSheet = true }) {
                            Icon(Icons.Default.FolderOpen, "Saved websites", tint = colors.accent)
                        }
                    }

                    if (state.phase == ForgePhase.FAILED && !state.error.isNullOrBlank()) {
                        NovaGlassCard(borderColor = colors.error.copy(alpha = 0.6f)) {
                            Text(
                                text = state.error.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.error
                            )
                            Spacer(Modifier.height(NovaSpacing.md))
                            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md)) {
                                NovaButton(
                                    text = "Retry",
                                    onClick = {
                                        revealCompleted = false
                                        ForgeController.retry(context)
                                    },
                                    icon = Icons.Default.Refresh
                                )
                                NovaButton(
                                    text = "Settings",
                                    onClick = onOpenSettings,
                                    style = NovaButtonStyle.SECONDARY
                                )
                            }
                        }
                    }

                    NovaGlassCard {
                        Text(
                            text = "Describe the website you want to forge",
                            fontFamily = InstrumentSerifFamily,
                            fontStyle = FontStyle.Italic,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.height(NovaSpacing.sm))
                        Text(
                            text = "Joya crafts a responsive, animated 3D single-file website live from Gemini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(Modifier.height(NovaSpacing.lg))
                        NovaTextField(
                            value = promptDraft,
                            onValueChange = { promptDraft = it },
                            placeholder = "e.g. Ek modern rooftop cafe ki website banao",
                            singleLine = false
                        )
                        if (!startMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(NovaSpacing.sm))
                            Text(
                                text = startMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.warning
                            )
                        }
                        Spacer(Modifier.height(NovaSpacing.lg))
                        NovaButton(
                            text = "Launch Forge",
                            onClick = {
                                revealCompleted = false
                                val res = ForgeController.start(context, promptDraft.ifBlank {
                                    "A luxury artisan coffee roastery cafe with warm dark atmosphere"
                                })
                                startMessage = if (res == com.Lia.assistant.forge.ForgeStartResult.Started) {
                                    null
                                } else res.spokenSummary()
                            },
                            icon = Icons.Default.Web,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "forge_launch_button"
                        )
                    }

                    val quickIdeas = listOf(
                        "Artisan cafe & espresso bar with warm mood lighting",
                        "Independent game studio portfolio with neon 3D showcase",
                        "Boutique yoga & breathwork retreat in Rishikesh"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                        Text(
                            text = "QUICK IDEAS",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent
                        )
                        quickIdeas.forEach { idea ->
                            NovaGlassCard(
                                contentPadding = PaddingValues(NovaSpacing.md),
                                onClick = { promptDraft = idea }
                            ) {
                                Text(
                                    text = idea,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Edit Website", color = colors.textPrimary) },
            text = {
                NovaTextField(
                    value = editInput,
                    onValueChange = { editInput = it },
                    placeholder = "e.g. Change the accent to emerald and add a pricing table",
                    singleLine = false
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val req = editInput.trim()
                    if (req.isNotEmpty()) {
                        showEditDialog = false
                        editInput = ""
                        revealCompleted = false
                        ForgeController.edit(context, req)
                    }
                }) { Text("Apply Edit", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Delete website?", color = colors.textPrimary) },
            text = { Text("This removes the saved HTML file from your device.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    state.file?.let { ForgeController.deleteSaved(it) }
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Keep", color = colors.textSecondary)
                }
            }
        )
    }

    if (showSavedSheet) {
        val savedFiles = remember(showSavedSheet, state.buildId) {
            ForgeController.listSavedWebsites(context)
        }
        AlertDialog(
            onDismissRequest = { showSavedSheet = false },
            containerColor = colors.surfaceRaised,
            title = { Text("My Websites", color = colors.textPrimary) },
            text = {
                if (savedFiles.isEmpty()) {
                    Text("No saved websites yet.", color = colors.textSecondary)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                        modifier = Modifier.defaultMinSize(minHeight = 60.dp)
                    ) {
                        items(savedFiles, key = { it.absolutePath }) { file: File ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(NovaRadii.sm))
                                    .background(colors.surfaceGlass)
                                    .clickable {
                                        showSavedSheet = false
                                        revealCompleted = true
                                        ForgeController.openSaved(file)
                                    }
                                    .padding(NovaSpacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Web, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(NovaSpacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${(file.length() / 1024).coerceAtLeast(1)} KB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedSheet = false }) {
                    Text("Close", color = colors.accent)
                }
            }
        )
    }
}

@Composable
private fun ForgeHud(
    state: ForgeUiState,
    reducedMotion: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    Box(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(NovaSpacing.lg)
    ) {
        // Top prompt chip
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .clip(RoundedCornerShape(NovaRadii.pill))
                .background(colors.surfaceGlass)
                .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Web, null, tint = colors.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = state.prompt,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bottom quiet glass status card
        NovaGlassCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (reducedMotion) {
                        Text(
                            text = state.stage.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    } else {
                        AnimatedContent(
                            targetState = state.stage.label,
                            transitionSpec = {
                                (fadeIn() + slideInVertically { it / 2 })
                                    .togetherWith(fadeOut() + slideOutVertically { -it / 2 })
                            },
                            label = "stageLabel"
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                    Text(
                        text = state.log.lastOrNull().orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${(state.progress * 100).toInt()}%",
                    fontFamily = InstrumentSerifFamily,
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.accent
                )
            }

            Spacer(Modifier.height(NovaSpacing.md))

            // Six-segment stage track
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeStage.entries.forEach { st ->
                    val filled = st.index <= state.stage.index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(NovaRadii.pill))
                            .background(if (filled) colors.accent else colors.textTertiary.copy(alpha = 0.25f))
                    )
                }
            }

            Spacer(Modifier.height(NovaSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatChip("SIZE", "${state.metrics.chars / 1024} KB")
                StatChip("SECTIONS", "${state.metrics.sections}")
                StatChip("TOK/S", "${state.metrics.tokensPerSec}")
                StatChip("TIME", String.format(Locale.US, "%.1fs", state.metrics.elapsedSec))
                NovaButton(
                    text = "Cancel",
                    onClick = onCancel,
                    style = NovaButtonStyle.SECONDARY,
                    testTag = "forge_cancel_button"
                )
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    val colors = LocalNovaColors.current
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
    }
}
