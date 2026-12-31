package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentGoal
import com.classagent.app.agent.decision.AgentGoalType
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.verification.AgentVerifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentVerificationTest {

    @Test
    fun offlineQueue_replaysQueuedActionsOnReconnect() {
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val verifier = AgentVerifier(registry, AgentBudgetGovernor())

        verifier.enqueueOffline(
            AgentToolCall("off-1", "create_todo", mapOf("courseId" to "c1", "title" to "离线补建待办")),
        )
        assertEquals(1, verifier.pendingOfflineCount())
        assertTrue(verifier.flushOfflineQueue(isOnline = false).isEmpty())
        assertTrue(gw.todos.isEmpty())

        val replayed = verifier.flushOfflineQueue(isOnline = true)
        assertEquals(1, replayed.size)
        assertEquals(0, verifier.pendingOfflineCount())
        assertEquals(1, gw.todos.size)
    }

    @Test
    fun executeGoal_rollsBackPriorStepsAndEscalatesOnSecondFailure() {
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val verifier = AgentVerifier(registry, AgentBudgetGovernor())

        val failingGoal = AgentGoal(
            id = "g-fail",
            type = AgentGoalType.ORGANIZE,
            title = "测试回滚",
            reason = "测试事务回滚",
            steps = listOf(
                AgentToolCall("ok-step-1", "create_todo", mapOf("courseId" to "c1", "title" to "临时待办")),
                AgentToolCall("bad-step-2", "unknown_tool", emptyMap()),
            ),
        )

        val r1 = verifier.executeGoal(failingGoal)
        assertFalse(r1.succeeded)
        assertEquals(1, r1.rolledBackCount)
        assertFalse(r1.escalatedToUser)
        assertTrue(gw.todos.isEmpty()) // Rolled back cleanly

        val r2 = verifier.executeGoal(failingGoal)
        assertFalse(r2.succeeded)
        assertTrue(r2.escalatedToUser) // 2nd consecutive failure reports to user
    }

    @Test
    fun reviewOutcomeAndWeeklyReport_tracksAchievementAndTightensBudget() {
        val gw = InMemoryWorkspaceGateway()
        val budget = AgentBudgetGovernor()
        val verifier = AgentVerifier(AgentToolRegistry(gw), budget)

        verifier.registerReviewGoal("g-ok", "c1", "t1", baselineAccuracy = 0.40, initialIntervalDays = 3)
        val okRes = verifier.recordReviewOutcome("g-ok", accuracyAfter = 0.80)!!
        assertTrue(okRes.achieved)
        assertEquals(7, okRes.reviewIntervalDays)
        assertEquals(3, okRes.difficultyLevel)

        verifier.registerReviewGoal("g-miss", "c1", "t2", baselineAccuracy = 0.50, initialIntervalDays = 3, initialDifficulty = 2)
        val missRes = verifier.recordReviewOutcome("g-miss", accuracyAfter = 0.45)!!
        assertFalse(missRes.achieved)
        assertEquals(1, missRes.reviewIntervalDays)
        assertEquals(1, missRes.difficultyLevel)

        // Execute 4 actions and undo 1 (25% > 10% -> tighten daily action cap)
        val goal = AgentGoal(
            id = "g-run",
            type = AgentGoalType.ASSIGNMENT,
            title = "批量",
            reason = "验证周报",
            steps = (1..4).map {
                AgentToolCall("wk-$it", "create_todo", mapOf("courseId" to "c1", "title" to "任务$it"))
            },
        )
        verifier.executeGoal(goal)
        verifier.recordUndo()
        val report = verifier.buildWeeklyReport()
        assertEquals(4, report.totalActions)
        assertEquals(1, report.undoneActions)
        assertEquals(0.25, report.undoRate, 1e-6)
        assertEquals(0.50, report.goalAchievementRate, 1e-6)
        assertTrue(report.tightenedBudget)
        assertEquals(5, budget.config.maxDailyActions)
    }

    @Test
    fun conflictMerge_combinesOrDeduplicatesTitles() {
        val verifier = AgentVerifier(AgentToolRegistry(InMemoryWorkspaceGateway()), AgentBudgetGovernor())
        assertEquals("实验报告二", verifier.mergeConflict("实验报告二", "实验报告二"))
        assertEquals("实验报告二（附复杂度）", verifier.mergeConflict("实验报告二（附复杂度）", "实验报告二"))
        assertEquals("预习第4章 / 整理红黑树", verifier.mergeConflict("预习第4章", "整理红黑树"))
    }

    @Test
    fun demoLine_recordingFinishedAutoProducesNoteTodoAndQuizWithZeroManualSteps() = runBlocking {
        val perceptionStore = InMemoryPerceptionStore()
        val eventBus = AgentEventBus(perceptionStore)
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val budget = AgentBudgetGovernor()
        val planner = AgentPlanner(registry = registry, budget = budget, llmClient = null)
        val verifier = AgentVerifier(registry = registry, budget = budget)

        val snapshot = eventBus.buildSnapshot(
            courses = listOf(CourseStateSummary("course-ds", "数据结构", noteCount = 0, recordingCount = 1)),
            remainingTodayCourses = 0,
            upcomingDeadlines = emptyList(),
            streakDays = 3,
            dueReviewCount = 0,
            nowEpochMs = 1_700_000_000_000L,
        )

        val evt = eventBus.publish(
            AgentEvent(
                id = "rec-demo-1",
                type = AgentEventType.RECORDING_FINISHED,
                courseId = "course-ds",
                courseName = "数据结构",
                payload = mapOf(
                    "topic" to "递归边界与红黑树旋转",
                    "transcript" to "讲递归必须先定义边界条件防止栈溢出；作业为实验报告二，周日 23:59 前提交。",
                    "assignmentTitle" to "实验报告二（附复杂度分析）",
                    "assignmentDue" to "周日 23:59",
                    "assignmentConfidence" to "0.94",
                ),
                timestampEpochMs = 1_700_000_000_000L,
            ),
            hourOfDay = 16,
            inClassNow = false,
        )

        val plan = planner.planForEvent(evt, snapshot)
        assertEquals(1, plan.goals.size)
        val execReport = verifier.executeGoal(plan.goals.first(), isOnline = true)
        assertTrue(execReport.succeeded)

        // All 3 deliverables generated automatically with zero manual actions:
        assertEquals(1, gw.notes.size)
        assertEquals(1, gw.todos.size)
        assertEquals(1, gw.quizzes.size)
        assertEquals(3, gw.quizzes.values.first().questionCount)
        assertTrue(gw.todos.values.first().title.contains("实验报告二"))
    }
}
