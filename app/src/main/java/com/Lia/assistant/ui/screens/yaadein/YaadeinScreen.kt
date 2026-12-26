package com.Lia.assistant.ui.screens.yaadein

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.Lia.assistant.core.LifeHubStore
import com.Lia.assistant.core.LongTermMemoryStore
import com.Lia.assistant.core.NetworkMonitorStore
import com.Lia.assistant.core.UserDoNotRulesStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.SoftRaisedCard
import com.Lia.assistant.ui.components.SoftScreenHeader
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

private data class BuiltInTaskItem(
    val title: String,
    val meta: String,
    val prompt: String
)

private val BUILT_IN_TASKS = listOf(
    BuiltInTaskItem(
        title = "gemini se poochho",
        meta = "8 steps · sawaal · built-in",
        prompt = "Mujhe ek sawaal ka chhota, saaf aur practical jawab chahiye. Pehle poochho kya sawaal hai?"
    ),
    BuiltInTaskItem(
        title = "chatgpt se poochho",
        meta = "8 steps · sawaal · built-in",
        prompt = "Is topic ko aasan Hinglish me samjhao aur 3 seedhe action steps do."
    ),
    BuiltInTaskItem(
        title = "gemini video",
        meta = "16 steps · video prompt · built-in",
        prompt = "Mere liye ek cinematic AI video prompt likh do with camera angle, lighting aur sound."
    ),
    BuiltInTaskItem(
        title = "gemini image",
        meta = "17 steps · image prompt · built-in",
        prompt = "Mere liye ek ultra-realistic image generation prompt bana do jo direct copy-paste ho sake."
    ),
    BuiltInTaskItem(
        title = "chatgpt image",
        meta = "14 steps · image prompt · built-in",
        prompt = "Ek clean poster/thumbnail ke liye detailed image prompt likh do."
    )
)

@Composable
fun YaadeinScreen(
    appState: NovaAppState,
    onOpenMenu: () -> Unit,
    onOpenBell: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenHistory: () -> Unit,
    onRunPromptInChat: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val bottomBarInset = LocalBottomBarInset.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var memories by remember { mutableStateOf(LongTermMemoryStore.load(context)) }
    var rules by remember { mutableStateOf(UserDoNotRulesStore.load(context)) }
    var notes by remember { mutableStateOf(LifeHubStore.loadNotes(context)) }
    var shortcuts by remember { mutableStateOf(NetworkMonitorStore.loadFastShortcuts(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                memories = LongTermMemoryStore.load(context)
                rules = UserDoNotRulesStore.load(context)
                notes = LifeHubStore.loadNotes(context)
                shortcuts = NetworkMonitorStore.loadFastShortcuts(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomBarInset + 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SoftScreenHeader(
            title = "Yaadein",
            onMenu = onOpenMenu,
            onBell = onOpenBell
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Mere baare me",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                ),
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            if (memories.isEmpty() && rules.isEmpty() && notes.isEmpty()) {
                Text(
                    text = "Abhi khaali hai. Apni details batao ya notes save karo — ${appState.assistantName} yaad rakhegi.",
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            } else {
                SoftRaisedCard(
                    shape = RoundedCornerShape(22.dp),
                    padding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        memories.take(5).forEach { m ->
                            MemoryChipRow(label = m.category.displayName, text = m.content)
                        }
                        rules.take(4).forEach { r ->
                            MemoryChipRow(label = "Rule", text = r)
                        }
                        notes.take(3).forEach { n ->
                            MemoryChipRow(label = n.title, text = n.content)
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Sikhe hue tasks",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp
                ),
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            shortcuts.filterNot { it.id == "default_morning" }.forEach { sc ->
                LearnedTaskCard(
                    title = sc.nameHindi,
                    meta = "${sc.steps.size} steps · saved shortcut",
                    testTag = "yaadein_shortcut_${sc.id}",
                    onRun = {
                        onRunPromptInChat("Shortcut '${sc.nameHindi}' chalao: ${sc.steps.joinToString(", ")}")
                    }
                )
            }

            BUILT_IN_TASKS.forEachIndexed { idx, task ->
                LearnedTaskCard(
                    title = task.title,
                    meta = task.meta,
                    testTag = "yaadein_task_$idx",
                    onRun = { onRunPromptInChat(task.prompt) }
                )
            }

            // Auto-remember toggle card
            SoftRaisedCard(
                shape = RoundedCornerShape(24.dp),
                padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Baat ke baad khud yaad rakhe",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            ),
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Har baat khatam hone par kaam ki baatein khud save karti hai",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = appState.autoMemoryEnabled,
                        onCheckedChange = { appState.applyAutoMemoryEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.accent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = colors.textTertiary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.testTag("yaadein_auto_memory_switch")
                    )
                }
            }

            // Backup & restore entry card
            SoftRaisedCard(
                shape = RoundedCornerShape(24.dp),
                padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                onClick = onOpenBackup,
                modifier = Modifier.testTag("yaadein_backup_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Backup & restore",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Apni yaadein aur chats dusre phone pe le jao",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }

            // Quick access to existing chat history screen
            SoftRaisedCard(
                shape = RoundedCornerShape(24.dp),
                padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                onClick = onOpenHistory,
                modifier = Modifier.testTag("yaadein_history_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Purani baatein (History)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${appState.conversations.size} saved conversations dekho",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun LearnedTaskCard(
    title: String,
    meta: String,
    testTag: String,
    onRun: () -> Unit
) {
    val colors = LocalNovaColors.current
    SoftRaisedCard(
        shape = RoundedCornerShape(26.dp),
        padding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        onClick = onRun,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onRun)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Chalao $title",
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "Chalao",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    ),
                    color = colors.accent
                )
            }
        }
    }
}

@Composable
private fun MemoryChipRow(label: String, text: String) {
    val colors = LocalNovaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.accent.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.accent,
                maxLines = 1
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
