package com.classagent.app.ui

import com.classagent.app.domain.model.ChatEntry
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Lightweight local intent detectors for creative Personal Agent widgets:
 * 1) Auto-memory suggestion chip extraction
 * 2) In-chat Pomodoro focus timer trigger
 * 3) Weekly report trigger
 */
object CreativeIntentHelpers {
    private val MEMORY_KEYWORDS = listOf(
        "期中", "期末", "考试", "截止", "ddl", "DDL", "习惯", "偏好", "喜欢",
        "不喜欢", "容易忘", "总是忘", "最怕", "卡壳", "每周", "晚上", "早上", "周末",
    )
    private val TIMER_MINUTES_RE = Regex("""(\d{1,3})\s*(分钟|min|m)""", RegexOption.IGNORE_CASE)

    fun extractMemoryCandidate(userText: String): String? {
        val clean = userText.trim()
        if (clean.length < 4 || clean.length > 60) return null
        if (clean.endsWith("?") || clean.endsWith("？")) return null
        return if (MEMORY_KEYWORDS.any { clean.contains(it) }) clean else null
    }

    fun detectFocusTimer(userText: String): Pair<String, Int>? {
        val lower = userText.lowercase()
        // Never hijack dashboard / OpenUI / chart requests into a Pomodoro timer
        if (lower.contains("openui") || lower.contains("看板") || lower.contains("图表") ||
            lower.contains("barchart") || lower.contains("linechart") || lower.contains("donutchart")
        ) {
            return null
        }
        val wantsTimer = lower.contains("番茄钟") || lower.contains("倒计时") ||
            lower.contains("开始专注") || lower.contains("陪我专注") ||
            lower.contains("开启专注") || lower.contains("专注计时") ||
            (lower.contains("陪我") && lower.contains("分钟"))
        if (!wantsTimer) return null
        val mins = TIMER_MINUTES_RE.find(userText)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 120) ?: 25
        val title = userText
            .replace(TIMER_MINUTES_RE, "")
            .replace("陪我", "")
            .replace("开启", "")
            .replace("番茄钟", "")
            .replace("专注", "")
            .replace("计时", "")
            .trim()
            .ifBlank { "专注学习" }
        return title to (mins * 60)
    }

    fun wantsWeeklyReport(userText: String): Boolean {
        val q = userText.trim()
        return q.contains("周报") || q.contains("本周总结") || q.contains("学习报告") || q.contains("成长报告")
    }
}

@Composable
fun AutoMemoryChip(
    candidateText: String,
    saved: Boolean,
    darkTheme: Boolean,
    accentColor: Color,
    subInkColor: Color,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (saved) accentColor.copy(alpha = if (darkTheme) 0.16f else 0.08f)
                else if (darkTheme) Color(0xFF242426) else Color.White,
            )
            .border(
                0.6.dp,
                if (saved) accentColor.copy(alpha = 0.25f) else if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB),
                RoundedCornerShape(999.dp),
            )
            .clickable(enabled = !saved) { onSave() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = if (saved) TablerIcons.CircleCheck else TablerIcons.BookmarkPlus,
            contentDescription = null,
            tint = if (saved) accentColor else subInkColor,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = if (saved) "已记住：$candidateText" else "+ 记住：$candidateText",
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontWeight = FontWeight.Medium,
            color = if (saved) accentColor else subInkColor,
            maxLines = 1,
        )
    }
}

@Composable
fun FocusTimerCardView(
    entry: ChatEntry.FocusTimerCard,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onComplete: (taskTitle: String, minutes: Int) -> Unit,
) {
    var remainingSec by remember(entry.id) { mutableIntStateOf(entry.totalSeconds) }
    var running by remember(entry.id) { mutableStateOf(true) }
    var completed by remember(entry.id) { mutableStateOf(entry.completed) }

    LaunchedEffect(running, completed, remainingSec) {
        if (running && !completed && remainingSec > 0) {
            delay(1000L)
            remainingSec -= 1
            if (remainingSec == 0) {
                running = false
                completed = true
                onComplete(entry.taskTitle, (entry.totalSeconds / 60).coerceAtLeast(1))
            }
        }
    }

    val cardBg = if (darkTheme) Color(0xFF242426) else Color.White
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val timeText = "%02d:%02d".format(mins, secs)
    val progress = if (entry.totalSeconds <= 0) 1f else (entry.totalSeconds - remainingSec).toFloat() / entry.totalSeconds

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(0.8.dp, border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(TablerIcons.Clock, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            Text(
                text = if (completed) "专注完成 · ${entry.taskTitle}" else "陪学番茄钟 · ${entry.taskTitle}",
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (completed) "已完成" else if (running) "进行中" else "已暂停",
                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
            )
        }
        Text(
            text = timeText,
            fontSize = MaterialTheme.typography.titleMedium.fontSize,
            fontWeight = FontWeight.Bold,
            color = inkColor,
        )
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFE5E7EB),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
        if (!completed) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6))
                        .clickable { running = !running }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (running) TablerIcons.PlayerPause else TablerIcons.PlayerPlay,
                        contentDescription = null,
                        tint = inkColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (running) "暂停" else "继续", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Medium, color = inkColor)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.12f))
                        .clickable {
                            running = false
                            completed = true
                            onComplete(entry.taskTitle, (entry.totalSeconds / 60).coerceAtLeast(1))
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("完成打卡", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
            }
        } else {
            Text(
                text = "已记录本次专注，默契度 +1。",
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                color = subInkColor,
            )
        }
    }
}

@Composable
fun WeeklyReportCardView(
    entry: ChatEntry.WeeklyReportCard,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onExport: (() -> Unit)? = null,
) {
    val cardBg = if (darkTheme) Color(0xFF242426) else Color.White
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val tileBg = if (darkTheme) Color(0xFF141416) else Color(0xFFF3F4F6)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(0.8.dp, border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("本周学习周报", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                Text("由「${entry.agentName}」根据你的记录生成", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text("默契 ${entry.rapportScore} 分", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "已录课堂" to "${entry.archiveCount} 节",
                "长期记忆" to "${entry.memoryCount} 条",
                "待重练错题" to "${entry.wrongCount} 道",
            ).forEach { (label, value) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tileBg)
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(value, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = accentColor)
                    Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = border)
        Text(entry.summaryNote, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = inkColor, lineHeight = MaterialTheme.typography.bodySmall.lineHeight)
        if (onExport != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.10f))
                    .clickable { onExport() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(TablerIcons.Share, contentDescription = "导出周报", tint = accentColor, modifier = Modifier.size(14.dp))
                Text("导出 Markdown 周报", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
            }
        }
    }
}
