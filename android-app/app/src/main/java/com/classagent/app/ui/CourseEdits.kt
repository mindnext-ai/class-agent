package com.classagent.app.ui

import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.CourseHub

/** Read the current entity at click time, even if two clicks precede recomposition. */
internal fun List<CourseHub>.editLatest(
    courseId: String,
    edit: (CourseHub) -> CourseHub,
): CourseHub? = singleOrNull { it.id == courseId }?.let(edit)?.also { require(it.id == courseId) }

/** A schedule edit owns timetable fields and newly appended remarks, never the rest of a course. */
internal fun List<CourseHub>.mergeScheduleEdit(before: CourseHub, edited: CourseHub): CourseHub? {
    if (before.id != edited.id) return null
    val current = singleOrNull { it.id == before.id } ?: return null
    if (!current.scheduleEnabled || current.slotVersion() != before.slotVersion()) return null
    val knownNotes = (current.notes + before.notes).mapTo(mutableSetOf()) { it.id }
    return current.copy(
        name = edited.name,
        teacher = edited.teacher,
        room = edited.room,
        scheduleDay = edited.scheduleDay,
        startSlot = edited.startSlot,
        endSlot = edited.endSlot,
        timeRange = edited.timeRange,
        credit = edited.credit,
        colorIndex = edited.colorIndex,
        weekRange = edited.weekRange,
        notes = edited.notes.filterNot { it.id in knownNotes } + current.notes,
    )
}

/** Length-prefixed values avoid ambiguous delimiters in user-entered course fields. */
internal fun CourseHub.slotVersion(): String =
    listOf(id, semester, scheduleDay, startSlot, endSlot, timeRange, weekRange, room, name, teacher, credit, colorIndex)
        .joinToString("") { value -> value.toString().let { "${it.length}:$it" } }

/** A legacy or stale log must never authorize deletion. Even a successful undo keeps the hub. */
internal fun MutableList<CourseHub>.undoPrimarySchedule(log: ActionLogItem): Boolean {
    val id = log.targetCourseId ?: return false
    if (log.undone || log.actionType != "add_schedule" || id != log.targetItemId) return false
    val course = singleOrNull { it.id == id } ?: return false
    if (!course.scheduleEnabled || course.slotVersion() != log.expectedSchedule) return false
    this[indexOf(course)] = course.copy(scheduleEnabled = false)
    return true
}
