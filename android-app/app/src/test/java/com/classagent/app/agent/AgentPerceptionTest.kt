package com.classagent.app.agent

import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.perception.MasteryCalculator
import com.classagent.app.agent.perception.QuietWindowPolicy
import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.CourseSampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPerceptionTest {

    @Test
    fun masteryCalculator_updatesCorrectWrongAndDailyDecay() {
        assertEquals(0.75, MasteryCalculator.onAnswerCorrect(0.50), 1e-6)
        assertEquals(1.0, MasteryCalculator.onAnswerCorrect(0.90), 1e-6)
        assertEquals(0.35, MasteryCalculator.onAnswerWrong(0.70), 1e-6)
        assertEquals(0.0, MasteryCalculator.onAnswerWrong(0.10), 1e-6)

        val decayed1d = MasteryCalculator.applyDailyDecay(1.0, 1.0)
        assertEquals(0.97, decayed1d, 1e-6)
        val decayed2d = MasteryCalculator.applyDailyDecay(1.0, 2.0)
        assertEquals(0.9409, decayed2d, 1e-6)

        assertTrue(MasteryCalculator.isWeak(0.49))
        assertFalse(MasteryCalculator.isWeak(0.50))
    }

    @Test
    fun eventBus_mergesSameEventWithinTwoHoursAndEmitsNewAfterWindow() {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val baseTs = 1_700_000_000_000L

        val e1 = bus.publish(
            AgentEvent("e1", AgentEventType.NOTE_ADDED, courseId = "c1", courseName = "数据结构", timestampEpochMs = baseTs),
            hourOfDay = 14,
            inClassNow = false,
        )
        assertEquals(1, e1.mergedCount)

        // 30 minutes later: merges into existing event
        val e2 = bus.publish(
            AgentEvent("e2", AgentEventType.NOTE_ADDED, courseId = "c1", courseName = "数据结构", timestampEpochMs = baseTs + 30 * 60_000L),
            hourOfDay = 14,
            inClassNow = false,
        )
        assertEquals(e1.id, e2.id)
        assertEquals(2, e2.mergedCount)
        assertEquals(1, bus.allEvents().size)

        // 2h 5m after the merged event (155m after baseTs): creates a distinct event
        val e3 = bus.publish(
            AgentEvent("e3", AgentEventType.NOTE_ADDED, courseId = "c1", courseName = "数据结构", timestampEpochMs = baseTs + 155 * 60_000L),
            hourOfDay = 16,
            inClassNow = false,
        )
        assertEquals(1, e3.mergedCount)
        assertEquals(2, bus.allEvents().size)
    }

    @Test
    fun eventBus_suppressesPushDuringClassAndLateNight() {
        assertTrue(QuietWindowPolicy.shouldSuppressPush(hourOfDay = 23, inClassNow = false))
        assertTrue(QuietWindowPolicy.shouldSuppressPush(hourOfDay = 3, inClassNow = false))
        assertTrue(QuietWindowPolicy.shouldSuppressPush(hourOfDay = 10, inClassNow = true))
        assertFalse(QuietWindowPolicy.shouldSuppressPush(hourOfDay = 19, inClassNow = false))

        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val nightEvt = bus.publish(
            AgentEvent("n1", AgentEventType.TODO_OVERDUE, courseId = "c1", timestampEpochMs = 1_700_000_000_000L),
            hourOfDay = 1,
            inClassNow = false,
        )
        assertTrue(nightEvt.suppressedNotification)
    }

    @Test
    fun masteryOutcome_emitsWeakEventWhenCrossingBelowHalf() {
        val store = InMemoryPerceptionStore()
        val bus = AgentEventBus(store)
        val rec = bus.recordMasteryOutcome(
            courseId = "c1",
            courseName = "数据结构",
            topicId = "t1",
            topicTitle = "递归",
            isCorrect = false,
            nowEpochMs = 1_700_000_000_000L,
            hourOfDay = 19,
            defaultInitialMastery = 0.70,
        )
        assertEquals(0.35, rec.mastery, 1e-6)
        assertTrue(bus.pendingEvents().any { it.type == AgentEventType.MASTERY_BELOW_THRESHOLD })

        val snap = bus.buildSnapshot(
            courses = listOf(CourseStateSummary("c1", "数据结构", noteCount = 1)),
            remainingTodayCourses = 0,
            upcomingDeadlines = emptyList(),
            streakDays = 1,
            dueReviewCount = 1,
            nowEpochMs = 1_700_000_000_000L,
        )
        assertEquals(1, snap.courses.first().weakTopics.size)
        assertTrue(snap.summaryLine.contains("1 个薄弱知识点"))
    }

    @Test
    fun productionDefaults_doNotReturnHardcodedDemoData() {
        assertTrue(CourseSampleData.initialCourses().isEmpty())
        assertTrue(AgentSampleData.initialArchives().isEmpty())
        assertTrue(AgentSampleData.initialReviewQueue().isEmpty())
        assertTrue(AgentSampleData.initialLogs().isEmpty())
    }
}
