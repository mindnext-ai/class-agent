package com.classagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.data.CourseScheduleItem
import java.util.Calendar

private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val SLOT_TIMES = listOf(
    1 to "08:00",
    2 to "08:55",
    3 to "10:00",
    4 to "10:55",
    5 to "13:10",
    6 to "14:00",
    7 to "14:55",
    8 to "16:00",
    9 to "18:30",
    10 to "19:25",
)

private fun currentDayIndex1Based(): Int {
    val cal = Calendar.getInstance()
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
}

private fun currentMinutesOfDay(): Int {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

private fun parseTimeRangeMinutes(range: String): Pair<Int, Int>? {
    val parts = range.split("-")
    if (parts.size != 2) return null
    fun toMin(s: String): Int? {
        val hm = s.trim().split(":")
        if (hm.size != 2) return null
        val h = hm[0].toIntOrNull() ?: return null
        val m = hm[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
    val start = toMin(parts[0]) ?: return null
    val end = toMin(parts[1]) ?: return null
    return start to end
}

/**
 * Basic clean weekly timetable view (Tab 1: 课程表) with live "上课中" highlight & one-tap recording.
 */
@Composable
fun ScheduleTabView(
    courseHubs: List<CourseHub>,
    importedCourses: List<CourseScheduleItem>,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onImportIcs: () -> Unit,
    onOpenCourse: (CourseHub) -> Unit,
    onStartCourseRecording: (CourseHub) -> Unit = {},
) {
    val todayDay = remember { currentDayIndex1Based() }
    val nowMinutes = remember { currentMinutesOfDay() }
    val ongoingCourse = remember(courseHubs, todayDay, nowMinutes) {
        courseHubs.firstOrNull { c ->
            if (c.scheduleDay != todayDay) return@firstOrNull false
            val range = parseTimeRangeMinutes(c.timeRange) ?: return@firstOrNull false
            nowMinutes in range.first..range.second
        }
    }
    val nextCourse = remember(courseHubs, todayDay, nowMinutes, ongoingCourse) {
        if (ongoingCourse != null) null
        else {
            courseHubs
                .filter { c ->
                    val range = parseTimeRangeMinutes(c.timeRange)
                    c.scheduleDay == todayDay && range != null && range.first > nowMinutes
                }
                .minByOrNull { parseTimeRangeMinutes(it.timeRange)?.first ?: Int.MAX_VALUE }
                ?: courseHubs.firstOrNull()
        }
    }
    var selectedDay by remember { mutableIntStateOf(0) } // 0 = 周视图, 1..7 = 单日
    val dayCourses = remember(courseHubs, selectedDay) {
        if (selectedDay == 0) courseHubs else courseHubs.filter { it.scheduleDay == selectedDay }
    }
    val cellBg = if (darkTheme) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.025f)
    val slotTint = if (darkTheme) tokens.surfaceElevated else Color(0xFFEAEEF3)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topPadding + 42.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("课程表", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        text = if (importedCourses.isNotEmpty()) {
                            "已同步 ${importedCourses.size} 条 .ics 日程 · 点击课程可查看详情"
                        } else {
                            "第 16 周 · 基础周视图 · 点击课程进入详情"
                        },
                        fontSize = 12.5.sp,
                        color = tokens.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(DesignRadii.pill))
                        .background(tokens.surfaceElevated)
                        .border(0.6.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                        .clickable { onImportIcs() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text("导入 .ics", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                }
            }

            // Live "正在上课" / upcoming course banner with one-tap course-scoped recording
            val bannerCourse = ongoingCourse ?: nextCourse
            if (bannerCourse != null) {
                val isLive = ongoingCourse != null
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isLive) tokens.success.copy(alpha = if (darkTheme) 0.14f else 0.08f) else Color.Transparent)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isLive) "正在上课 · ${bannerCourse.timeRange}" else "下一节课程 · ${WEEKDAYS.getOrElse(bannerCourse.scheduleDay - 1) { "周一" }} ${bannerCourse.timeRange}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isLive) tokens.success else tokens.accent,
                            )
                            Text(
                                text = "《${bannerCourse.name}》${if (bannerCourse.room.isNotBlank()) " · ${bannerCourse.room}" else ""}",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = "录音将自动归档到此课程并同步 RAG 索引",
                                fontSize = 11.5.sp,
                                color = tokens.textSecondary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(if (isLive) tokens.success else tokens.accent)
                                .clickable { onStartCourseRecording(bannerCourse) }
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(TablerIcons.Microphone, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    if (isLive) "本课录音" else "开始录音",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Day filter pills (周视图 + 周一..周日)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayChip("周视图", selected = selectedDay == 0, isToday = false, tokens = tokens) {
                    selectedDay = 0
                }
                WEEKDAYS.forEachIndexed { idx, label ->
                    val dayNum = idx + 1
                    DayChip(
                        label = label,
                        selected = selectedDay == dayNum,
                        isToday = dayNum == todayDay,
                        tokens = tokens,
                    ) { selectedDay = dayNum }
                }
            }

            if (selectedDay == 0) {
                // Minimal basic weekly grid (Mon–Fri default compact view)
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Weekday header row
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "节次",
                                modifier = Modifier.width(42.dp),
                                fontSize = 11.5.sp,
                                color = tokens.textTertiary,
                                textAlign = TextAlign.Center,
                            )
                            (1..5).forEach { dayNum ->
                                val isToday = dayNum == todayDay
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isToday) tokens.accent.copy(alpha = 0.14f) else Color.Transparent)
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = WEEKDAYS[dayNum - 1],
                                        fontSize = 12.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isToday) tokens.accent else tokens.textSecondary,
                                    )
                                }
                            }
                        }

                        // Period rows (1..10)
                        SLOT_TIMES.forEach { (slot, timeLabel) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.width(42.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text("$slot", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
                                    Text(timeLabel, fontSize = 10.sp, color = tokens.textTertiary)
                                }
                                (1..5).forEach { dayNum ->
                                    val matching = courseHubs.firstOrNull {
                                        it.scheduleDay == dayNum && slot in it.startSlot..it.endSlot
                                    }
                                    val isStart = matching != null && slot == matching.startSlot
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (matching != null) slotTint else cellBg)
                                            .border(
                                                width = if (matching != null) 0.7.dp else 0.dp,
                                                color = if (matching != null) tokens.accent.copy(alpha = 0.35f) else Color.Transparent,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                            .then(
                                                if (matching != null) Modifier.clickable { onOpenCourse(matching) } else Modifier,
                                            )
                                            .padding(horizontal = 4.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (matching != null) {
                                            if (isStart) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                ) {
                                                    Text(
                                                        text = matching.name,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = tokens.textPrimary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center,
                                                        lineHeight = 13.sp,
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = matching.room.ifBlank { "续" },
                                                    fontSize = 10.sp,
                                                    color = tokens.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Day agenda cards (always shown below grid or for selected single day)
            Text(
                text = if (selectedDay == 0) "本周课程安排" else "${WEEKDAYS[selectedDay - 1]}课程",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )

            if (dayCourses.isEmpty()) {
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("这一天没有排课，适合自主复习或整理笔记。", fontSize = 13.sp, color = tokens.textSecondary)
                    }
                }
            } else {
                dayCourses.sortedWith(compareBy({ it.scheduleDay }, { it.startSlot })).forEach { course ->
                    ContentSurfaceCard(
                        tokens = tokens,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenCourse(course) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(74.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.surfaceElevated)
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    WEEKDAYS.getOrElse(course.scheduleDay - 1) { "周一" },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accent,
                                )
                                Text(
                                    course.timeRange.substringBefore("-"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    course.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    "${course.room.ifBlank { "教室待定" }} · ${course.teacher} · ${course.timeRange}",
                                    fontSize = 12.sp,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "当前进度：${course.progressPercent}% · ${course.currentChapterTitle}",
                                    fontSize = 12.sp,
                                    color = tokens.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                TablerIcons.Book,
                                contentDescription = "打开课程",
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (importedCourses.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("已导入的 .ics 日程（前 6 条）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
                importedCourses.take(6).forEach { c ->
                    ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                                Text(
                                    "${c.dateKey} ${c.startTime}-${c.endTime}${if (c.location.isNotBlank()) " · ${c.location}" else ""}",
                                    fontSize = 12.sp,
                                    color = tokens.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayChip(
    label: String,
    selected: Boolean,
    isToday: Boolean,
    tokens: DesignColorTokens,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(if (selected) tokens.accent else tokens.surfaceElevated)
            .border(
                width = if (isToday && !selected) 1.dp else 0.5.dp,
                color = if (isToday && !selected) tokens.accent else tokens.border,
                shape = RoundedCornerShape(DesignRadii.pill),
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(
            text = if (isToday) "$label·今" else label,
            fontSize = 12.5.sp,
            fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.onAccent else tokens.textPrimary,
            maxLines = 1,
        )
    }
}
