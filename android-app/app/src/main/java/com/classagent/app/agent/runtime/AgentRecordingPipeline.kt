package com.classagent.app.agent.runtime

import com.classagent.app.agent.execution.AgentWorkspaceGateway
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.perception.LearnerStateSnapshot
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.QuizQuestion
import com.classagent.app.domain.model.ReviewQueueItem

data class AssignmentExtraction(
    val title: String,
    val dueLabel: String,
    val confidence: Double,
)

/**
 * Extracts explicit assignment statements and due dates from classroom transcript text.
 * Assigns >= 0.88 when both an assignment keyword and explicit deadline are detected,
 * or 0.65 when vague (which triggers the Execution layer's < 0.80 confirmation gate).
 */
object AssignmentTranscriptExtractor {
    private val duePattern = Regex(
        """(下周[一二三四五六日天]|本周[一二三四五六日天]|这周[一二三四五六日天]|明天|后天|今晚|\d{1,2}月\d{1,2}[日号])(\s*\d{1,2}[:：]\d{2})?""",
    )
    private val assignmentKeyword = Regex("""(交|提交|完成|布置|作业|实验报告|论文|习题|报告|课后题)""")
    private val explicitTitlePattern = Regex(
        """(?:交|提交|完成|布置(?:一下|一个)?)\s*([^，。！？；,\.!?;]{2,24})""",
    )

    fun extract(transcript: String): AssignmentExtraction? {
        val text = transcript.trim()
        if (text.isEmpty() || !assignmentKeyword.containsMatchIn(text)) return null

        val dueMatch = duePattern.find(text)
        val hasStrongKeyword = text.contains("实验报告") || text.contains("作业") ||
            text.contains("提交") || text.contains("交") || text.contains("论文")
        if (dueMatch == null && !hasStrongKeyword) return null

        val rawTitle = explicitTitlePattern.find(text)?.groupValues?.get(1)?.trim()
            ?.trimEnd('的', '吧', '啊', '呀', '哦')
            ?.takeIf { it.length >= 2 }
            ?: when {
                text.contains("实验报告") -> "实验报告"
                text.contains("作业") -> "课后作业"
                text.contains("论文") -> "课程论文"
                else -> "随堂布置任务"
            }

        val dueLabel = dueMatch?.value?.trim()?.replace("：", ":") ?: "待确认"
        val confidence = when {
            dueMatch != null && hasStrongKeyword -> 0.92
            dueMatch != null -> 0.82
            else -> 0.65
        }
        return AssignmentExtraction(
            title = rawTitle,
            dueLabel = dueLabel,
            confidence = confidence,
        )
    }
}

/**
 * Live adapter binding Layer 2 AgentToolRegistry directly to Compose state lists.
 * Keeps all Agent writes strictly routed through the Tool Registry with undo rollback.
 */
