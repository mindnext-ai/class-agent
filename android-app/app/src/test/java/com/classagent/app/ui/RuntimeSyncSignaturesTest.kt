package com.classagent.app.ui

import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.ReviewQueueItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RuntimeSyncSignaturesTest {
    private fun baseCourse() = CourseHub(
        id = "c1",
        name = "数据结构",
        teacher = "李老师",
        room = "计科楼101",
        scheduleDay = 1,
        startSlot = 1,
        endSlot = 2,
        timeRange = "08:20-09:55",
        credit = "4.0 学分",
        todos = listOf(CourseTodoItem("t1", "红黑树实验", "明天", done = false, createdAt = 1000L)),
        chapters = listOf(CourseChapterItem("ch1", "绪论", completed = false)),
        notes = listOf(CourseNoteItem("n1", "笔记1", "原始内容", "今天")),
        mindMap = CourseMindMapNode("mm1", "数据结构"),
    )

    @Test
    fun noteAndMindMapEditsDoNotInvalidateScheduleSignature() {
        val original = listOf(baseCourse())
        val noteUpdated = listOf(
            baseCourse().copy(
                notes = listOf(CourseNoteItem("n1", "笔记1", "修改后的正文", "刚刚")),
                mindMap = CourseMindMapNode("mm1", "数据结构（更新）"),
            ),
        )
        assertEquals(
            RuntimeSyncSignatures.scheduleSignature(original, emptyList()),
            RuntimeSyncSignatures.scheduleSignature(noteUpdated, emptyList()),
        )
        assertNotEquals(
            RuntimeSyncSignatures.ragSignature(original),
            RuntimeSyncSignatures.ragSignature(noteUpdated),
        )
    }

    @Test
    fun scheduleTodoAndReviewEditsInvalidateScheduleSignature() {
        val original = listOf(baseCourse())
        val timeChanged = listOf(baseCourse().copy(timeRange = "10:15-11:50"))
        val todoDone = listOf(
            baseCourse().copy(
                todos = listOf(CourseTodoItem("t1", "红黑树实验", "明天", done = true, createdAt = 1000L)),
            ),
        )
        val review = ReviewQueueItem(
            id = "r1",
            courseName = "数据结构",
            knowledgePointTitle = "红黑树",
            questionPrompt = "红黑树高度？",
            options = emptyList(),
            correctKey = "A",
            explanation = "O(log n)",
            courseId = "c1",
            dueAt = 2000L,
        )
        val baseSig = RuntimeSyncSignatures.scheduleSignature(original, emptyList())
        assertNotEquals(baseSig, RuntimeSyncSignatures.scheduleSignature(timeChanged, emptyList()))
        assertNotEquals(baseSig, RuntimeSyncSignatures.scheduleSignature(todoDone, emptyList()))
        assertNotEquals(baseSig, RuntimeSyncSignatures.scheduleSignature(original, listOf(review)))
    }
}
