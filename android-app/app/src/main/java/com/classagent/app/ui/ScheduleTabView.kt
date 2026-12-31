package com.classagent.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.data.CourseScheduleItem
import java.util.Calendar

private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

private data class PeriodSlot(val slot: Int, val start: String, val end: String)

private val PERIOD_SLOTS = listOf(
    PeriodSlot(1, "08:20", "09:05"),
    PeriodSlot(2, "09:10", "09:55"),
    PeriodSlot(3, "10:15", "11:00"),
    PeriodSlot(4, "11:05", "11:50"),
    PeriodSlot(5, "14:30", "15:15"),
    PeriodSlot(6, "15:20", "16:05"),
    PeriodSlot(7, "16:25", "17:10"),
    PeriodSlot(8, "17:15", "18:00"),
    PeriodSlot(9, "19:00", "19:45"),
    PeriodSlot(10, "19:50", "20:35"),
)

private val SLOT_PAIR_OPTIONS = listOf(
    1 to 2,
    3 to 4,
    5 to 6,
    7 to 8,
    9 to 10,
)

private data class PastelCourseStyle(
    val lightBg: Color,
    val lightFg: Color,
    val darkBg: Color,
    val darkFg: Color,
    val dot: Color,
)

// 8 soft pastel palettes matching the reference OriginOS-style timetable
private val COURSE_PASTELS = listOf(
    PastelCourseStyle(Color(0xFFF6ECE8), Color(0xFFC25B3A), Color(0xFF3A2924), Color(0xFFF5A990), Color(0xFFD96B48)), // Coral
    PastelCourseStyle(Color(0xFFEEEDF7), Color(0xFF5D57A8), Color(0xFF28263D), Color(0xFFBDB9F2), Color(0xFF726BC4)), // Indigo
    PastelCourseStyle(Color(0xFFF7EFE6), Color(0xFFB96D33), Color(0xFF3B2E22), Color(0xFFF0BE8A), Color(0xFFD08245)), // Amber
    PastelCourseStyle(Color(0xFFE9F3F9), Color(0xFF2C78A6), Color(0xFF1F323F), Color(0xFF91CAF0), Color(0xFF3E91C4)), // Sky Blue
    PastelCourseStyle(Color(0xFFECF4EE), Color(0xFF3B8550), Color(0xFF223426), Color(0xFF97D6A8), Color(0xFF4CA064)), // Mint Green
    PastelCourseStyle(Color(0xFFE7F3F2), Color(0xFF2C7D7B), Color(0xFF1E3434), Color(0xFF8DD1CF), Color(0xFF3B9A97)), // Teal
    PastelCourseStyle(Color(0xFFF4ECF4), Color(0xFF8A4F8E), Color(0xFF362436), Color(0xFFDCA6E0), Color(0xFFA667AA)), // Plum
    PastelCourseStyle(Color(0xFFF6E9EC), Color(0xFFAF4C65), Color(0xFF3A232A), Color(0xFFEEA1B5), Color(0xFFC9607A)), // Rose
)

private fun pastelFor(index: Int): PastelCourseStyle =
    COURSE_PASTELS[((index % COURSE_PASTELS.size) + COURSE_PASTELS.size) % COURSE_PASTELS.size]

private fun timeRangeForSlots(startSlot: Int, endSlot: Int): String {
    val s = PERIOD_SLOTS.firstOrNull { it.slot == startSlot }?.start ?: "08:20"
    val e = PERIOD_SLOTS.firstOrNull { it.slot == endSlot }?.end ?: "09:55"
    return "$s-$e"
}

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

private fun weekDatesForOffset(weekOffset: Int): List<String> {
    val cal = Calendar.getInstance()
    cal.firstDayOfWeek = Calendar.MONDAY
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val diffToMonday = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
    cal.add(Calendar.DAY_OF_MONTH, diffToMonday + weekOffset * 7)
    return List(7) { idx ->
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        if (idx < 6) cal.add(Calendar.DAY_OF_MONTH, 1)
        "%02d/%02d".format(m, d)
    }
}

