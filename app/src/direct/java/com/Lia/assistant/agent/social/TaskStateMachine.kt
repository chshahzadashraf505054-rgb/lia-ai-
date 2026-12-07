package com.Lia.assistant.agent.social

enum class TaskState(val isTerminal: Boolean = false) {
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
    COMPLETED(isTerminal = true),
    FAILED(isTerminal = true),
    CANCELLED(isTerminal = true)
}

class TaskStateMachine(initialState: TaskState = TaskState.IDLE) {
    private val _history = mutableListOf(initialState)
    var currentState: TaskState = initialState
        private set

    val history: List<TaskState> get() = _history.toList()

    companion object {
        private val ALLOWED_TRANSITIONS: Map<TaskState, Set<TaskState>> = mapOf(
            TaskState.IDLE to setOf(TaskState.OPENING_APP, TaskState.OBSERVING),
            TaskState.OPENING_APP to setOf(TaskState.OBSERVING, TaskState.WAITING_FOR_UI, TaskState.WAITING_FOR_USER),
            TaskState.OBSERVING to setOf(TaskState.RESOLVING_TARGET, TaskState.WAITING_FOR_USER, TaskState.COMPLETED),
            TaskState.RESOLVING_TARGET to setOf(TaskState.VALIDATING_TARGET, TaskState.RETRY, TaskState.REOBSERVE, TaskState.WAITING_FOR_USER),
            TaskState.VALIDATING_TARGET to setOf(TaskState.EXECUTING_ACTION, TaskState.WAITING_FOR_CONFIRMATION, TaskState.REOBSERVE, TaskState.WAITING_FOR_USER),
            TaskState.EXECUTING_ACTION to setOf(TaskState.WAITING_FOR_UI, TaskState.VERIFYING, TaskState.RETRY, TaskState.WAITING_FOR_USER),
            TaskState.WAITING_FOR_UI to setOf(TaskState.OBSERVING, TaskState.VERIFYING, TaskState.REOBSERVE),
            TaskState.VERIFYING to setOf(TaskState.NEXT_STEP, TaskState.COMPLETED, TaskState.RETRY, TaskState.REOBSERVE, TaskState.WAITING_FOR_USER),
            TaskState.NEXT_STEP to setOf(TaskState.OBSERVING, TaskState.RESOLVING_TARGET, TaskState.WAITING_FOR_CONFIRMATION, TaskState.COMPLETED),
            TaskState.RETRY to setOf(TaskState.OBSERVING, TaskState.RESOLVING_TARGET, TaskState.EXECUTING_ACTION, TaskState.REOBSERVE),
            TaskState.REOBSERVE to setOf(TaskState.OBSERVING, TaskState.RESOLVING_TARGET),
            TaskState.WAITING_FOR_CONFIRMATION to setOf(TaskState.EXECUTING_ACTION, TaskState.COMPLETED),
            TaskState.WAITING_FOR_USER to setOf(TaskState.OBSERVING, TaskState.REOBSERVE),
            TaskState.COMPLETED to emptySet(),
            TaskState.FAILED to emptySet(),
            TaskState.CANCELLED to emptySet()
        )
    }

    fun canMoveTo(next: TaskState): Boolean {
        if (currentState.isTerminal) return false
        if (next == TaskState.FAILED || next == TaskState.CANCELLED) return true
        return ALLOWED_TRANSITIONS[currentState]?.contains(next) == true
    }

    fun moveTo(next: TaskState): TaskState {
        if (!canMoveTo(next)) {
            throw IllegalStateException("Illegal transition from $currentState to $next")
        }
        currentState = next
        _history.add(next)
        return next
    }
}
