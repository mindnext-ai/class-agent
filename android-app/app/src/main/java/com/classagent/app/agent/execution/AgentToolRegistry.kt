package com.classagent.app.agent.execution

/**
 * Unified Tool Registry for Layer 2 Execution.
 * Handles registration, parameter validation, permission enforcement, idempotency keys,
 * extraction confidence gating (< 0.80 -> confirmation), pre-write snapshots, and undo rollback.
 */
class AgentToolRegistry(
    private val gateway: AgentWorkspaceGateway,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val specs: Map<String, ToolSpec> = listOf(
        ToolSpec(
            name = "create_todo",
            description = "Create a course todo item with due label",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "title"),
            undoable = true,
        ),
        ToolSpec(
            name = "update_todo",
            description = "Update completion state of an existing todo",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "todoId", "done"),
            undoable = true,
        ),
        ToolSpec(
            name = "schedule_review",
            description = "Enqueue a knowledge point into the 1/3/7/15 day spaced-repetition queue",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "topicTitle"),
            undoable = true,
        ),
        ToolSpec(
            name = "generate_quiz",
            description = "Generate practice questions for a course topic",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "topicTitle"),
            undoable = true,
        ),
        ToolSpec(
            name = "summarize_recording",
            description = "Summarize a recording transcript into a structured course note",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "title", "content"),
            extractionConfidenceGate = true,
            undoable = true,
        ),
        ToolSpec(
            name = "extract_assignments",
            description = "Extract assignment deadlines from transcript text and create todos",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "title"),
            extractionConfidenceGate = true,
            undoable = true,
        ),
        ToolSpec(
            name = "update_mastery",
            description = "Update knowledge point mastery score (0.0-1.0)",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("courseId", "topicId", "mastery"),
            undoable = true,
        ),
        ToolSpec(
            name = "send_notification",
            description = "Send a proactive notification respecting daily push budgets",
            permission = ToolPermissionLevel.AUTO,
            requiredParams = setOf("title", "body"),
            undoable = false,
        ),
        ToolSpec(
            name = "modify_schedule",
            description = "Modify timetable slot (requires user confirmation by default)",
            permission = ToolPermissionLevel.CONFIRM,
            requiredParams = setOf("courseId", "day", "timeRange"),
            undoable = false,
        ),
        ToolSpec(
            name = "delete_data",
            description = "Delete notes, recordings, or todos (forbidden autonomously)",
            permission = ToolPermissionLevel.FORBIDDEN,
            requiredParams = setOf("targetId"),
            undoable = false,
        ),
    ).associateBy { it.name }

    private val executedKeys = linkedMapOf<String, ToolExecutionResult>()
    private val undoHandlers = linkedMapOf<String, () -> Boolean>()
    val pendingConfirmations = mutableListOf<PendingConfirmation>()

    fun allSpecs(): Collection<ToolSpec> = specs.values

    fun specOf(toolName: String): ToolSpec? = specs[toolName]

    fun hasTool(toolName: String): Boolean = specs.containsKey(toolName)

    fun needsApproval(call: AgentToolCall): Boolean =
        specs[call.toolName]?.extractionConfidenceGate == true &&
            (!call.confidence.isFinite() || call.confidence !in EXTRACTION_CONFIDENCE_THRESHOLD..1.0)

    fun execute(
        call: AgentToolCall,
        userConfirmed: Boolean = false,
        allowConfirmLevelAutonomously: Boolean = false,
    ): ToolExecutionResult {
        val spec = specs[call.toolName]
            ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "Unknown tool: ${call.toolName}")

        // 1. Parameter validation
        val missing = spec.requiredParams.filter { call.params[it].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            return ToolExecutionResult(
                ToolExecutionStatus.FAILED,
                "Missing required params for ${call.toolName}: ${missing.joinToString()}",
            )
        }

        // 2. Hard security boundary: delete_data is ALWAYS forbidden autonomously
        if (spec.permission == ToolPermissionLevel.FORBIDDEN) {
            return ToolExecutionResult(
                ToolExecutionStatus.FORBIDDEN,
                "Tool ${call.toolName} is forbidden from autonomous execution",
            )
        }

        // 3. Idempotency check
        if (call.idempotencyKey.isNotBlank()) {
            executedKeys[call.idempotencyKey]?.let { prior ->
                return prior.copy(
                    status = ToolExecutionStatus.SKIPPED_IDEMPOTENT,
                    message = "Skipped duplicate call (${call.idempotencyKey})",
                )
            }
        }

        // 4. Permission & extraction confidence gate (< 0.80 requires confirmation)
        val needsConfirmByPermission =
            spec.permission == ToolPermissionLevel.CONFIRM && !userConfirmed && !allowConfirmLevelAutonomously
        val needsConfirmByConfidence =
            needsApproval(call) && !userConfirmed
        if (needsConfirmByPermission || needsConfirmByConfidence) {
            val summary = if (needsConfirmByConfidence) {
                "低置信度（${"%.2f".format(call.confidence)} < $EXTRACTION_CONFIDENCE_THRESHOLD）：待确认 ${call.toolName}"
            } else {
                "高风险操作需确认：${call.toolName}"
            }
            val pending = PendingConfirmation(
                id = "confirm-${clockMs()}-${pendingConfirmations.size + 1}",
                call = call,
                summary = summary,
                confidence = call.confidence,
                createdAtEpochMs = clockMs(),
            )
            pendingConfirmations.removeAll { it.call.idempotencyKey == call.idempotencyKey }
            pendingConfirmations += pending
            return ToolExecutionResult(
                status = ToolExecutionStatus.NEEDS_CONFIRMATION,
                message = summary,
                pendingConfirmation = pending,
            )
        }

        // 5. Execute tool with pre-write snapshot and rollback token
        if (userConfirmed) pendingConfirmations.removeAll { it.call.idempotencyKey == call.idempotencyKey }
        val result = runCatching {
            val receipt = gateway.applyLearningCommand(call)
            if (receipt == null) {
                dispatch(call)
            } else if (receipt.status == ToolExecutionStatus.EXECUTED && spec.undoable) {
                receipt.copy(undoToken = registerUndo("undo-learning") { gateway.compensateLearningCommand(call, receipt) })
            } else {
                receipt
            }
        }.getOrElse { exc ->
            ToolExecutionResult(ToolExecutionStatus.FAILED, "Tool ${call.toolName} threw: ${exc.message}")
        }

        if (result.status == ToolExecutionStatus.EXECUTED && call.idempotencyKey.isNotBlank()) {
            executedKeys[call.idempotencyKey] = result
        }
        return result
    }

    fun undo(undoToken: String): Boolean {
        val handler = undoHandlers[undoToken] ?: return false
        if (!runCatching { handler() }.getOrDefault(false)) return false
        undoHandlers.remove(undoToken)
        executedKeys.entries.removeAll { it.value.undoToken == undoToken }
        return true
    }

    private fun registerUndo(tokenPrefix: String, rollback: () -> Boolean): String {
        val token = "$tokenPrefix-${java.util.UUID.randomUUID()}"
        undoHandlers[token] = rollback
        return token
    }

    private fun dispatch(call: AgentToolCall): ToolExecutionResult {
        val p = call.params
        return when (call.toolName) {
            "create_todo" -> {
                val courseId = p.getValue("courseId")
                val title = p.getValue("title")
                val due = p["dueLabel"] ?: "待定"
                val source = p["sourceHint"] ?: "Agent 自动创建"
                val todoId = gateway.createTodo(courseId, title, due, source)
                val snapshot = "existed=false;todoId=$todoId"
                val undoToken = registerUndo("undo-todo") { gateway.deleteTodo(courseId, todoId) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已创建待办「$title」",
                    output = mapOf("todoId" to todoId, "title" to title, "courseId" to courseId),
                    preStateSnapshot = snapshot,
                    undoToken = undoToken,
                )
            }
            "update_todo" -> {
                val courseId = p.getValue("courseId")
                val todoId = p.getValue("todoId")
                val done = p.getValue("done").toBooleanStrictOrNull()
                    ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "Invalid boolean for done")
                val prev = gateway.getTodoDone(courseId, todoId)
                    ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "Todo not found: $todoId")
                if (!gateway.updateTodoStatus(courseId, todoId, done)) {
                    return ToolExecutionResult(ToolExecutionStatus.FAILED, "Failed to update todo: $todoId")
                }
                val snapshot = "todoId=$todoId;done=$prev"
                val undoToken = registerUndo("undo-upd-todo") { gateway.updateTodoStatus(courseId, todoId, prev) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已更新待办状态为${if (done) "已完成" else "未完成"}",
                    output = mapOf("todoId" to todoId, "done" to done.toString()),
                    preStateSnapshot = snapshot,
                    undoToken = undoToken,
                )
            }
            "schedule_review" -> {
                val courseId = p.getValue("courseId")
                val courseName = p["courseName"] ?: courseId
                val topic = p.getValue("topicTitle")
                val interval = (p["intervalDays"]?.toIntOrNull() ?: 1).let {
                    if (it in ALLOWED_REVIEW_INTERVALS) it else 1
                }
                val reviewId = gateway.scheduleReview(courseId, courseName, topic, interval)
                val undoToken = registerUndo("undo-rev") { gateway.removeReview(reviewId) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已排入 ${interval}天轮复习队列：$topic",
                    output = mapOf("reviewId" to reviewId, "intervalDays" to interval.toString()),
                    preStateSnapshot = "existed=false",
                    undoToken = undoToken,
                )
            }
            "generate_quiz" -> {
                val courseId = p.getValue("courseId")
                val courseName = p["courseName"] ?: courseId
                val topic = p.getValue("topicTitle")
                val count = (p["questionCount"]?.toIntOrNull() ?: 3).coerceIn(1, 5)
                val quizId = gateway.generateQuiz(courseId, courseName, topic, count)
                val undoToken = registerUndo("undo-quiz") { gateway.removeQuiz(quizId) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已生成 $count 道巩固题：$topic",
                    output = mapOf("quizId" to quizId, "questionCount" to count.toString()),
                    preStateSnapshot = "existed=false",
                    undoToken = undoToken,
                )
            }
            "summarize_recording" -> {
                val courseId = p.getValue("courseId")
                val courseName = p["courseName"] ?: courseId
                val title = p.getValue("title")
                val content = p.getValue("content")
                val noteId = gateway.saveRecordingNote(courseId, courseName, title, content)
                val undoToken = registerUndo("undo-note") { gateway.removeNote(courseId, noteId) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已归档结构化笔记「$title」",
                    output = mapOf("noteId" to noteId, "title" to title),
                    preStateSnapshot = "existed=false",
                    undoToken = undoToken,
                )
            }
            "extract_assignments" -> {
                val courseId = p.getValue("courseId")
                val title = p.getValue("title")
                val due = p["dueLabel"] ?: "待核实"
                val todoId = gateway.createTodo(courseId, title, due, "录音自动抽取（置信度 ${"%.2f".format(call.confidence)}）")
                val undoToken = registerUndo("undo-extract") { gateway.deleteTodo(courseId, todoId) }
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已从录音抽取作业待办「$title」",
                    output = mapOf("todoId" to todoId, "title" to title, "dueLabel" to due),
                    preStateSnapshot = "existed=false",
                    undoToken = undoToken,
                )
            }
            "update_mastery" -> {
                val courseId = p.getValue("courseId")
                val courseName = p["courseName"] ?: courseId
                val topicId = p.getValue("topicId")
                val topicTitle = p["topicTitle"] ?: topicId
                val value = p.getValue("mastery").toDoubleOrNull()?.coerceIn(0.0, 1.0)
                    ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "Invalid mastery value")
                val prev = gateway.getMastery(courseId, topicId)
                gateway.setMastery(courseId, courseName, topicId, topicTitle, value)
                val snapshot = "previousMastery=${prev ?: "null"}"
                val undoToken = if (prev != null) {
                    registerUndo("undo-mastery") {
                        gateway.setMastery(courseId, courseName, topicId, topicTitle, prev)
                        true
                    }
                } else null
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已更新「$topicTitle」掌握度为 ${"%.2f".format(value)}",
                    output = mapOf("topicId" to topicId, "mastery" to "%.2f".format(value)),
                    preStateSnapshot = snapshot,
                    undoToken = undoToken,
                )
            }
            "send_notification" -> {
                val notifId = gateway.sendNotification(p.getValue("title"), p.getValue("body"))
                ToolExecutionResult(
                    status = ToolExecutionStatus.EXECUTED,
                    message = "已发送通知「${p.getValue("title")}」",
                    output = mapOf("notificationId" to notifId),
                )
            }
            "modify_schedule" -> {
                val courseId = p.getValue("courseId")
                val day = p.getValue("day").toIntOrNull()?.takeIf { it in 1..7 }
                    ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "Invalid day (1..7)")
                val range = p.getValue("timeRange")
                val ok = gateway.modifySchedule(courseId, day, range)
                if (ok) {
                    ToolExecutionResult(
                        ToolExecutionStatus.EXECUTED,
                        "已调整课程日程为周$day $range",
                        output = mapOf("courseId" to courseId, "day" to day.toString(), "timeRange" to range),
                    )
                } else {
                    ToolExecutionResult(ToolExecutionStatus.FAILED, "Schedule update failed")
                }
            }
            else -> ToolExecutionResult(ToolExecutionStatus.FAILED, "Unhandled tool: ${call.toolName}")
        }
    }

    companion object {
        const val EXTRACTION_CONFIDENCE_THRESHOLD = 0.80
        val ALLOWED_REVIEW_INTERVALS = setOf(1, 3, 7, 15)
    }
}
