package com.classagent.app.data

import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class IcsScheduleParserTest {
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test
    fun parsesUtcAndTzidEventsIntoTargetTimezone() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:utc-1
            SUMMARY:高等数学
            LOCATION:教A-101
            DTSTART:20260907T002000Z
            DTEND:20260907T015500Z
            END:VEVENT
            BEGIN:VEVENT
            UID:tz-1
            SUMMARY:Linear Algebra
            LOCATION:B202
            DTSTART;TZID=America/New_York:20260907T080000
            DTEND;TZID=America/New_York:20260907T093000
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val items = IcsScheduleParser.parse(ics, targetZone = shanghai)
        assertEquals(2, items.size)
        val calc = items.first { it.uid == "utc-1" }
        assertEquals("20260907", calc.dateKey)
        assertEquals("08:20", calc.startTime)
        assertEquals("09:55", calc.endTime)
        assertEquals(1, calc.dayOfWeek)

        val la = items.first { it.uid == "tz-1" }
        // EDT (UTC-4) 08:00 -> Shanghai (UTC+8) 20:00 same day
        assertEquals("20260907", la.dateKey)
        assertEquals("20:00", la.startTime)
        assertEquals("21:30", la.endTime)
    }

    @Test
    fun expandsBiweeklyRruleAppliesExdateAndRecurrenceOverride() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:algo-101
            SUMMARY:算法设计
            LOCATION:C301
            DTSTART:20260907T143000
            DTEND:20260907T160500
            RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=4
            EXDATE:20260921T143000
            END:VEVENT
            BEGIN:VEVENT
            UID:algo-101
            RECURRENCE-ID:20261005T143000
            SUMMARY:算法设计（调课）
            LOCATION:D405
            DTSTART:20261006T190000
            DTEND:20261006T203500
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val items = IcsScheduleParser.parse(ics, targetZone = shanghai)
        // Base biweekly dates: 09-07, 09-21 (excluded), 10-05 (overridden to 10-06), 10-19
        assertEquals(listOf("20260907", "20261006", "20261019"), items.map { it.dateKey })
        val override = items.first { it.dateKey == "20261006" }
        assertEquals("19:00", override.startTime)
        assertEquals("D405", override.location)
        assertEquals("算法设计（调课）", override.title)
    }

    @Test
    fun deduplicatesRepeatedImportsAndMergesPreservingExistingCourseData() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:eng-1
            SUMMARY:大学英语
            LOCATION:外语楼201
            DTSTART:20260908T101500
            DTEND:20260908T115000
            END:VEVENT
            BEGIN:VEVENT
            UID:eng-1
            SUMMARY:大学英语
            LOCATION:外语楼201
            DTSTART:20260908T101500
            DTEND:20260908T115000
            END:VEVENT
            BEGIN:VEVENT
            UID:eng-2
            SUMMARY:大学英语
            LOCATION:外语楼205
            DTSTART:20260910T143000
            DTEND:20260910T160500
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = IcsScheduleParser.parse(ics, targetZone = shanghai)
        assertEquals(2, parsed.size)

        val existing = CourseHub(
            id = "existing-eng",
            name = "大学英语",
            teacher = "王老师",
            room = "外语楼201",
            scheduleDay = 2,
            startSlot = 3,
            endSlot = 4,
            timeRange = "10:15-11:50",
            credit = "2.0 学分",
            todos = listOf(CourseTodoItem("t1", "背单词", "明天")),
            notes = listOf(CourseNoteItem("n1", "笔记1", "重要句型", "今天")),
            mindMap = CourseMindMapNode("mm1", "大学英语"),
        )

        val mergedOnce = IcsScheduleParser.mergeIntoCourseHubs(listOf(existing), parsed)
        assertEquals(1, mergedOnce.size)
        val eng = mergedOnce.first()
        assertEquals("existing-eng", eng.id)
        assertEquals("王老师", eng.teacher)
        assertEquals(1, eng.todos.size)
        assertEquals(1, eng.notes.size)
        assertEquals(1, eng.extraSlots.size)
        assertEquals(4, eng.extraSlots.first().day)
        assertEquals(5, eng.extraSlots.first().startSlot)
        assertEquals(6, eng.extraSlots.first().endSlot)

        // Importing the same .ics again must be completely idempotent.
        val mergedTwice = IcsScheduleParser.mergeIntoCourseHubs(mergedOnce, parsed)
        assertEquals(1, mergedTwice.first().extraSlots.size)
    }

    @Test
    fun inferSlotPairMapsMorningAfternoonAndEveningPeriods() {
        assertEquals(1 to 2, IcsScheduleParser.inferSlotPair("08:20-09:55"))
        assertEquals(5 to 6, IcsScheduleParser.inferSlotPair("14:30-16:05"))
        assertEquals(9 to 10, IcsScheduleParser.inferSlotPair("19:00-20:35"))
        val newHubs = IcsScheduleParser.mergeIntoCourseHubs(
            emptyList(),
            listOf(CourseScheduleItem("x", "数据结构", "计科楼", "20260907", "14:30", "16:05", dayOfWeek = 1)),
        )
        assertEquals(1, newHubs.size)
        assertTrue(newHubs.first().id.startsWith("ics-course-"))
    }
}
