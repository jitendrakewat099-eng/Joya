package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Centralized UI selector configuration for Instagram and app-install buttons.
 * If Instagram changes its layout/resource IDs, only this config file (or the JSON
 * override in SharedPreferences) needs to be updated — never hardcoded coordinates.
 */
data class SelectorSpec(
    val resourceIds: List<String>,
    val contentLabels: List<String>
)

object InstagramSelectors {
    const val PACKAGE_NAME = "com.instagram.android"

    val DEFAULT_LIKE = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/like_button",
            "com.instagram.android:id/row_feed_button_like",
            "com.instagram.android:id/clips_viewer_like_button"
        ),
        contentLabels = listOf("Like", "पसंद करें", "लाइक")
    )

    val DEFAULT_LIKED_INDICATORS = listOf("Liked", "Unlike", "पसंद किया गया", "लाइक किया")

    val DEFAULT_SHARE = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/share_button",
            "com.instagram.android:id/row_feed_button_share",
            "com.instagram.android:id/direct_share_button"
        ),
        contentLabels = listOf("Send", "Share", "शेयर", "भेजें")
    )

    val DEFAULT_ADD_TO_STORY = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/add_to_story_button",
            "com.instagram.android:id/share_to_story_button"
        ),
        contentLabels = listOf("Add reel to your story", "Add to story", "Add post to your story", "स्टोरी में जोड़ें", "Your story")
    )

    val DEFAULT_INSTALL = SelectorSpec(
        resourceIds = listOf(
            "com.android.vending:id/0_resource_name_obfuscated",
            "com.instagram.android:id/install_button"
        ),
        contentLabels = listOf("Install", "इंस्टॉल करें", "इंस्टॉल")
    )

    val DEFAULT_STICKERS = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/sticker_tray_button",
            "com.instagram.android:id/story_sticker_button",
            "com.instagram.android:id/asset_button"
        ),
        contentLabels = listOf("Stickers", "Sticker", "Add sticker", "स्टिकर", "स्टिकर्स")
    )

    val DEFAULT_MUSIC_STICKER = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/music_sticker_button",
            "com.instagram.android:id/clips_music_button"
        ),
        contentLabels = listOf("Music", "MUSIC", "संगीत", "गाना", "Audio")
    )

    val DEFAULT_MUSIC_SEARCH = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/music_search_edit_text",
            "com.instagram.android:id/search_bar_real",
            "com.instagram.android:id/row_search_edit_text"
        ),
        contentLabels = listOf("Search music", "Search", "गाना खोजें", "खोजें")
    )

    val DEFAULT_MENTION_STICKER = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/mention_sticker_button"
        ),
        contentLabels = listOf("@Mention", "Mention", "मेंशन", "@मेंशन")
    )

    val DEFAULT_MENTION_INPUT = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/mention_sticker_edit_text",
            "com.instagram.android:id/sticker_edit_text"
        ),
        contentLabels = listOf("@username", "Mention", "Type a username", "मेंशन")
    )

    val DEFAULT_STORY_DONE = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/done_button",
            "com.instagram.android:id/music_editor_done_button",
            "com.instagram.android:id/text_tool_done_button"
        ),
        contentLabels = listOf("Done", "हो गया", "पूरा हुआ")
    )

    val DEFAULT_PUBLISH_STORY = SelectorSpec(
        resourceIds = listOf(
            "com.instagram.android:id/story_share_controls_your_story_button",
            "com.instagram.android:id/recipient_picker_share_button",
            "com.instagram.android:id/share_to_your_story_button"
        ),
        contentLabels = listOf("Your story", "Your Story", "Share", "आपकी स्टोरी", "स्टोरी शेयर करें", "शेयर करें")
    )

    fun loadLike(context: Context): SelectorSpec = loadOverride(context, "like", DEFAULT_LIKE)
    fun loadShare(context: Context): SelectorSpec = loadOverride(context, "share", DEFAULT_SHARE)
    fun loadAddToStory(context: Context): SelectorSpec = loadOverride(context, "add_to_story", DEFAULT_ADD_TO_STORY)
    fun loadInstall(context: Context): SelectorSpec = loadOverride(context, "install", DEFAULT_INSTALL)
    fun loadStickers(context: Context): SelectorSpec = loadOverride(context, "stickers", DEFAULT_STICKERS)
    fun loadMusicSticker(context: Context): SelectorSpec = loadOverride(context, "music_sticker", DEFAULT_MUSIC_STICKER)
    fun loadMusicSearch(context: Context): SelectorSpec = loadOverride(context, "music_search", DEFAULT_MUSIC_SEARCH)
    fun loadMentionSticker(context: Context): SelectorSpec = loadOverride(context, "mention_sticker", DEFAULT_MENTION_STICKER)
    fun loadMentionInput(context: Context): SelectorSpec = loadOverride(context, "mention_input", DEFAULT_MENTION_INPUT)
    fun loadStoryDone(context: Context): SelectorSpec = loadOverride(context, "story_done", DEFAULT_STORY_DONE)
    fun loadPublishStory(context: Context): SelectorSpec = loadOverride(context, "publish_story", DEFAULT_PUBLISH_STORY)

    fun isLikedLabel(label: String): Boolean {
        val clean = label.trim().lowercase()
        return DEFAULT_LIKED_INDICATORS.any { clean.contains(it.lowercase()) }
    }

    private fun loadOverride(context: Context, key: String, fallback: SelectorSpec): SelectorSpec {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.IG_SELECTORS_JSON, "")
        if (raw.isBlank()) return fallback
        return runCatching {
            val obj = JSONObject(raw).optJSONObject(key) ?: return fallback
            val ids = obj.optJSONArray("resource_ids")?.toStringList().orEmpty()
            val labels = obj.optJSONArray("content_labels")?.toStringList().orEmpty()
            SelectorSpec(
                resourceIds = ids.ifEmpty { fallback.resourceIds },
                contentLabels = labels.ifEmpty { fallback.contentLabels }
            )
        }.getOrDefault(fallback)
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) {
            val s = optString(i).trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}
