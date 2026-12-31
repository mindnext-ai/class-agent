package com.classagent.app.agent

import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.runtime.ClockScheduleCalculator
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseTodoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentClockSchedulerTest {

    private fun sampleCourse(id: String, name: String, day: Int, range: String, due: String? = null) = CourseHub(
        id = id,
        name = name,
        teacher = "教师",
        room = "教一 101",
        scheduleDay = day,
        startSlot = 1,
        endSlot = 2,
        timeRange = range,
        credit = "3.0 学分",
        mindMap = CourseMindMapNode("mm-$id", name),
        todos = if (due != null) listOf(CourseTodoItem("t-$id", "实验报告", due, false, "manual")) else emptyList(),
    )

    @Test
    fun computeTasks_generatesPrePostDailyAndDeadlineAndUpdatesOnCourseChange() {
        val c1 = sampleCourse("c1", "数据结构", day = 1, range = "14:00-15:40", due = "明天 23:59")
        val tasks1 = ClockScheduleCalculator.computeTasks(
            courses = listOf(c1),
            nowEpochMs = 1_700_000_000_000L,
            nowDayOfWeek = 1,
            nowHour = 10,
            nowMinute = 0,
        )
        val types1 = tasks1.map { it.eventType }.toSet()
        assertTrue(AgentEventType.CLASS_BEFORE_30M in types1)
        assertTrue(AgentEventType.CLASS_AFTER_10M in types1)
        assertTrue(AgentEventType.DAILY_WRAP_21H in types1)
        assertTrue(AgentEventType.ASSIGNMENT_DUE_24H in types1)

        // Reschedule after adding a second course -> task list reflects both courses
        val c2 = sampleCourse("c2", "高等数学", day = 2, range = "08:20-09:55")
        val tasks2 = ClockScheduleCalculator.computeTasks(
            courses = listOf(c1, c2),
            nowEpochMs = 1_700_000_000_000L,
            nowDayOfWeek = 1,
            nowHour = 10,
            nowMinute = 0,
        )
        assertTrue(tasks2.size > tasks1.size)
        assertTrue(tasks2.any { it.courseId == "c2" && it.eventType == AgentEventType.CLASS_BEFORE_30M })
    }

    @Test
    fun isEventExpired_skipsPreClassDelayedMoreThanTwoHours() {
        val scheduled = 1_700_000_000_000L
        val oneHourLater = scheduled + 60L * 60L * 1000L
        val threeHoursLater = scheduled + 3L * 60L * 60L * 1000L

        assertFalse(ClockScheduleCalculator.isEventExpired(AgentEventType.CLASS_BEFORE_30M, scheduled, oneHourLater))
        assertTrue(ClockScheduleCalculator.isEventExpired(AgentEventType.CLASS_BEFORE_30M, scheduled, threeHoursLater))
        // Non-pre-class wrap-up events are not skipped as stale pre-class notices
        assertFalse(ClockScheduleCalculator.isEventExpired(AgentEventType.DAILY_WRAP_21H, scheduled, threeHoursLater))
    }

    @Test
    fun nextOccurrenceDelayMs_wrapsToNextWeekIfTimeAlreadyPassedToday() {
        val delay = ClockScheduleCalculator.nextOccurrenceDelayMs(
            targetDayOfWeek = 1,
            targetMinuteOfDay = 8 * 60,
            nowDayOfWeek = 1,
            nowMinuteOfDay = 10 * 60,
        )
        assertEquals((7L * 24L - 2L) * 60L * 60L * 1000L, delay)
    }
}
