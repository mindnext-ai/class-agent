package com.classagent.app.agent.runtime

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.SqlitePerceptionStore
import com.classagent.app.domain.model.CourseHub
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class ScheduledClockTask(
    val uniqueName: String,
    val eventType: AgentEventType,
    val courseId: String,
    val courseName: String,
    val scheduledEpochMs: Long,
    val delayMs: Long,
    val payload: Map<String, String> = emptyMap(),
)

/**
 * Pure-Kotlin schedule math for WorkManager clock events:
 * - Pre-class preview: 30 minutes before start time
 * - Post-class organize: 10 minutes after end time
 * - Daily wrap-up: 21:00
 * - Assignment deadline reminder: 24 hours before due time
 * - Stale pre-class events delayed > 2 hours are skipped cleanly.
 */
object ClockScheduleCalculator {
    const val PRE_CLASS_LEAD_MIN = 30
    const val POST_CLASS_LAG_MIN = 10
    const val DAILY_WRAP_HOUR = 21
    const val STALE_PRE_CLASS_THRESHOLD_MS = 2L * 60L * 60L * 1000L // 2 hours
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val MIN_MS = 60L * 1000L

    fun parseTimeMinutes(hhmm: String): Int? {
        val m = Regex("""(\d{1,2}):(\d{2})""").find(hhmm.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }

    fun parseTimeRange(range: String): Pair<Int, Int>? {
        val parts = range.split("-", "–", "~")
        if (parts.size < 2) return null
        val start = parseTimeMinutes(parts[0]) ?: return null
        val end = parseTimeMinutes(parts[1]) ?: return null
        return start to end
    }

    /**
     * Converts (dayOfWeek 1=Mon..7=Sun, minuteOfDay) into the next epoch offset >= 0ms.
     */
    fun nextOccurrenceDelayMs(
        targetDayOfWeek: Int,
        targetMinuteOfDay: Int,
        nowDayOfWeek: Int,
        nowMinuteOfDay: Int,
    ): Long {
        var deltaDays = (targetDayOfWeek - nowDayOfWeek + 7) % 7
        val deltaMinutes = targetMinuteOfDay - nowMinuteOfDay
        if (deltaDays == 0 && deltaMinutes <= 0) {
            deltaDays = 7
        }
        return (deltaDays * DAY_MS) + (deltaMinutes * MIN_MS)
    }

    fun computeTasks(
        courses: List<CourseHub>,
        nowEpochMs: Long,
        nowDayOfWeek: Int, // 1=Mon..7=Sun
        nowHour: Int,
        nowMinute: Int,
    ): List<ScheduledClockTask> {
        val nowMin = nowHour * 60 + nowMinute
        val tasks = mutableListOf<ScheduledClockTask>()

        for (hub in courses) {
            val slot = parseTimeRange(hub.timeRange)
            if (slot != null) {
                val (startMin, endMin) = slot
                val preMin = (startMin - PRE_CLASS_LEAD_MIN).coerceAtLeast(0)
                val preDelay = nextOccurrenceDelayMs(hub.scheduleDay, preMin, nowDayOfWeek, nowMin)
                tasks += ScheduledClockTask(
                    uniqueName = "agent_pre_${hub.id}_${hub.scheduleDay}",
                    eventType = AgentEventType.CLASS_BEFORE_30M,
                    courseId = hub.id,
                    courseName = hub.name,
                    scheduledEpochMs = nowEpochMs + preDelay,
                    delayMs = preDelay,
                    payload = mapOf("timeRange" to hub.timeRange, "room" to hub.room),
                )

                val postMin = (endMin + POST_CLASS_LAG_MIN).coerceAtMost(23 * 60 + 59)
                val postDelay = nextOccurrenceDelayMs(hub.scheduleDay, postMin, nowDayOfWeek, nowMin)
                tasks += ScheduledClockTask(
                    uniqueName = "agent_post_${hub.id}_${hub.scheduleDay}",
                    eventType = AgentEventType.CLASS_AFTER_10M,
                    courseId = hub.id,
                    courseName = hub.name,
                    scheduledEpochMs = nowEpochMs + postDelay,
                    delayMs = postDelay,
                    payload = mapOf("timeRange" to hub.timeRange),
                )
            }

            // Schedule 24h-before deadline reminder for uncompleted todos
            hub.todos.filter { !it.done && it.dueLabel.isNotBlank() }.forEachIndexed { idx, todo ->
                val remindDelay = parseRelativeDueHours(todo.dueLabel)?.let { dueHours ->
                    ((dueHours - 24.0).coerceAtLeast(0.05) * 60.0 * MIN_MS).toLong()
                } ?: return@forEachIndexed
                tasks += ScheduledClockTask(
                    uniqueName = "agent_due_${hub.id}_${todo.id}",
                    eventType = AgentEventType.ASSIGNMENT_DUE_24H,
                    courseId = hub.id,
                    courseName = hub.name,
                    scheduledEpochMs = nowEpochMs + remindDelay,
                    delayMs = remindDelay,
                    payload = mapOf("title" to todo.title, "dueLabel" to todo.dueLabel),
                )
            }
        }

        // Daily 21:00 wrap-up
        val wrapTargetMin = DAILY_WRAP_HOUR * 60
        val wrapDelay = if (wrapTargetMin > nowMin) {
            (wrapTargetMin - nowMin) * MIN_MS
        } else {
            DAY_MS - (nowMin - wrapTargetMin) * MIN_MS
        }
        tasks += ScheduledClockTask(
            uniqueName = "agent_daily_wrap_21h",
            eventType = AgentEventType.DAILY_WRAP_21H,
            courseId = "",
            courseName = "今日学习日结",
            scheduledEpochMs = nowEpochMs + wrapDelay,
            delayMs = wrapDelay,
        )

        return tasks
    }

    private fun parseRelativeDueHours(dueLabel: String): Double? = when {
        dueLabel.contains("明天") -> 24.0
        dueLabel.contains("今晚") -> 6.0
        dueLabel.contains("后天") -> 48.0
        dueLabel.contains("本周五") || dueLabel.contains("周五") -> 72.0
        dueLabel.contains("下周三") -> 120.0
        else -> null
    }

    /**
     * WorkManager latency guard: pre-class preview events delayed past 2 hours are stale
     * and must be skipped without pushing misleading notifications.
     */
    fun isEventExpired(
        eventType: AgentEventType,
        scheduledEpochMs: Long,
        actualTriggerEpochMs: Long,
    ): Boolean {
        if (scheduledEpochMs <= 0L) return false
        val lag = actualTriggerEpochMs - scheduledEpochMs
        return eventType == AgentEventType.CLASS_BEFORE_30M && lag > STALE_PRE_CLASS_THRESHOLD_MS
    }

    /** Converts java.util.Calendar.DAY_OF_WEEK (1=Sun..7=Sat) to ISO (1=Mon..7=Sun). */
    fun calendarDayToIso(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
    }
}

/**
 * Callback hook registered by the notification layer so clock workers can emit system notifications
 * without creating circular package dependencies.
 */
object AgentClockNotifierBridge {
    @Volatile
    var onClockEventFired: ((context: Context, event: AgentEvent) -> Unit)? = null
}

/**
 * Background CoroutineWorker executing scheduled Agent clock triggers safely.
 * Persisted by WorkManager across device reboots; never crashes the host app.
 */
class AgentClockWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val typeStr = inputData.getString(KEY_EVENT_TYPE) ?: return Result.success()
            val eventType = AgentEventType.entries.firstOrNull { it.name == typeStr }
                ?: return Result.success()
            val scheduledMs = inputData.getLong(KEY_SCHEDULED_MS, 0L)
            val actualNow = System.currentTimeMillis()

