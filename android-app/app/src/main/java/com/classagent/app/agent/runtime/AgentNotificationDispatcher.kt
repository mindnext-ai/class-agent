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
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.QuietWindowPolicy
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
        return runCatching {
            val hasPerm = hasNotificationPermission(context)
            val sentToday = dailySentCount(context)
            if (!NotificationDispatchPolicy.canNotify(hasPerm, paused, hourOfDay, inClassNow, sentToday)) {
                return@runCatching false
            }

            ensureChannel(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, TAB_FEED)
                if (logId.isNotBlank()) putExtra(EXTRA_HIGHLIGHT_LOG_ID, logId)
            }
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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

            NotificationManagerCompat.from(context).notify(notifId, notification)
            sp.edit()
                .putString(KEY_DAY, todayKey())
                .putInt(KEY_COUNT, sentToday + 1)
                .putInt(KEY_NOTIF_SEQ, notifId + 1)
                .apply()
            true
        }.getOrDefault(false)
    }

    /** Connects background AgentClockWorker events directly to budgeted system notifications. */
    fun registerClockBridge() {
        AgentClockNotifierBridge.onClockEventFired = { context, event: AgentEvent ->
            if (!event.suppressedNotification) {
                val (title, reason) = when (event.type) {
                    AgentEventType.CLASS_BEFORE_30M ->
                        "课前 30 分钟：${event.courseName}" to "距离上课还有 30 分钟，建议快速回顾上节薄弱点。"
                    AgentEventType.CLASS_AFTER_10M ->
                        "课后整理：${event.courseName}" to "下课 10 分钟内整理要点与作业可显著提高留存。"
                    AgentEventType.DAILY_WRAP_21H ->
                        "今日学习日结" to "21:00 定时汇总：查看今日掌握度变化与明日安排。"
                    AgentEventType.ASSIGNMENT_DUE_24H ->
                        "作业截止提醒：${event.payload["title"] ?: event.courseName}" to "距离截止不足 24 小时，建议优先完成。"
                    else -> "学习提醒" to "点击查看动态详情。"
                }
                val sp = context.getSharedPreferences("class_agent_trust", Context.MODE_PRIVATE)
                val paused = sp.getBoolean("paused", false)
                postProactiveNotification(
                    context = context,
                    title = title,
                    body = reason,
                    reason = reason,
                    logId = event.id,
                    paused = paused,
                )
            }
        }
    }

    fun syncPausedState(context: Context, paused: Boolean) {
        context.getSharedPreferences("class_agent_trust", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("paused", paused)
            .apply()
    }
}
