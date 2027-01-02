package com.classagent.app.agent.runtime

import com.classagent.app.agent.perception.AgentEventCategory
import com.classagent.app.agent.perception.KnowledgeMasteryRecord
import com.classagent.app.agent.perception.MasteryCalculator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.domain.model.ClassArchiveItem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.ToolExecutionResult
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
        if (Regex("不用交|不需要交|不必交|无需交|不交作业|没有作业|取消作业|不用提交").containsMatchIn(text)) return null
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
    private val onNotify: (title: String, body: String, reason: String) -> Boolean,
    private val measurements: com.classagent.app.agent.perception.AgentEventBus? = null,
) : AgentWorkspaceGateway {

    override fun applyLearningCommand(call: AgentToolCall): ToolExecutionResult? {
        val p = call.params
        if (call.toolName == "send_notification") {
            val id = sendNotification(p.getValue("title"), p.getValue("body"))
            return if (id.isBlank()) {
                ToolExecutionResult(ToolExecutionStatus.SUPPRESSED, "通知未提交系统")
            } else ToolExecutionResult(ToolExecutionStatus.EXECUTED, "通知已提交系统", mapOf("notificationId" to id))
        }
        // Mastery is derived exclusively from a validated answer, never a model-supplied number.
        if (call.toolName == "update_mastery") {
            return ToolExecutionResult(ToolExecutionStatus.FORBIDDEN, "掌握度必须由有效作答更新")
        }
        val course = p["courseId"] ?: return null
        val hub = courseHubs.firstOrNull { it.id == course }
            ?: return ToolExecutionResult(ToolExecutionStatus.FAILED, "冲突：找不到目标课程")
        return when (call.toolName) {
            "generate_quiz" -> {
                val review = p["reviewId"]?.let { id -> reviewQueue.firstOrNull { it.id == id && it.courseId == course } }
                val card = if (review != null) {
                    if (review.attempt.toString() != p["attempt"] || review.stageIndex >= 3) {
                        return ToolExecutionResult(ToolExecutionStatus.FAILED, "冲突：本轮复习已更新")
                    }
                    StudyEvidence.practice(review)
                } else {
                    val source = p["sourceId"].orEmpty()
                    val questions = StudyEvidence.questions(
                        course, source, p["evidence"].orEmpty(), p["questionCount"]?.toIntOrNull()?.coerceIn(1, 5) ?: 3,
                    )
                    if (questions.isEmpty()) {
                        return ToolExecutionResult(ToolExecutionStatus.SUPPRESSED, "原文不足，未出题")
                    }
                    ChatEntry.QuizCard(
                        id = "quiz-${StudyEvidence.key(course, source)}",
                        title = "《${hub.name}》课后回忆",
                        subtitle = "依据本节录音原文 · 共 ${questions.size} 题",
                        questions = questions, courseId = course, sourceId = source,
                    )
                }
                if (feed.any { it.id == card.id }) {
                    return ToolExecutionResult(ToolExecutionStatus.SKIPPED_IDEMPOTENT, "已有同轮题卡")
                }
                feed.add(card)
                check(feed.last() == card)
                ToolExecutionResult(
                    ToolExecutionStatus.EXECUTED, "已生成 ${card.questions.size} 道原文题",
                    mapOf("quizId" to card.id, "questionCount" to card.questions.size.toString()),
                )
            }
            "schedule_review" -> reschedule(call)
            "summarize_recording" -> {
                val id = saveRecordingNote(course, hub.name, p.getValue("title"), p.getValue("content"))
                val stored = courseHubs[courseIndex(course)].notes.single { it.id == id }
                check(stored.content == p["content"])
                ToolExecutionResult(
                    ToolExecutionStatus.EXECUTED, "已归档课堂原文",
                    mapOf("noteId" to id, "version" to StudyEvidence.key(stored.toString())),
                )
            }
            "extract_assignments", "create_todo" -> {
                val title = p.getValue("title")
                val due = p["dueLabel"] ?: "待确认"
                if (hub.todos.any { !it.done && it.title == title && it.dueLabel == due }) {
                    return ToolExecutionResult(ToolExecutionStatus.SKIPPED_IDEMPOTENT, "同一待办已存在")
                }
                val id = "todo-agent-${java.util.UUID.randomUUID()}"
                val item = CourseTodoItem(
                    id, title, due, sourceHint = "课堂原文 · ${p["sourceId"].orEmpty()}",
                    createdAt = p["recordedAt"]?.toLongOrNull() ?: System.currentTimeMillis(),
                )
                courseHubs[courseIndex(course)] = hub.copy(todos = listOf(item) + hub.todos)
                val stored = courseHubs[courseIndex(course)].todos.single { it.id == id }
                check(stored.title == title && stored.dueLabel == due)
                ToolExecutionResult(
                    ToolExecutionStatus.EXECUTED, "已创建待办「$title」· $due",
                    mapOf("todoId" to id, "version" to StudyEvidence.key(stored.toString())),
                )
            }
            else -> null
        }
    }

    private fun reschedule(call: AgentToolCall): ToolExecutionResult {
        val p = call.params
        val raw = p["question"] ?: return ToolExecutionResult(ToolExecutionStatus.SUPPRESSED, "缺少真实题目")
        val question = StudyEvidence.decode(raw)
        val course = p.getValue("courseId")
        val topic = p.getValue("topicId")
        val index = reviewQueue.indexOfFirst { it.courseId == course && (it.topicId == topic || it.id == p["reviewId"]) }
        val previous = reviewQueue.getOrNull(index)
        if ((previous?.attempt ?: -1).toString() != p["expectedAttempt"]) {
            return ToolExecutionResult(ToolExecutionStatus.FAILED, "冲突：已有更新的复测结果")
        }
        val interval = p.getValue("intervalDays").toInt()
        require(interval in setOf(1, 3, 7, 15))
        val now = p.getValue("answeredAt").toLong()
        val due = now + interval * 86_400_000L
        val stage = listOf(1, 3, 7, 15).indexOf(interval)
        val label = if (stage == 3) "已完成 7 天复测" else {
            val date = java.time.Instant.ofEpochMilli(due).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            "${interval}天轮 · $date 到期"
        }
        val updated = ReviewQueueItem(
            id = previous?.id ?: "rq-${StudyEvidence.key(course, topic)}",
            courseId = course, courseName = p.getValue("courseName"),
            knowledgePointTitle = p.getValue("topicTitle"),
            questionPrompt = question.prompt, options = question.options,
            correctKey = question.correctKey, explanation = question.explanation,
            stageIndex = stage, dueLabel = label, completedCount = (previous?.completedCount ?: 0) +
                (if (previous != null && p["correct"] == "true") 1 else 0),
            lastReviewedLabel = now.toString(), topicId = topic, goalId = p.getValue("goalId"),
            dueAt = due, attempt = (previous?.attempt ?: 0) + 1, sourceId = p["sourceId"].orEmpty(),
            mastery = p.getValue("mastery").toDouble(), intervalDays = interval,
            difficulty = p.getValue("difficulty").toInt().coerceIn(1, 3),
        )
        if (index < 0) reviewQueue.add(0, updated) else reviewQueue[index] = updated
        check(reviewQueue.first { it.id == updated.id } == updated)
        return ToolExecutionResult(
            ToolExecutionStatus.EXECUTED, label,
            mapOf("reviewId" to updated.id, "version" to StudyEvidence.key(updated.toString())),
            preStateSnapshot = previous?.let(StudyEvidence::encodeReview),
        )
    }

    override fun compensateLearningCommand(call: AgentToolCall, result: ToolExecutionResult): Boolean {
        val course = call.params["courseId"] ?: return false
        val hub = courseHubs.firstOrNull { it.id == course } ?: return false
        val output = result.output
        fun unchanged(value: Any) = output["version"] == StudyEvidence.key(value.toString())
        return when (call.toolName) {
            "generate_quiz" -> feed.removeAll {
                it is ChatEntry.QuizCard && it.courseId == course && it.id == output["quizId"] && !it.submitted &&
                    it.selectedAnswers.isEmpty() && it.openAnswer.isBlank()
            }
            "schedule_review" -> {
                val i = reviewQueue.indexOfFirst { it.courseId == course && it.id == output["reviewId"] }
                if (i < 0 || !unchanged(reviewQueue[i])) return false
                val previous = result.preStateSnapshot
                if (previous == null) reviewQueue.removeAt(i) else reviewQueue[i] = StudyEvidence.decodeReview(previous)
                true
            }
            "summarize_recording" -> {
                val item = hub.notes.firstOrNull { it.id == output["noteId"] } ?: return false
                unchanged(item) && removeNote(course, item.id)
            }
            "create_todo", "extract_assignments" -> {
                val item = hub.todos.firstOrNull { it.id == output["todoId"] } ?: return false
                unchanged(item) && deleteTodo(course, item.id)
            }
            else -> false
        }
    }

    private fun courseIndex(courseId: String): Int =
        courseHubs.indexOfFirst { it.id == courseId }

    override fun createTodo(courseId: String, title: String, dueLabel: String, sourceHint: String): String {
        val id = "todo-agent-${java.util.UUID.randomUUID()}"
        val idx = courseIndex(courseId)
        require(idx >= 0) { "找不到目标课程" }
        run {
            val hub = courseHubs[idx]
            val item = CourseTodoItem(id = id, title = title, dueLabel = dueLabel, done = false, sourceHint = sourceHint)
            courseHubs[idx] = hub.copy(todos = listOf(item) + hub.todos)
        }
        return id
    }

    override fun deleteTodo(courseId: String, todoId: String): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.id == courseId && hub.todos.any { it.id == todoId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(todos = hub.todos.filterNot { it.id == todoId })
        return true
    }

    override fun getTodoDone(courseId: String, todoId: String): Boolean? =
        courseHubs.firstOrNull { it.id == courseId }?.todos?.firstOrNull { it.id == todoId }?.done

    override fun updateTodoStatus(courseId: String, todoId: String, done: Boolean): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.id == courseId && hub.todos.any { it.id == todoId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(
            todos = hub.todos.map { t -> if (t.id == todoId) t.copy(done = done) else t },
        )
        return true
    }

    override fun scheduleReview(courseId: String, courseName: String, topicTitle: String, intervalDays: Int): String =
        error("复习必须经带题目与版本的注册表命令提交")

    override fun removeReview(reviewId: String): Boolean =
        reviewQueue.removeAll { it.id == reviewId }

    override fun generateQuiz(courseId: String, courseName: String, topicTitle: String, questionCount: Int): String =
        error("出题必须经带原文或复习 ID 的注册表命令提交")

    override fun removeQuiz(quizId: String): Boolean =
        feed.removeAll { it.id == quizId }

    override fun saveRecordingNote(courseId: String, courseName: String, title: String, content: String): String {
        val id = "note-agent-${java.util.UUID.randomUUID()}"
        val idx = courseIndex(courseId)
        require(idx >= 0) { "找不到目标课程" }
        run {
            val hub = courseHubs[idx]
            val note = CourseNoteItem(id = id, title = title, content = content, dateLabel = "刚刚")
            courseHubs[idx] = hub.copy(notes = listOf(note) + hub.notes)
        }
        return id
    }

    override fun removeNote(courseId: String, noteId: String): Boolean {
        val idx = courseHubs.indexOfFirst { hub -> hub.id == courseId && hub.notes.any { it.id == noteId } }
        if (idx < 0) return false
        val hub = courseHubs[idx]
        courseHubs[idx] = hub.copy(notes = hub.notes.filterNot { it.id == noteId })
        return true
    }

    override fun getMastery(courseId: String, topicId: String): Double? =
        measurements?.mastery(courseId, topicId)?.mastery

    override fun setMastery(courseId: String, courseName: String, topicId: String, topicTitle: String, value: Double) {
        error("掌握度由作答事实派生")
    }

    override fun sendNotification(title: String, body: String): String {
        val id = "notif-${System.currentTimeMillis()}"
        return if (onNotify(title, body, body)) id else ""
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
 * One UI-owned consumer for local writes. WorkManager publishes facts, never competing
 * JSON snapshots. Event acknowledgements follow the atomic workspace save, never precede it.
 */
class AgentRecordingPipeline(
    private val coordinator: AgentRuntimeCoordinator,
    private val onLogAction: (ActionLogItem) -> Unit,
    private val onNotify: (title: String, body: String, reason: String) -> Unit = { _, _, _ -> },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val courses: List<CourseHub> = emptyList(),
    private val reviews: List<ReviewQueueItem> = emptyList(),
    private val archives: List<ClassArchiveItem> = emptyList(),
    private val feed: MutableList<ChatEntry> = mutableListOf(),
    private val gateway: AgentWorkspaceGateway? = null,
    private val allowHomework: () -> Boolean = { true },
    private val liveTrust: (() -> AgentTrustConfig)? = null,
    private val changed: () -> Unit = {},
    saved: String = "",
) {
    private val bus = coordinator.eventBus
    private val budget = coordinator.budget
    private val lock = Mutex()
    private var journal = StudyJournal(saved, feed)
    private val day = 86_400_000L
    private val zone get() = java.time.ZoneId.systemDefault()
    private fun date(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone)
    private fun refresh() {
        liveTrust?.let { coordinator.updateTrustConfig(it()) }
        budget.rollDayIfNeeded(date(clockMs()).toLocalDate().toString())
    }

    init {
        budget.restore(journal.budget)
        refresh()
    }

    val approvals get() = journal.jobs.values.filter { it.approval }
    val cloudOrigin get() = journal.cloudOrigin

    fun setCloudOrigin(origin: String) {
        journal.cloudOrigin = origin
        changed()
    }

    fun serialize() = journal.encode(feed, budget.state)
    fun acknowledgeSaved() {
        journal.handled.toList().forEach { id ->
            bus.markProcessed(id)
            journal.handled.remove(id)
        }
    }

    fun clear() {
        journal = StudyJournal("", feed)
        bus.clear()
        feed.removeAll { it is ChatEntry.QuizCard || it is ChatEntry.QuizResultCard }
        changed()
    }

    fun snapshot(now: Long = clockMs()): LearnerStateSnapshot {
        val current = date(now)
        val activeDays = journal.answers.values.map { date(it).toLocalDate() }.toSet()
        var cursor = current.toLocalDate()
        var streak = 0
        while (cursor in activeDays) {
            streak++
            cursor = cursor.minusDays(1)
        }
        val pending = courses.flatMap { h ->
            h.todos.filter { todo ->
                !todo.done && ClockScheduleCalculator.deadline(todo)?.let { it in now..(now + day) } == true
            }
                .map { "${h.name} · ${it.title} · ${it.dueLabel}" }
        }
        return bus.buildSnapshot(
            courses.map { hub ->
                CourseStateSummary(
                    hub.id, hub.name, noteCount = hub.notes.size,
                    pendingTodoCount = hub.pendingTodoCount,
                    recordingCount = archives.count { it.courseId == hub.id },
                )
            },
            remainingTodayCourses = courses.count {
                it.scheduleEnabled && it.scheduleDay == current.dayOfWeek.value &&
                    (ClockScheduleCalculator.parseTimeRange(it.timeRange)?.first ?: -1) > current.hour * 60 + current.minute
            },
            upcomingDeadlines = pending,
            streakDays = streak,
            dueReviewCount = reviews.count { it.stageIndex < 3 && it.dueAt in 1..now },
            nowEpochMs = now,
        )
    }

    private fun log(
        title: String,
        reason: String,
        summary: String,
        courseId: String? = null,
        target: String? = null,
        undo: Boolean = false,
    ): String {
        val id = "agent-" + java.util.UUID.randomUUID()
        val moment = date(clockMs()).toLocalDateTime().withNano(0).toString().replace('T', ' ')
        onLogAction(
            ActionLogItem(
                id, title, detail = reason, reason = reason, resultSummary = summary,
                targetCourseId = courseId, targetItemId = target, timestampLabel = moment,
                actionType = if (undo) "verified_write" else "info",
            ),
        )
        return id
    }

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
        sessionId: String = "rec-" + java.util.UUID.randomUUID(),
        recordedAt: Long? = null,
    ): RecordingPipelineResult = lock.withLock {
        val now = clockMs()
        if (sessionId in journal.recorded) return@withLock RecordingPipelineResult(true, summary = "已处理该录音")
        val failed = transcript.isNullOrBlank()
        val event = AgentEvent(
            id = if (failed) "failure-$sessionId" else sessionId,
            type = AgentEventType.RECORDING_FINISHED, courseId = courseId, courseName = courseName,
            dedupKey = "recording:$sessionId:$failed",
            payload = mapOf(
                "topic" to topic, "transcript" to transcript.orEmpty(), "durationSec" to durationSec.toString(),
                "status" to if (failed) "asr_failed" else "ready",
                "error" to errorReason.orEmpty(),
            ),
            timestampEpochMs = recordedAt ?: now,
        )
        try {
            val recorded = bus.publish(event, hourOfDay, inClassNow)
            processRecording(recorded, isOnline)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (e: Exception) {
            log("课堂整理待重试", "录音 $sessionId", e.javaClass.simpleName, courseId)
            RecordingPipelineResult(false, summary = "课堂处理失败，保留原音")
        }
    }

    private suspend fun processRecording(event: AgentEvent, online: Boolean): RecordingPipelineResult {
        val data = event.payload
        val text = data["transcript"].orEmpty()
        if (text.isBlank() || data["status"] != "ready") {
            finish(event)
            log("录音转写失败", data["error"].orEmpty().ifBlank { "没有可验证原文" }, "未创建题目或笔记", event.courseId)
            return RecordingPipelineResult(false, summary = "未取得有效课堂原文")
        }
        if (event.id in journal.recorded || (gateway != null && archives.none { it.id == event.id && it.courseId == event.courseId })) {
            finish(event)
            return RecordingPipelineResult(false, summary = "录音已处理或来源已删除")
        }
        refresh()
        if (coordinator.trustConfig.paused) return RecordingPipelineResult(true, deferredPaused = true)
        val extra = if (allowHomework()) AssignmentTranscriptExtractor.extract(text) else null
        val payload = data.toMutableMap()
        if (extra != null) {
            payload["assignmentTitle"] = extra.title
            payload["assignmentDue"] = extra.dueLabel
            payload["assignmentConfidence"] = extra.confidence.toString()
        }
        val before = journal
        val plan = coordinator.planner.planForEvent(event.copy(payload = payload), snapshot(), allowNetwork = online)
        plan.goals.forEach { budget.releaseGoalSlot() }
        refresh()
        if (before !== journal || coordinator.trustConfig.paused) return RecordingPipelineResult(true, deferredPaused = true)
        if (gateway != null && archives.none { it.id == event.id && it.courseId == event.courseId }) {
            finish(event)
            return RecordingPipelineResult(false, summary = "来源已删除")
        }
        if (plan.deferredGoals.isNotEmpty()) return RecordingPipelineResult(false, summary = "等待可用执行额度")
        val done = linkedSetOf<String>()
        for (goal in plan.goals) {
            for (step in goal.steps) {
                val bound = step.copy(params = step.params + mapOf(
                    "sourceId" to event.id, "recordedAt" to event.timestampEpochMs.toString(),
                ))
                val job = StudyCommand(bound, event.timestampEpochMs, "${plan.source} · ${goal.reason}")
                if (runJob(job) == ToolExecutionStatus.EXECUTED) done += step.toolName
            }
        }
        journal.recorded += event.id
        finish(event)
        return RecordingPipelineResult(
            succeeded = true,
            noteCreated = "summarize_recording" in done, todoCreated = "extract_assignments" in done,
            quizCreated = "generate_quiz" in done, summary = "已执行 ${done.size} 项，待确认 ${approvals.size} 项",
        )
    }

    private fun finish(event: AgentEvent) {
        journal.handled += event.id
        changed()
    }

    private fun runJob(job: StudyCommand, confirmed: Boolean = false): ToolExecutionStatus {
        refresh()
        val call = job.call
        val id = call.idempotencyKey
        val old = journal.jobs[id]
        val now = clockMs()
        val course = call.params["courseId"]
        val source = call.params["sourceId"].orEmpty()
        val disabled = call.toolName == "extract_assignments" && !allowHomework()
        val deleted = gateway != null && source.startsWith("rec-") && archives.none { it.id == source && it.courseId == course }
        val result = if (disabled || deleted || now - job.at > 7L * day) {
            ToolExecutionResult(ToolExecutionStatus.SUPPRESSED, "来源过期、已删除或设置关闭")
        } else coordinator.executeStep(call, confirmed)
        journal.jobs.remove(id)
        val status = result.status
        val explanation = "${job.source} · ${call.reason}"
        when (status) {
            ToolExecutionStatus.EXECUTED -> {
                val output = result.output
                val target = output["noteId"] ?: output["todoId"] ?: output["quizId"] ?: output["reviewId"]
                val undo = result.undoToken != null && target != null
                val logId = log(result.message, explanation, "已核验 · $id", course, target, undo)
                if (undo) journal.receipts[logId] = StudyReceipt(call, result)
            }
            ToolExecutionStatus.NEEDS_CONFIRMATION -> {
                journal.jobs[id] = job.copy(approval = true)
                if (old?.approval != true) log("待确认 · ${call.toolName}", explanation, "未执行", course)
            }
            ToolExecutionStatus.DEFERRED_BUDGET, ToolExecutionStatus.DEFERRED_PAUSED -> {
                val wake = if (status == ToolExecutionStatus.DEFERRED_BUDGET) {
                    date(now).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                } else now
                journal.jobs[id] = job.copy(wakeAt = wake)
                if (old == null) log("已延后", explanation, result.message, course)
            }
            ToolExecutionStatus.FAILED -> {
                val retry = job.failures < 1 && !result.message.startsWith("冲突")
                if (retry) journal.jobs[id] = job.copy(failures = job.failures + 1, wakeAt = now + 30_000L)
                log(if (retry) "失败，稍后重试" else "需要检查，已停止重试", explanation, result.message, course)
            }
            else -> log("未执行", explanation, result.message, course)
        }
        changed()
        return status
    }

    fun decide(id: String, approve: Boolean): Boolean {
        val job = journal.jobs[id]?.takeIf { it.approval } ?: return false
        refresh()
        if (!approve) {
            journal.jobs.remove(id)
            log("已拒绝", job.call.reason, "不再执行", job.call.params["courseId"])
            changed()
            return true
        }
        if (coordinator.trustConfig.paused) return false
        return runJob(job, confirmed = true) == ToolExecutionStatus.EXECUTED
    }

    fun undo(id: String): Boolean {
        val receipt = journal.receipts[id] ?: return false
        val token = receipt.result.undoToken
        val undone = if (token != null) coordinator.registry.undo(token)
        else gateway?.compensateLearningCommand(receipt.call, receipt.result) == true
        if (!undone) return false
        journal.receipts.remove(id)
        coordinator.verifier.recordUndo()
        changed()
        return true
    }

    /**
     * Persist each graded observation as an absolute result before materialising it. A crash
     * between SQLite and the workspace file replays the same score rather than applying a delta twice.
     */
    fun submit(card: ChatEntry.QuizCard): Boolean {
        if (card.questions.isEmpty() || card.questions.distinctBy { it.id }.size != card.questions.size ||
            card.questions.any { q -> !StudyEvidence.valid(q) || q.options.none { it.key == card.selectedAnswers[q.id] } }
        ) return false
        val course = courses.firstOrNull { it.id == card.courseId } ?: return card.courseId == null
        val now = clockMs()
        val original = card.reviewId?.let { id -> reviews.firstOrNull { it.id == id && it.courseId == course.id } }
        if (card.reviewId != null) {
            if (original == null) return false
            val current = StudyEvidence.practice(original)
            if (card.id != current.id && !card.id.startsWith(current.id + "-early-")) return false
            if (card.questions != current.questions) return false
        }
        for (q in card.questions) {
            val key = "answer-" + StudyEvidence.key(course.id, card.id, q.id)
            if (key in journal.answers) continue
            // Use the original absolute measurement even after the event merge window.
            val pending = bus.pendingGrade(key)
            if (pending != null) {
                applyAnswer(pending)
                if (pending.payload["correct"] != (card.selectedAnswers[q.id] == q.correctKey).toString()) return false
                continue
            }
            val topic = original?.topicId?.ifBlank { null } ?: StudyEvidence.key(course.id, card.sourceId, q.prompt)
            val prior = original ?: reviews.firstOrNull { it.courseId == course.id && it.topicId == topic }
            val prev = bus.mastery(course.id, topic)
            val before = prev?.let {
                MasteryCalculator.applyDailyDecay(it.mastery, (now - it.lastUpdatedEpochMs).coerceAtLeast(0) / day.toDouble())
            } ?: prior?.mastery ?: 0.60
            val correct = card.selectedAnswers[q.id] == q.correctKey
            val score = if (correct) MasteryCalculator.onAnswerCorrect(before) else MasteryCalculator.onAnswerWrong(before)
            val fields = mapOf(
                "topicTitle" to q.prompt.take(48), "topicId" to topic, "question" to StudyEvidence.encode(original?.let(StudyEvidence::question) ?: q),
                "sourceId" to card.sourceId, "card" to card.id, "correct" to correct.toString(),
                "before" to before.toString(), "mastery" to score.toString(),
                "goalId" to (prior?.goalId?.ifBlank { null } ?: "goal-$key"),
                "expectedAttempt" to (prior?.attempt ?: -1).toString(),
                "reviewId" to prior?.id.orEmpty(),
            )
            val event = bus.publish(
                AgentEvent(
                    id = key, type = AgentEventType.QUIZ_COMPLETED,
                    courseId = course.id, courseName = course.name, dedupKey = key, payload = fields,
                    timestampEpochMs = now,
                ),
                date(now).hour,
            )
            applyAnswer(event)
        }
        changed()
        return true
    }

    private fun applyAnswer(event: AgentEvent) {
        if (event.id in journal.answers) return finish(event)
        val p = event.payload
        val topic = p.getValue("topicId")
        val correct = p.getValue("correct").toBooleanStrict()
        val goal = p.getValue("goalId")
        val score = p.getValue("mastery").toDouble()
        val prior = reviews.firstOrNull { it.courseId == event.courseId && it.id == p["reviewId"] }
        val verifier = coordinator.verifier
        verifier.registerReviewGoal(
            goal, event.courseId, topic, p.getValue("before").toDouble(), prior?.intervalDays ?: 1, prior?.difficulty ?: 2,
        )
        val outcome = checkNotNull(verifier.recordReviewOutcome(goal, if (correct) 1.0 else 0.0))
        val early = prior != null && prior.dueAt > event.timestampEpochMs
        val plan = if (early && correct) null else coordinator.planner.afterAnswer(
            event.copy(payload = p + ("difficulty" to outcome.difficultyLevel.toString())),
            correct, prior != null, outcome.reviewIntervalDays, score,
        )
        val title = p.getValue("topicTitle")
        val previous = bus.mastery(event.courseId, topic)
        if (previous == null || previous.lastUpdatedEpochMs <= event.timestampEpochMs) {
            bus.saveMeasurement(
                KnowledgeMasteryRecord(
                    event.courseId, event.courseName, topic, title, score, event.timestampEpochMs,
                    if (plan == null) prior?.dueAt else if (outcome.reviewIntervalDays == 15) null else event.timestampEpochMs + outcome.reviewIntervalDays * day,
                ),
            )
        }
        journal.answers[event.id] = event.timestampEpochMs
        val summary = when {
            early && correct -> "提前练习，保持原到期日"
            plan == null -> "无需追加复习"
            correct -> "延长复测间隔"
            else -> "缩短间隔，下一轮可回看原文"
        }
        log(
            if (correct) "本题答对" else "本题答错",
            "$title · 掌握度 ${"%.2f".format(score)}", summary, event.courseId,
        )
        plan?.steps?.forEach { runJob(StudyCommand(it, event.timestampEpochMs, "复测反馈 · $goal")) }
        finish(event)
    }

    /** Foreground catch-up. A cold Worker can independently deliver an already scheduled reminder. */
    suspend fun reconcile(online: Boolean): Int = lock.withLock {
        refresh()
        val now = clockMs()
        var processed = 0
        for (event in bus.pendingEvents().sortedBy { it.timestampEpochMs }) {
            if (event.id in journal.handled) continue
            if (event.courseId.isNotEmpty() && gateway != null && courses.none { it.id == event.courseId }) {
                finish(event)
                continue
            }
            when {
                event.type == AgentEventType.RECORDING_FINISHED -> {
                    if (coordinator.trustConfig.paused) continue
                    processRecording(event, online)
                }
                event.type == AgentEventType.QUIZ_COMPLETED && event.payload.containsKey("question") -> applyAnswer(event)
                event.category == AgentEventCategory.CLOCK -> {
                    log("排期 · ${event.courseName}", event.type.name, event.payload["delivery"] ?: "仅记录", event.courseId)
                    finish(event)
                }
                else -> finish(event)
            }
            processed++
        }
        refresh()
        if (!coordinator.trustConfig.paused) {
            journal.jobs.values.toList().filter { !it.approval && it.wakeAt <= now }.forEach {
                if (runJob(it) == ToolExecutionStatus.EXECUTED) processed++
            }
            val excluded = journal.recorded + journal.jobs.keys
            coordinator.planner.dueReviews(reviews, now, excluded).forEach { step ->
                runJob(StudyCommand(step, now, "按到期日和掌握度排序"))
                journal.recorded += step.idempotencyKey
            }
        }
        processed
    }

    suspend fun replayOfflineActions(isOnline: Boolean): Int = if (isOnline) reconcile(true) else 0

    @Suppress("UNUSED_PARAMETER")
    suspend fun resumeFromPause(
        snapshot: LearnerStateSnapshot,
        hourOfDay: Int,
        inClassNow: Boolean,
        isOnline: Boolean,
    ): Int = reconcile(isOnline)
}
