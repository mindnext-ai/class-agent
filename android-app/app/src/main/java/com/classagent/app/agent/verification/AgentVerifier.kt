package com.classagent.app.agent.verification

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentGoal
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.ToolExecutionResult
import com.classagent.app.agent.execution.ToolExecutionStatus

enum class FailureCategory {
    NETWORK_OFFLINE,
    SCHEMA_INVALID,
    TOOL_ERROR,
    DATA_CONFLICT,
}

data class OfflineQueuedAction(
    val id: String,
    val call: AgentToolCall,
    val enqueuedAtEpochMs: Long,
    val attempts: Int = 0,
)

data class GoalExecutionReport(
    val goalId: String,
    val results: List<ToolExecutionResult>,
    val succeeded: Boolean,
    val rolledBackCount: Int = 0,
    val escalatedToUser: Boolean = false,
    val failureCategory: FailureCategory? = null,
    val failureDetail: String? = null,
)

data class GoalOutcomeRecord(
    val goalId: String,
    val courseId: String,
    val topicId: String,
    val baselineAccuracy: Double,
    val latestAccuracy: Double? = null,
    val achieved: Boolean = false,
    val reviewIntervalDays: Int = 3,
    val difficultyLevel: Int = 2, // 1=easy, 2=standard, 3=hard
)

data class WeeklyAgentReport(
    val totalActions: Int,
    val undoneActions: Int,
    val undoRate: Double,
    val goalsTracked: Int,
    val goalsAchieved: Int,
    val goalAchievementRate: Double,
    val notificationsSent: Int,
    val notificationsOpened: Int,
    val notificationOpenRate: Double,
    val tightenedBudget: Boolean,
)

/**
 * Layer 4 Verification:
 * - Transactional goal execution with rollback on step failure
 * - Consecutive failure escalation (reports to user on 2nd consecutive failure)
 * - Offline action queue & replay on reconnect (zero lost actions)
 * - Conflict merge helper for duplicate todos
 * - Review outcome tracking (accuracy rebound -> achieved; otherwise shorten interval & lower difficulty)
 * - Weekly self-check report + automatic budget tightening when undo rate > 10%
 */
