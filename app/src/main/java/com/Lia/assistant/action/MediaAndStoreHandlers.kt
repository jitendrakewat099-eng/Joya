package com.Lia.assistant.action

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.Lia.assistant.core.BlockedCallersStore
import com.Lia.assistant.core.FrequentCallersStore
import com.Lia.assistant.data.YouTubeApiKeyStore
import com.Lia.assistant.voice.ZoyaGlowController
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Shared real Android handlers for storage percentage, YouTube/local music launch,
 * Play Store download (confirmation-first), privacy-gated location sharing, and blocked callers.
 */
object MediaAndStoreHandlers {
    fun getStorageStatus(): JSONObject = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes.coerceAtLeast(1L)
        val freeBytes = stat.availableBytes.coerceAtLeast(0L)
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPct = ((usedBytes * 100.0) / totalBytes).toInt().coerceIn(0, 100)
        val totalGb = String.format(Locale.US, "%.1f", totalBytes / 1_073_741_824.0)
        val freeGb = String.format(Locale.US, "%.1f", freeBytes / 1_073_741_824.0)
        JSONObject()
            .put("result", "ok")
            .put("used_percent", usedPct)
            .put("free_percent", 100 - usedPct)
            .put("total_gb", totalGb)
            .put("free_gb", freeGb)
            .put("spoken_hindi", "स्टोरेज $usedPct% भरा है, $freeGb GB खाली है।")
    }.getOrElse {
        JSONObject().put("result", "storage_unavailable")
    }

    fun isAudioActive(context: Context): Boolean = runCatching {
        context.getSystemService(AudioManager::class.java)?.isMusicActive == true
    }.getOrDefault(false)

    fun openYouTubeQuery(context: Context, query: String): JSONObject {
        val q = query.trim()
        if (q.isEmpty()) return JSONObject().put("error", "missing_query")
        val encoded = URLEncoder.encode(q, Charsets.UTF_8.name())
        val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedApp = runCatching {
            context.applicationContext.startActivity(ytIntent)
            true
        }.getOrDefault(false)
        if (!launchedApp) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedWeb = runCatching {
                context.applicationContext.startActivity(webIntent)
                true
            }.getOrDefault(false)
            if (!openedWeb) {
                return JSONObject().put("result", "youtube_unavailable").put("query", q)
            }
        }
        return JSONObject()
            .put("result", "youtube_opened")
            .put("query", q)
            .put("audio_active_now", isAudioActive(context))
            .put("task_format", "कार्य: वीडियो खोलना | ऐप: YouTube | टेक्स्ट: $q")
    }

    suspend fun playYouTubeSong(context: Context, query: String): JSONObject {
        val q = query.trim()
        if (q.isEmpty()) return JSONObject().put("error", "missing_query")

        val apiKey = YouTubeApiKeyStore.getKey(context)
        if (apiKey.isEmpty()) {
            return openYouTubeQuery(context, q)
                .put("fallback_reason", "missing_youtube_api_key")
                .put("note", "Add a YouTube Data API key in Settings to auto-play the first video directly.")
        }

        val matches = YouTubeSearchClient.searchTopVideos(
            apiKey = apiKey,
            query = q,
            maxResults = YouTubeSearchClient.DEFAULT_MAX_RESULTS
        )
        val firstStep = YouTubeQueueStore.setQueue(q, matches)
            ?: return openYouTubeQuery(context, q)
                .put("fallback_reason", "youtube_search_failed")

        return launchYouTubeVideo(context, firstStep)
    }

    fun playQueueStep(context: Context, direction: Int): JSONObject {
        if (!YouTubeQueueStore.hasQueue()) {
            return JSONObject()
                .put("result", "queue_empty")
                .put("spoken_hindi", "अभी कोई गाना लिस्ट में याद नहीं है, पहले कोई गाना चलाने को बोलो।")
        }
        val step = if (direction >= 0) YouTubeQueueStore.next() else YouTubeQueueStore.previous()
        if (step == null) {
            return if (direction >= 0) {
                JSONObject()
                    .put("result", "end_of_queue")
                    .put("queue_size", YouTubeQueueStore.size())
                    .put("spoken_hindi", "लिस्ट का आख़िरी गाना चल रहा है, कोई नया गाना खोजूँ?")
            } else {
                JSONObject()
                    .put("result", "start_of_queue")
                    .put("queue_size", YouTubeQueueStore.size())
                    .put("spoken_hindi", "ये लिस्ट का पहला गाना है।")
            }
        }
        return launchYouTubeVideo(context, step)
    }

    private fun launchYouTubeVideo(context: Context, step: YouTubeQueueStore.QueueStep): JSONObject {
        val videoId = step.match.videoId
        val appDeepLinkIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val watchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val opened = runCatching {
            context.applicationContext.startActivity(appDeepLinkIntent)
            true
        }.getOrDefault(false) || runCatching {
            context.applicationContext.startActivity(watchIntent)
            true
        }.getOrDefault(false) || runCatching {
            context.applicationContext.startActivity(webIntent)
            true
        }.getOrDefault(false)

        if (!opened) {
            return JSONObject()
                .put("result", "youtube_unavailable")
                .put("query", step.query)
                .put("video_id", videoId)
        }

        YouTubeQueueStore.markOpened(step.match)
        val displayTitle = step.match.title.ifBlank { step.query }
        return JSONObject()
            .put("result", "youtube_video_opened")
            .put("query", step.query)
            .put("video_id", videoId)
            .put("title", step.match.title)
            .put("channel", step.match.channelTitle)
            .put("queue_index", step.index + 1)
            .put("queue_size", step.total)
            .put("audio_active_now", isAudioActive(context))
            .put("spoken_hindi", "$displayTitle चला रही हूँ।")
            .put("task_format", "कार्य: गाना चलाना (${step.index + 1}/${step.total}) | ऐप: YouTube | वीडियो: $displayTitle")
    }

    fun playMusicQuery(context: Context, query: String): JSONObject {
        val q = query.trim()
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(android.app.SearchManager.QUERY, q)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
        return JSONObject()
            .put("result", if (opened) "music_player_opened" else "music_player_unavailable")
            .put("query", q)
            .put("audio_active_now", isAudioActive(context))
            .put("note", if (opened) "Works with local offline music players or Spotify/YT Music." else "No default music player handled the search intent.")
    }

    fun downloadAppFromPlayStore(context: Context, appName: String, confirmed: Boolean): JSONObject {
        val name = appName.trim()
        if (name.isEmpty()) return JSONObject().put("error", "missing_app_name")
        val blocked = com.Lia.assistant.core.AppManagerCore.isBlockedAppOrQuery(name)
        if (blocked != null) {
            return JSONObject()
                .put("result", "blocked_unsafe_app")
                .put("app_name", name)
                .put("warning_hindi", blocked)
        }
        val bankingNote = if (com.Lia.assistant.core.AppManagerCore.isBankingOrUpiQuery(name)) {
            " बैंकिंग/UPI ऐप केवल आधिकारिक Google Play Store या बैंक की असली वेबसाइट से ही लें।"
        } else ""
        if (!confirmed) {
            ZoyaGlowController.triggerAlert("confirmation_pending", "Confirm $name".take(20), holdMs = 4_000L)
            return JSONObject()
                .put("result", "confirmation_required")
                .put("app_name", name)
                .put("ask_hindi", com.Lia.assistant.core.AppManagerCore.formatDownloadConfirmHindi(name) + bankingNote)
                .put("note", "Confirm app name, developer, size, rating, and whether it is free or paid before opening Play Store.")
        }
        val encoded = URLEncoder.encode(name, Charsets.UTF_8.name())
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$encoded&c=apps")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            context.applicationContext.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (!openedMarket) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$encoded&c=apps")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openedWeb = runCatching {
                context.applicationContext.startActivity(webIntent)
                true
            }.getOrDefault(false)
            if (!openedWeb) return JSONObject().put("result", "play_store_unavailable")
        }
        return JSONObject()
            .put("result", "play_store_opened")
            .put("app_name", name)
            .put("honesty_note", "Verify publisher name and price on Play Store before tapping Install. Unknown APK sideloading is disabled for safety.")
    }

    fun shareLocation(
        context: Context,
        recipient: String,
        isLive: Boolean,
        durationMinutes: Int,
        confirmed: Boolean
    ): JSONObject {
        val cleanRecipient = recipient.trim()
        val safeDuration = if (durationMinutes <= 0) 60 else durationMinutes.coerceIn(5, 480)
        if (!confirmed) {
            ZoyaGlowController.triggerAlert("confirmation_pending", "Location Share", holdMs = 4_500L)
            return JSONObject()
                .put("result", "confirmation_required")
                .put("recipient", cleanRecipient)
                .put("is_live", isLive)
                .put("duration_minutes", safeDuration)
                .put("note", "Location is private. Confirm recipient name and duration ($safeDuration minutes) explicitly before sharing.")
        }
        // Open Google Maps / location sharing UI safely without silent background GPS tracking
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
        return JSONObject()
            .put("result", if (opened) "location_picker_opened" else "maps_unavailable")
            .put("recipient", cleanRecipient)
            .put("is_live", isLive)
            .put("duration_minutes", safeDuration)
            .put("note", "Confirm the pin/share button inside Maps or WhatsApp to complete location sharing.")
    }

    fun blockNumber(context: Context, number: String, label: String, confirmed: Boolean): JSONObject {
        val cleanNum = number.trim()
        if (cleanNum.isEmpty()) return JSONObject().put("error", "missing_number")
        val norm = BlockedCallersStore.normalizeNumber(cleanNum)
        val isFav = FrequentCallersStore.getFavorites(context).any {
            BlockedCallersStore.normalizeNumber(it.number) == norm
        }
        val isSaved = runCatching {
            ContactResolver.lookup(context, cleanNum) is ContactResolver.LookupResult.Found
        }.getOrDefault(false)

        if ((isFav || isSaved) && !confirmed) {
            return JSONObject()
                .put("result", "confirmation_required_saved_contact")
                .put("number", cleanNum)
                .put("note", "यह नंबर आपके सेव कॉन्टैक्ट/पसंदीदा लिस्ट में है। ब्लॉक करने से पहले हाँ पूछें।")
        }
        BlockedCallersStore.block(context, cleanNum, label, reason = "user_command")
        return JSONObject()
            .put("result", "number_blocked")
            .put("number", cleanNum)
            .put("label", label.ifBlank { cleanNum })
    }

    fun unblockNumber(context: Context, number: String): JSONObject {
        BlockedCallersStore.unblock(context, number)
        return JSONObject()
            .put("result", "number_unblocked")
            .put("number", number)
    }

    fun getBlockedNumbers(context: Context): JSONObject {
        val items = BlockedCallersStore.getBlocked(context)
        return JSONObject()
            .put("result", "ok")
            .put("count", items.size)
            .put("blocked", BlockedCallersStore.toJsonArray(items))
    }
}