            // Skip stale pre-class events delayed > 2 hours
            if (ClockScheduleCalculator.isEventExpired(eventType, scheduledMs, actualNow)) {
                return Result.success()
            }

            val courseId = inputData.getString(KEY_COURSE_ID).orEmpty()
            val courseName = inputData.getString(KEY_COURSE_NAME).orEmpty()
            val title = inputData.getString(KEY_TITLE).orEmpty()
            val dueLabel = inputData.getString(KEY_DUE_LABEL).orEmpty()

            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val store = SqlitePerceptionStore(applicationContext)
            val bus = AgentEventBus(store)
            val payload = buildMap {
                put("scheduledMs", scheduledMs.toString())
                put("actualTriggerMs", actualNow.toString())
                if (title.isNotBlank()) put("title", title)
                if (dueLabel.isNotBlank()) put("dueLabel", dueLabel)
            }
            val evt = bus.publish(
                event = AgentEvent(
                    id = "clk-${eventType.name}-${courseId.ifBlank { "global" }}-$actualNow",
                    type = eventType,
                    courseId = courseId,
                    courseName = courseName,
                    payload = payload,
                    timestampEpochMs = actualNow,
                ),
                hourOfDay = hour,
                inClassNow = false,
            )

            AgentClockNotifierBridge.onClockEventFired?.invoke(applicationContext, evt)
            Result.success()
        }.getOrElse {
            Result.success() // Never crash app or infinite-retry on bad clock payload
        }
    }

    companion object {
        const val KEY_EVENT_TYPE = "eventType"
        const val KEY_COURSE_ID = "courseId"
        const val KEY_COURSE_NAME = "courseName"
        const val KEY_SCHEDULED_MS = "scheduledMs"
        const val KEY_TITLE = "title"
        const val KEY_DUE_LABEL = "dueLabel"
    }
}

