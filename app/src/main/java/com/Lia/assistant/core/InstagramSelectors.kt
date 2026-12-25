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

    fun loadLike(context: Context): SelectorSpec = loadOverride(context, "like", DEFAULT_LIKE)
    fun loadShare(context: Context): SelectorSpec = loadOverride(context, "share", DEFAULT_SHARE)
    fun loadAddToStory(context: Context): SelectorSpec = loadOverride(context, "add_to_story", DEFAULT_ADD_TO_STORY)
    fun loadInstall(context: Context): SelectorSpec = loadOverride(context, "install", DEFAULT_INSTALL)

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
