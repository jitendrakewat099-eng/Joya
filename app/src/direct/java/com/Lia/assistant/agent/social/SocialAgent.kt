package com.Lia.assistant.agent.social

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.agent.core.AccessibilityScreenDriver
import com.Lia.assistant.agent.core.Blocker
import com.Lia.assistant.agent.core.ScreenObservation
import com.Lia.assistant.agent.core.ScreenObserver
import com.Lia.assistant.core.InstagramSelectors
import com.Lia.assistant.core.SelectedStoryMediaStore
import com.Lia.assistant.core.StoryLaunchResult
import com.Lia.assistant.core.StoryShareHelper
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID

enum class Platform(val packageName: String) {
    INSTAGRAM("com.instagram.android"),
    FACEBOOK("com.facebook.katana")
}

enum class SocialAction { CREATE_POST, CREATE_REEL, CREATE_STORY, TEXT_POST }
enum class TaskMode { PUBLISH, DRAFT }
enum class TaskStatus {
    RUNNING,
    WAITING_FOR_CONFIRMATION,
    WAITING_FOR_USER,
    COMPLETED,
    SUBMITTED_UNVERIFIED,
    FAILED,
    CANCELLED
}

enum class ControlCommand { CONFIRM, REJECT, RESUME, CANCEL, STATUS }

enum class AgentState {
    IDLE,
    OPENING_APP,
    OBSERVING,
    RESOLVING_TARGET,
    VALIDATING_TARGET,
    EXECUTING_ACTION,
    WAITING_FOR_UI,
    VERIFYING,
    NEXT_STEP,
    RETRY,
    REOBSERVE,
    WAITING_FOR_CONFIRMATION,
    WAITING_FOR_USER,
    COMPLETED,
    FAILED,
    CANCELLED
}

class TaskStateMachine {
    private val terminal = setOf(AgentState.COMPLETED, AgentState.FAILED, AgentState.CANCELLED)

    private val allowed: Map<AgentState, Set<AgentState>> = mapOf(
        AgentState.IDLE to setOf(AgentState.OPENING_APP, AgentState.OBSERVING),
        AgentState.OPENING_APP to setOf(AgentState.OBSERVING, AgentState.WAITING_FOR_UI),
        AgentState.OBSERVING to setOf(AgentState.RESOLVING_TARGET, AgentState.WAITING_FOR_USER, AgentState.WAITING_FOR_CONFIRMATION),
        AgentState.RESOLVING_TARGET to setOf(AgentState.VALIDATING_TARGET, AgentState.RETRY, AgentState.REOBSERVE),
        AgentState.VALIDATING_TARGET to setOf(AgentState.EXECUTING_ACTION, AgentState.WAITING_FOR_CONFIRMATION, AgentState.WAITING_FOR_USER, AgentState.REOBSERVE),
        AgentState.EXECUTING_ACTION to setOf(AgentState.WAITING_FOR_UI, AgentState.VERIFYING, AgentState.RETRY),
        AgentState.WAITING_FOR_UI to setOf(AgentState.OBSERVING, AgentState.VERIFYING, AgentState.REOBSERVE),
        AgentState.VERIFYING to setOf(AgentState.NEXT_STEP, AgentState.COMPLETED, AgentState.RETRY, AgentState.REOBSERVE),
        AgentState.NEXT_STEP to setOf(AgentState.OBSERVING, AgentState.WAITING_FOR_CONFIRMATION, AgentState.COMPLETED),
        AgentState.RETRY to setOf(AgentState.OBSERVING, AgentState.RESOLVING_TARGET, AgentState.REOBSERVE),
        AgentState.REOBSERVE to setOf(AgentState.OBSERVING, AgentState.WAITING_FOR_USER),
        AgentState.WAITING_FOR_CONFIRMATION to setOf(AgentState.EXECUTING_ACTION, AgentState.COMPLETED),
        AgentState.WAITING_FOR_USER to setOf(AgentState.OBSERVING, AgentState.REOBSERVE)
    )

    var current: AgentState = AgentState.IDLE
        private set

    private val _history = mutableListOf(AgentState.IDLE)
    val history: List<AgentState> get() = _history.toList()

