package com.classagent.app.ui

import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.KnowledgeMastery
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.classagent.app.data.CourseScheduleItem
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.PrismalGlassToggle
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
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

private data class RenderedScheduleBlock(
    val course: CourseHub,
    val day: Int,
    val startSlot: Int,
    val endSlot: Int,
    val room: String,
    val timeRange: String,
)

private data class PastelCourseStyle(
    val lightBg: Color,
    val lightFg: Color,
    val darkBg: Color,
    val darkFg: Color,
    val dot: Color,
)

// Exact 8 soft pastel palettes sampled directly from the user's reference timetable screenshot
private val COURSE_PASTELS = listOf(
    PastelCourseStyle(Color(0xFFFDF5F3), Color(0xFF965249), Color(0xFF332320), Color(0xFFF5B7AD), Color(0xFFC86454)), // Coral
    PastelCourseStyle(Color(0xFFF7F6FC), Color(0xFF635E94), Color(0xFF232238), Color(0xFFC8C5F5), Color(0xFF6B65A8)), // Indigo
    PastelCourseStyle(Color(0xFFFBF3E9), Color(0xFFAB6331), Color(0xFF36281B), Color(0xFFF3C699), Color(0xFFC4753B)), // Amber
    PastelCourseStyle(Color(0xFFEEF7FD), Color(0xFF2C6C90), Color(0xFF1A2D39), Color(0xFF9AD0F0), Color(0xFF3583B0)), // Sky Blue
    PastelCourseStyle(Color(0xFFEDF7EA), Color(0xFF466D3E), Color(0xFF1D301D), Color(0xFFA2D89A), Color(0xFF4E8A44)), // Mint
    PastelCourseStyle(Color(0xFFF5F9FA), Color(0xFF5A918E), Color(0xFF1B2E2F), Color(0xFF9CD6D3), Color(0xFF5A918E)), // Slate Teal
    PastelCourseStyle(Color(0xFFF5FAF6), Color(0xFF567A52), Color(0xFF1F2E21), Color(0xFFA8D2A4), Color(0xFF688F63)), // Sage
    PastelCourseStyle(Color(0xFFFCF2F3), Color(0xFF8B1128), Color(0xFF341C22), Color(0xFFF2A6B5), Color(0xFFB82942)), // Rose
)

private fun pastelFor(index: Int): PastelCourseStyle =
    COURSE_PASTELS[((index % COURSE_PASTELS.size) + COURSE_PASTELS.size) % COURSE_PASTELS.size]

private fun timeRangeForSlots(startSlot: Int, endSlot: Int): String {
    val s = PERIOD_SLOTS.firstOrNull { it.slot == startSlot }?.start ?: "08:20"
    val e = PERIOD_SLOTS.firstOrNull { it.slot == endSlot }?.end ?: "09:55"
    return "$s-$e"
}

private fun slotPairFor(slot: Int): Pair<Int, Int> = when (slot) {
    1, 2 -> 1 to 2
    3, 4 -> 3 to 4
    5, 6 -> 5 to 6
    7, 8 -> 7 to 8
    else -> 9 to 10
}

private fun nextSlotPairFor(nowMinutes: Int): Pair<Int, Int> {
    for (pair in SLOT_PAIR_OPTIONS) {
        val start = PERIOD_SLOTS.firstOrNull { it.slot == pair.first }?.start ?: continue
        val startMin = parseTimeRangeMinutes("$start-23:59")?.first ?: continue
        if (startMin > nowMinutes) return pair
    }
    return SLOT_PAIR_OPTIONS.first()
}