class ComposeAgentWorkspaceGateway(
    private val courseHubs: MutableList<CourseHub>,
    private val reviewQueue: MutableList<ReviewQueueItem>,
    private val feed: MutableList<ChatEntry>,
    private val onNotify: (title: String, body: String, reason: String) -> Unit,
    private val masteryMirror: MutableMap<String, Double> = linkedMapOf(),
) : AgentWorkspaceGateway {

    private fun courseIndex(courseId: String): Int =
        courseHubs.indexOfFirst { it.id == courseId }.takeIf { it >= 0 }
            ?: if (courseHubs.isNotEmpty()) 0 else -1

    override fun createTodo(courseId: String, title: String, dueLabel: String, sourceHint: String): String {
        val id = "todo-agent-${System.currentTimeMillis()}-${(100..999).random()}"
        val idx = courseIndex(courseId)
        if (idx >= 0) {
            val hub = courseHubs[idx]
            val item = CourseTodoItem(id = id, title = title, dueLabel = dueLabel, done = false, sourceHint = sourceHint)
            courseHubs[idx] = hub.copy(todos = listOf(item) + hub.todos)
        }
        return id
    }

    override fun deleteTodo(courseId: String, todoId: String): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.todos.any { it.id == todoId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(todos = hub.todos.filterNot { it.id == todoId })
        return true
    }

    override fun getTodoDone(courseId: String, todoId: String): Boolean? =
        courseHubs.flatMap { it.todos }.firstOrNull { it.id == todoId }?.done

    override fun updateTodoStatus(courseId: String, todoId: String, done: Boolean): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.todos.any { it.id == todoId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(
            todos = hub.todos.map { t -> if (t.id == todoId) t.copy(done = done) else t },
        )
        return true
    }

    override fun scheduleReview(courseId: String, courseName: String, topicTitle: String, intervalDays: Int): String {
        val id = "rq-agent-${System.currentTimeMillis()}-${(100..999).random()}"
        val stageIdx = when (intervalDays) {
            1 -> 0
            3 -> 1
            7 -> 2
            else -> 2
        }
        val item = ReviewQueueItem(
            id = id,
            courseId = courseId.takeIf { it.isNotBlank() },
            courseName = courseName,
            knowledgePointTitle = topicTitle,
            questionPrompt = "请回顾《$courseName》中「$topicTitle」的核心条件与常见易错点。",
            options = listOf(
                QuizOption("A", "能独立复述定义、条件与推导步骤"),
                QuizOption("B", "记得大概概念但细节模糊"),
                QuizOption("C", "需要重新看课堂原文"),
            ),
            correctKey = "A",
            explanation = "若无法独立复述适用条件，建议点击「回听原句」巩固。",
            stageIndex = stageIdx,
            dueLabel = "${intervalDays}天轮 · 今日到期",
            completedCount = 0,
        )
        if (reviewQueue.none { it.knowledgePointTitle == topicTitle && it.courseName == courseName }) {
            reviewQueue.add(0, item)
        }
        return id
    }

    override fun removeReview(reviewId: String): Boolean =
        reviewQueue.removeAll { it.id == reviewId }

    override fun generateQuiz(courseId: String, courseName: String, topicTitle: String, questionCount: Int): String {
        val id = "quiz-agent-${System.currentTimeMillis()}-${(100..999).random()}"
        val questions = LearningLoopEngine.buildPostClassQuizQuestions(courseName, topicTitle).take(questionCount.coerceIn(1, 5))
        feed.add(
            ChatEntry.QuizCard(
                id = id,
                title = "《$courseName》课后 ${questions.size} 题巩固",
                subtitle = "由小研自动生成 · 答错自动按 1/3/7 天排入遗忘曲线",
                questions = questions,
            ),
        )
        return id
    }

    override fun removeQuiz(quizId: String): Boolean =
        feed.removeAll { it.id == quizId }

    override fun saveRecordingNote(courseId: String, courseName: String, title: String, content: String): String {
        val id = "note-agent-${System.currentTimeMillis()}-${(100..999).random()}"
        val idx = courseIndex(courseId)
        if (idx >= 0) {
            val hub = courseHubs[idx]
            val note = CourseNoteItem(id = id, title = title, content = content, dateLabel = "刚刚")
            courseHubs[idx] = hub.copy(notes = listOf(note) + hub.notes)
        }
        return id
    }

    override fun removeNote(courseId: String, noteId: String): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.notes.any { it.id == noteId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(notes = hub.notes.filterNot { it.id == noteId })
        return true
    }

    override fun getMastery(courseId: String, topicId: String): Double? =
        masteryMirror["$courseId::$topicId"]

    override fun setMastery(courseId: String, courseName: String, topicId: String, topicTitle: String, value: Double) {
        masteryMirror["$courseId::$topicId"] = value.coerceIn(0.0, 1.0)
    }

    override fun sendNotification(title: String, body: String): String {
        val id = "notif-${System.currentTimeMillis()}"
        onNotify(title, body, body)
        return id
    }

    override fun modifySchedule(courseId: String, newDay: Int, newTimeRange: String): Boolean {
        val idx = courseIndex(courseId)
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(scheduleDay = newDay.coerceIn(1, 7), timeRange = newTimeRange)
        return true
    }
}

