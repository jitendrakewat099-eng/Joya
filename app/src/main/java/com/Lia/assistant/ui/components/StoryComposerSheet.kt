package com.Lia.assistant.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.SelectedStoryMediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.Lia.assistant.core.StoryLaunchResult
import com.Lia.assistant.core.StoryShareHelper
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryComposerSheet(
    initialUri: Uri?,
    initialSong: String,
    initialMention: String,
    onDismiss: () -> Unit,
    onLaunchStory: (Uri, String, String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pickedUri by remember(initialUri) { mutableStateOf(initialUri) }
    var songText by remember(initialSong) { mutableStateOf(initialSong) }
    var mentionText by remember(initialMention) { mutableStateOf(initialMention) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            SelectedStoryMediaStore.setUri(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (colors.isDark) colors.surface else Color(0xFFEAF2FC),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Instagram Story lagao",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary
            )
            Text(
                text = "Photo chuno, optional gaana ya @mention daalo — Joya seedha Instagram Story khol degi.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            // Photo picker preview card (zero storage permission)
            val cardShape = RoundedCornerShape(20.dp)
            SoftRaisedCard(
                shape = cardShape,
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("story_pick_photo_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val previewBitmap by produceState<ImageBitmap?>(initialValue = null, pickedUri) {
                        val target = pickedUri
                        value = if (target == null) {
                            null
                        } else {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    context.contentResolver.openInputStream(target)?.use { stream ->
                                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                        BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                                    }
                                }.getOrNull()
                            }
                        }
                    }
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!,
                            contentDescription = "Selected story photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Pick photo",
                                tint = colors.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pickedUri != null) "Photo select ho gaya" else "Photo select karo",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (pickedUri != null) "Badalne ke liye tap karo" else "Gallery se photo chuno (zero permission)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Song field
            StoryInputPill(
                value = songText,
                onValueChange = { songText = it },
                placeholder = "Gaana (optional) — jaise Kesariya",
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = "Song",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                },
                testTag = "story_song_input"
            )

            // Mention field
            StoryInputPill(
                value = mentionText,
                onValueChange = { mentionText = it },
                placeholder = "@mention (optional) — jaise @rohit",
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.AlternateEmail,
                        contentDescription = "Mention handle",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                },
                testTag = "story_mention_input"
            )

            Spacer(Modifier.height(4.dp))

            SoftPrimaryButton(
                text = "Seedha Story lagao",
                onClick = {
                    val uri = pickedUri
                    if (uri == null) {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                        return@SoftPrimaryButton
                    }
                    val cleanSong = songText.trim()
                    val cleanMention = StoryShareHelper.normalizeMentionHandle(mentionText)
                    SelectedStoryMediaStore.updateSelection(uri, cleanSong, cleanMention)
                    onLaunchStory(uri, cleanSong, cleanMention)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("story_post_now_button")
            )

            SoftSecondaryButton(
                text = "Band karo",
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("story_cancel_button")
            )
        }
    }
}

@Composable
private fun StoryInputPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: @Composable () -> Unit,
    testTag: String
) {
    val colors = LocalNovaColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(if (colors.isDark) colors.surfaceGlass else Color.White.copy(alpha = 0.72f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.9f)), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon()
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(colors.accent),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            ),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    inner()
                }
            },
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
    }
}

fun launchStoryWithFeedback(
    context: android.content.Context,
    uri: Uri,
    song: String,
    mention: String
): StoryLaunchResult {
    val res = StoryShareHelper.launchInstagramStory(
        context = context,
        mediaUri = uri,
        musicQuery = song,
        mentionHandle = mention
    )
    when (res) {
        is StoryLaunchResult.Launched -> {
            val extras = StoryShareHelper.buildStoryExtrasSummary(song, mention)
            val msg = if (extras.isNotEmpty()) {
                "Instagram Story khul gayi ($extras)"
            } else {
                "Instagram Story khul gayi"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
        StoryLaunchResult.InstagramNotInstalled -> {
            Toast.makeText(context, "Instagram install nahi hai", Toast.LENGTH_SHORT).show()
        }
        is StoryLaunchResult.Failed -> {
            Toast.makeText(context, "Story kholne me dikkat: ${res.reason}", Toast.LENGTH_SHORT).show()
        }
    }
    return res
}