private fun String.cleanScheduleMeta(): String? {
    val trimmed = trim()
    return if (trimmed.isBlank() || trimmed == "待补充" || trimmed == "教室待定" || trimmed == "任课教师" || trimmed == "待定") null else trimmed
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
 * Upgraded Schedule Tab (Tab 1: 课程表) audited against design-agent.md:
 * - Smart 5/7-column view (defaults to Mon–Fri when weekends are empty -> +40% wider readable blocks)
 * - Compact top header + 1-line "正在上课/下节课程" strip (zero 64dp dead top void)
 * - Multi-session weekly blocks (`extraSlots`), clickable empty cells to quick-add courses
 * - 44dp touch targets, `BackHandler` on sheets, visible form labels, Delete course, semantic tokens
 */
@Composable
fun ScheduleTabView(
    courseHubs: List<CourseHub>,
    importedCourses: List<CourseScheduleItem>,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onImportIcs: () -> Unit,
    onOpenCourse: (CourseHub) -> Unit,
    onStartCourseRecording: (CourseHub) -> Unit = {},
    onUpdateCourse: (CourseHub) -> Unit = {},
    onEditConflict: () -> Unit = {},
    onSaveCourse: (CourseHub) -> Unit = {},
    onDeleteCourse: (String) -> Unit = {},
    onModalSheetVisibleChanged: (Boolean) -> Unit = {},
) {
    var todayDay by remember { mutableIntStateOf(currentDayIndex1Based()) }
    var nowMinutes by remember { mutableIntStateOf(currentMinutesOfDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            todayDay = currentDayIndex1Based()
            nowMinutes = currentMinutesOfDay()
        }
    }
    var currentWeek by remember { mutableIntStateOf(16) }
    val weekDates = remember(currentWeek) { weekDatesForOffset(currentWeek - 16) }

    // Flatten primary + extra weekly slots into merged renderable blocks
    val allBlocks = remember(courseHubs.toList()) {
        buildList {
            courseHubs.forEach { c ->
                if (c.scheduleEnabled) add(RenderedScheduleBlock(c, c.scheduleDay, c.startSlot, c.endSlot, c.room, c.timeRange))
                c.extraSlots.forEach { ex ->
                    add(
                        RenderedScheduleBlock(
                            course = c,
                            day = ex.day,
                            startSlot = ex.startSlot,
                            endSlot = ex.endSlot,
                            room = ex.room.ifBlank { c.room },
                            timeRange = timeRangeForSlots(ex.startSlot, ex.endSlot),
                        ),
                    )
                }
            }
        }
    }

    val hasWeekendClass = remember(allBlocks) { allBlocks.any { it.day >= 6 } }
    var showWeekend by remember(hasWeekendClass) { mutableStateOf(hasWeekendClass) }
    val dayCount = if (showWeekend) 7 else 5

    val ongoingBlock = remember(allBlocks, todayDay, nowMinutes, currentWeek) {
        if (currentWeek != 16) null
        else allBlocks.firstOrNull { b ->
            if (b.day != todayDay) return@firstOrNull false
            val r = parseTimeRangeMinutes(b.timeRange) ?: return@firstOrNull false
            nowMinutes in r.first..r.second
        }
    }
    val nextBlock = remember(allBlocks, todayDay, nowMinutes, ongoingBlock) {
        if (ongoingBlock != null) null
        else {
            allBlocks
                .filter { b ->
                    val r = parseTimeRangeMinutes(b.timeRange)
                    b.day == todayDay && r != null && r.first > nowMinutes
                }
                .minByOrNull { parseTimeRangeMinutes(it.timeRange)?.first ?: Int.MAX_VALUE }
                ?: allBlocks.minWithOrNull(compareBy({ it.day }, { it.startSlot }))
        }
    }

    var detailCourseId by remember { mutableStateOf<String?>(null) }
    val detailCourse = courseHubs.firstOrNull { it.id == detailCourseId }
    var editingCourse by remember { mutableStateOf<CourseHub?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var prefillDay by remember { mutableIntStateOf(5) }
    var prefillSlotPair by remember { mutableStateOf(1 to 2) }

    LaunchedEffect(showAddSheet, detailCourseId) {
        onModalSheetVisibleChanged(showAddSheet || detailCourseId != null)
    }

    BackHandler(enabled = showAddSheet) {
        showAddSheet = false
        editingCourse = null
    }
    BackHandler(enabled = !showAddSheet && detailCourse != null) {
        detailCourseId = null
    }

    val outerBg = if (darkTheme) tokens.pageBackdrop else Color(0xFFF2F3F5)
    val sheetBg = if (darkTheme) tokens.surface else tokens.background
    val gridLine = if (darkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFFE5E7EB)
    val glassTint = if (darkTheme) Color(0xFF363739) else Color.White
    val glassAlpha = if (darkTheme) 0.72f else 0.74f
    val rowHeight = 64.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(outerBg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // Compact Top Bar with breathing room
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPadding + 4.dp, bottom = 10.dp, start = 16.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "2026学年第一学期",
                            fontSize = MaterialTheme.typography.titleMedium.fontSize,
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
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "第${currentWeek}周 ▾",
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Compact 5/7 column toggle pill (neutral Liquid Glass; text color shows active state)
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { showWeekend = !showWeekend },
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = glassTint,
                    tintAlpha = glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .defaultMinSize(minWidth = DesignTouchTargets.minTouch)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (showWeekend) "7天" else "5天",
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showWeekend) tokens.accent else tokens.textPrimary,
                        )
                    }
                }

                // 44dp Liquid Glass '+' button (defaults to today + next upcoming slot)
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = {
                        editingCourse = null
                        prefillDay = todayDay
                        prefillSlotPair = nextSlotPairFor(nowMinutes)
                        showAddSheet = true
                    },
                    modifier = Modifier.size(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = glassTint,
                    tintAlpha = glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(TablerIcons.Plus, contentDescription = "添加课程", tint = tokens.textPrimary, modifier = Modifier.size(19.dp))
                    }
                }

                // 44dp Liquid Glass '.ics' import button (unified with Tab 0 search button)
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { onImportIcs() },
                    modifier = Modifier.size(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = glassTint,
                    tintAlpha = glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(TablerIcons.Paperclip, contentDescription = "导入课表", tint = tokens.textPrimary, modifier = Modifier.size(17.dp))
                    }
                }
            }

            // Compact 1-line "正在上课 / 下节课程" Liquid Glass status strip
            val bannerBlock = ongoingBlock ?: nextBlock
            if (bannerBlock != null) {
                val isLive = ongoingBlock != null
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { detailCourseId = bannerBlock.course.id },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    shape = { PrismalRoundedRectangle(20.dp) },
                    blurRadius = 10.dp,
                    tint = if (isLive) tokens.success else glassTint,
                    tintAlpha = if (isLive) 0.14f else glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isLive) tokens.success else pastelFor(bannerBlock.course.colorIndex).dot),
                        )
                        Text(
                            text = buildString {
                                append(if (isLive) "上课中 · " else "下节 · ")
                                append("《${bannerBlock.course.name}》 ")
                                append("${WEEKDAYS.getOrElse(bannerBlock.day - 1) { "周一" }} ${bannerBlock.timeRange}")
                                bannerBlock.room.cleanScheduleMeta()?.let { append(" · $it") }
                            },
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(if (isLive) tokens.success else tokens.accent)
                                .clickable { onStartCourseRecording(bannerBlock.course) }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        ) {
                            Text(
                                if (isLive) "本课录音" else "录音",
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isLive) Color.White else tokens.onAccent,
                            )
                        }
                    }
                }
            }

            // Main rounded timetable sheet (5 columns default, 7 columns when weekend toggled)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(sheetBg),
            ) {
                // Weekday + MM/dd header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 8.dp, start = 4.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(42.dp))
                    (0 until dayCount).forEach { idx ->
                        val dayNum = idx + 1
                        val isToday = dayNum == todayDay && currentWeek == 16
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isToday) tokens.accent.copy(alpha = if (darkTheme) 0.22f else 0.12f) else Color.Transparent)
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = WEEKDAYS[idx],
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isToday) tokens.accent else tokens.textPrimary,
                            )
                            Text(
                                text = weekDates[idx],
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                color = if (isToday) tokens.accent else tokens.textSecondary,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(gridLine))

                // Scrollable 10-period grid with clickable empty cells + merged blocks
                val totalGridHeight = rowHeight * PERIOD_SLOTS.size
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 4.dp, end = 6.dp, bottom = bottomPadding),
                ) {
                    // Left time gutter (1..10)
                    Column(modifier = Modifier.width(42.dp)) {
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
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = p.start,
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                    color = tokens.textSecondary,
                                    lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                )
                                Text(
                                    text = p.end,
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                    color = tokens.textSecondary,
                                    lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                )
                            }
                        }
                    }

                    // Grid columns with clickable empty cells + merged course block overlay
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(totalGridHeight),
                    ) {
                        // Empty clickable cells
                        Column(modifier = Modifier.fillMaxSize()) {
                            PERIOD_SLOTS.forEach { p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(rowHeight),
                                ) {
                                    (1..dayCount).forEach { dayNum ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .border(0.5.dp, gridLine)
                                                .clickable {
                                                    editingCourse = null
                                                    prefillDay = dayNum
                                                    prefillSlotPair = slotPairFor(p.slot)
                                                    showAddSheet = true
                                                },
                                        )
                                    }
                                }
                            }
                        }

                        // Merged course blocks overlay
                        Row(modifier = Modifier.fillMaxSize()) {
                            (1..dayCount).forEach { dayNum ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                ) {
                                    allBlocks
                                        .filter { it.day == dayNum }
                                        .forEach { block ->
                                            val course = block.course
                                            val style = pastelFor(course.colorIndex)
                                            val bg = if (darkTheme) style.darkBg else style.lightBg
                                            val fg = if (darkTheme) style.darkFg else style.lightFg
                                            val startIdx = (block.startSlot - 1).coerceIn(0, PERIOD_SLOTS.lastIndex)
                                            val span = (block.endSlot - block.startSlot + 1).coerceAtLeast(1)
                                            val range = parseTimeRangeMinutes(block.timeRange)
                                            val isLive = dayNum == todayDay && currentWeek == 16 &&
                                                range != null && nowMinutes in range.first..range.second

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    .offset(y = rowHeight * startIdx)
                                                    .height(rowHeight * span - 4.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(bg)
                                                    .then(
                                                        if (isLive) Modifier.border(1.4.dp, style.dot, RoundedCornerShape(10.dp))
                                                        else Modifier,
                                                    )
                                                    .clickable { detailCourseId = course.id }
                                                    .padding(horizontal = 5.dp, vertical = 6.dp),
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
                                                                .padding(horizontal = 4.dp, vertical = 1.dp),
                                                        ) {
                                                            Text(
                                                                "上课中",
                                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color.White,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = course.name,
                                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                        fontWeight = FontWeight.Bold,
                                                        color = fg,
                                                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    block.room.cleanScheduleMeta()?.let { cleanRoom ->
                                                        Text(
                                                            text = cleanRoom,
                                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                            color = fg,
                                                            lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    course.teacher.cleanScheduleMeta()?.let { cleanTeacher ->
                                                        if (span >= 2) {
                                                            Text(
                                                                text = cleanTeacher,
                                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                                color = fg,
                                                                lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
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
        }

        // Course Detail Bottom Sheet (课程详情)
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
                    backdrop = backdrop,
                    chromatic = chromatic,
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
                        courseHubs.editLatest(course.id) { it.copy(autoStudyMode = enabled) }?.let(onUpdateCourse)
                    },
                )
            }
        }

        // Add / Edit Course Full-Height Sheet (TabBar hidden by parent while open)
        AnimatedVisibility(
            visible = showAddSheet,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            AddOrEditCourseSheet(
                existing = editingCourse,
                initialDay = prefillDay,
                initialSlotPair = prefillSlotPair,
                backdrop = backdrop,
                chromatic = chromatic,
                tokens = tokens,
                darkTheme = darkTheme,
                topPadding = topPadding,
                onCancel = {
                    showAddSheet = false
                    editingCourse = null
                },
                onConfirm = { saved ->
                    val before = editingCourse
                    val merged = if (before == null) saved else courseHubs.mergeScheduleEdit(before, saved)
                    if (merged == null) onEditConflict() else onSaveCourse(merged)
                    showAddSheet = false
                    editingCourse = null
                },
                onDelete = { courseId ->
                    onDeleteCourse(courseId)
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
    backdrop: PrismalBackdrop,
    chromatic: Float,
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
    val sheetBg = tokens.pageBackdrop
    val cardBg = if (darkTheme) tokens.surfaceElevated else tokens.background
    val glassTint = if (darkTheme) Color(0xFF363739) else Color.White
    val glassAlpha = if (darkTheme) 0.72f else 0.76f
    var freq by remember(course.id) { mutableStateOf("每次") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(sheetBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .navigationBarsPadding()
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("课程详情", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            // 44dp Liquid Glass close button
            PrismalGlassSurface(
                backdrop = backdrop,
                onClick = onClose,
                modifier = Modifier.size(DesignTouchTargets.minTouch),
                shape = { PrismalRoundedRectangle(22.dp) },
                blurRadius = 10.dp,
                tint = glassTint,
                tintAlpha = glassAlpha,
                chromaticAberration = chromatic,
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(TablerIcons.X, contentDescription = "关闭", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(style.dot),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(course.name.take(1), fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Text(
                            course.name,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PrismalGlassSurface(
                        backdrop = backdrop,
                        onClick = onEdit,
                        modifier = Modifier.height(34.dp),
                        shape = { PrismalRoundedRectangle(17.dp) },
                        blurRadius = 10.dp,
                        tint = glassTint,
                        tintAlpha = glassAlpha,
                        chromaticAberration = chromatic,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("编辑", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.accent)
                        }
                    }
                }

                val dayLabel = WEEKDAYS.getOrElse(course.scheduleDay - 1) { "周一" }
                val extraSummary = course.extraSlots.joinToString("；") {
                    "${WEEKDAYS.getOrElse(it.day - 1) { "周一" }} ${it.startSlot}-${it.endSlot}节"
                }
                Text(
                    "$dayLabel 第 ${course.startSlot}-${course.endSlot} 节 (${course.timeRange})" +
                        if (extraSummary.isNotBlank()) " · 另：$extraSummary" else "",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = tokens.textSecondary,
                )
                Text(course.weekRange, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                course.room.cleanScheduleMeta()?.let { cleanRoom ->
                    Text("教室：$cleanRoom", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                }
                course.teacher.cleanScheduleMeta()?.let { cleanTeacher ->
                    Text("教师：$cleanTeacher", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrismalGlassSurface(
                        backdrop = backdrop,
                        onClick = onOpenCourse,
                        modifier = Modifier
                            .weight(1f)
                            .height(DesignTouchTargets.minTouch),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        blurRadius = 10.dp,
                        tint = glassTint,
                        tintAlpha = glassAlpha,
                        chromaticAberration = chromatic,
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("进入课程主页", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        }
                    }
                    PrismalGlassSurface(
                        backdrop = backdrop,
                        onClick = onRecord,
                        modifier = Modifier
                            .weight(1f)
                            .height(DesignTouchTargets.minTouch),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        blurRadius = 10.dp,
                        tint = tokens.accent,
                        tintAlpha = 0.90f,
                        chromaticAberration = chromatic,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(TablerIcons.Microphone, contentDescription = null, tint = tokens.onAccent, modifier = Modifier.size(14.dp))
                            Text("本课录音", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.onAccent)
                        }
                    }
                }
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("关联学习模式", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    PrismalGlassToggle(
                        selected = { course.autoStudyMode },
                        onSelect = onToggleAutoStudy,
                        backdrop = backdrop,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { freq = if (freq == "每次") "仅复习周" else if (freq == "仅复习周") "考前提醒" else "每次" }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("关联频率", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                    Text("$freq ▾", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun AddOrEditCourseSheet(
    existing: CourseHub?,
    initialDay: Int,
    initialSlotPair: Pair<Int, Int>,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    onCancel: () -> Unit,
    onConfirm: (CourseHub) -> Unit,
    onDelete: (String) -> Unit,
) {
    val sheetBg = tokens.pageBackdrop
    val cardBg = if (darkTheme) tokens.surfaceElevated else tokens.background
    val glassTint = if (darkTheme) Color(0xFF363739) else Color.White
    val glassAlpha = if (darkTheme) 0.72f else 0.76f

    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var colorIndex by remember(existing) { mutableIntStateOf(existing?.colorIndex ?: 0) }
    var credit by remember(existing) { mutableStateOf(existing?.credit ?: "") }
    var remark by remember(existing) { mutableStateOf("") }
    var day by remember(existing, initialDay) { mutableIntStateOf(existing?.scheduleDay ?: initialDay) }
    var slotPair by remember(existing, initialSlotPair) {
        mutableStateOf(if (existing != null) (existing.startSlot to existing.endSlot) else initialSlotPair)
    }
    var weekRange by remember(existing) { mutableStateOf(existing?.weekRange ?: "第 1 - 20 周") }
    var room by remember(existing) { mutableStateOf(existing?.room ?: "") }
    var teacher by remember(existing) { mutableStateOf(existing?.teacher ?: "") }
    var showColorPicker by remember { mutableStateOf(false) }

    val canSave = name.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(sheetBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {},
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(top = topPadding),
        ) {
            // Header: 44dp Liquid Glass X  添加课程/编辑课程  44dp Liquid Glass ✓
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = onCancel,
                    modifier = Modifier.size(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = glassTint,
                    tintAlpha = glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(TablerIcons.X, contentDescription = "取消", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = if (existing == null) "添加课程" else "编辑课程",
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = {
                        if (canSave) {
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
                                    teacher = teacher.trim(),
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
                        }
                    },
                    modifier = Modifier.size(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (canSave) tokens.accent else glassTint,
                    tintAlpha = if (canSave) 0.90f else glassAlpha,
                    chromaticAberration = chromatic,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            TablerIcons.Check,
                            contentDescription = "保存课程",
                            tint = if (canSave) tokens.onAccent else tokens.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Card 1 with visible labels on every field
                ContentSurfaceCard(
                    tokens = tokens,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SheetInputRow("课程名称", name, { name = it }, "请填写课程名称", tokens)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showColorPicker = !showColorPicker }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("课程颜色", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Medium, color = tokens.textSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(pastelFor(colorIndex).dot),
                                )
                                Text(if (showColorPicker) "收起" else "▾", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textSecondary)
                            }
                        }
                        AnimatedVisibility(visible = showColorPicker) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                COURSE_PASTELS.forEachIndexed { idx, p ->
                                    val selected = idx == colorIndex
                                    // 44dp touch target per swatch
                                    Box(
                                        modifier = Modifier
                                            .size(DesignTouchTargets.minTouch)
                                            .clickable { colorIndex = idx },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(p.dot)
                                                .border(
                                                    width = if (selected) 2.5.dp else 0.dp,
                                                    color = if (selected) tokens.textPrimary else Color.Transparent,
                                                    shape = CircleShape,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        SheetInputRow("学分", credit, { credit = it }, "如：3.0 学分", tokens)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        SheetInputRow("备注", remark, { remark = it }, "选填，将存为课程笔记", tokens)
                    }
                }

                Text(
                    "时间段 1",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )

                ContentSurfaceCard(
                    tokens = tokens,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                Text("课程时间", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Medium, color = tokens.textSecondary)
                                Text(
                                    "${WEEKDAYS.getOrElse(day - 1) { "周一" }} 第 ${slotPair.first}-${slotPair.second} 节",
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary,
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
                                            .background(if (active) tokens.accent else tokens.surfaceElevated)
                                            .clickable { day = d }
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            label,
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = if (active) tokens.onAccent else tokens.textSecondary,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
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
                                            .background(if (active) tokens.accent else tokens.surfaceElevated)
                                            .clickable { slotPair = pair }
                                            .padding(horizontal = 11.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            "第${pair.first}-${pair.second}节",
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = if (active) tokens.onAccent else tokens.textSecondary,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        SheetInputRow("课程周数", weekRange, { weekRange = it }, "如：第 1 - 20 周", tokens)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        SheetInputRow("上课教室", room, { room = it }, "如：教二 304", tokens)
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.6.dp).background(tokens.border))
                        SheetInputRow("任课教师", teacher, { teacher = it }, "如：李教授", tokens)
                    }
                }

                // Destructive delete action when editing existing course
                if (existing != null) {
                    ContentSurfaceCard(
                        tokens = tokens,
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        onClick = { onDelete(existing.id) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("删除此课程", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tokens: DesignColorTokens,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            fontWeight = FontWeight.Medium,
            color = tokens.textSecondary,
            modifier = Modifier.width(68.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, fontSize = MaterialTheme.typography.bodyLarge.fontSize, color = tokens.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = MaterialTheme.typography.bodyLarge.fontSize, color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
