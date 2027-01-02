package com.classagent.app.agent.runtime

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.SqlitePerceptionStore
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.PersistedAgentState
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.ReviewQueueItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.UUID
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

    // Same numbered periods as the weekly timetable.
    private val starts = listOf(500, 550, 615, 665, 870, 920, 985, 1035, 1140, 1190)
    private data class Slot(val day: Int, val start: Int, val end: Int)

    private fun slots(course: CourseHub): List<Slot> = buildList<Slot> {
        if (course.scheduleEnabled) {
            parseTimeRange(course.timeRange)?.let { (start, end) ->
                if (start < end) add(Slot(course.scheduleDay, start, end))
            }
        }
        course.extraSlots.forEach { extra ->
            val start = starts.getOrNull(extra.startSlot - 1) ?: return@forEach
            val end = starts.getOrNull(extra.endSlot - 1) ?: return@forEach
            if (end >= start) add(Slot(extra.day, start, end + 45))
        }
    }.distinct()

    fun inClass(courses: List<CourseHub>, nowMs: Long): Boolean {
        val now = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
        val minute = now.hour * 60 + now.minute
        return courses.any { hub -> slots(hub).any { it.day == now.dayOfWeek.value && minute in it.start until it.end } }
    }

    // Relative labels are resolved against creation, never against a later refresh.
    // Unknown legacy creation time or ambiguous text must not manufacture a deadline.
    fun deadline(todo: CourseTodoItem): Long? {
        val label = todo.dueLabel.trim().replace('：', ':')
        val time = Regex("""(\d{1,2}:\d{2})$""").find(label)?.value
        val minutes = if (time == null) 23 * 60 + 59 else parseTimeMinutes(time) ?: return null
        val key = if (time != null) label.removeSuffix(time).trim() else label
        val zone = ZoneId.systemDefault()
        val base = Instant.ofEpochMilli(todo.createdAt).atZone(zone).toLocalDate()
        val absolute = Regex("""\d{4}-\d{2}-\d{2}""").matches(key)
        if (!absolute && todo.createdAt <= 0) return null
        val date = runCatching {
            when {
                absolute -> LocalDate.parse(key)
                key == "今天" || key == "今晚" -> base
                key == "明天" -> base.plusDays(1)
                key == "后天" -> base.plusDays(2)
                Regex("""(下周|本周|这周|周)[一二三四五六日天]""").matches(key) -> {
                    val target = "一二三四五六日".indexOf(key.last()).let { if (it < 0) 7 else it + 1 }
                    val offset = target - base.dayOfWeek.value
                    val nextWeek = key.startsWith("下周") || (key.startsWith("周") && offset < 0)
                    base.plusDays(offset.toLong() + if (nextWeek) 7L else 0L)
                }
                Regex("""\d{1,2}月\d{1,2}[日号]""").matches(key) -> {
                    val month = key.substringBefore("月").toInt()
                    val day = key.substringAfter("月").dropLast(1).toInt()
                    LocalDate.of(base.year + if (base.monthValue == 12 && month == 1) 1 else 0, month, day)
                }
                else -> return null
            }
        }.getOrNull() ?: return null
        return date.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
    }

    fun computeTasks(
        courses: List<CourseHub>,
        nowEpochMs: Long,
        nowDayOfWeek: Int,
        nowHour: Int,
        nowMinute: Int,
        reviews: List<ReviewQueueItem> = emptyList(),
    ): List<ScheduledClockTask> {
        val tasks = mutableListOf<ScheduledClockTask>()
        val nowMin = nowHour * 60 + nowMinute
        val minuteStart = nowEpochMs - nowEpochMs % MIN_MS
        fun task(key: String, type: AgentEventType, id: String, name: String, at: Long, payload: Map<String, String>) {
            tasks += ScheduledClockTask(key, type, id, name, at, (at - nowEpochMs).coerceAtLeast(0L), payload)
        }
        for (hub in courses) {
            for (slot in slots(hub)) {
                val key = "${hub.id}-${slot.day}-${slot.start}-${slot.end}"
                val startDelay = nextOccurrenceDelayMs(slot.day, slot.start, nowDayOfWeek, nowMin)
                val pre = minuteStart + startDelay - PRE_CLASS_LEAD_MIN * MIN_MS
                val post = minuteStart + nextOccurrenceDelayMs(slot.day, slot.end + POST_CLASS_LAG_MIN, nowDayOfWeek, nowMin)
                task("pre-$key", AgentEventType.CLASS_BEFORE_30M, hub.id, hub.name, pre,
                    mapOf("startMs" to (minuteStart + startDelay).toString()))
                task("post-$key", AgentEventType.CLASS_AFTER_10M, hub.id, hub.name, post, emptyMap())
            }
            for (todo in hub.todos) {
                if (todo.done) continue
                val due = deadline(todo) ?: continue
                if (due <= nowEpochMs) continue
                val at = maxOf(due - DAY_MS, todo.createdAt)
                task("assignment-${hub.id}-${todo.id}-$due", AgentEventType.ASSIGNMENT_DUE_24H, hub.id, hub.name, at,
                    mapOf("title" to todo.title, "todoId" to todo.id, "dueLabel" to todo.dueLabel, "dueAt" to due.toString()))
            }
        }
        reviews.filter { it.stageIndex < 3 && it.dueAt > 0 }.forEach { review ->
            task("review-${review.id}-${review.attempt}", AgentEventType.REVIEW_DUE,
                review.courseId.orEmpty(), review.courseName, review.dueAt, mapOf(
                    "reviewId" to review.id, "attempt" to review.attempt.toString(),
                    "goalId" to review.goalId, "topicId" to review.topicId, "dueAt" to review.dueAt.toString(),
                ))
        }
        val today = minuteStart + (DAILY_WRAP_HOUR * 60 - nowMin) * MIN_MS
        task("daily", AgentEventType.DAILY_WRAP_21H, "", "今日学习日结",
            if (today > nowEpochMs) today else today + DAY_MS, emptyMap())
        return tasks
    }

    fun at(courses: List<CourseHub>, reviews: List<ReviewQueueItem>, now: Long): List<ScheduledClockTask> {
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        return computeTasks(courses, now, local.dayOfWeek.value, local.hour, local.minute, reviews)
    }

    fun due(courses: List<CourseHub>, reviews: List<ReviewQueueItem>, now: Long): List<ScheduledClockTask> =
        at(courses, reviews, now - STALE_PRE_CLASS_THRESHOLD_MS).filter { task ->
            task.scheduledEpochMs <= now && when (task.eventType) {
                AgentEventType.CLASS_BEFORE_30M -> now < task.payload.getValue("startMs").toLong()
                AgentEventType.ASSIGNMENT_DUE_24H -> now < task.payload.getValue("dueAt").toLong()
                AgentEventType.REVIEW_DUE -> now - task.scheduledEpochMs < DAY_MS
                else -> now - task.scheduledEpochMs <= STALE_PRE_CLASS_THRESHOLD_MS
            }
        }.sortedBy { it.scheduledEpochMs }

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

