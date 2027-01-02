package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.AssignmentTranscriptExtractor
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.domain.model.ActionLogItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRuntimeWiringTest {

    private fun buildPipeline(
        gw: InMemoryWorkspaceGateway = InMemoryWorkspaceGateway(),
        paused: Boolean = false,
        logs: MutableList<ActionLogItem> = mutableListOf(),
    ): Triple<AgentRecordingPipeline, AgentRuntimeCoordinator, InMemoryWorkspaceGateway> {
        val bus = AgentEventBus(InMemoryPerceptionStore())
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
            initialTrust = AgentTrustConfig(AutonomyLevel.STANDARD, paused = paused),
        )
        val pipeline = AgentRecordingPipeline(coordinator, onLogAction = { logs += it })
        return Triple(pipeline, coordinator, gw)
    }

    @Test
    fun assignmentExtractor_parsesExplicitDueDateWithHighConfidence() {
        val ext = AssignmentTranscriptExtractor.extract("同学们记住，下周三交实验报告，必须写时间复杂度。")
        assertNotNull(ext)
        assertEquals("下周三", ext!!.dueLabel)
        assertTrue(ext.title.contains("实验报告"))
        assertTrue(ext.confidence >= 0.85)
    }

    @Test
    fun recordingPipeline_successProducesNoteTodoQuizAndAuditReasons() = runBlocking {
        val logs = mutableListOf<ActionLogItem>()
        val (pipeline, _, gw) = buildPipeline(logs = logs)

        val res = pipeline.onRecordingCompleted(
            courseId = "course-ds",
            courseName = "数据结构",
            topic = "红黑树与递归",
            transcript = "今天重点讲递归边界条件，记得下周三交实验报告。",
            durationSec = 185f,
            isOnline = true,
            hourOfDay = 16,
        )

        assertTrue(res.succeeded)
        assertTrue(res.noteCreated)
        assertTrue(res.todoCreated)
        assertTrue(res.quizCreated)
        assertEquals(1, gw.notes.size)
        assertEquals(1, gw.todos.size)
        assertEquals("下周三", gw.todos.values.first().dueLabel)
        assertEquals(1, gw.quizzes.size)
        assertEquals(3, gw.quizzes.values.first().questionCount)
        assertTrue(logs.isNotEmpty())
        assertTrue(logs.all { it.reason.isNotBlank() })
    }

    @Test
    fun recordingPipeline_failureLogsDegradedEntryNeverSilentlyDropped() = runBlocking {
        val logs = mutableListOf<ActionLogItem>()
        val (pipeline, coordinator, _) = buildPipeline(logs = logs)

        val res = pipeline.onRecordingCompleted(
            courseId = "course-ds",
            courseName = "数据结构",
            topic = "随堂录音",
            transcript = null,
            durationSec = 95f,
            errorReason = "网络超时",
        )

        assertFalse(res.succeeded)
        assertEquals(1, coordinator.eventBus.allEvents().size)
        assertTrue(logs.any { it.title.contains("转写失败") && it.reason.contains("网络超时") })
    }

    @Test
    fun recordingPipeline_pausedModeRecordsOnlyThenResumesOnUnpause() = runBlocking {
        val logs = mutableListOf<ActionLogItem>()
        val (pipeline, coordinator, gw) = buildPipeline(paused = true, logs = logs)

        val res = pipeline.onRecordingCompleted(
            courseId = "course-ds",
            courseName = "数据结构",
            topic = "图论",
            transcript = "下周三交实验报告",
            durationSec = 180f,
            hourOfDay = 15,
        )

        assertTrue(res.deferredPaused)
        assertTrue(gw.notes.isEmpty())
        assertTrue(gw.todos.isEmpty())
        assertEquals(1, coordinator.eventBus.pendingEvents().size)

        // Unpause -> summarize & execute queued event
        coordinator.updateTrustConfig(AgentTrustConfig(AutonomyLevel.STANDARD, paused = false))
        val snap = coordinator.eventBus.buildSnapshot(emptyList(), 0, emptyList(), 1, 0, System.currentTimeMillis())
        val processed = pipeline.resumeFromPause(snap, hourOfDay = 15, inClassNow = false, isOnline = true)
        assertEquals(1, processed)
        assertEquals(1, gw.notes.size)
        assertEquals(1, gw.todos.size)
    }

    @Test
    fun recordingPipeline_offlineLocalWritesAreNeverRepeatedOnReconnect() = runBlocking {
        val logs = mutableListOf<ActionLogItem>()
        val (pipeline, coordinator, gw) = buildPipeline(logs = logs)

        val res = pipeline.onRecordingCompleted(
            courseId = "course-ds",
            courseName = "数据结构",
            topic = "动态规划",
            transcript = "本周五交动态规划作业",
            durationSec = 190f,
            isOnline = false,
            hourOfDay = 15,
        )

        assertFalse(res.queuedOffline)
        assertTrue(res.noteCreated)
        assertTrue(res.todoCreated)
        assertEquals(0, coordinator.verifier.pendingOfflineCount())

        val replayed = pipeline.replayOfflineActions(isOnline = true)
        assertEquals(0, replayed)
        assertEquals(1, gw.notes.size)
        assertEquals(1, gw.todos.size)
    }
}
