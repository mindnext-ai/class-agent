package com.classagent.app.agent.runtime

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.classagent.app.MainActivity
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.QuietWindowPolicy
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.PersistedAgentState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pure-Kotlin policy guarding system proactive notifications:
 * - max 3 notifications per day
 * - never notify during class slots or late-night 23:00-07:00
 * - never notify when Agent is paused
 * - gracefully degrades to Feed-only when Android 13+ permission is denied
 */
object NotificationDispatchPolicy {
    fun blockedByPolicy(state: PersistedAgentState, type: AgentEventType?, now: Long): String? {
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return when {
            state.agentPaused -> "paused"
            state.autonomyLevelKey !in setOf("standard", "autonomous") -> "quiet"
            type == AgentEventType.DAILY_WRAP_21H && !state.enableDailyBrief -> "disabled"
            type != AgentEventType.DAILY_WRAP_21H && !state.enableClassReminder -> "disabled"
            type == AgentEventType.ASSIGNMENT_DUE_24H && !state.enableHomeworkPrompt -> "disabled"
            QuietWindowPolicy.isLateNight(hour) -> "night"
            ClockScheduleCalculator.inClass(state.courseHubs, now) -> "class"
            else -> null
        }
    }

    const val MAX_DAILY_NOTIFICATIONS = 3

    fun canNotify(
        hasPermission: Boolean,
        paused: Boolean,
        hourOfDay: Int,
        inClassNow: Boolean,
        dailySentCount: Int,
        maxDaily: Int = MAX_DAILY_NOTIFICATIONS,
    ): Boolean {
        if (!hasPermission || paused) return false
        if (QuietWindowPolicy.shouldSuppressPush(hourOfDay, inClassNow)) return false
        return dailySentCount < maxDaily
    }
}

object AgentNotificationDispatcher {
    const val CHANNEL_ID = "class_agent_proactive"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_HIGHLIGHT_LOG_ID = "extra_highlight_log_id"
    const val EXTRA_COURSE_ID = "extra_course_id"
    const val TAB_FEED = 4

    private const val PREFS_NAME = "class_agent_notif_budget"
    private const val KEY_DAY = "day_key"
    private const val KEY_COUNT = "sent_count"
    private const val KEY_NOTIF_SEQ = "notif_seq"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "学习主动提醒",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "课前预习、课后整理与遗忘曲线复习提醒（每日上限 3 条，安静时段免打扰）"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun dailySentCount(context: Context): Int {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (sp.getString(KEY_DAY, "") == todayKey()) sp.getInt(KEY_COUNT, 0) else 0
    }

    fun postProactiveNotification(
        context: Context,
        title: String,
        body: String,
        reason: String,
        logId: String = "",
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        inClassNow: Boolean = false,
        paused: Boolean = false,
    ): Boolean {
        if (paused || QuietWindowPolicy.shouldSuppressPush(hourOfDay, inClassNow)) return false
        val state = runCatching { AgentLocalStore.load(context) }.getOrNull() ?: return false
        if (NotificationDispatchPolicy.blockedByPolicy(state, null, System.currentTimeMillis()) != null) return false
        return submit(context, title, body, reason, logId) == "submitted"
    }

    internal fun dispatchClock(context: Context, task: ScheduledClockTask): String {
        val state = AgentLocalStore.load(context)
        val now = System.currentTimeMillis()
        val due = ClockScheduleCalculator.due(state.courseHubs, state.reviewQueue, now)
        if (due.none { it.eventId() == task.eventId() }) return "expired"
        NotificationDispatchPolicy.blockedByPolicy(state, task.eventType, now)?.let { return it }
        val (title, body) = when (task.eventType) {
            AgentEventType.CLASS_BEFORE_30M -> {
                val left = (task.payload.getValue("startMs").toLong() - now + 59_999) / 60_000
                "课前预习：${task.courseName}" to "约 $left 分钟后上课，看看上次留下的问题。"
            }
            AgentEventType.CLASS_AFTER_10M -> "课后整理：${task.courseName}" to "检查这节课的笔记和待办。"
            AgentEventType.DAILY_WRAP_21H -> "今日学习日结" to "查看待办和复习安排。"
            AgentEventType.ASSIGNMENT_DUE_24H -> "作业提醒：${task.courseName}" to "请核对作业截止时间。"
            AgentEventType.REVIEW_DUE -> "复习到期：${task.courseName}" to "有到期的复习题，可以开始练习。"
            else -> return "unsupported"
        }
        return submit(context, title, body, body, task.eventId(), courseId = task.courseId)
    }

    /** Reserve a slot before dispatch. Reconcile an interrupted submission as uncertain. */
    @Synchronized
    private fun submit(
        context: Context,
        title: String,
        body: String,
        reason: String,
        logId: String,
        courseId: String = "",
    ): String {
        return try {
            val policy = context.getSharedPreferences("class_agent_trust", Context.MODE_PRIVATE)
            if (policy.getBoolean("paused", false)) return "paused"
            if (policy.getBoolean("quiet", false)) return "quiet"
            if (!hasNotificationPermission(context)) return "denied"
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return "denied"
            ensureChannel(context)
            val channel = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL_ID)
            if (channel == null || channel.importance == NotificationManager.IMPORTANCE_NONE) return "denied"
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val day = todayKey()
            val sameDay = sp.getString(KEY_DAY, "") == day
            val sentToday = if (sameDay) sp.getInt(KEY_COUNT, 0) else 0
            val receipts = if (sameDay) sp.getStringSet("receipts", emptySet()).orEmpty() else emptySet()
            if (logId.isNotBlank() && logId in receipts) return "submitted"
            if (logId.isNotBlank() && logId == sp.getString("reserved", "")) return "uncertain"
            if (sentToday >= NotificationDispatchPolicy.MAX_DAILY_NOTIFICATIONS) return "quota"
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, TAB_FEED)
                if (logId.isNotBlank()) putExtra(EXTRA_HIGHLIGHT_LOG_ID, logId)
                if (courseId.isNotBlank()) putExtra(EXTRA_COURSE_ID, courseId)
            }
            val notifId = 2000 + (sp.getInt(KEY_NOTIF_SEQ, 0) % 500)
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val fullBody = if (reason.isNotBlank() && reason != body) "$body\n理由：$reason" else body
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(fullBody))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            val reserved = sp.edit()
                .putString(KEY_DAY, day)
                .putStringSet("receipts", receipts)
                .putString("reserved", logId)
                .putInt(KEY_COUNT, sentToday + 1)
                .putInt(KEY_NOTIF_SEQ, notifId + 1)
                .commit()
            if (!reserved) return "failed"
            try {
                manager.notify(notifId, notification)
            } catch (failure: RuntimeException) {
                sp.edit().remove("reserved").putInt(KEY_COUNT, sentToday).commit()
                return if (failure is SecurityException) "denied" else "failed"
            }
            val sent = if (logId.isNotBlank()) receipts + logId else receipts
            sp.edit().remove("reserved").putStringSet("receipts", sent).commit()
            "submitted"
        } catch (_: Exception) {
            "failed"
        }
    }

    // Legacy Activity calls remain harmless. Workers dispatch directly from applicationContext.
    fun registerClockBridge() = Unit

    fun syncPausedState(context: Context, paused: Boolean, autonomyLevelKey: String = "standard") {
        context.getSharedPreferences("class_agent_trust", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("paused", paused)
            .putBoolean("quiet", autonomyLevelKey == "quiet")
            .apply()
    }
}
