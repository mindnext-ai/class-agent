package com.classagent.app.agent.decision

import com.classagent.app.agent.execution.AgentToolCall

/**
 * Strictly 5 permitted autonomous goal types.
 */
enum class AgentGoalType {
    REVIEW,
    PREVIEW,
    ASSIGNMENT,
    ORGANIZE,
    QUIZ,
}

data class AgentGoal(
    val id: String,
    val type: AgentGoalType,
    val title: String,
    val reason: String,
    val priority: Int = 1,
    val steps: List<AgentToolCall>,
)

data class AgentPlan(
    val eventId: String,
    val goals: List<AgentGoal>,
    val source: String, // "llm" | "rule_fallback"
    val deferredGoals: List<AgentGoal> = emptyList(),
)

data class AgentBudgetConfig(
    val maxParallelGoals: Int = 3,
    val maxDailyActions: Int = 10,
    val maxDailyNotifications: Int = 3,
)

data class AgentBudgetState(
    val dayKey: String,
    val activeGoals: Int = 0,
    val dailyActionsUsed: Int = 0,
    val dailyNotificationsUsed: Int = 0,
)

sealed interface PlanValidationResult {
    data class Valid(val goals: List<AgentGoal>) : PlanValidationResult
    data class Invalid(val error: String) : PlanValidationResult
}