internal fun ScheduledClockTask.eventId(): String =
    "clk-" + UUID.nameUUIDFromBytes("$uniqueName:$scheduledEpochMs".toByteArray(Charsets.UTF_8))

/** Applies exactly one clock evaluation to committed data. A submitted receipt means
 * Android accepted the notification, not that the student opened it.
 */
internal fun dispatchDueClockEvents(
    current: PersistedAgentState,
    now: Long,
    attempt: Int,
    bus: AgentEventBus,
    recorded: (String) -> Boolean,
    dispatch: (ScheduledClockTask) -> String,
): Boolean {
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val inClass = ClockScheduleCalculator.inClass(current.courseHubs, now)
    var retry = false
    for (task in ClockScheduleCalculator.due(current.courseHubs, current.reviewQueue, now)) {
        val eventId = task.eventId()
        if (recorded(eventId)) continue
        val receipt = NotificationDispatchPolicy.blockedByPolicy(current, task.eventType, now) ?: dispatch(task)
        if (receipt == "failed" && attempt < 2) {
            retry = true
            continue
        }
        bus.publish(
            AgentEvent(
                id = eventId,
                dedupKey = eventId,
                type = task.eventType,
                courseId = task.courseId,
                courseName = task.courseName,
                timestampEpochMs = now,
                suppressedNotification = receipt != "submitted",
                payload = task.payload + mapOf(
                    "scheduledMs" to task.scheduledEpochMs.toString(),
                    "actualTriggerMs" to now.toString(),
                    "delivery" to receipt,
                ),
            ),
            hour,
            inClass,
        )
    }
    return retry
}

/** No Activity callback: every invocation re-reads the committed state and current policy. */
class AgentClockWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            dispatchLock.withLock {
                val context = applicationContext
                val current = AgentLocalStore.load(context)
                val now = System.currentTimeMillis()
                AgentClockScheduler.scheduleNext(context, current.courseHubs, current.reviewQueue, now)
                val retry = SqlitePerceptionStore(context).use { store ->
                    dispatchDueClockEvents(
                        current, now, runAttemptCount, AgentEventBus(store),
                        recorded = { eventId ->
                            store.readableDatabase.rawQuery(
                                "SELECT 1 FROM agent_events WHERE id = ? LIMIT 1",
                                arrayOf(eventId),
                            ).use { it.moveToFirst() }
                        },
                        dispatch = { task -> AgentNotificationDispatcher.dispatchClock(context, task) },
                    )
                }
                if (retry) Result.retry() else Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private companion object {
        val dispatchLock = Mutex()
    }
}

/**
 * Keep one next wake-up per distinct instant. A durable periodic sweep repairs missed
 * scheduling (reboot, process death, wall-clock changes). Obsolete work carries no
 * user payload and only evaluates the latest live schedule, so it cannot replay old dates.
 */
object AgentClockScheduler {
    const val TAG_AGENT_CLOCK = "class_agent_clock"
    private const val RECONCILE = "class_agent_clock_reconcile_v2"

    fun rescheduleAll(context: Context, courses: List<CourseHub>, reviews: List<ReviewQueueItem> = emptyList()) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("agent_daily_wrap_21h_periodic")
        wm.enqueueUniquePeriodicWork(
            RECONCILE,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AgentClockWorker>(30, TimeUnit.MINUTES)
                .addTag(TAG_AGENT_CLOCK)
                .build(),
        )
        val now = System.currentTimeMillis()
        scheduleNext(context, courses, reviews, now)
        val due = ClockScheduleCalculator.due(courses, reviews, now)
        if (due.isNotEmpty()) {
            val id = UUID.nameUUIDFromBytes(due.map { it.eventId() }.sorted().joinToString().toByteArray())
            enqueue(wm, "agent_due_$id", 0L)
        }
    }

    internal fun scheduleNext(context: Context, courses: List<CourseHub>, reviews: List<ReviewQueueItem>, now: Long) {
        val next = ClockScheduleCalculator.at(courses, reviews, now)
            .filter { it.scheduledEpochMs > now }
            .minByOrNull { it.scheduledEpochMs } ?: return
        enqueue(WorkManager.getInstance(context), "agent_at_${next.scheduledEpochMs}", next.delayMs)
    }

    private fun enqueue(wm: WorkManager, name: String, delay: Long) {
        val work = OneTimeWorkRequestBuilder<AgentClockWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(TAG_AGENT_CLOCK)
            .build()
        wm.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, work)
    }
}
