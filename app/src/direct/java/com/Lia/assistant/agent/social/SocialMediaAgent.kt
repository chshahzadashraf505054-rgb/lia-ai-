package com.Lia.assistant.agent.social

import com.Lia.assistant.agent.core.ActionExpectation
import com.Lia.assistant.agent.core.ActionResult
import com.Lia.assistant.agent.core.FailureReason
import com.Lia.assistant.agent.core.ScreenDriver
import com.Lia.assistant.agent.core.TargetResolver
import com.Lia.assistant.agent.core.TextInputExecutor
import com.Lia.assistant.agent.core.UiActionExecutor
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SocialMediaAgent(
    private val driver: ScreenDriver,
    private val appOpener: suspend (String) -> Boolean
) {
    private data class ActiveTask(
        val taskId: String,
        val request: SocialTaskRequest,
        val machine: TaskStateMachine,
        val steps: List<PlanStep>,
        var stepIndex: Int = 0,
        val completedSteps: MutableList<String> = mutableListOf(),
        var lastReport: TaskReport
    )

    private val tasks = ConcurrentHashMap<String, ActiveTask>()
    private val uiExecutor = UiActionExecutor(driver)
    private val textExecutor = TextInputExecutor(driver)

    suspend fun startTask(args: JSONObject): TaskReport {
        val parsed = SocialTaskRequest.parse(args)
        if (parsed is SocialTaskRequest.ParseResult.Invalid) {
            return TaskReport(
                taskId = "",
                status = TaskStatus.FAILED,
                state = TaskState.IDLE,
                message = parsed.error
            )
        }

        val request = (parsed as SocialTaskRequest.ParseResult.Valid).request
        val taskId = "soc_${UUID.randomUUID().toString().take(8)}"
        val machine = TaskStateMachine()
        val steps = PlatformSelectors.buildPlan(request)
        val task = ActiveTask(
            taskId = taskId,
            request = request,
            machine = machine,
            steps = steps,
            lastReport = TaskReport(taskId, TaskStatus.RUNNING, TaskState.IDLE, "Starting task")
        )
        tasks[taskId] = task

        machine.moveTo(TaskState.OPENING_APP)
        val opened = appOpener(request.platform.packageName)
        if (!opened) {
            machine.moveTo(TaskState.FAILED)
            val report = TaskReport(
                taskId = taskId,
                status = TaskStatus.FAILED,
                state = machine.currentState,
                message = "Could not open ${request.platform.name.lowercase()}."
            )
            task.lastReport = report
            return report
        }

        return runLoop(task)
    }

    suspend fun control(
        command: ControlCommand,
        taskId: String,
        userConfirmed: Boolean = false
    ): TaskReport {
        val task = tasks[taskId]
            ?: return TaskReport(
                taskId = taskId,
                status = TaskStatus.FAILED,
                state = TaskState.FAILED,
                message = "Task not found: $taskId"
            )

        return when (command) {
            ControlCommand.STATUS -> task.lastReport
            ControlCommand.CANCEL, ControlCommand.REJECT -> {
                if (!task.machine.currentState.isTerminal) {
                    task.machine.moveTo(TaskState.CANCELLED)
                }
                val report = TaskReport(
                    taskId = taskId,
                    status = TaskStatus.CANCELLED,
                    state = task.machine.currentState,
                    message = "Task cancelled by user.",
                    completedSteps = task.completedSteps.toList()
                )
                task.lastReport = report
                report
            }
            ControlCommand.RESUME -> {
                if (task.machine.currentState != TaskState.WAITING_FOR_USER) {
                    return TaskReport(
                        taskId = taskId,
                        status = task.lastReport.status,
                        state = task.machine.currentState,
                        message = "Task is not waiting for user action."
                    )
                }
                runLoop(task)
            }
            ControlCommand.CONFIRM -> {
                if (task.machine.currentState != TaskState.WAITING_FOR_CONFIRMATION) {
                    return TaskReport(
                        taskId = taskId,
                        status = TaskStatus.FAILED,
                        state = task.machine.currentState,
                        message = "Task is not awaiting confirmation."
                    )
                }
                if (!userConfirmed) {
                    return TaskReport(
                        taskId = taskId,
                        status = TaskStatus.WAITING_CONFIRMATION,
                        state = task.machine.currentState,
                        message = "Refused: only confirm after the user explicitly said yes."
                    )
                }
                executePendingPublish(task)
            }
        }
    }

    private suspend fun runLoop(task: ActiveTask): TaskReport {
        val machine = task.machine
        while (task.stepIndex < task.steps.size) {
            val step = task.steps[task.stepIndex]
            machine.moveTo(TaskState.OBSERVING)
            val obs = driver.capture()
            if (obs == null) {
                machine.moveTo(TaskState.FAILED)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.FAILED,
                    state = machine.currentState,
                    message = "Accessibility screen capture unavailable.",
                    completedSteps = task.completedSteps.toList()
                )
                task.lastReport = report
                return report
            }

            BlockerDetector.detect(obs)?.let { blocker ->
                machine.moveTo(TaskState.WAITING_FOR_USER)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.WAITING_USER,
                    state = machine.currentState,
                    message = "Paused due to ${blocker.name.lowercase()} screen. Complete it and say resume.",
                    completedSteps = task.completedSteps.toList(),
                    blocker = blocker
                )
                task.lastReport = report
                return report
            }

            machine.moveTo(TaskState.RESOLVING_TARGET)
            val target = TargetResolver.resolve(obs, step.spec)
            if (target == null) {
                machine.moveTo(TaskState.FAILED)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.FAILED,
                    state = machine.currentState,
                    message = "Could not find UI element for step '${step.name}'.",
                    completedSteps = task.completedSteps.toList()
                )
                task.lastReport = report
                return report
            }

            machine.moveTo(TaskState.VALIDATING_TARGET)
            if (step.isIrreversiblePublish && task.request.mode == TaskMode.PUBLISH) {
                machine.moveTo(TaskState.WAITING_FOR_CONFIRMATION)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.WAITING_CONFIRMATION,
                    state = machine.currentState,
                    message = "Ready to publish on ${task.request.platform.name.lowercase()}. Ask the user to explicitly confirm before proceeding.",
                    completedSteps = task.completedSteps.toList()
                )
                task.lastReport = report
                return report
            }

            machine.moveTo(TaskState.EXECUTING_ACTION)
            val actionResult = if (step.inputText != null) {
                textExecutor.inputAndVerify(obs, target, step.inputText)
            } else {
                uiExecutor.clickAndVerify(obs, target, step.expectation)
            }

            when (actionResult) {
                is ActionResult.Blocked -> {
                    machine.moveTo(TaskState.WAITING_FOR_USER)
                    val report = TaskReport(
                        taskId = task.taskId,
                        status = TaskStatus.WAITING_USER,
                        state = machine.currentState,
                        message = "Paused due to ${actionResult.blocker.name.lowercase()}.",
                        completedSteps = task.completedSteps.toList(),
                        blocker = actionResult.blocker
                    )
                    task.lastReport = report
                    return report
                }
                is ActionResult.Failed -> {
                    machine.moveTo(TaskState.FAILED)
                    val report = TaskReport(
                        taskId = task.taskId,
                        status = TaskStatus.FAILED,
                        state = machine.currentState,
                        message = actionResult.detail,
                        completedSteps = task.completedSteps.toList()
                    )
                    task.lastReport = report
                    return report
                }
                is ActionResult.Success -> {
                    machine.moveTo(TaskState.VERIFYING)
                    task.completedSteps += step.name
                    task.stepIndex++
                    if (task.stepIndex < task.steps.size) {
                        machine.moveTo(TaskState.NEXT_STEP)
                    } else {
                        machine.moveTo(TaskState.COMPLETED)
                        val finalStatus = if (task.request.mode == TaskMode.DRAFT) {
                            TaskStatus.DRAFT_SAVED
                        } else {
                            TaskStatus.COMPLETED
                        }
                        val report = TaskReport(
                            taskId = task.taskId,
                            status = finalStatus,
                            state = machine.currentState,
                            message = if (finalStatus == TaskStatus.DRAFT_SAVED) {
                                "Saved as draft without publishing."
                            } else {
                                "Task completed."
                            },
                            completedSteps = task.completedSteps.toList()
                        )
                        task.lastReport = report
                        return report
                    }
                }
            }
        }

        machine.moveTo(TaskState.COMPLETED)
        val report = TaskReport(
            taskId = task.taskId,
            status = TaskStatus.COMPLETED,
            state = machine.currentState,
            message = "Task completed.",
            completedSteps = task.completedSteps.toList()
        )
        task.lastReport = report
        return report
    }

    private suspend fun executePendingPublish(task: ActiveTask): TaskReport {
        val machine = task.machine
        val step = task.steps[task.stepIndex]
        val obs = driver.capture()
        if (obs == null) {
            machine.moveTo(TaskState.FAILED)
            return TaskReport(task.taskId, TaskStatus.FAILED, machine.currentState, "Screen unavailable")
        }
        val target = TargetResolver.resolve(obs, step.spec)
        if (target == null) {
            machine.moveTo(TaskState.FAILED)
            return TaskReport(task.taskId, TaskStatus.FAILED, machine.currentState, "Publish button no longer visible")
        }

        machine.moveTo(TaskState.EXECUTING_ACTION)
        val result = uiExecutor.clickAndVerify(obs, target, step.expectation)
        return when (result) {
            is ActionResult.Success -> {
                machine.moveTo(TaskState.VERIFYING)
                task.completedSteps += step.name
                machine.moveTo(TaskState.COMPLETED)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.COMPLETED,
                    state = machine.currentState,
                    message = "Published and verified.",
                    completedSteps = task.completedSteps.toList()
                )
                task.lastReport = report
                report
            }
            is ActionResult.Failed -> {
                if (result.reason == FailureReason.VERIFICATION_FAILED) {
                    machine.moveTo(TaskState.VERIFYING)
                    task.completedSteps += step.name
                    machine.moveTo(TaskState.COMPLETED)
                    val report = TaskReport(
                        taskId = task.taskId,
                        status = TaskStatus.SUBMITTED_UNVERIFIED,
                        state = machine.currentState,
                        message = "Submitted, but could not verify completion on screen. Please check the app.",
                        completedSteps = task.completedSteps.toList()
                    )
                    task.lastReport = report
                    report
                } else {
                    machine.moveTo(TaskState.FAILED)
                    val report = TaskReport(
                        taskId = task.taskId,
                        status = TaskStatus.FAILED,
                        state = machine.currentState,
                        message = result.detail,
                        completedSteps = task.completedSteps.toList()
                    )
                    task.lastReport = report
                    report
                }
            }
            is ActionResult.Blocked -> {
                machine.moveTo(TaskState.WAITING_FOR_USER)
                val report = TaskReport(
                    taskId = task.taskId,
                    status = TaskStatus.WAITING_USER,
                    state = machine.currentState,
                    message = "Blocked by ${result.blocker.name.lowercase()}",
                    completedSteps = task.completedSteps.toList(),
                    blocker = result.blocker
                )
                task.lastReport = report
                report
            }
        }
    }
}
