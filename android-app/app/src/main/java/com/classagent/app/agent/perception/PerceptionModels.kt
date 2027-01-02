package com.classagent.app.agent.perception

import kotlin.math.pow

/**
 * Quantitative mastery state for a single knowledge point (0.0 to 1.0).
 */
data class KnowledgeMasteryRecord(
    val courseId: String,
    val courseName: String,
    val topicId: String,
    val topicTitle: String,
    val mastery: Double,
    val lastUpdatedEpochMs: Long,
    val reviewDueEpochMs: Long? = null,
)

/**
 * Exponential decay & delta-based mastery update rules:
 * - correct answer: +0.25
 * - wrong answer: -0.35
 * - natural daily decay: 3% per elapsed day
 * - weak threshold: < 0.50
 */
object MasteryCalculator {
    const val CORRECT_DELTA = 0.25
    const val WRONG_DELTA = -0.35
    const val DAILY_DECAY_RATE = 0.03
    const val WEAK_THRESHOLD = 0.50

    fun onAnswerCorrect(current: Double): Double =
        (current + CORRECT_DELTA).coerceIn(0.0, 1.0)

    fun onAnswerWrong(current: Double): Double =
        (current + WRONG_DELTA).coerceIn(0.0, 1.0)

    fun applyDailyDecay(current: Double, elapsedDays: Double): Double {
        if (elapsedDays <= 0.0) return current.coerceIn(0.0, 1.0)
        val factor = (1.0 - DAILY_DECAY_RATE).pow(elapsedDays)
        return (current * factor).coerceIn(0.0, 1.0)
    }

    fun isWeak(mastery: Double): Boolean = mastery < WEAK_THRESHOLD
}

data class CourseStateSummary(
    val courseId: String,
    val courseName: String,
    val lastClassEpochMs: Long? = null,
    val noteCount: Int = 0,
    val recordingCount: Int = 0,
    val pendingTodoCount: Int = 0,
    val recentQuizAccuracy: Double? = null,
    val weakTopics: List<KnowledgeMasteryRecord> = emptyList(),
)

data class LearnerStateSnapshot(
    val generatedAtEpochMs: Long,
    val courses: List<CourseStateSummary>,
    val remainingTodayCourses: Int = 0,
    val upcomingDeadlines: List<String> = emptyList(),
    val streakDays: Int = 0,
    val dueReviewCount: Int = 0,
    val summaryLine: String = "",
)

enum class AgentEventCategory {
    CLOCK,
    BEHAVIOR,
    STATE,
}

enum class AgentEventType(val category: AgentEventCategory) {
    // Clock triggers
    CLASS_BEFORE_30M(AgentEventCategory.CLOCK),
    CLASS_AFTER_10M(AgentEventCategory.CLOCK),
    DAILY_WRAP_21H(AgentEventCategory.CLOCK),
    ASSIGNMENT_DUE_24H(AgentEventCategory.CLOCK),
    REVIEW_DUE(AgentEventCategory.CLOCK),

    // Behavior triggers
    RECORDING_FINISHED(AgentEventCategory.BEHAVIOR),
    NOTE_ADDED(AgentEventCategory.BEHAVIOR),
    QUIZ_COMPLETED(AgentEventCategory.BEHAVIOR),
    TODO_COMPLETED(AgentEventCategory.BEHAVIOR),
    TODO_OVERDUE(AgentEventCategory.BEHAVIOR),

    // State triggers
    MASTERY_BELOW_THRESHOLD(AgentEventCategory.STATE),
}

data class AgentEvent(
    val id: String,
    val type: AgentEventType,
    val category: AgentEventCategory = type.category,
    val courseId: String = "",
    val courseName: String = "",
    val dedupKey: String = "${type.name}:${courseId.ifBlank { "global" }}",
    val payload: Map<String, String> = emptyMap(),
    val timestampEpochMs: Long,
    val mergedCount: Int = 1,
    val suppressedNotification: Boolean = false,
    val processed: Boolean = false,
)

/**
 * Suppresses active push notifications during scheduled class slots and late-night hours (23:00-07:00).
 * Events are still persisted for later planning/digest.
 */
object QuietWindowPolicy {
    fun isLateNight(hourOfDay: Int): Boolean = hourOfDay >= 23 || hourOfDay < 7

    fun shouldSuppressPush(hourOfDay: Int, inClassNow: Boolean): Boolean =
        inClassNow || isLateNight(hourOfDay)
}
