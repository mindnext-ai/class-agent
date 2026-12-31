package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.decision.PlanSchemaValidator
import com.classagent.app.agent.decision.PlanValidationResult
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.NotificationDispatchPolicy
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.data.ClassAgentApiClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentIntegrationTest {

    @Test
    fun normalizeHttpsBaseUrlRejectsPlaintextAndBlank() {
        val fallback = ClassAgentApiClient.normalizeHttpsBaseUrl("http://10.0.2.2:8001/api/v1")
        assertTrue(fallback.startsWith("https://"))
        assertEquals(fallback, ClassAgentApiClient.normalizeHttpsBaseUrl(""))
        assertEquals("https://safe.example.com/api/v1", ClassAgentApiClient.normalizeHttpsBaseUrl("https://safe.example.com/api/v1/"))
    }

    @Test
    fun invalidLlmJsonFallsBackToRulePlannerWithReason() = runBlocking {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val gw = InMemoryWorkspaceGateway()
        val reg = AgentToolRegistry(gw)
        val budget = AgentBudgetGovernor()
        var attempts = 0
        val planner = AgentPlanner(
            registry = reg,
            budget = budget,
            llmClient = { _, _ ->
                attempts++
                "{ broken json !!!"
            },
        )
        val snap = bus.buildSnapshot(
            courses = listOf(CourseStateSummary("c1", "数据结构", pendingTodoCount = 1)),
            remainingTodayCourses = 0,
            upcomingDeadlines = listOf("实验报告二"),
            streakDays = 2,
            dueReviewCount = 1,
            nowEpochMs = 1_000_000L,
        )
        val event = AgentEvent(
            id = "e1",
            type = AgentEventType.RECORDING_FINISHED,
            courseId = "c1",
            courseName = "数据结构",
            payload = mapOf("transcript" to "今天讲红黑树旋转，下周三交实验报告。"),
            timestampEpochMs = 1_000_000L,
        )
        val plan = planner.planForEvent(event, snap)
        assertEquals(2, attempts)
        assertEquals("rule_fallback", plan.source)
        assertTrue(plan.goals.isNotEmpty())
        assertTrue(plan.goals.all { it.reason.isNotBlank() })
    }

    @Test
    fun toolCreateTodoSupportsUndoRollback() {
        val gw = InMemoryWorkspaceGateway()
        val reg = AgentToolRegistry(gw)
        val res = reg.execute(
            AgentToolCall(
                idempotencyKey = "idem-int-todo-1",
                toolName = "create_todo",
                params = mapOf("courseId" to "c1", "title" to "提交实验报告", "dueLabel" to "下周三"),
                confidence = 0.95,
            ),
        )
        assertEquals(ToolExecutionStatus.EXECUTED, res.status)
        assertEquals(1, gw.todos.size)
        assertNotNull(res.undoToken)

        assertTrue(reg.undo(res.undoToken!!))
        assertTrue(gw.todos.isEmpty())
    }

    @Test
    fun deleteDataToolIsAlwaysBlockedEvenWithFullConfidence() {
        val gw = InMemoryWorkspaceGateway()
        val reg = AgentToolRegistry(gw)
        val res = reg.execute(
            AgentToolCall(
                idempotencyKey = "idem-int-del-1",
                toolName = "delete_data",
                params = mapOf("targetId" to "c1"),
                confidence = 1.0,
            ),
        )
        assertEquals(ToolExecutionStatus.FORBIDDEN, res.status)
    }

    @Test
    fun notificationPolicyBlocksOverBudgetAndQuietWindow() {
        assertTrue(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 14, inClassNow = false, dailySentCount = 2))
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 14, inClassNow = false, dailySentCount = 3))
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 23, inClassNow = false, dailySentCount = 0))
        assertFalse(NotificationDispatchPolicy.canNotify(hasPermission = true, paused = false, hourOfDay = 6, inClassNow = false, dailySentCount = 0))
    }

    @Test
    fun schemaValidatorRejectsGoalWithoutReason() {
        val reg = AgentToolRegistry(InMemoryWorkspaceGateway())
        val validator = PlanSchemaValidator(reg.allSpecs().map { it.name }.toSet())
        val raw = """{"goals":[{"type":"REVIEW","title":"复习红黑树","reason":"","steps":[{"tool":"schedule_review","params":{}},{"tool":"generate_quiz","params":{}}]}]}"""
        assertTrue(validator.validate(raw, "e-bad") is PlanValidationResult.Invalid)
    }

    @Test
    fun recordingPipelineProducesNoteTodoAndQuizZeroTouch() = runBlocking {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val gw = InMemoryWorkspaceGateway()
        val reg = AgentToolRegistry(gw)
        val budget = AgentBudgetGovernor()
        val planner = AgentPlanner(reg, budget)
        val verifier = AgentVerifier(reg, budget)
        val coord = AgentRuntimeCoordinator(
            eventBus = bus,
            registry = reg,
            budget = budget,
            planner = planner,
            verifier = verifier,
            initialTrust = AgentTrustConfig(AutonomyLevel.STANDARD, paused = false),
        )
        val logs = mutableListOf<String>()
        val pipeline = AgentRecordingPipeline(
            coordinator = coord,
            onLogAction = { logs.add(it.title) },
            onNotify = { _, _, _ -> },
        )
        val result = pipeline.onRecordingCompleted(
            courseId = "c1",
            courseName = "数据结构",
            topic = "红黑树",
            transcript = "今天讲解红黑树插入旋转与黑高性质，下周三交实验报告三。",
            durationSec = 240f,
            isOnline = true,
            hourOfDay = 15,
        )
        assertTrue(result.noteCreated)
        assertTrue(result.todoCreated)
        assertTrue(result.quizCreated)
        assertTrue(logs.isNotEmpty())
        assertTrue(gw.notes.isNotEmpty())
        assertTrue(gw.todos.isNotEmpty())
        assertTrue(gw.quizzes.isNotEmpty())
    }
}