data class RecordingPipelineResult(
    val succeeded: Boolean,
    val noteCreated: Boolean = false,
    val todoCreated: Boolean = false,
    val quizCreated: Boolean = false,
    val queuedOffline: Boolean = false,
    val deferredPaused: Boolean = false,
    val summary: String = "",
)

/**
 * Connects real recording completion (and transcription failures) into the 5-layer Agent runtime.
 * Never crashes the host app: all exceptions are caught and written to the visible audit timeline.
 */
class AgentRecordingPipeline(
    private val coordinator: AgentRuntimeCoordinator,
    private val onLogAction: (ActionLogItem) -> Unit,
    private val onNotify: (title: String, body: String, reason: String) -> Unit = { _, _, _ -> },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun onRecordingCompleted(
        courseId: String,
        courseName: String,
        topic: String,
        transcript: String?,
        durationSec: Float,
        errorReason: String? = null,
        isOnline: Boolean = true,
        hourOfDay: Int = 14,
        inClassNow: Boolean = false,
    ): RecordingPipelineResult {
        return runCatching {
            val now = clockMs()
            val snapshot = coordinator.eventBus.buildSnapshot(
                courses = listOf(CourseStateSummary(courseId, courseName, recordingCount = 1)),
                remainingTodayCourses = 0,
                upcomingDeadlines = emptyList(),
                streakDays = 1,
                dueReviewCount = 0,
                nowEpochMs = now,
            )

            // Transcription failure path: emit event + degraded audit entry (never silently dropped)
            if (transcript.isNullOrBlank()) {
                val failReason = errorReason?.ifBlank { "语音转写未返回有效文本" } ?: "语音转写未返回有效文本"
                coordinator.eventBus.publish(
                    AgentEvent(
                        id = "rec-fail-$now",
                        type = AgentEventType.RECORDING_FINISHED,
                        courseId = courseId,
                        courseName = courseName,
                        dedupKey = "RECORDING_FAILED:$courseId:$now",
                        payload = mapOf(
                            "courseId" to courseId,
                            "topic" to topic,
                            "durationSec" to "%.1f".format(durationSec),
                            "status" to "asr_failed",
                            "error" to failReason,
                        ),
                        timestampEpochMs = now,
                    ),
                    hourOfDay = hourOfDay,
                    inClassNow = inClassNow,
                )
                onLogAction(
                    ActionLogItem(
                        id = "log-asr-fail-$now",
                        title = "录音转写失败 · 已降级存档",
                        detail = "《$courseName》录音时长 ${"%.0f".format(durationSec)}s，原音频已保留",
                        actionType = "info",
                        targetCourseId = courseId,
                        timestampLabel = "刚刚",
                        reason = failReason,
                        resultSummary = "未丢失录音，可在网络恢复后重试转写",
                    ),
                )
                return@runCatching RecordingPipelineResult(
                    succeeded = false,
                    summary = "转写失败：$failReason",
                )
            }

            val extraction = AssignmentTranscriptExtractor.extract(transcript)
            val payload = mutableMapOf(
                "courseId" to courseId,
                "topic" to topic,
                "transcript" to transcript,
                "durationSec" to "%.1f".format(durationSec),
            )
            if (extraction != null) {
                payload["assignmentTitle"] = extraction.title
                payload["assignmentDue"] = extraction.dueLabel
                payload["assignmentConfidence"] = extraction.confidence.toString()
            }

            val event = AgentEvent(
                id = "rec-$now",
                type = AgentEventType.RECORDING_FINISHED,
                courseId = courseId,
                courseName = courseName,
                dedupKey = "RECORDING_FINISHED:$courseId:$now",
                payload = payload,
                timestampEpochMs = now,
            )

            // If paused, record event ONLY without executing actions
            if (coordinator.trustConfig.paused) {
                coordinator.eventBus.publish(event, hourOfDay = hourOfDay, inClassNow = inClassNow)
                onLogAction(
                    ActionLogItem(
                        id = "log-paused-$now",
                        title = "已感知录音结束（暂停中）",
                        detail = "《$courseName》$topic（${"%.0f".format(durationSec)}s）已排队",
                        actionType = "info",
                        targetCourseId = courseId,
                        timestampLabel = "刚刚",
                        reason = "当前处于「一键暂停」状态，仅感知不行动",
                        resultSummary = "恢复后自动汇总决策",
                    ),
                )
                return@runCatching RecordingPipelineResult(
                    succeeded = true,
                    deferredPaused = true,
                    summary = "暂停中：已记录事件，恢复后汇总执行",
                )
            }

            // If offline, plan locally via rule engine and enqueue actions for automatic replay on reconnect
            if (!isOnline) {
                coordinator.eventBus.publish(event, hourOfDay = hourOfDay, inClassNow = inClassNow)
                val offlinePlan = coordinator.planner.planForEvent(event, snapshot)
                var queued = 0
                offlinePlan.goals.forEach { goal ->
                    goal.steps.forEach { step ->
                        coordinator.verifier.enqueueOffline(step)
                        queued++
                    }
                    coordinator.budget.releaseGoalSlot()
                }
                onLogAction(
                    ActionLogItem(
                        id = "log-offline-$now",
                        title = "离线排队待同步（$queued 步）",
                        detail = "《$courseName》录音已完成，网络恢复后自动补执行笔记/待办/复习题",
                        actionType = "info",
                        targetCourseId = courseId,
                        timestampLabel = "刚刚",
                        reason = "当前处于离线/飞行模式，防止动作丢失",
                        resultSummary = "已排队 $queued 项动作等待联网重放",
                    ),
                )
                return@runCatching RecordingPipelineResult(
                    succeeded = true,
                    queuedOffline = true,
                    summary = "离线已排队 $queued 项动作",
                )
            }

            val (plan, reports) = coordinator.handleEvent(
                event = event,
                snapshot = snapshot,
                hourOfDay = hourOfDay,
                inClassNow = inClassNow,
                isOnline = true,
            )

            var noteCreated = false
            var todoCreated = false
            var quizCreated = false
            val planGoals = plan?.goals.orEmpty()
            reports.forEachIndexed { gIdx, report ->
                val goal = planGoals.getOrNull(gIdx)
                report.results.forEachIndexed { sIdx, res ->
                    val step = goal?.steps?.getOrNull(sIdx)
                    val actionType = when (step?.toolName) {
                        "extract_assignments", "create_todo" -> {
                            if (res.status == ToolExecutionStatus.EXECUTED) todoCreated = true
                            "add_todo"
                        }
                        "generate_quiz" -> {
                            if (res.status == ToolExecutionStatus.EXECUTED) quizCreated = true
                            "generate_quiz"
                        }
                        "summarize_recording" -> {
                            if (res.status == ToolExecutionStatus.EXECUTED) noteCreated = true
                            "add_note"
                        }
                        "schedule_review" -> "enqueue_review"
                        else -> "info"
                    }
                    val targetId = res.output["todoId"] ?: res.output["quizId"] ?: res.output["noteId"] ?: res.output["reviewId"]
                    onLogAction(
                        ActionLogItem(
                            id = "log-agent-${now}-$gIdx-$sIdx",
                            title = res.message,
                            detail = "《$courseName》· ${step?.toolName ?: "agent"}",
                            actionType = actionType,
                            targetCourseId = courseId,
                            targetItemId = targetId,
                            timestampLabel = "刚刚",
                            reason = step?.reason ?: goal?.reason.orEmpty(),
                            resultSummary = if (res.status == ToolExecutionStatus.EXECUTED) "已执行（可撤销）" else res.status.name,
                        ),
                    )
                }
            }

            val summary = buildString {
                append("《$courseName》课后闭环：")
                val parts = mutableListOf<String>()
                if (noteCreated) parts += "笔记已归档"
                if (todoCreated) parts += "待办已创建(${extraction?.dueLabel ?: "待核实"})"
                if (quizCreated) parts += "3道复习题已生成"
                append(if (parts.isEmpty()) "已完成记录" else parts.joinToString(" · "))
            }
            if (noteCreated || todoCreated || quizCreated) {
                onNotify("课后整理完成：$courseName", summary, planGoals.firstOrNull()?.reason ?: summary)
            }
            RecordingPipelineResult(
                succeeded = true,
                noteCreated = noteCreated,
                todoCreated = todoCreated,
                quizCreated = quizCreated,
                summary = summary,
            )
        }.getOrElse { exc ->
            val now = clockMs()
            onLogAction(
                ActionLogItem(
                    id = "log-bg-err-$now",
                    title = "后台任务异常",
                    detail = "《$courseName》录音后续处理失败",
                    actionType = "info",
                    targetCourseId = courseId,
                    timestampLabel = "刚刚",
                    reason = exc.message ?: exc.javaClass.simpleName,
                    resultSummary = "已隔离异常，主应用不受影响",
                ),
            )
            RecordingPipelineResult(succeeded = false, summary = "后台异常已隔离：${exc.message}")
        }
    }

    fun replayOfflineActions(isOnline: Boolean): Int {
        if (!isOnline) return 0
        val replayed = coordinator.verifier.flushOfflineQueue(true)
        val executedCount = replayed.count { it.status == ToolExecutionStatus.EXECUTED }
        if (executedCount > 0) {
            onLogAction(
                ActionLogItem(
                    id = "log-replay-${clockMs()}",
                    title = "网络恢复 · 自动补执行 $executedCount 项动作",
                    detail = "离线期间排队的课后整理任务已全部完成",
                    actionType = "info",
                    timestampLabel = "刚刚",
                    reason = "检测到网络连接恢复，自动重放本地待同步队列",
                    resultSummary = "成功补执行 $executedCount 项",
                ),
            )
        }
        return executedCount
    }

    suspend fun resumeFromPause(
        snapshot: LearnerStateSnapshot,
        hourOfDay: Int,
        inClassNow: Boolean,
        isOnline: Boolean,
    ): Int {
        val pending = coordinator.eventBus.pendingEvents()
        var processed = 0
        for (evt in pending) {
            runCatching {
                val (plan, reports) = coordinator.handleEvent(
                    event = evt,
                    snapshot = snapshot,
                    hourOfDay = hourOfDay,
                    inClassNow = inClassNow,
                    isOnline = isOnline,
                )
                if (plan != null) {
                    processed++
                    onLogAction(
                        ActionLogItem(
                            id = "log-resume-${clockMs()}-$processed",
                            title = "恢复行动 · 汇总处理事件",
                            detail = "${evt.courseName.ifBlank { "学习" }} · ${evt.type.name}",
                            actionType = "info",
                            targetCourseId = evt.courseId.ifBlank { null },
                            timestampLabel = "刚刚",
                            reason = "暂停期间累计事件已恢复执行（${reports.size} 个目标）",
                            resultSummary = "已补齐决策",
                        ),
                    )
                }
            }.onFailure { exc ->
                onLogAction(
                    ActionLogItem(
                        id = "log-resume-err-${clockMs()}",
                        title = "恢复汇总异常",
                        detail = evt.type.name,
                        actionType = "info",
                        timestampLabel = "刚刚",
                        reason = exc.message ?: "未知错误",
                        resultSummary = "已隔离异常",
                    ),
                )
            }
        }
        return processed
    }
}
