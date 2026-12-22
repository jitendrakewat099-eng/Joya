package com.Lia.assistant.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    appState: NovaAppState,
    onOpenChat: (String?) -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    var query by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val formatter = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    val filtered = remember(appState.conversations, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) appState.conversations
        else appState.conversations.filter {
            it.title.lowercase().contains(q) || it.preview.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.edgeViolet)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(bottom = bottomBarInset)
    ) {
        NovaTopBar(
            title = "History",
            subtitle = "${appState.conversations.size} conversations",
            actions = {
                if (appState.conversations.isNotEmpty()) {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear all history",
                            tint = colors.textSecondary
                        )
                    }
                }
            }
        )

        NovaTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search conversations...",
            modifier = Modifier.padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm)
        )

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(NovaSpacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LiaOrb3D(
                    state = NovaOrbState.IDLE,
                    size = 110.dp,
                    amplitude = 0f,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName,
                    modifier = Modifier.graphicsLayer { alpha = 0.55f }
                )
                Spacer(Modifier.height(NovaSpacing.lg))
                Text(
                    text = "No conversations yet",
                    fontFamily = InstrumentSerifFamily,
                    fontStyle = FontStyle.Italic,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(NovaSpacing.sm))
                Text(
                    text = "Start a chat with ${appState.assistantName} and your threads will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(NovaSpacing.xl))
                NovaButton(
                    text = "Start Chat",
                    onClick = { onOpenChat(null) },
                    style = NovaButtonStyle.PRIMARY,
                    icon = Icons.Default.ChatBubbleOutline
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    horizontal = NovaSpacing.lg,
                    vertical = NovaSpacing.sm
                ),
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
            ) {
                itemsIndexed(filtered, key = { _, rec -> rec.id }) { idx, record ->
                    val tiltX = if (!reducedMotion && idx == listState.firstVisibleItemIndex) {
                        (listState.firstVisibleItemScrollOffset / 18f).coerceIn(0f, 12f)
                    } else 0f

                    NovaGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                rotationX = -tiltX
                                cameraDistance = 12f * density
                            },
                        onClick = { onOpenChat(record.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(NovaSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = record.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = record.preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = formatter.format(Date(record.updatedAtMs)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary
                                )
                            }
                            IconButton(onClick = { appState.applyDeleteConversation(record.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete conversation",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surfaceRaised,
            title = { Text("सारी चैट हटाएँ?", color = colors.textPrimary) },
            text = {
                Text(
                    text = "इससे आपकी सभी पुरानी बातचीत हट जाएँगी। इसे वापस नहीं लाया जा सकता।",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        appState.applyClearHistory()
                        showClearConfirm = false
                    }
                ) {
                    Text("हटाएँ", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("रद्द करें", color = colors.textSecondary)
                }
            }
        )
    }
}
