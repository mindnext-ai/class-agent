package com.classagent.app.agent

import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.InMemoryWorkspaceGateway
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.execution.ToolPermissionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentExecutionTest {

    @Test
    fun registry_containsAllTenRequiredTools() {
        val registry = AgentToolRegistry(InMemoryWorkspaceGateway())
        val expected = setOf(
            "create_todo",
            "update_todo",
            "schedule_review",
            "generate_quiz",
            "summarize_recording",
            "extract_assignments",
            "update_mastery",
            "send_notification",
            "modify_schedule",
            "delete_data",
        )
        assertEquals(expected, registry.allSpecs().map { it.name }.toSet())
        assertEquals(ToolPermissionLevel.CONFIRM, registry.specOf("modify_schedule")!!.permission)
        assertEquals(ToolPermissionLevel.FORBIDDEN, registry.specOf("delete_data")!!.permission)
    }

    @Test
    fun createTodo_isIdempotentAndUndoable() {
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val call = AgentToolCall(
            idempotencyKey = "idem-todo-1",
            toolName = "create_todo",
            params = mapOf("courseId" to "c1", "title" to "整理笔记", "dueLabel" to "本周五"),
        )
        val r1 = registry.execute(call)
        assertEquals(ToolExecutionStatus.EXECUTED, r1.status)
        assertEquals(1, gw.todos.size)
        assertNotNull(r1.undoToken)

        // Duplicate call with same idempotency key must NOT duplicate todo
        val r2 = registry.execute(call)
        assertEquals(ToolExecutionStatus.SKIPPED_IDEMPOTENT, r2.status)
        assertEquals(1, gw.todos.size)

        // Undo removes the created todo
        assertTrue(registry.undo(r1.undoToken!!))
        assertTrue(gw.todos.isEmpty())
    }

    @Test
    fun updateTodo_rollsBackToPreviousState() {
        val gw = InMemoryWorkspaceGateway()
        val todoId = gw.createTodo("c1", "复习", "明天", "manual")
        val registry = AgentToolRegistry(gw)

        val res = registry.execute(
            AgentToolCall(
                idempotencyKey = "idem-upd-1",
                toolName = "update_todo",
                params = mapOf("courseId" to "c1", "todoId" to todoId, "done" to "true"),
            ),
        )
        assertEquals(ToolExecutionStatus.EXECUTED, res.status)
        assertEquals(true, gw.todos[todoId]!!.done)

        assertTrue(registry.undo(res.undoToken!!))
        assertEquals(false, gw.todos[todoId]!!.done)
    }

    @Test
    fun extractAssignments_belowConfidenceThreshold_requiresConfirmation() {
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)
        val res = registry.execute(
            AgentToolCall(
                idempotencyKey = "idem-ext-low",
                toolName = "extract_assignments",
                params = mapOf("courseId" to "c1", "title" to "疑似作业"),
                confidence = 0.65,
            ),
        )
        assertEquals(ToolExecutionStatus.NEEDS_CONFIRMATION, res.status)
        assertNotNull(res.pendingConfirmation)
        assertTrue(gw.todos.isEmpty())

        // High confidence auto-executes
        val ok = registry.execute(
            AgentToolCall(
                idempotencyKey = "idem-ext-hi",
                toolName = "extract_assignments",
                params = mapOf("courseId" to "c1", "title" to "确定作业", "dueLabel" to "周日"),
                confidence = 0.92,
            ),
        )
        assertEquals(ToolExecutionStatus.EXECUTED, ok.status)
        assertEquals(1, gw.todos.size)
    }

    @Test
    fun permissions_confirmScheduleAndForbidDeleteData() {
        val gw = InMemoryWorkspaceGateway()
        val registry = AgentToolRegistry(gw)

        val sched = registry.execute(
            AgentToolCall("s1", "modify_schedule", mapOf("courseId" to "c1", "day" to "2", "timeRange" to "10:00-11:40")),
        )
        assertEquals(ToolExecutionStatus.NEEDS_CONFIRMATION, sched.status)
        assertTrue(gw.scheduleChanges.isEmpty())

        val del = registry.execute(
            AgentToolCall("d1", "delete_data", mapOf("targetId" to "note-1")),
            userConfirmed = true,
            allowConfirmLevelAutonomously = true,
        )
        assertEquals(ToolExecutionStatus.FORBIDDEN, del.status)
    }
}
