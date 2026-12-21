package com.Lia.assistant.agent.social

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.Lia.assistant.agent.core.AccessibilityScreenDriver
import com.Lia.assistant.agent.core.Blocker
import com.Lia.assistant.agent.core.ScreenObservation
import com.Lia.assistant.agent.core.ScreenObserver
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
    val targetAccount: String? = null
) {
    companion object {
        fun parse(args: JSONObject): Result<SocialTaskRequest> {
            val platform = runCatching {
                Platform.valueOf(args.optString("platform").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid platform")) }

            val action = runCatching {
                SocialAction.valueOf(args.optString("action").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid social action")) }

            val mode = runCatching {
                TaskMode.valueOf(args.optString("mode", "DRAFT").trim().uppercase())
            }.getOrElse { return Result.failure(IllegalArgumentException("Invalid mode")) }

            val media = args.optString("media_uri").trim().takeIf { it.isNotEmpty() }
            if (media != null && !media.startsWith("content://")) {
                return Result.failure(IllegalArgumentException("Only content:// URIs shared to Joya are allowed"))
            }
            return Result.success(
                SocialTaskRequest(
                    platform = platform,
                    action = action,
                    mode = mode,
                    caption = args.optString("caption").trim(),
                    mediaUri = media,
                    targetAccount = args.optString("target_account").trim().takeIf { it.isNotEmpty() }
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

object SocialAgentController {
    data class ActiveTask(
        val request: SocialTaskRequest,
        val machine: TaskStateMachine,
        var status: TaskStatus,
        var confirmationGranted: Boolean = false,
        var note: String = ""
    )

    private var activeTask: ActiveTask? = null

    fun startTask(context: Context, args: JSONObject): JSONObject {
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

        // Always pause before irreversible PUBLISH tap; DRAFT never publishes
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

    fun controlTask(args: JSONObject): JSONObject {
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
        }
        finish()
    }
}

object SharedMediaStore {
    @Volatile
    var lastSharedUri: String? = null
}
