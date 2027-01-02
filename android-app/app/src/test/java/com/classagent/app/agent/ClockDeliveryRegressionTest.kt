package com.classagent.app.agent

import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.runtime.ClockScheduleCalculator
import com.classagent.app.agent.runtime.dispatchDueClockEvents
import com.classagent.app.agent.runtime.eventId
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseTimeSlot
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.ReviewQueueItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime
import java.time.ZoneId

class ClockDeliveryRegressionTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun epoch(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2027, 1, day, hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val course = CourseHub(
        "id", "英语", "老师", "教一", 1, 1, 2, "09:00-10:30", "3 学分",
        mindMap = CourseMindMapNode("m", "语法"),
        extraSlots = listOf(CourseTimeSlot(2, 1, 2)),
    )
    private val review = ReviewQueueItem(
        "r", "id", "英语", "时态", "请选择", emptyList(), "A", "解释",
        topicId = "t", attempt = 2, dueAt = epoch(4, 14, 20),
    )

    @Test
    fun coldStartAndSecondWeekKeepStableKeysAndSkipLatePreviews() {
        // 2027-01-04 is Monday. The same clock source is used by both worker paths.
        val first = ClockScheduleCalculator.due(listOf(course), emptyList(), epoch(4, 8, 30)).single()
        val again = ClockScheduleCalculator.due(listOf(course), emptyList(), epoch(4, 8, 59)).single()
        val nextWeek = ClockScheduleCalculator.due(listOf(course), emptyList(), epoch(11, 8, 30)).single()
        assertEquals(AgentEventType.CLASS_BEFORE_30M, first.eventType)
        assertEquals(first.eventId(), again.eventId())
        assertNotEquals(first.eventId(), nextWeek.eventId())
        assertTrue(ClockScheduleCalculator.due(listOf(course), emptyList(), epoch(4, 9, 0)).isEmpty())
        assertTrue(ClockScheduleCalculator.due(listOf(course.copy(scheduleEnabled = false)), emptyList(), epoch(4, 8, 30)).isEmpty())
        assertTrue(ClockScheduleCalculator.due(listOf(course.copy(scheduleDay = 3)), emptyList(), epoch(4, 8, 30)).isEmpty())
        assertTrue(ClockScheduleCalculator.inClass(listOf(course), epoch(5, 9, 50)))
        assertFalse(ClockScheduleCalculator.inClass(listOf(course), epoch(5, 9, 55)))
        val extra = ClockScheduleCalculator.due(listOf(course), emptyList(), epoch(5, 7, 50)).single()
        assertEquals(AgentEventType.CLASS_BEFORE_30M, extra.eventType)
    }

    @Test
    fun relativeAssignmentDatesNeverShiftOnRescheduleAndCompletedWorkDoesNotFire() {
        val todo = CourseTodoItem("hw", "阅读", "下周三 14:00", createdAt = epoch(3, 11, 0))
        assertEquals(epoch(6, 14, 0), ClockScheduleCalculator.deadline(todo))
        assertEquals(epoch(6, 14, 0), ClockScheduleCalculator.deadline(todo.copy(dueLabel = "2027-01-06 14:00")))
        assertNull(ClockScheduleCalculator.deadline(todo.copy(dueLabel = "待确认")))
        assertNull(ClockScheduleCalculator.deadline(todo.copy(dueLabel = "明天", createdAt = 0L)))
        val assigned = course.copy(todos = listOf(todo))
        val due = ClockScheduleCalculator.due(listOf(assigned), emptyList(), epoch(5, 14, 0)).single()
        assertEquals("hw", due.payload["todoId"])
        assertEquals(due.eventId(), ClockScheduleCalculator.due(listOf(assigned), emptyList(), epoch(5, 15, 0)).single().eventId())
        val done = assigned.copy(todos = listOf(todo.copy(done = true)))
        assertTrue(ClockScheduleCalculator.due(listOf(done), emptyList(), epoch(5, 14, 0)).isEmpty())
        assertTrue(ClockScheduleCalculator.due(listOf(assigned), emptyList(), epoch(6, 14, 0)).isEmpty())
    }

    @Test
    fun persistedPolicySuppressesDeliveryWithoutLosingTheFactualEvent() {
        val files = AgentLocalStore.files(temporary.newFolder())
        val base = files.load().copy(courseHubs = listOf(course), reviewQueue = listOf(review))
        val cases = listOf(
            base.copy(agentPaused = true) to "paused",
            base.copy(autonomyLevelKey = "quiet") to "quiet",
            base.copy(enableClassReminder = false) to "disabled",
            base.copy(reviewQueue = listOf(review.copy(dueAt = epoch(4, 9, 10)))) to "class",
            base.copy(reviewQueue = listOf(review.copy(dueAt = epoch(4, 2, 0)))) to "night",
        )
        for ((snapshot, reason) in cases) {
            files.save(snapshot)
            val restored = files.load()
            val bus = AgentEventBus(InMemoryPerceptionStore())
            val retry = dispatchDueClockEvents(
                restored, restored.reviewQueue.single().dueAt, 0, bus, { false },
            ) { error("Unexpected notification") }
            assertFalse(retry)
            val event = bus.pendingEvents().single()
            assertEquals(reason, event.payload["delivery"])
            assertEquals(AgentEventType.REVIEW_DUE, event.type)
            assertEquals(review.id, event.payload["reviewId"])
            assertEquals("2", event.payload["attempt"])
            assertTrue(event.suppressedNotification)
        }
    }

    @Test
    fun sameReviewCannotBeSentTwiceAcrossRestartsAndNextAttemptUsesDifferentKey() {
        val files = AgentLocalStore.files(temporary.newFolder())
        files.save(files.load().copy(reviewQueue = listOf(review)))
        val store = InMemoryPerceptionStore()
        var posted = 0
        repeat(2) {
            val bus = AgentEventBus(store)
            dispatchDueClockEvents(files.load(), review.dueAt, 0, bus, { key -> bus.allEvents().any { it.id == key } }) {
                posted++
                "submitted"
            }
            val receipt = bus.allEvents().single()
            assertEquals("submitted", receipt.payload["delivery"])
            bus.markProcessed(receipt.id)
        }
        assertEquals(1, posted)
        val next = ClockScheduleCalculator.due(emptyList(), listOf(review.copy(attempt = 3)), review.dueAt).single()
        assertNotEquals(store.listEvents().single().id, next.eventId())
        assertTrue(ClockScheduleCalculator.due(emptyList(), listOf(review.copy(stageIndex = 3)), review.dueAt).isEmpty())
    }

    @Test
    fun failureRetriesAreBoundedAndLastFailureIsAuditable() {
        val files = AgentLocalStore.files(temporary.newFolder())
        val snapshot = files.load().copy(reviewQueue = listOf(review))
        val bus = AgentEventBus(InMemoryPerceptionStore())
        repeat(3) { attempt ->
            val retry = dispatchDueClockEvents(snapshot, review.dueAt, attempt, bus, { false }) { "failed" }
            assertEquals(attempt < 2, retry)
        }
        assertEquals("failed", bus.pendingEvents().single().payload["delivery"])
    }
}
