package com.classagent.app.agent

import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentBehaviorWiringTest {

    @Test
    fun quizTodoAndNoteEvents_recordIntoEventBusAndDropMasteryOnWrongAnswer() {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val now = 1_700_000_000_000L

        val m = bus.recordMasteryOutcome(
            courseId = "c1",
            courseName = "数据结构",
            topicId = "q1",
            topicTitle = "递归边界",
            isCorrect = false,
            nowEpochMs = now,
            hourOfDay = 15,
            defaultInitialMastery = 0.60,
        )
        assertEquals(0.25, m.mastery, 1e-6)
        assertTrue(bus.pendingEvents().any { it.type == AgentEventType.MASTERY_BELOW_THRESHOLD })

        bus.publish(
            AgentEvent("q-done", AgentEventType.QUIZ_COMPLETED, courseId = "c1", courseName = "数据结构", payload = mapOf("accuracy" to "0.33"), timestampEpochMs = now),
            hourOfDay = 15,
        )
        bus.publish(
            AgentEvent("t-done", AgentEventType.TODO_COMPLETED, courseId = "c1", courseName = "数据结构", payload = mapOf("title" to "实验报告"), timestampEpochMs = now),
            hourOfDay = 15,
        )
        bus.publish(
            AgentEvent("n-add", AgentEventType.NOTE_ADDED, courseId = "c1", courseName = "数据结构", payload = mapOf("title" to "红黑树笔记"), timestampEpochMs = now),
            hourOfDay = 15,
        )

        val types = bus.allEvents().map { it.type }.toSet()
        assertTrue(AgentEventType.MASTERY_BELOW_THRESHOLD in types)
        assertTrue(AgentEventType.QUIZ_COMPLETED in types)
        assertTrue(AgentEventType.TODO_COMPLETED in types)
        assertTrue(AgentEventType.NOTE_ADDED in types)
    }
}
