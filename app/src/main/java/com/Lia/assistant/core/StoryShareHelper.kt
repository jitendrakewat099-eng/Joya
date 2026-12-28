package com.Lia.assistant.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class StoryDraftRequest(
    val mediaUri: Uri? = null,
    val musicQuery: String = "",
    val mentionHandle: String = "",
    val autoPost: Boolean = true
)

sealed class StoryLaunchResult {
    data class Launched(val mode: String) : StoryLaunchResult()
    data object InstagramNotInstalled : StoryLaunchResult()
    data class Failed(val reason: String) : StoryLaunchResult()
}

/**
 * Shared zero-permission store for user-selected Story media (via Android Photo Picker)
 * and pending song / @mention details.
 */
object SelectedStoryMediaStore {
    private val _selectedUri = MutableStateFlow<Uri?>(null)
    val selectedUri: StateFlow<Uri?> = _selectedUri.asStateFlow()

    private val _selectedSong = MutableStateFlow("")
    val selectedSong: StateFlow<String> = _selectedSong.asStateFlow()

    private val _selectedMention = MutableStateFlow("")
    val selectedMention: StateFlow<String> = _selectedMention.asStateFlow()

    private val _pickerRequests = MutableSharedFlow<StoryDraftRequest>(extraBufferCapacity = 4)
    val pickerRequests: SharedFlow<StoryDraftRequest> = _pickerRequests.asSharedFlow()

    fun updateSelection(uri: Uri?, song: String = "", mention: String = "") {
        _selectedUri.value = uri
        if (song.isNotBlank()) _selectedSong.value = song.trim()
        if (mention.isNotBlank()) _selectedMention.value = StoryShareHelper.normalizeMentionHandle(mention)
    }

    fun setUri(uri: Uri?) {
        _selectedUri.value = uri
    }

    fun setSong(song: String) {
        _selectedSong.value = song.trim()
    }

    fun setMention(mention: String) {
        _selectedMention.value = StoryShareHelper.normalizeMentionHandle(mention)
    }

    fun clear() {
        _selectedUri.value = null
        _selectedSong.value = ""
        _selectedMention.value = ""
    }

    fun requestPicker(
        musicQuery: String = "",
        mentionHandle: String = "",
        autoPost: Boolean = true
    ) {
        val cleanSong = musicQuery.trim()
        val cleanMention = StoryShareHelper.normalizeMentionHandle(mentionHandle)
        if (cleanSong.isNotEmpty()) _selectedSong.value = cleanSong
        if (cleanMention.isNotEmpty()) _selectedMention.value = cleanMention
        _pickerRequests.tryEmit(
            StoryDraftRequest(
                mediaUri = _selectedUri.value,
                musicQuery = cleanSong,
                mentionHandle = cleanMention,
                autoPost = autoPost
            )
        )
    }
}

/**
 * Builds and dispatches real Instagram Add-to-Story intents (`com.instagram.share.ADD_TO_STORY`)
 * using only zero-permission Photo Picker `content://` URIs.
 */
object StoryShareHelper {
    const val ACTION_ADD_TO_STORY = "com.instagram.share.ADD_TO_STORY"
    const val INSTAGRAM_PACKAGE = InstagramSelectors.PACKAGE_NAME

    fun normalizeMentionHandle(raw: String): String {
        val trimmed = raw.trim()
            .trimEnd(',', '.', ';', ':', '!', '?')
            .replace(Regex("\\s+"), "")
        if (trimmed.isEmpty()) return ""
        val withoutLeadingAt = trimmed.trimStart('@')
        if (withoutLeadingAt.isEmpty()) return ""
        return "@$withoutLeadingAt"
    }

    fun buildStoryExtrasSummary(musicQuery: String, mentionHandle: String): String {
        val parts = mutableListOf<String>()
        val cleanMention = normalizeMentionHandle(mentionHandle)
        val cleanSong = musicQuery.trim()
        if (cleanMention.isNotEmpty()) parts += cleanMention
        if (cleanSong.isNotEmpty()) parts += "Song: $cleanSong"
        return parts.joinToString(" • ")
    }

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            cm.setPrimaryClip(ClipData.newPlainText(label, clean))
            true
        }.getOrDefault(false)
    }

    fun buildAddToStoryIntent(context: Context, mediaUri: Uri, mimeType: String? = null): Intent {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(mediaUri) }.getOrNull()
            ?: "image/*"
        return Intent(ACTION_ADD_TO_STORY).apply {
            setDataAndType(mediaUri, resolvedMime)
            putExtra("source_application", context.packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("story_media", mediaUri)
        }
    }

    fun buildFallbackSendIntent(context: Context, mediaUri: Uri, mimeType: String? = null): Intent {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(mediaUri) }.getOrNull()
            ?: "image/*"
        return Intent(Intent.ACTION_SEND).apply {
            type = resolvedMime
            setPackage(INSTAGRAM_PACKAGE)
            putExtra(Intent.EXTRA_STREAM, mediaUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("story_media", mediaUri)
        }
    }

    fun isInstagramInstalled(context: Context): Boolean =
        runCatching {
            context.packageManager.getLaunchIntentForPackage(INSTAGRAM_PACKAGE) != null
        }.getOrDefault(false)

    fun launchInstagramStory(
        context: Context,
        mediaUri: Uri,
        mimeType: String? = null,
        musicQuery: String = "",
        mentionHandle: String = ""
    ): StoryLaunchResult {
        if (!isInstagramInstalled(context)) {
            return StoryLaunchResult.InstagramNotInstalled
        }
        val cleanMention = normalizeMentionHandle(mentionHandle)
        if (cleanMention.isNotEmpty()) {
            copyToClipboard(context, "Joya Story Mention", cleanMention)
        } else if (musicQuery.isNotBlank()) {
            copyToClipboard(context, "Joya Story Song", musicQuery.trim())
        }

        runCatching {
            context.grantUriPermission(
                INSTAGRAM_PACKAGE,
                mediaUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val addIntent = buildAddToStoryIntent(context, mediaUri, mimeType)
        val canHandleAdd = runCatching {
            addIntent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
        if (canHandleAdd) {
            return runCatching {
                context.startActivity(addIntent)
                StoryLaunchResult.Launched("add_to_story_intent")
            }.getOrElse { StoryLaunchResult.Failed(it.message ?: "Failed to launch Add to Story") }
        }

        val sendIntent = buildFallbackSendIntent(context, mediaUri, mimeType)
        return runCatching {
            context.startActivity(sendIntent)
            StoryLaunchResult.Launched("action_send_instagram")
        }.getOrElse { StoryLaunchResult.Failed(it.message ?: "Failed to share media to Instagram") }
    }
}