class AgentVerifier(
    private val registry: AgentToolRegistry,
    private val budget: AgentBudgetGovernor,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val offlineQueue = mutableListOf<OfflineQueuedAction>()
    private val outcomes = linkedMapOf<String, GoalOutcomeRecord>()
    private var consecutiveFailures = 0

    var totalActionsExecuted = 0
        private set
    var totalActionsUndone = 0
        private set
    var notificationsSent = 0
        private set
    var notificationsOpened = 0
        private set

    fun executeGoal(
        goal: AgentGoal,
        isOnline: Boolean = true,
        allowConfirmLevelAutonomously: Boolean = false,
    ): GoalExecutionReport {
        val executedResults = mutableListOf<ToolExecutionResult>()
        val undoTokens = mutableListOf<String>()

        try {
            for (step in goal.steps) {
                if (!isOnline && step.toolName == "send_notification") {
                    enqueueOffline(step)
                    executedResults += ToolExecutionResult(
                        status = ToolExecutionStatus.SKIPPED_IDEMPOTENT,
                        message = "离线状态：通知已加入本地待同步队列",
                    )
                    continue
                }
                if (step.toolName == "send_notification" && !budget.canSendNotification()) {
                    executedResults += ToolExecutionResult(
                        status = ToolExecutionStatus.SKIPPED_IDEMPOTENT,
                        message = "已达今日推送上限（${budget.config.maxDailyNotifications} 条）",
                    )
                    continue
                }
                if (!budget.canExecuteAction()) {
                    executedResults += ToolExecutionResult(
                        status = ToolExecutionStatus.SKIPPED_IDEMPOTENT,
                        message = "已达今日主动动作上限（${budget.config.maxDailyActions} 次）",
                    )
                    continue
                }

                val res = registry.execute(
                    call = step,
                    allowConfirmLevelAutonomously = allowConfirmLevelAutonomously,
                )
                executedResults += res

                when (res.status) {
                    ToolExecutionStatus.EXECUTED -> {
                        budget.consumeAction()
                        totalActionsExecuted++
                        res.undoToken?.let { undoTokens += it }
                        if (step.toolName == "send_notification") {
                            budget.consumeNotification()
                            notificationsSent++
                        }
                    }
                    ToolExecutionStatus.FAILED, ToolExecutionStatus.FORBIDDEN -> {
                        // Roll back all prior executed writes in this goal transactionally
                        var rolledBack = 0
                        undoTokens.asReversed().forEach { tok ->
                            if (registry.undo(tok)) rolledBack++
                        }
                        consecutiveFailures++
                        return GoalExecutionReport(
                            goalId = goal.id,
                            results = executedResults,
                            succeeded = false,
                            rolledBackCount = rolledBack,
                            escalatedToUser = consecutiveFailures >= 2,
                            failureCategory = FailureCategory.TOOL_ERROR,
                            failureDetail = res.message,
                        )
                    }
                    else -> {
                        // SKIPPED_IDEMPOTENT / NEEDS_CONFIRMATION keep going cleanly
                    }
                }
            }
            consecutiveFailures = 0
            return GoalExecutionReport(
                goalId = goal.id,
                results = executedResults,
                succeeded = true,
            )
        } finally {
            budget.releaseGoalSlot()
        }
    }

    fun recordUndo() {
        totalActionsUndone++
    }

    fun recordNotificationOpened() {
        notificationsOpened++
    }

    fun enqueueOffline(call: AgentToolCall): OfflineQueuedAction {
        val item = OfflineQueuedAction(
            id = "offline-${clockMs()}-${offlineQueue.size + 1}",
            call = call,
            enqueuedAtEpochMs = clockMs(),
        )
        offlineQueue += item
        return item
    }

    fun pendingOfflineCount(): Int = offlineQueue.size

    fun flushOfflineQueue(isOnline: Boolean): List<ToolExecutionResult> {
        if (!isOnline || offlineQueue.isEmpty()) return emptyList()
        val replayed = mutableListOf<ToolExecutionResult>()
        val remaining = mutableListOf<OfflineQueuedAction>()
        for (item in offlineQueue) {
            val res = registry.execute(item.call)
            replayed += res
            if (res.status == ToolExecutionStatus.FAILED) {
                remaining += item.copy(attempts = item.attempts + 1)
            } else if (res.status == ToolExecutionStatus.EXECUTED) {
                totalActionsExecuted++
            }
        }
        offlineQueue.clear()
        offlineQueue.addAll(remaining)
        return replayed
    }

    fun mergeConflict(existingTitle: String, incomingTitle: String): String {
        val a = existingTitle.trim()
        val b = incomingTitle.trim()
        return when {
            a.equals(b, ignoreCase = true) -> a
            a.contains(b, ignoreCase = true) -> a
            b.contains(a, ignoreCase = true) -> b
            else -> "$a / $b"
        }
    }

    fun registerReviewGoal(
        goalId: String,
        courseId: String,
        topicId: String,
        baselineAccuracy: Double,
        initialIntervalDays: Int = 3,
        initialDifficulty: Int = 2,
    ) {
        outcomes[goalId] = GoalOutcomeRecord(
            goalId = goalId,
            courseId = courseId,
            topicId = topicId,
            baselineAccuracy = baselineAccuracy.coerceIn(0.0, 1.0),
            reviewIntervalDays = initialIntervalDays,
            difficultyLevel = initialDifficulty.coerceIn(1, 3),
        )
    }

    fun recordReviewOutcome(goalId: String, accuracyAfter: Double): GoalOutcomeRecord? {
        val cur = outcomes[goalId] ?: return null
        val acc = accuracyAfter.coerceIn(0.0, 1.0)
        val achieved = acc >= 0.70 || acc > cur.baselineAccuracy + 0.05
        val nextInterval = if (achieved) {
            when (cur.reviewIntervalDays) {
                1 -> 3
                3 -> 7
                else -> 15
            }
        } else {
            when (cur.reviewIntervalDays) {
                15 -> 7
                7 -> 3
                else -> 1
            }
        }
        val nextDifficulty = if (achieved) {
            (cur.difficultyLevel + 1).coerceAtMost(3)
        } else {
            (cur.difficultyLevel - 1).coerceAtLeast(1)
        }
        val updated = cur.copy(
            latestAccuracy = acc,
            achieved = achieved,
            reviewIntervalDays = nextInterval,
            difficultyLevel = nextDifficulty,
        )
        outcomes[goalId] = updated
        return updated
    }

    fun buildWeeklyReport(): WeeklyAgentReport {
        val undoRate = if (totalActionsExecuted > 0) {
            totalActionsUndone.toDouble() / totalActionsExecuted
        } else 0.0
        val tracked = outcomes.size
        val achieved = outcomes.values.count { it.achieved }
        val achievementRate = if (tracked > 0) achieved.toDouble() / tracked else 0.0
        val openRate = if (notificationsSent > 0) {
            notificationsOpened.toDouble() / notificationsSent
        } else 0.0
        val tighten = totalActionsExecuted >= 3 && undoRate > 0.10
        if (tighten) {
            budget.tightenDailyActions(5)
        }
        return WeeklyAgentReport(
            totalActions = totalActionsExecuted,
            undoneActions = totalActionsUndone,
            undoRate = undoRate,
            goalsTracked = tracked,
            goalsAchieved = achieved,
            goalAchievementRate = achievementRate,
            notificationsSent = notificationsSent,
            notificationsOpened = notificationsOpened,
            notificationOpenRate = openRate,
            tightenedBudget = tighten,
        )
    }
}
