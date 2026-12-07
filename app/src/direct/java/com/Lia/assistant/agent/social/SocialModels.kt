package com.Lia.assistant.agent.social

import com.Lia.assistant.agent.core.ActionExpectation
import com.Lia.assistant.agent.core.Blocker
import com.Lia.assistant.agent.core.BlockerClassifier
import com.Lia.assistant.agent.core.ScreenObservation
import com.Lia.assistant.agent.core.TargetSpec
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class Platform(val packageName: String) {
    INSTAGRAM("com.instagram.android"),
    FACEBOOK("com.facebook.katana")
}

enum class SocialAction {
    CREATE_POST,
    CREATE_REEL,
    CREATE_STORY,
    TEXT_POST
}

enum class TaskMode {
    PUBLISH,
    DRAFT
}

enum class TaskStatus {
    RUNNING,
    WAITING_CONFIRMATION,
    WAITING_USER,
    COMPLETED,
    DRAFT_SAVED,
    SUBMITTED_UNVERIFIED,
    FAILED,
    CANCELLED
}

enum class ControlCommand {
    CONFIRM,
    REJECT,
    RESUME,
    CANCEL,
    STATUS
}

data class PlanStep(
    val name: String,
    val spec: TargetSpec,
    val inputText: String? = null,
    val isIrreversiblePublish: Boolean = false,
    val isDraftSave: Boolean = false,
    val expectation: ActionExpectation = ActionExpectation.WindowChanged
)

data class TaskReport(
    val taskId: String,
    val status: TaskStatus,
    val state: TaskState,
    val message: String,
    val completedSteps: List<String> = emptyList(),
    val blocker: Blocker? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("task_id", taskId)
        .put("status", status.name)
        .put("state", state.name)
        .put("message", message)
        .apply {
            blocker?.let { put("blocker", it.name) }
        }
}

data class SocialTaskRequest(
    val platform: Platform,
    val action: SocialAction,
    val mediaUri: String?,
    val caption: String,
    val mode: TaskMode,
    val targetAccount: String?
) {
    sealed class ParseResult {
        data class Valid(val request: SocialTaskRequest) : ParseResult()
        data class Invalid(val error: String) : ParseResult()
    }

    companion object {
        fun parse(args: JSONObject): ParseResult {
            val platformRaw = args.optString("platform").trim().uppercase()
            val platform = Platform.entries.firstOrNull { it.name == platformRaw }
                ?: return ParseResult.Invalid("Unsupported or missing platform: $platformRaw")

            val actionRaw = args.optString("action").trim().uppercase()
            val action = SocialAction.entries.firstOrNull { it.name == actionRaw }
                ?: return ParseResult.Invalid("Unsupported or missing action: $actionRaw")

            val modeRaw = args.optString("mode").trim().uppercase().ifEmpty { "PUBLISH" }
            val mode = TaskMode.entries.firstOrNull { it.name == modeRaw }
                ?: return ParseResult.Invalid("Invalid mode: $modeRaw")

            val caption = args.optString("caption").trim()
            val mediaUri = args.optString("media_uri").trim().ifEmpty { null }
            val targetAccount = args.optString("target_account").trim().ifEmpty { null }

            if (action == SocialAction.TEXT_POST && platform != Platform.FACEBOOK) {
                return ParseResult.Invalid("TEXT_POST is only supported on Facebook")
            }
            if (action == SocialAction.TEXT_POST && caption.isEmpty()) {
                return ParseResult.Invalid("TEXT_POST requires a non-empty caption")
            }
            if (mediaUri != null && !MediaResolver.isAllowedSharedUri(mediaUri)) {
                return ParseResult.Invalid("media_uri must be a content:// URI shared to Lia")
            }

            return ParseResult.Valid(
                SocialTaskRequest(
                    platform = platform,
                    action = action,
                    mediaUri = mediaUri,
                    caption = caption,
                    mode = mode,
                    targetAccount = targetAccount
                )
            )
        }
    }
}

object MediaResolver {
    private val sharedUris = ConcurrentHashMap.newKeySet<String>()

    fun registerSharedUri(uri: String) {
        if (uri.startsWith("content://")) {
            sharedUris.add(uri)
        }
    }

    fun isAllowedSharedUri(uri: String): Boolean {
        return uri.startsWith("content://")
    }

    fun latestSharedUris(): List<String> = sharedUris.toList()
}

object BlockerDetector {
    fun detect(obs: ScreenObservation): Blocker? = BlockerClassifier.detect(obs)
}

object PlatformSelectors {
    fun buildPlan(req: SocialTaskRequest): List<PlanStep> {
        val steps = mutableListOf<PlanStep>()
        when (req.platform) {
            Platform.INSTAGRAM -> {
                steps += PlanStep(
                    name = "open_create",
                    spec = TargetSpec(labels = listOf("Create", "New post", "Plus"), clickableOnly = true),
                    expectation = ActionExpectation.WindowChanged
                )
                val typeLabel = when (req.action) {
                    SocialAction.CREATE_REEL -> listOf("Reel", "Reels")
                    SocialAction.CREATE_STORY -> listOf("Story", "Your story")
                    else -> listOf("Post", "Next")
                }
                steps += PlanStep(
                    name = "select_format",
                    spec = TargetSpec(labels = typeLabel),
                    expectation = ActionExpectation.WindowChanged
                )
                if (req.caption.isNotEmpty() && req.action != SocialAction.CREATE_STORY) {
                    steps += PlanStep(
                        name = "enter_caption",
                        spec = TargetSpec(labels = listOf("Write a caption", "Caption", "Add a caption"), editableOnly = true),
                        inputText = req.caption,
                        expectation = ActionExpectation.TextPresent(req.caption)
                    )
                }
                if (req.mode == TaskMode.PUBLISH) {
                    steps += PlanStep(
                        name = "publish_post",
                        spec = TargetSpec(labels = listOf("Share", "Publish", "Post")),
                        isIrreversiblePublish = true,
                        expectation = ActionExpectation.TextPresent("Shared")
                    )
                } else {
                    steps += PlanStep(
                        name = "save_draft",
                        spec = TargetSpec(labels = listOf("Save draft", "Save as draft")),
                        isDraftSave = true,
                        expectation = ActionExpectation.WindowChanged
                    )
                }
            }
            Platform.FACEBOOK -> {
                steps += PlanStep(
                    name = "open_composer",
                    spec = TargetSpec(labels = listOf("What's on your mind", "Create post", "Photo", "Reel")),
                    expectation = ActionExpectation.WindowChanged
                )
                if (req.caption.isNotEmpty()) {
                    steps += PlanStep(
                        name = "enter_caption",
                        spec = TargetSpec(labels = listOf("What's on your mind", "Write something", "Say something"), editableOnly = true),
                        inputText = req.caption,
                        expectation = ActionExpectation.TextPresent(req.caption)
                    )
                }
                if (req.mode == TaskMode.PUBLISH) {
                    steps += PlanStep(
                        name = "publish_post",
                        spec = TargetSpec(labels = listOf("Post", "Share now", "Publish")),
                        isIrreversiblePublish = true,
                        expectation = ActionExpectation.TextPresent("Posted")
                    )
                } else {
                    steps += PlanStep(
                        name = "save_draft",
                        spec = TargetSpec(labels = listOf("Save draft", "Save as draft")),
                        isDraftSave = true,
                        expectation = ActionExpectation.WindowChanged
                    )
                }
            }
        }
        return steps
    }
}
