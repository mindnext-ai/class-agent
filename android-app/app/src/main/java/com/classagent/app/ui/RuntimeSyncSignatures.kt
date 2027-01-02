package com.classagent.app.ui

import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.ReviewQueueItem

/**
 * Pure deterministic signatures scoping background side effects so unrelated UI edits
 * (e.g. editing a note or mind map) do not trigger redundant WorkManager rescheduling.
 */
object RuntimeSyncSignatures {
    fun scheduleSignature(
        courses: List<CourseHub>,
        reviews: List<ReviewQueueItem>,
    ): Int {
        var result = 17
        courses.forEach { c ->
            result = 31 * result + c.id.hashCode()
            result = 31 * result + c.name.hashCode()
            result = 31 * result + c.scheduleEnabled.hashCode()
            result = 31 * result + c.scheduleDay
            result = 31 * result + c.timeRange.hashCode()
            c.extraSlots.forEach { s ->
                result = 31 * result + s.day
                result = 31 * result + s.startSlot
                result = 31 * result + s.endSlot
            }
            c.todos.forEach { t ->
                result = 31 * result + t.id.hashCode()
                result = 31 * result + t.title.hashCode()
                result = 31 * result + t.dueLabel.hashCode()
                result = 31 * result + t.done.hashCode()
                result = 31 * result + t.createdAt.hashCode()
            }
        }
        reviews.forEach { r ->
            result = 31 * result + r.id.hashCode()
            result = 31 * result + r.courseId.hashCode()
            result = 31 * result + r.courseName.hashCode()
            result = 31 * result + r.stageIndex
            result = 31 * result + r.dueAt.hashCode()
            result = 31 * result + r.attempt
            result = 31 * result + r.goalId.hashCode()
            result = 31 * result + r.topicId.hashCode()
        }
        return result
    }

    fun ragSignature(courses: List<CourseHub>): Int {
        var result = 17
        courses.forEach { c ->
            result = 31 * result + c.id.hashCode()
            result = 31 * result + c.name.hashCode()
            result = 31 * result + c.teacher.hashCode()
            result = 31 * result + c.room.hashCode()
            result = 31 * result + c.notes.hashCode()
            result = 31 * result + c.todos.hashCode()
            result = 31 * result + c.knowledgePoints.hashCode()
            result = 31 * result + c.chapters.hashCode()
            result = 31 * result + c.mindMap.hashCode()
        }
        return result
    }
}
