package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.execution.ToolPermissionLevel
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AgentTrustGate
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTrustTest {

    @Test
    fun trustGate_enforcesAllThreeLevelsAndHardDeleteBoundary() {
        val autoCall = AgentToolCall("a1", "create_todo", mapOf("courseId" to "c1", "title" to "t"))
        val confirmCall = AgentToolCall("c1", "modify_schedule", mapOf("courseId" to "c1", "day" to "1", "timeRange" to "08:00-09:40"))
        val deleteCall = AgentToolCall("d1", "delete_data", mapOf("targetId" to "x"))

        // QUIET: everything needs confirmation except delete_data (still forbidden)
        val quiet = AgentTrustConfig(AutonomyLevel.QUIET, paused = false)
        assertEquals(ToolExecutionStatus.NEEDS_CONFIRMATION, AgentTrustGate.evaluate(autoCall, ToolPermissionLevel.AUTO, quiet))
        assertEquals(ToolExecutionStatus.NEEDS_CONFIRMATION, AgentTrustGate.evaluate(confirmCall, ToolPermissionLevel.CONFIRM, quiet))
        assertEquals(ToolExecutionStatus.FORBIDDEN, AgentTrustGate.evaluate(deleteCall, ToolPermissionLevel.FORBIDDEN, quiet))

        // STANDARD: AUTO passes, CONFIRM prompts, FORBIDDEN blocked
        val std = AgentTrustConfig(AutonomyLevel.STANDARD, paused = false)
        assertNull(AgentTrustGate.evaluate(autoCall, ToolPermissionLevel.AUTO, std))
        assertEquals(ToolExecutionStatus.NEEDS_CONFIRMATION, AgentTrustGate.evaluate(confirmCall, ToolPermissionLevel.CONFIRM, std))
        assertEquals(ToolExecutionStatus.FORBIDDEN, AgentTrustGate.evaluate(deleteCall, ToolPermissionLevel.FORBIDDEN, std))

        // AUTONOMOUS: AUTO & CONFIRM pass, delete_data STILL FORBIDDEN
        val auto = AgentTrustConfig(AutonomyLevel.AUTONOMOUS, paused = false)
        assertNull(AgentTrustGate.evaluate(autoCall, ToolPermissionLevel.AUTO, auto))
        assertNull(AgentTrustGate.evaluate(confirmCall, ToolPermissionLevel.CONFIRM, auto))
        assertEquals(ToolExecutionStatus.FORBIDDEN, AgentTrustGate.evaluate(deleteCall, ToolPermissionLevel.FORBIDDEN, auto))
    }

    @Test
    fun coordinator_pausedModeRecordsEventWithoutExecutingActions() = runBlocking {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val budget = AgentBudgetGovernor()
        val planner = AgentPlanner(registry, budget)
        val verifier = AgentVerifier(registry, budget)
        val coordinator = AgentRuntimeCoordinator(
            eventBus = bus,
            registry = registry,
            budget = budget,
            planner = planner,
            verifier = verifier,
            initialTrust = AgentTrustConfig(AutonomyLevel.STANDARD, paused = true),
        )

        val snap = bus.buildSnapshot(
            courses = listOf(CourseStateSummary("c1", "数据结构")),
            remainingTodayCourses = 0,
            upcomingDeadlines = emptyList(),
            streakDays = 1,
            dueReviewCount = 0,
            nowEpochMs = 1_700_000_000_000L,
        )
        val evt = AgentEvent(
            id = "evt-paused-1",
            type = AgentEventType.RECORDING_FINISHED,
            courseId = "c1",
            courseName = "数据结构",
            payload = mapOf("topic" to "栈", "transcript" to "先进后出"),
            timestampEpochMs = 1_700_000_000_000L,
        )
        val (plan, reports) = coordinator.handleEvent(evt, snap, hourOfDay = 15)
        assertNull(plan)
        assertTrue(reports.isEmpty())
        assertEquals(1, bus.pendingEvents().size) // Perceived & stored
        assertTrue(gw.notes.isEmpty()) // No autonomous writes executed
        assertTrue(gw.quizzes.isEmpty())
    }
}
