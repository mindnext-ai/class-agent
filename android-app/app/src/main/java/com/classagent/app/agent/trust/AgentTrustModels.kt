package com.classagent.app.agent.trust

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlan
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.ToolExecutionResult
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.execution.ToolPermissionLevel
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.LearnerStateSnapshot
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.agent.verification.GoalExecutionReport

/**
 * Three-level autonomy control for the Trust Layer:
 * - QUIET: suggest only, never execute writes automatically
 * - STANDARD: auto-execute low-risk tools (if confidence >= 0.8), confirm high-risk tools (default)
 * - AUTONOMOUS: auto-execute everything EXCEPT delete_data (always forbidden autonomously)
 */
enum class AutonomyLevel(val key: String, val label: String, val shortLabel: String) {
    QUIET("quiet", "安静 · 只建议不执行", "安静"),
    STANDARD("standard", "标准 · 低风险自动 / 高风险确认", "标准"),
    AUTONOMOUS("autonomous", "放手 · 除删除外全自动", "放手");

    companion object {
        fun fromKey(key: String?): AutonomyLevel =
            entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

data class AgentTrustConfig(
    val autonomyLevel: AutonomyLevel = AutonomyLevel.STANDARD,
    val paused: Boolean = false,
)

/**
 * Enforces Trust Layer red lines BEFORE any tool call hits AgentToolRegistry.
 */
object AgentTrustGate {
    fun evaluate(
        call: AgentToolCall,
        permission: ToolPermissionLevel,
        config: AgentTrustConfig,
        userConfirmed: Boolean = false,
    ): ToolExecutionStatus? {
        // Red line: delete_data is ALWAYS forbidden autonomously regardless of autonomy level.
        if (permission == ToolPermissionLevel.FORBIDDEN) {
            return ToolExecutionStatus.FORBIDDEN
        }
        if (userConfirmed) return null
        if (config.paused) {
            return ToolExecutionStatus.DEFERRED_PAUSED
        }
        return when (config.autonomyLevel) {
            AutonomyLevel.QUIET -> ToolExecutionStatus.NEEDS_CONFIRMATION
            AutonomyLevel.STANDARD -> if (permission == ToolPermissionLevel.CONFIRM) {
                ToolExecutionStatus.NEEDS_CONFIRMATION
            } else null
            AutonomyLevel.AUTONOMOUS -> null
        }
    }
}

/**
 * Single-entry facade composing all 5 True-Agent layers:
 * Perception -> Decision -> Execution -> Verification -> Trust.
 * Keeps UI wiring in ClassAgentComposeApp.kt minimal and cleanly isolated.
 */
class AgentRuntimeCoordinator(
    val eventBus: AgentEventBus,
    val registry: AgentToolRegistry,
    val budget: AgentBudgetGovernor,
    val planner: AgentPlanner,
    val verifier: AgentVerifier,
    initialTrust: AgentTrustConfig = AgentTrustConfig(),
) {
    var trustConfig: AgentTrustConfig = initialTrust
        private set

    fun updateTrustConfig(config: AgentTrustConfig) {
        trustConfig = config
    }

    /**
     * Publishes an event into Perception. If paused, event is recorded only (no action executed).
     * Otherwise plans & executes respecting TrustGate, Budgets, and Verifier rollback.
     */
    suspend fun handleEvent(
        event: AgentEvent,
        snapshot: LearnerStateSnapshot,
        hourOfDay: Int,
        inClassNow: Boolean = false,
        isOnline: Boolean = true,
    ): Pair<AgentPlan?, List<GoalExecutionReport>> {
        val recorded = eventBus.publish(event, hourOfDay = hourOfDay, inClassNow = inClassNow)
        if (trustConfig.paused) {
            return null to emptyList()
        }
        val plan = planner.planForEvent(recorded, snapshot)
        val reports = mutableListOf<GoalExecutionReport>()
        for (goal in plan.goals) {
            // Respect QUIET mode: convert every step to confirmation suggestion without mutating state
            val blockedStatuses = goal.steps.mapNotNull { step ->
                val spec = registry.specOf(step.toolName) ?: return@mapNotNull null
                AgentTrustGate.evaluate(step, spec.permission, trustConfig)
            }
            if (trustConfig.autonomyLevel == AutonomyLevel.QUIET && blockedStatuses.isNotEmpty()) {
                val results = goal.steps.map { step ->
                    ToolExecutionResult(
                        status = ToolExecutionStatus.NEEDS_CONFIRMATION,
                        message = "安静模式：仅建议「${step.toolName}」，等待确认",
                    )
                }
                budget.releaseGoalSlot()
                reports += GoalExecutionReport(goal.id, results, succeeded = true)
                continue
            }
            val allowConfirmAuto = trustConfig.autonomyLevel == AutonomyLevel.AUTONOMOUS
            val report = verifier.executeGoal(
                goal = goal,
                isOnline = isOnline && !recorded.suppressedNotification,
                allowConfirmLevelAutonomously = allowConfirmAuto,
            )
            reports += report
        }
        eventBus.markProcessed(recorded.id)
        return plan to reports
    }
}
