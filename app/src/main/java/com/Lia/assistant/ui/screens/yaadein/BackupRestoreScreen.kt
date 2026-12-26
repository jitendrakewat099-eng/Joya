package com.Lia.assistant.ui.screens.yaadein

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Lia.assistant.data.JoyaBackupManager
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.SoftPrimaryButton
import com.Lia.assistant.ui.components.SoftRaisedCard
import com.Lia.assistant.ui.components.SoftSafetyNoteCard
import com.Lia.assistant.ui.components.SoftScreenHeader
import com.Lia.assistant.ui.components.SoftSecondaryButton
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    appState: NovaAppState,
    onBack: () -> Unit,
    onOpenBell: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var counts by remember(appState.conversations.size) {
        mutableStateOf(JoyaBackupManager.counts(context, appState))
    }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = JoyaBackupManager.exportToJson(context, appState)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("File khul nahi saki")
        }.onSuccess {
            val msg = "Backup safely save ho gaya (keys & passwords excluded)."
            statusMessage = msg
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            val msg = "Save failed: ${err.message ?: "dobara koshish karo"}"
            statusMessage = msg
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("File padh nahi saki")
            JoyaBackupManager.importFromJson(context, appState, raw).getOrThrow()
        }.onSuccess { summary ->
            counts = JoyaBackupManager.counts(context, appState)
            val msg = if (summary.totalAdded == 0) {
                "Sab pehle se saved hai — kuch duplicate nahi hua."
            } else {
                "Restore complete! +${summary.addedMemories + summary.addedRules + summary.addedNotes} yaadein, +${summary.addedConversations} chats, +${summary.addedContacts} contacts jude."
            }
            statusMessage = msg
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }.onFailure { err ->
            val msg = "Restore error: ${err.message ?: "valid JSON file chuno"}"
            statusMessage = msg
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SoftScreenHeader(
            title = "Backup aur Restore",
            onBack = onBack,
            onBell = onOpenBell
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!statusMessage.isNullOrBlank()) {
                SoftSafetyNoteCard(text = statusMessage!!)
            }

            // Card 1: What gets backed up
            SoftRaisedCard(
                shape = RoundedCornerShape(26.dp),
                padding = PaddingValues(18.dp)
            ) {
                BackupCardHeader(
                    icon = Icons.Filled.CloudUpload,
                    title = "Kya backup hota hai",
                    subtitle = "${appState.assistantName} ne tumhare baare me jo kuch seekha hai"
                )
                Spacer(Modifier.height(14.dp))
                BackupCountRow(
                    title = "Memories",
                    subtitle = "${appState.assistantName} ko yaad baatein",
                    count = counts.memories
                )
                Spacer(Modifier.height(10.dp))
                BackupCountRow(
                    title = "Conversations",
                    subtitle = "save kiye hue chat transcripts",
                    count = counts.conversations
                )
                Spacer(Modifier.height(10.dp))
                BackupCountRow(
                    title = "Favourite contacts",
                    subtitle = "SOS contacts bhi",
                    count = counts.contacts
                )
                Spacer(Modifier.height(14.dp))
                SoftSafetyNoteCard(
                    text = "API keys, passwords aur voice print isme NAHI hote — backup file aisi hai jo Drive ya WhatsApp se bhejna safe hai."
                )
            }

            // Card 2: Export
            SoftRaisedCard(
                shape = RoundedCornerShape(26.dp),
                padding = PaddingValues(18.dp)
            ) {
                BackupCardHeader(
                    icon = Icons.Filled.Share,
                    title = "Export",
                    subtitle = "Ek copy save karo ya apne dusre phone pe bhejo"
                )
                Spacer(Modifier.height(14.dp))
                SoftPrimaryButton(
                    text = "Backup file save karo",
                    testTag = "backup_save_button",
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        saveLauncher.launch("joya_backup_$stamp.json")
                    }
                )
                Spacer(Modifier.height(10.dp))
                SoftSecondaryButton(
                    text = "Backup share karo",
                    testTag = "backup_share_button",
                    onClick = {
                        val json = JoyaBackupManager.exportToJson(context, appState)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${appState.assistantName} Backup")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Backup share karo"))
                        }
                    }
                )
            }

            // Card 3: Restore
            SoftRaisedCard(
                shape = RoundedCornerShape(26.dp),
                padding = PaddingValues(18.dp)
            ) {
                BackupCardHeader(
                    icon = Icons.Filled.Refresh,
                    title = "Restore",
                    subtitle = "Dusre device se backup yahan lao"
                )
                Spacer(Modifier.height(14.dp))
                SoftPrimaryButton(
                    text = "Backup file chuno",
                    testTag = "backup_restore_button",
                    onClick = {
                        restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
                Spacer(Modifier.height(14.dp))
                SoftSafetyNoteCard(
                    text = "Restore is phone me sirf jodta hai — yahan jo pehle se hai wo delete nahi hota, aur same file do baar import karne se kuch nahi badalta."
                )
            }
        }
    }
}

@Composable
private fun BackupCardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = LocalNovaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF83C2FF), Color(0xFF3E94F9))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 17.sp
                ),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun BackupCountRow(
    title: String,
    subtitle: String,
    count: Int
) {
    val colors = LocalNovaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            ),
            color = colors.accent
        )
    }
}
