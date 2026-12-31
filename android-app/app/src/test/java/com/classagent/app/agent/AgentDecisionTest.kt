package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetConfig
import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.decision.PlanSchemaValidator
import com.classagent.app.agent.decision.PlanValidationResult
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.LearnerStateSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentDecisionTest {

    private val registry = AgentToolRegistry(InMemoryWorkspaceGateway())
    private val validator = PlanSchemaValidator(registry.allSpecs().map { it.name }.toSet())
    private val sampleSnapshot = LearnerStateSnapshot(
        generatedAtEpochMs = 1_700_000_000_000L,
        courses = listOf(CourseStateSummary("c1", "数据结构", noteCount = 2, pendingTodoCount = 1)),
        dueReviewCount = 2,
        summaryLine = "1 门课，2 项待复习",
    )
    private val sampleEvent = AgentEvent(
        id = "evt-1",
        type = AgentEventType.MASTERY_BELOW_THRESHOLD,
        courseId = "c1",
        courseName = "数据结构",
        payload = mapOf("topicTitle" to "递归", "mastery" to "0.35"),
        timestampEpochMs = 1_700_000_000_000L,
    )

    @Test
    fun schemaValidator_acceptsValidPlanAndRejectsMissingReasonOrBadSteps() {
        val validJson = """
            {
              "goals": [{
                "type": "REVIEW",
                "title": "复习递归",
                "reason": "掌握度 0.35 低于 0.50",
                "priority": 1,
                "steps": [
                  {"tool": "schedule_review", "params": {"courseId": "c1", "topicTitle": "递归", "intervalDays": "1"}},
                  {"tool": "generate_quiz", "params": {"courseId": "c1", "topicTitle": "递归", "questionCount": "3"}}
                ]
              }]
            }
        """.trimIndent()
        val ok = validator.validate(validJson, "e1")
        assertTrue(ok is PlanValidationResult.Valid)

        val missingReason = validJson.replace("掌握度 0.35 低于 0.50", "")
        assertTrue(validator.validate(missingReason, "e1") is PlanValidationResult.Invalid)

        val badType = validJson.replace("REVIEW", "UNKNOWN_TYPE")
        assertTrue(validator.validate(badType, "e1") is PlanValidationResult.Invalid)

        val tooFewSteps = """
            {"goals":[{"type":"REVIEW","title":"t","reason":"r","steps":[{"tool":"generate_quiz","params":{}}]}]}
        """.trimIndent()
        assertTrue(validator.validate(tooFewSteps, "e1") is PlanValidationResult.Invalid)

        val forbiddenTool = validJson.replace("schedule_review", "delete_data")
        assertTrue(validator.validate(forbiddenTool, "e1") is PlanValidationResult.Invalid)
    }

    @Test
    fun planner_retriesOnceOnInvalidSchemaThenFallsBackToRuleEngine() = runBlocking {
        var calls = 0
        val planner = AgentPlanner(
            registry = registry,
            llmClient = { _, _ ->
                calls++
                "{invalid json"
            },
        )
        val plan = planner.planForEvent(sampleEvent, sampleSnapshot)
        assertEquals(2, calls) // initial attempt + exactly 1 retry
        assertEquals("rule_fallback", plan.source)
        assertEquals(1, plan.goals.size)
        assertTrue(plan.goals.first().reason.contains("0.35"))
        assertTrue(plan.goals.first().steps.size in 2..5)
    }

    @Test
    fun budgetGovernor_enforcesParallelGoalsActionsAndNotifications() {
        val gov = AgentBudgetGovernor(AgentBudgetConfig(maxParallelGoals = 3, maxDailyActions = 10, maxDailyNotifications = 3))
        assertTrue(gov.consumeGoalSlot())
        assertTrue(gov.consumeGoalSlot())
        assertTrue(gov.consumeGoalSlot())
        assertFalse(gov.consumeGoalSlot())

        repeat(10) { assertTrue(gov.consumeAction()) }
        assertFalse(gov.consumeAction())

        repeat(3) { assertTrue(gov.consumeNotification()) }
        assertFalse(gov.consumeNotification())

        // New day resets counters
        gov.rollDayIfNeeded("2027-01-01")
        assertTrue(gov.canAcceptGoal())
        assertTrue(gov.canExecuteAction())
        assertTrue(gov.canSendNotification())
    }
}