/**
 * Redesigned Schedule Tab (Tab 1: 课程表) matching the 3 OriginOS-style reference screenshots:
 * 1) Full 7-column merged-slot pastel timetable with real MM/dd dates & 10-period gutter
 * 2) In-app Course Detail bottom sheet (edit, open course hub, record class, study mode toggle)
 * 3) In-app Add / Edit Course full-height rounded sheet (8-color pastel picker, slot/day picker)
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
    onUpdateCourse: (CourseHub) -> Unit = {},
    onSaveCourse: (CourseHub) -> Unit = {},
) {
    val todayDay = remember { currentDayIndex1Based() }
    val nowMinutes = remember { currentMinutesOfDay() }
    var currentWeek by remember { mutableIntStateOf(16) }
    val weekDates = remember(currentWeek) { weekDatesForOffset(currentWeek - 16) }

    var detailCourseId by remember { mutableStateOf<String?>(null) }
    val detailCourse = remember(courseHubs, detailCourseId) {
        courseHubs.firstOrNull { it.id == detailCourseId }
    }
    var editingCourse by remember { mutableStateOf<CourseHub?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    val outerBg = if (darkTheme) tokens.background else Color(0xFFF3F4F6)
    val sheetBg = if (darkTheme) tokens.surface else Color(0xFFFFFFFF)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFEBECEF)
    val controlBg = if (darkTheme) tokens.surfaceElevated else Color(0xFFFFFFFF)
    val rowHeight = 62.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(outerBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar matching Reference Image 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding + 40.dp, bottom = 10.dp, start = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "2026学年第一学期",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .clickable { currentWeek = if (currentWeek >= 20) 1 else currentWeek + 1 }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "第 $currentWeek 周 ▾",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                    if (importedCourses.isNotEmpty()) {
                        Text(
                            text = "已同步 ${importedCourses.size} 条 .ics 日程",
                            fontSize = 11.sp,
                            color = tokens.textTertiary,
                        )
                    }
                }

                // Circular '+' button -> Add Course sheet
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(0.6.dp, hairline, CircleShape)
                        .clickable {
                            editingCourse = null
                            showAddSheet = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TablerIcons.Plus, contentDescription = "添加课程", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
                }

                // Circular '.ics' import button
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(0.6.dp, hairline, CircleShape)
                        .clickable { onImportIcs() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TablerIcons.Paperclip, contentDescription = "导入课表", tint = tokens.textPrimary, modifier = Modifier.size(17.dp))
                }
            }

            // Main rounded white 7-column timetable sheet
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(sheetBg),
            ) {
                // 7-column weekday + MM/dd header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 8.dp, start = 4.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(38.dp))
                    WEEKDAYS.forEachIndexed { idx, label ->
                        val dayNum = idx + 1
                        val isToday = dayNum == todayDay && currentWeek == 16
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isToday) tokens.accent.copy(alpha = if (darkTheme) 0.18f else 0.10f) else Color.Transparent)
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isToday) tokens.accent else tokens.textPrimary,
                            )
                            Text(
                                text = weekDates[idx],
                                fontSize = 9.5.sp,
                                color = if (isToday) tokens.accent else tokens.textTertiary,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(hairline))

                // Scrollable 10-period grid with merged course blocks
                val totalGridHeight = rowHeight * PERIOD_SLOTS.size
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 4.dp, end = 6.dp, bottom = bottomPadding),
                ) {
                    // Left time gutter (1..10)
                    Column(modifier = Modifier.width(38.dp)) {
                        PERIOD_SLOTS.forEach { p ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = "${p.slot}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = p.start,
                                    fontSize = 8.5.sp,
                                    color = tokens.textTertiary,
                                    lineHeight = 10.sp,
                                )
                                Text(
                                    text = p.end,
                                    fontSize = 8.5.sp,
                                    color = tokens.textTertiary,
                                    lineHeight = 10.sp,
                                )
                            }
                        }
                    }

                    // 7 day columns with merged multi-slot blocks overlaid cleanly
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(totalGridHeight),
                    ) {
                        // Subtle grid hairlines
                        Column(modifier = Modifier.fillMaxSize()) {
                            PERIOD_SLOTS.forEach { _ ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight),
                                ) {
                                    repeat(7) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .border(0.4.dp, hairline),
                                        )
                                    }
                                }
                            }
                        }

                        // Merged course blocks overlay per weekday
                        Row(modifier = Modifier.fillMaxSize()) {
                            (1..7).forEach { dayNum ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                ) {
                                    courseHubs
                                        .filter { it.scheduleDay == dayNum }
                                        .forEach { course ->
                                            val style = pastelFor(course.colorIndex)
                                            val bg = if (darkTheme) style.darkBg else style.lightBg
                                            val fg = if (darkTheme) style.darkFg else style.lightFg
                                            val startIdx = (course.startSlot - 1).coerceIn(0, PERIOD_SLOTS.lastIndex)
                                            val span = (course.endSlot - course.startSlot + 1).coerceAtLeast(1)
                                            val range = parseTimeRangeMinutes(course.timeRange)
                                            val isLive = dayNum == todayDay && currentWeek == 16 &&
                                                range != null && nowMinutes in range.first..range.second

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 1.5.dp, vertical = 2.dp)
                                                    .offset(y = rowHeight * startIdx)
                                                    .height(rowHeight * span - 4.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(bg)
                                                    .then(
                                                        if (isLive) Modifier.border(1.2.dp, style.dot, RoundedCornerShape(8.dp))
                                                        else Modifier,
                                                    )
                                                    .clickable { detailCourseId = course.id }
                                                    .padding(horizontal = 3.5.dp, vertical = 5.dp),
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxSize(),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    if (isLive) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .background(style.dot)
                                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                                        ) {
                                                            Text(
                                                                "上课中",
                                                                fontSize = 8.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color.White,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = course.name,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = fg,
                                                        lineHeight = 13.sp,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (course.room.isNotBlank()) {
                                                        Text(
                                                            text = course.room,
                                                            fontSize = 9.sp,
                                                            color = fg.copy(alpha = 0.85f),
                                                            lineHeight = 11.sp,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    if (course.teacher.isNotBlank() && span >= 2) {
                                                        Text(
                                                            text = course.teacher,
                                                            fontSize = 8.8.sp,
                                                            color = fg.copy(alpha = 0.72f),
                                                            lineHeight = 11.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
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
            }
        }

        // Reference Image 2: In-app Course Detail Bottom Sheet (课程详情)
        AnimatedVisibility(
            visible = detailCourse != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.30f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { detailCourseId = null },
            )
        }
        AnimatedVisibility(
            visible = detailCourse != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            detailCourse?.let { course ->
                CourseDetailBottomSheet(
                    course = course,
                    tokens = tokens,
                    darkTheme = darkTheme,
                    bottomPadding = bottomPadding,
                    onClose = { detailCourseId = null },
                    onEdit = {
                        editingCourse = course
                        detailCourseId = null
                        showAddSheet = true
                    },
                    onOpenCourse = {
                        detailCourseId = null
                        onOpenCourse(course)
                    },
                    onRecord = {
                        detailCourseId = null
                        onStartCourseRecording(course)
                    },
                    onToggleAutoStudy = { enabled ->
                        onUpdateCourse(course.copy(autoStudyMode = enabled))
                    },
                )
            }
        }

        // Reference Image 3: In-app Add / Edit Course Sheet (添加课程 / 编辑课程)
        AnimatedVisibility(
            visible = showAddSheet,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            AddOrEditCourseSheet(
                existing = editingCourse,
                tokens = tokens,
                darkTheme = darkTheme,
                topPadding = topPadding,
                onCancel = {
                    showAddSheet = false
                    editingCourse = null
                },
                onConfirm = { saved ->
                    onSaveCourse(saved)
                    showAddSheet = false
                    editingCourse = null
                },
            )
        }
    }
}

@Composable
private fun CourseDetailBottomSheet(
    course: CourseHub,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    bottomPadding: Dp,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onOpenCourse: () -> Unit,
    onRecord: () -> Unit,
    onToggleAutoStudy: (Boolean) -> Unit,
) {
    val style = pastelFor(course.colorIndex)
    val sheetBg = if (darkTheme) Color(0xFF151E2E) else Color(0xFFF3F4F6)
    val cardBg = if (darkTheme) Color(0xFF1E293B) else Color(0xFFFFFFFF)
    var freq by remember(course.id) { mutableStateOf("每次") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(sheetBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Sheet Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("课程详情", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(TablerIcons.X, contentDescription = "关闭", tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
            }
        }

        // Card 1: Course metadata + Edit + quick actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(style.dot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            course.name.take(1),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Text(
                        course.name,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(DesignRadii.pill))
                        .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFF3F4F6))
                        .clickable { onEdit() }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text("编辑", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = style.dot)
                }
            }

            val dayLabel = WEEKDAYS.getOrElse(course.scheduleDay - 1) { "周一" }
            Text(
                "$dayLabel 第 ${course.startSlot} - ${course.endSlot} 节 (${course.timeRange})",
                fontSize = 13.sp,
                color = tokens.textSecondary,
            )
            Text(course.weekRange, fontSize = 13.sp, color = tokens.textSecondary)
            Text("教室：${course.room.ifBlank { "待定" }}", fontSize = 13.sp, color = tokens.textSecondary)
            Text("教师：${course.teacher.ifBlank { "待定" }}", fontSize = 13.sp, color = tokens.textSecondary)

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFF3F4F6))
                        .clickable { onOpenCourse() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("进入课程主页", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(style.dot)
                        .clickable { onRecord() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(TablerIcons.Microphone, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("本课录音", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }

        // Card 2: 关联学习模式
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("关联学习模式", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                Switch(
                    checked = course.autoStudyMode,
                    onCheckedChange = onToggleAutoStudy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = style.dot,
                    ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { freq = if (freq == "每次") "仅复习周" else if (freq == "仅复习周") "考前提醒" else "每次" }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("关联频率", fontSize = 13.5.sp, color = tokens.textSecondary)
                Text("$freq ▾", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            }
        }
    }
}

@Composable
private fun AddOrEditCourseSheet(
    existing: CourseHub?,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    onCancel: () -> Unit,
    onConfirm: (CourseHub) -> Unit,
) {
    val sheetBg = if (darkTheme) Color(0xFF0F172A) else Color(0xFFF3F4F6)
    val cardBg = if (darkTheme) Color(0xFF1E293B) else Color(0xFFFFFFFF)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFEBECEF)

    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var colorIndex by remember(existing) { mutableIntStateOf(existing?.colorIndex ?: 0) }
    var credit by remember(existing) { mutableStateOf(existing?.credit ?: "") }
    var remark by remember(existing) { mutableStateOf("") }
    var day by remember(existing) { mutableIntStateOf(existing?.scheduleDay ?: 5) }
    var slotPair by remember(existing) {
        mutableStateOf(
            if (existing != null) (existing.startSlot to existing.endSlot) else (1 to 2),
        )
    }
    var weekRange by remember(existing) { mutableStateOf(existing?.weekRange ?: "第 1 - 20 周") }
    var room by remember(existing) { mutableStateOf(existing?.room ?: "") }
    var teacher by remember(existing) { mutableStateOf(existing?.teacher ?: "") }
    var showColorPicker by remember { mutableStateOf(false) }

    val canSave = name.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sheetBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(top = topPadding + 10.dp),
    ) {
        // Header: X  添加课程/编辑课程  ✓
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(TablerIcons.X, contentDescription = "取消", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = if (existing == null) "添加课程" else "编辑课程",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (canSave) pastelFor(colorIndex).dot else cardBg)
                    .clickable(enabled = canSave) {
                        val tRange = timeRangeForSlots(slotPair.first, slotPair.second)
                        val notesUpdated = if (remark.isNotBlank()) {
                            listOf(
                                CourseNoteItem(
                                    id = "note-${System.currentTimeMillis()}",
                                    title = "课程备注",
                                    content = remark.trim(),
                                    dateLabel = "刚刚",
                                ),
                            ) + (existing?.notes ?: emptyList())
                        } else existing?.notes ?: emptyList()

                        val result = if (existing != null) {
                            existing.copy(
                                name = name.trim(),
                                colorIndex = colorIndex,
                                credit = credit.trim().ifBlank { existing.credit },
                                scheduleDay = day,
                                startSlot = slotPair.first,
                                endSlot = slotPair.second,
                                timeRange = tRange,
                                weekRange = weekRange.trim().ifBlank { "第 1-20 周" },
                                room = room.trim(),
                                teacher = teacher.trim(),
                                notes = notesUpdated,
                            )
                        } else {
                            CourseHub(
                                id = "course-${System.currentTimeMillis()}",
                                name = name.trim(),
                                teacher = teacher.trim().ifBlank { "任课教师" },
                                room = room.trim(),
                                scheduleDay = day,
                                startSlot = slotPair.first,
                                endSlot = slotPair.second,
                                timeRange = tRange,
                                credit = credit.trim().ifBlank { "2.0 学分" },
                                colorIndex = colorIndex,
                                weekRange = weekRange.trim().ifBlank { "第 1-20 周" },
                                chapters = listOf(
                                    CourseChapterItem("ch-${System.currentTimeMillis()}-1", "第 1 章 绪论与基础", false, 3),
                                    CourseChapterItem("ch-${System.currentTimeMillis()}-2", "第 2 章 核心概念", false, 4),
                                ),
                                mindMap = CourseMindMapNode(
                                    id = "mm-${System.currentTimeMillis()}",
                                    title = "${name.trim()} 知识体系",
                                    mastery = KnowledgeMastery.LEARNING,
                                ),
                                notes = notesUpdated,
                            )
                        }
                        onConfirm(result)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    TablerIcons.Check,
                    contentDescription = "保存课程",
                    tint = if (canSave) Color.White else tokens.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Name / Background Color / Credit / Remark
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg),
            ) {
                SheetInputRow(name, { name = it }, "请填写课程名称", tokens)
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showColorPicker = !showColorPicker }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("课程背景色", fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(pastelFor(colorIndex).dot),
                        )
                        Text(if (showColorPicker) "收起" else "▾", fontSize = 12.sp, color = tokens.textTertiary)
                    }
                }
                AnimatedVisibility(visible = showColorPicker) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        COURSE_PASTELS.forEachIndexed { idx, p ->
                            val selected = idx == colorIndex
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(p.dot)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) tokens.textPrimary else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { colorIndex = idx },
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                SheetInputRow(credit, { credit = it }, "学分", tokens)
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                SheetInputRow(remark, { remark = it }, "备注", tokens)
            }

            // Section header: 时间段 1
            Text(
                "时间段 1",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )

            // Card 2: Time / Weeks / Room / Teacher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("课程时间", fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                        Text(
                            "${WEEKDAYS.getOrElse(day - 1) { "周一" }} 第 ${slotPair.first}-${slotPair.second} 节",
                            fontSize = 13.sp,
                            color = tokens.textSecondary,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WEEKDAYS.forEachIndexed { idx, label ->
                            val d = idx + 1
                            val active = day == d
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DesignRadii.pill))
                                    .background(if (active) pastelFor(colorIndex).dot else sheetBg)
                                    .clickable { day = d }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    color = if (active) Color.White else tokens.textSecondary,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SLOT_PAIR_OPTIONS.forEach { pair ->
                            val active = slotPair == pair
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DesignRadii.pill))
                                    .background(if (active) pastelFor(colorIndex).dot else sheetBg)
                                    .clickable { slotPair = pair }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    "第${pair.first}-${pair.second}节",
                                    fontSize = 12.sp,
                                    color = if (active) Color.White else tokens.textSecondary,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                SheetInputRow(weekRange, { weekRange = it }, "课程周数（如 第 1 - 20 周）", tokens)
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                SheetInputRow(room, { room = it }, "上课教室", tokens)
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(hairline))
                SheetInputRow(teacher, { teacher = it }, "任课教师", tokens)
            }
        }
    }
}

@Composable
private fun SheetInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tokens: DesignColorTokens,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 14.5.sp, color = tokens.textTertiary)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.5.sp, color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