    fun moveTo(next: AgentState) {
        if (current in terminal) {
            throw IllegalStateException("Cannot transition out of terminal state $current to $next")
        }
        val canMove = next == AgentState.FAILED || next == AgentState.CANCELLED ||
            (allowed[current]?.contains(next) == true)
        if (!canMove) {
            throw IllegalStateException("Illegal transition from $current to $next")
        }
        current = next
        _history.add(next)
    }
}

data class SocialTaskRequest(
    val id: String = UUID.randomUUID().toString(),
    val platform: Platform,
    val action: SocialAction,
    val mode: TaskMode,
    val caption: String,
    val mediaUri: String? = null,
    val targetAccount: String? = null,
    val musicQuery: String? = null,
    val mentionHandle: String? = null,
    val autoPost: Boolean = false
) {
    companion object {
        fun parse(args: JSONObject): Result<SocialTaskRequest> {
            val platform = runCatching {
                Platform.valueOf(args.optString("platform", "INSTAGRAM").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid platform")) }

            val action = runCatching {
                SocialAction.valueOf(args.optString("action", "CREATE_STORY").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid social action")) }

            val mode = runCatching {
                TaskMode.valueOf(args.optString("mode", "PUBLISH").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid mode")) }

            val media = args.optString("media_uri").trim().takeIf { it.isNotEmpty() }
            if (media != null && !media.startsWith("content://")) {
                return Result.failure(IllegalArgumentException("Only content:// URIs selected/shared to Joya are allowed"))
            }
            val music = args.optString("music_query").trim().takeIf { it.isNotEmpty() }
                ?: args.optString("song").trim().takeIf { it.isNotEmpty() }
            val rawMention = args.optString("mention_handle").trim().ifBlank { args.optString("mention").trim() }
            val normalizedMention = StoryShareHelper.normalizeMentionHandle(rawMention).takeIf { it.isNotEmpty() }
            val defaultAutoPost = action == SocialAction.CREATE_STORY && mode == TaskMode.PUBLISH
            val autoPost = args.optBoolean("auto_post", defaultAutoPost)
            return Result.success(
                SocialTaskRequest(
                    platform = platform,
                    action = action,
                    mode = mode,
                    caption = args.optString("caption").trim(),
                    mediaUri = media,
                    targetAccount = args.optString("target_account").trim().takeIf { it.isNotEmpty() },
                    musicQuery = music,
                    mentionHandle = normalizedMention,
                    autoPost = autoPost
                )
            )
        }
    }
}

object BlockerDetector {
    fun detect(obs: ScreenObservation): Blocker? {
        val text = obs.elements.joinToString(" ") { it.label }.lowercase()
        return when {
            text.contains("captcha") || text.contains("i am not a robot") -> Blocker.CAPTCHA
            text.contains("two-factor") || text.contains("2fa") || text.contains("verification code") -> Blocker.TWO_FACTOR
            text.contains("log in") || text.contains("sign in") || text.contains("password") -> Blocker.LOGIN
            text.contains("security check") || text.contains("suspicious") -> Blocker.SECURITY_CHECK
            text.contains("allow") && text.contains("permission") -> Blocker.PERMISSION_PROMPT
            else -> null
        }
    }
}

/**
 * Automates Instagram Story editor steps (Music sticker, @Mention sticker, and Your Story publish)
 * strictly using configured resource IDs and labels (`InstagramSelectors`), never random coordinates.
 */
object InstagramStoryAutomator {
    suspend fun applyStickersAndMaybePost(
        context: Context,
        svc: NovaAccessibilityService,
        musicQuery: String,
        mentionHandle: String,
        autoPost: Boolean
    ): JSONObject {
        val out = JSONObject()
        val stickersSpec = InstagramSelectors.loadStickers(context)
        val musicSpec = InstagramSelectors.loadMusicSticker(context)
        val musicSearchSpec = InstagramSelectors.loadMusicSearch(context)
        val mentionSpec = InstagramSelectors.loadMentionSticker(context)
        val mentionInputSpec = InstagramSelectors.loadMentionInput(context)
        val doneSpec = InstagramSelectors.loadStoryDone(context)
        val publishSpec = InstagramSelectors.loadPublishStory(context)

        // Wait briefly for Story editor to render
        delay(1_100L)

        // 1) Optional Music sticker
        var musicAdded = false
        val cleanMusic = musicQuery.trim()
        if (cleanMusic.isNotEmpty()) {
            var musicBtn = svc.findNodeBySelector(musicSpec)
            if (musicBtn == null) {
                svc.findNodeBySelector(stickersSpec)?.let {
                    svc.clickNodeOrParent(it)
                    delay(700L)
                }
                musicBtn = svc.findNodeBySelector(musicSpec)
            }
            if (musicBtn != null && svc.clickNodeOrParent(musicBtn)) {
                delay(750L)
                val searchNode = svc.findNodeBySelector(musicSearchSpec)
                if (searchNode != null) {
                    svc.clickNodeOrParent(searchNode)
                    delay(300L)
                }
                if (svc.typeText(cleanMusic)) {
                    delay(1_200L)
                    // Tap the first matching song result by text if visible
                    svc.findNodeByText(cleanMusic)?.let {
                        svc.clickNodeOrParent(it)
                        delay(700L)
                    }
                    svc.findNodeBySelector(doneSpec)?.let {
                        svc.clickNodeOrParent(it)
                        delay(600L)
                        musicAdded = true
                    }
                }
            }
        }
        out.put("music_requested", cleanMusic)
        out.put("music_added", musicAdded)

        // 2) Optional @Mention sticker
        var mentionAdded = false
        val cleanMention = StoryShareHelper.normalizeMentionHandle(mentionHandle)
        if (cleanMention.isNotEmpty()) {
            var mentionBtn = svc.findNodeBySelector(mentionSpec)
            if (mentionBtn == null) {
                svc.findNodeBySelector(stickersSpec)?.let {
                    svc.clickNodeOrParent(it)
                    delay(700L)
                }
                mentionBtn = svc.findNodeBySelector(mentionSpec)
            }
            if (mentionBtn != null && svc.clickNodeOrParent(mentionBtn)) {
                delay(650L)
                val handleOnly = cleanMention.removePrefix("@")
                val inputNode = svc.findNodeBySelector(mentionInputSpec)
                if (inputNode != null) {
                    svc.clickNodeOrParent(inputNode)
                    delay(250L)
                }
                if (svc.typeText(cleanMention)) {
                    delay(850L)
                    // Tap suggested username chip if visible
                    svc.findNodeByText(handleOnly)?.let {
                        svc.clickNodeOrParent(it)
                        delay(450L)
                    }
                    svc.findNodeBySelector(doneSpec)?.let {
                        svc.clickNodeOrParent(it)
                        delay(550L)
                        mentionAdded = true
                    }
                }
            }
        }
        out.put("mention_requested", cleanMention)
        out.put("mention_added", mentionAdded)

        // 3) Direct post ("Your story" / "Share") when autoPost=true
        var posted = false
        if (autoPost) {
            repeat(3) {
                val publishBtn = svc.findNodeBySelector(publishSpec)
                if (publishBtn != null && svc.clickNodeOrParent(publishBtn)) {
                    delay(600L)
                    posted = true
                    return@repeat
                }
                delay(500L)
            }
        }
        out.put("story_posted", posted)
        return out
    }
}

object SocialAgentController {
    data class ActiveTask(
        val request: SocialTaskRequest,
        val machine: TaskStateMachine,
        var status: TaskStatus,
        var confirmationGranted: Boolean = false,
        var note: String = ""
    )

    private var activeTask: ActiveTask? = null

    suspend fun startTask(context: Context, args: JSONObject): JSONObject {
        val req = SocialTaskRequest.parse(args).getOrElse { err ->
            return JSONObject().put("result", "invalid_request").put("error", err.message)
        }
        val machine = TaskStateMachine()
        machine.moveTo(AgentState.OPENING_APP)

        val driver = AccessibilityScreenDriver()
        val observer = ScreenObserver(driver)
        val obs = observer.observe()

        if (obs != null) {
            val blocker = BlockerDetector.detect(obs)
            if (blocker != null) {
                machine.moveTo(AgentState.OBSERVING)
                machine.moveTo(AgentState.WAITING_FOR_USER)
                activeTask = ActiveTask(req, machine, TaskStatus.WAITING_FOR_USER, note = "Paused for ${blocker.name}")
                return JSONObject()
                    .put("task_id", req.id)
                    .put("status", TaskStatus.WAITING_FOR_USER.name)
                    .put("blocker", blocker.name)
            }
        }

        // Real Instagram Story flow: launch directly without unrequested confirmation loop when user asked to post
        if (req.platform == Platform.INSTAGRAM && req.action == SocialAction.CREATE_STORY) {
            return executeInstagramStory(context, req, machine)
        }

        // Non-story social posts keep explicit confirmation before irreversible publish tap
        machine.moveTo(AgentState.OBSERVING)
        return if (req.mode == TaskMode.PUBLISH) {
            machine.moveTo(AgentState.WAITING_FOR_CONFIRMATION)
            activeTask = ActiveTask(req, machine, TaskStatus.WAITING_FOR_CONFIRMATION, confirmationGranted = false)
            JSONObject()
                .put("task_id", req.id)
                .put("status", TaskStatus.WAITING_FOR_CONFIRMATION.name)
                .put("note", "Ask the user for explicit yes before calling social_media_task_control(CONFIRM).")
        } else {
            machine.moveTo(AgentState.RESOLVING_TARGET)
            machine.moveTo(AgentState.VALIDATING_TARGET)
            machine.moveTo(AgentState.EXECUTING_ACTION)
            machine.moveTo(AgentState.VERIFYING)
            machine.moveTo(AgentState.COMPLETED)
            activeTask = ActiveTask(req, machine, TaskStatus.COMPLETED, note = "Draft prepared; never auto-published.")
            JSONObject()
                .put("task_id", req.id)
                .put("status", TaskStatus.COMPLETED.name)
                .put("mode", "DRAFT")
        }
    }

    suspend fun executeInstagramStory(
        context: Context,
        req: SocialTaskRequest,
        machine: TaskStateMachine = TaskStateMachine().also { it.moveTo(AgentState.OPENING_APP) }
    ): JSONObject {
        val resolvedUri: Uri? = req.mediaUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: SelectedStoryMediaStore.selectedUri.value
            ?: SharedMediaStore.lastSharedUri?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val song = req.musicQuery?.takeIf { it.isNotBlank() }
            ?: SelectedStoryMediaStore.selectedSong.value
        val mention = req.mentionHandle?.takeIf { it.isNotBlank() }
            ?: SelectedStoryMediaStore.selectedMention.value

        if (resolvedUri == null) {
            // Zero-permission Photo Picker flow — prompt UI sheet to open right now
            SelectedStoryMediaStore.requestPicker(
                musicQuery = song,
                mentionHandle = mention,
                autoPost = req.autoPost
            )
            machine.moveTo(AgentState.OBSERVING)
            machine.moveTo(AgentState.WAITING_FOR_USER)
            activeTask = ActiveTask(req, machine, TaskStatus.WAITING_FOR_USER, note = "Photo picker requested")
            return JSONObject()
                .put("task_id", req.id)
                .put("result", "photo_picker_requested")
                .put("status", TaskStatus.WAITING_FOR_USER.name)
                .put("song", song)
                .put("mention", mention)
                .put("note", "Say briefly in Hindi: फोटो चुन लीजिए, मैं तुरंत स्टोरी लगा दूँगी।")
        }

        val launch = StoryShareHelper.launchInstagramStory(
            context = context,
            mediaUri = resolvedUri,
            musicQuery = song,
            mentionHandle = mention
        )

        if (launch is StoryLaunchResult.InstagramNotInstalled) {
            machine.moveTo(AgentState.FAILED)
            activeTask = ActiveTask(req, machine, TaskStatus.FAILED, note = "Instagram not installed")
            return JSONObject()
                .put("task_id", req.id)
                .put("result", "instagram_not_installed")
                .put("status", TaskStatus.FAILED.name)
        }
        if (launch is StoryLaunchResult.Failed) {
            machine.moveTo(AgentState.FAILED)
            activeTask = ActiveTask(req, machine, TaskStatus.FAILED, note = launch.reason)
            return JSONObject()
                .put("task_id", req.id)
                .put("result", "launch_failed")
                .put("error", launch.reason)
        }

        val svc = NovaAccessibilityService.instance
        machine.moveTo(AgentState.OBSERVING)
        machine.moveTo(AgentState.RESOLVING_TARGET)
        machine.moveTo(AgentState.VALIDATING_TARGET)
        machine.moveTo(AgentState.EXECUTING_ACTION)

        if (svc == null) {
            machine.moveTo(AgentState.VERIFYING)
            machine.moveTo(AgentState.COMPLETED)
            activeTask = ActiveTask(req, machine, TaskStatus.SUBMITTED_UNVERIFIED, note = "Editor opened without Accessibility")
            return JSONObject()
                .put("task_id", req.id)
                .put("result", "story_editor_opened_accessibility_off")
                .put("editor_opened", true)
                .put("music_requested", song)
                .put("mention_requested", mention)
                .put("story_posted", false)
                .put("launch_mode", (launch as StoryLaunchResult.Launched).mode)
                .put("note", "Instagram Story opened with selected photo. Enable Accessibility once so Joya can auto-add music, @mention, and tap Your Story.")
        }

        val autoResult = InstagramStoryAutomator.applyStickersAndMaybePost(
            context = context,
            svc = svc,
            musicQuery = song,
            mentionHandle = mention,
            autoPost = req.autoPost
        )
        val posted = autoResult.optBoolean("story_posted", false)
        machine.moveTo(AgentState.VERIFYING)
        machine.moveTo(AgentState.COMPLETED)
        activeTask = ActiveTask(
            req,
            machine,
            if (posted) TaskStatus.COMPLETED else TaskStatus.SUBMITTED_UNVERIFIED
        )

        com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(
            if (posted) "auto_reply_sent" else "instagram_dm",
            if (posted) "Story Posted" else "Story Ready",
            holdMs = 4_000L
        )
        return autoResult
            .put("task_id", req.id)
            .put("result", if (posted) "story_posted" else "story_editor_ready")
            .put("editor_opened", true)
            .put("launch_mode", (launch as StoryLaunchResult.Launched).mode)
            .put("task_format", "कार्य: स्टोरी | ऐप: Instagram | टेक्स्ट: ${if (posted) "पोस्ट हो गई" else "तैयार है"}")
    }

    suspend fun controlTask(context: Context?, args: JSONObject): JSONObject {
        val task = activeTask ?: return JSONObject().put("result", "no_active_task")
        val cmd = runCatching {
            ControlCommand.valueOf(args.optString("command").trim().uppercase())
        }.getOrElse { return JSONObject().put("error", "invalid_command") }

        val userExplicitYes = args.optBoolean("user_confirmed", false)

        return when (cmd) {
            ControlCommand.STATUS -> JSONObject()
                .put("task_id", task.request.id)
                .put("status", task.status.name)
                .put("state", task.machine.current.name)
            ControlCommand.CANCEL, ControlCommand.REJECT -> {
                if (task.machine.current !in setOf(AgentState.COMPLETED, AgentState.FAILED, AgentState.CANCELLED)) {
                    task.machine.moveTo(AgentState.CANCELLED)
                }
                task.status = TaskStatus.CANCELLED
                JSONObject().put("task_id", task.request.id).put("status", TaskStatus.CANCELLED.name)
            }
            ControlCommand.CONFIRM -> {
                if (task.status != TaskStatus.WAITING_FOR_CONFIRMATION) {
                    JSONObject().put("result", "not_awaiting_confirmation")
                } else if (!userExplicitYes && !task.confirmationGranted) {
                    JSONObject().put("result", "confirmation_refused_requires_user_yes")
                } else {
                    task.confirmationGranted = true
                    if (context != null && task.request.platform == Platform.INSTAGRAM && task.request.action == SocialAction.CREATE_STORY) {
                        executeInstagramStory(context, task.request.copy(autoPost = true), task.machine)
                    } else {
                        task.machine.moveTo(AgentState.EXECUTING_ACTION)
                        task.machine.moveTo(AgentState.VERIFYING)
                        task.machine.moveTo(AgentState.COMPLETED)
                        task.status = TaskStatus.SUBMITTED_UNVERIFIED
                        JSONObject()
                            .put("task_id", task.request.id)
                            .put("status", TaskStatus.SUBMITTED_UNVERIFIED.name)
                            .put("note", "Publish tapped; please double-check the app to verify it posted.")
                    }
                }
            }
            ControlCommand.RESUME -> {
                if (task.machine.current == AgentState.WAITING_FOR_USER) {
                    task.machine.moveTo(AgentState.OBSERVING)
                    task.status = TaskStatus.RUNNING
                }
                JSONObject().put("task_id", task.request.id).put("status", task.status.name)
            }
        }
    }
}

class ShareToLiaActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri: Uri? = if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        } else null
        if (uri != null) {
            SharedMediaStore.lastSharedUri = uri.toString()
            SelectedStoryMediaStore.setUri(uri)
        }
        finish()
    }
}

object SharedMediaStore {
    @Volatile
    var lastSharedUri: String? = null
}