/**
 * Dynamic WorkManager scheduler that coalesces and reschedules all clock triggers
 * whenever the timetable changes. Survives device reboots via WorkManager persistence.
 */
object AgentClockScheduler {
    const val TAG_AGENT_CLOCK = "class_agent_clock"
    private const val DAILY_WRAP_WORK_NAME = "agent_daily_wrap_21h_periodic"

    fun rescheduleAll(context: Context, courses: List<CourseHub>) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            wm.cancelAllWorkByTag(TAG_AGENT_CLOCK)

            val cal = Calendar.getInstance()
            val nowMs = cal.timeInMillis
            val isoDay = ClockScheduleCalculator.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
            val tasks = ClockScheduleCalculator.computeTasks(
                courses = courses,
                nowEpochMs = nowMs,
                nowDayOfWeek = isoDay,
                nowHour = cal.get(Calendar.HOUR_OF_DAY),
                nowMinute = cal.get(Calendar.MINUTE),
            )

            for (task in tasks) {
                if (task.eventType == AgentEventType.DAILY_WRAP_21H) {
                    val periodic = PeriodicWorkRequestBuilder<AgentClockWorker>(24, TimeUnit.HOURS)
                        .setInitialDelay(task.delayMs.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
                        .addTag(TAG_AGENT_CLOCK)
                        .setInputData(
                            workDataOf(
                                AgentClockWorker.KEY_EVENT_TYPE to task.eventType.name,
                                AgentClockWorker.KEY_COURSE_ID to "",
                                AgentClockWorker.KEY_COURSE_NAME to task.courseName,
                                AgentClockWorker.KEY_SCHEDULED_MS to task.scheduledEpochMs,
                            ),
                        )
                        .build()
                    wm.enqueueUniquePeriodicWork(
                        DAILY_WRAP_WORK_NAME,
                        ExistingPeriodicWorkPolicy.UPDATE,
                        periodic,
                    )
                } else {
                    val req = OneTimeWorkRequestBuilder<AgentClockWorker>()
                        .setInitialDelay(task.delayMs.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
                        .addTag(TAG_AGENT_CLOCK)
                        .setInputData(
                            workDataOf(
                                AgentClockWorker.KEY_EVENT_TYPE to task.eventType.name,
                                AgentClockWorker.KEY_COURSE_ID to task.courseId,
                                AgentClockWorker.KEY_COURSE_NAME to task.courseName,
                                AgentClockWorker.KEY_SCHEDULED_MS to task.scheduledEpochMs,
                                AgentClockWorker.KEY_TITLE to (task.payload["title"] ?: ""),
                                AgentClockWorker.KEY_DUE_LABEL to (task.payload["dueLabel"] ?: ""),
                            ),
                        )
                        .build()
                    wm.enqueueUniqueWork(
                        task.uniqueName,
                        ExistingWorkPolicy.REPLACE,
                        req,
                    )
                }
            }
        }
    }
}
