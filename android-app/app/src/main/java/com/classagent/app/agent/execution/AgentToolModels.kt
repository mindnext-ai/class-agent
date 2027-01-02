package com.classagent.app.agent.execution

enum class ToolPermissionLevel {
    AUTO,
    CONFIRM,
    FORBIDDEN,
}

data class AgentToolCall(
    val idempotencyKey: String,
    val toolName: String,
    val params: Map<String, String> = emptyMap(),
    val confidence: Double = 1.0,
    val reason: String = "",
)

data class PendingConfirmation(
    val id: String,
    val call: AgentToolCall,
    val summary: String,
    val confidence: Double,
    val createdAtEpochMs: Long,
    val resolved: Boolean = false,
)

enum class ToolExecutionStatus {
    EXECUTED,
    SKIPPED_IDEMPOTENT,
    NEEDS_CONFIRMATION,
    FORBIDDEN,
    FAILED,
    ROLLED_BACK,
    DEFERRED_PAUSED,
    DEFERRED_BUDGET,
    SUPPRESSED,
}

data class ToolExecutionResult(
    val status: ToolExecutionStatus,
    val message: String,
    val output: Map<String, String> = emptyMap(),
    val preStateSnapshot: String? = null,
    val undoToken: String? = null,
    val pendingConfirmation: PendingConfirmation? = null,
)

data class ToolSpec(
    val name: String,
    val description: String,
    val permission: ToolPermissionLevel,
    val requiredParams: Set<String> = emptySet(),
    val extractionConfidenceGate: Boolean = false,
    val undoable: Boolean = false,
)

/**
 * Clean workspace adapter decoupling Execution from UI/Compose state.
 * All writes performed by the Agent flow through this gateway.
 */
interface AgentWorkspaceGateway {
    /** A production adapter can return a checked receipt for an evidence-bound command. */
    fun applyLearningCommand(call: AgentToolCall): ToolExecutionResult? = null
    fun compensateLearningCommand(call: AgentToolCall, result: ToolExecutionResult): Boolean = false
    fun createTodo(courseId: String, title: String, dueLabel: String, sourceHint: String): String
    fun deleteTodo(courseId: String, todoId: String): Boolean
    fun getTodoDone(courseId: String, todoId: String): Boolean?
    fun updateTodoStatus(courseId: String, todoId: String, done: Boolean): Boolean

    fun scheduleReview(courseId: String, courseName: String, topicTitle: String, intervalDays: Int): String
    fun removeReview(reviewId: String): Boolean

    fun generateQuiz(courseId: String, courseName: String, topicTitle: String, questionCount: Int): String
    fun removeQuiz(quizId: String): Boolean

    fun saveRecordingNote(courseId: String, courseName: String, title: String, content: String): String
    fun removeNote(courseId: String, noteId: String): Boolean

    fun getMastery(courseId: String, topicId: String): Double?
    fun setMastery(courseId: String, courseName: String, topicId: String, topicTitle: String, value: Double)

    fun sendNotification(title: String, body: String): String
    fun modifySchedule(courseId: String, newDay: Int, newTimeRange: String): Boolean
}

/**
 * In-memory implementation for pure JVM tests and end-to-end demo-line verification.
 */
class InMemoryWorkspaceGateway : AgentWorkspaceGateway {
    data class TodoRecord(val id: String, val courseId: String, val title: String, val dueLabel: String, val sourceHint: String, val done: Boolean = false)
    data class ReviewRecord(val id: String, val courseId: String, val courseName: String, val topicTitle: String, val intervalDays: Int)
    data class QuizRecord(val id: String, val courseId: String, val courseName: String, val topicTitle: String, val questionCount: Int)
    data class NoteRecord(val id: String, val courseId: String, val courseName: String, val title: String, val content: String)
    data class NotificationRecord(val id: String, val title: String, val body: String)
    data class ScheduleChange(val courseId: String, val newDay: Int, val newTimeRange: String)

    val todos = linkedMapOf<String, TodoRecord>()
    val reviews = linkedMapOf<String, ReviewRecord>()
    val quizzes = linkedMapOf<String, QuizRecord>()
    val notes = linkedMapOf<String, NoteRecord>()
    val mastery = linkedMapOf<String, Double>()
    val notifications = mutableListOf<NotificationRecord>()
    val scheduleChanges = mutableListOf<ScheduleChange>()

    private var seq = 0
    private fun nextId(prefix: String): String = "$prefix-${++seq}"

    override fun createTodo(courseId: String, title: String, dueLabel: String, sourceHint: String): String {
        val id = nextId("todo")
        todos[id] = TodoRecord(id, courseId, title, dueLabel, sourceHint)
        return id
    }

    override fun deleteTodo(courseId: String, todoId: String): Boolean = todos.remove(todoId) != null

    override fun getTodoDone(courseId: String, todoId: String): Boolean? = todos[todoId]?.done

    override fun updateTodoStatus(courseId: String, todoId: String, done: Boolean): Boolean {
        val existing = todos[todoId] ?: return false
        todos[todoId] = existing.copy(done = done)
        return true
    }

    override fun scheduleReview(courseId: String, courseName: String, topicTitle: String, intervalDays: Int): String {
        val id = nextId("rev")
        reviews[id] = ReviewRecord(id, courseId, courseName, topicTitle, intervalDays)
        return id
    }

    override fun removeReview(reviewId: String): Boolean = reviews.remove(reviewId) != null

    override fun generateQuiz(courseId: String, courseName: String, topicTitle: String, questionCount: Int): String {
        val id = nextId("quiz")
        quizzes[id] = QuizRecord(id, courseId, courseName, topicTitle, questionCount)
        return id
    }

    override fun removeQuiz(quizId: String): Boolean = quizzes.remove(quizId) != null

    override fun saveRecordingNote(courseId: String, courseName: String, title: String, content: String): String {
        val id = nextId("note")
        notes[id] = NoteRecord(id, courseId, courseName, title, content)
        return id
    }

    override fun removeNote(courseId: String, noteId: String): Boolean = notes.remove(noteId) != null

    override fun getMastery(courseId: String, topicId: String): Double? = mastery["$courseId::$topicId"]

    override fun setMastery(courseId: String, courseName: String, topicId: String, topicTitle: String, value: Double) {
        mastery["$courseId::$topicId"] = value.coerceIn(0.0, 1.0)
    }

    override fun sendNotification(title: String, body: String): String {
        val id = nextId("notif")
        notifications += NotificationRecord(id, title, body)
        return id
    }

    override fun modifySchedule(courseId: String, newDay: Int, newTimeRange: String): Boolean {
        scheduleChanges += ScheduleChange(courseId, newDay, newTimeRange)
        return true
    }
}
