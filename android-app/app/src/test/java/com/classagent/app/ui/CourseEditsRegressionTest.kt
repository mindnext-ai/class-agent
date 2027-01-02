package com.classagent.app.ui

import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.runtime.ClockScheduleCalculator
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CourseEditsRegressionTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val original = CourseHub(
        "course", "高数", "教师", "教室", 1, 1, 2, "08:00-09:40", "3.0 学分",
        mindMap = CourseMindMapNode("mm", "高数"),
    )
    private val log = ActionLogItem(
        "add", "添加课程", "高数",
        actionType = "add_schedule", targetCourseId = original.id, targetItemId = original.id,
        expectedSchedule = original.slotVersion(),
    )
    private val note = CourseNoteItem("first", "定义", "极限", "今天")
    private val work = CourseTodoItem("assignment", "作业", "明天")

    @Test
    fun p005_compensationRemovesOnlyThatSlotAndKeepsWorkAcrossRestart() {
        val files = AgentLocalStore.files(temporary.newFolder())
        val empty = files.load()
        val amended = original.copy(notes = listOf(note), todos = listOf(work))
        files.save(empty.copy(courseHubs = listOf(amended), actionLogs = listOf(log)))
        val stored = files.load()
        val hubs = stored.courseHubs.toMutableList()
        assertTrue(hubs.undoPrimarySchedule(stored.actionLogs.single()))
        assertFalse(hubs.undoPrimarySchedule(log))
        files.save(stored.copy(courseHubs = hubs))
        val remaining = files.load().courseHubs.single()
        assertEquals(amended.copy(scheduleEnabled = false), remaining)
        val tasks = ClockScheduleCalculator.computeTasks(listOf(remaining), 1000L, 1, 7, 0)
        assertFalse(tasks.any { it.eventType == AgentEventType.CLASS_BEFORE_30M || it.eventType == AgentEventType.CLASS_AFTER_10M })
        assertTrue(tasks.any { it.eventType == AgentEventType.ASSIGNMENT_DUE_24H })
    }

    @Test
    fun p005_changedOrUnversionedSchedulesFailClosed() {
        val edited = original.copy(startSlot = 3)
        val hubs = mutableListOf(edited)
        assertFalse(hubs.undoPrimarySchedule(log))
        assertEquals(edited, hubs.single())
        hubs[0] = original
        assertFalse(hubs.undoPrimarySchedule(log.copy(expectedSchedule = null)))
        assertFalse(hubs.undoPrimarySchedule(log.copy(targetItemId = "different")))
        assertEquals(original, hubs.single())
    }

    @Test
    fun p006_consecutiveEditsUseLatestRecordEvenBeforeRecomposition() {
        val hubs = mutableListOf(original)
        val staleId = original.id
        fun click(edit: (CourseHub) -> CourseHub) {
            hubs[0] = requireNotNull(hubs.editLatest(staleId, edit))
        }
        click { it.copy(todos = listOf(work) + it.todos) }
        click { it.copy(notes = listOf(note) + it.notes) }
        click { it.copy(todos = listOf(work.copy(id = "second")) + it.todos) }
        click { hub -> hub.copy(todos = hub.todos.map { if (it.id == work.id) it.copy(done = true) else it }) }
        val files = AgentLocalStore.files(temporary.newFolder())
        files.save(files.load().copy(courseHubs = hubs))
        val latest = files.load().courseHubs.single()
        assertEquals(listOf("second", work.id), latest.todos.map { it.id })
        assertTrue(latest.todos.last().done)
        assertEquals(note, latest.notes.single())
        hubs.clear()
        assertNull(hubs.editLatest(staleId) { original })
    }

    @Test
    fun p006_editingTimetableDoesNotDiscardAgentUpdatesOrResurrectDeletedCourse() {
        val latest = original.copy(notes = listOf(note), todos = listOf(work), autoStudyMode = true)
        val remark = note.copy(id = "remark")
        val edited = original.copy(room = "新教室", notes = listOf(remark))
        val merged = listOf(latest).mergeScheduleEdit(original, edited)
        assertEquals(latest.copy(room = edited.room, notes = listOf(remark, note)), merged)
        assertNull(listOf(latest.copy(scheduleDay = 2)).mergeScheduleEdit(original, edited))
        assertNull(emptyList<CourseHub>().mergeScheduleEdit(original, edited))
    }
}
