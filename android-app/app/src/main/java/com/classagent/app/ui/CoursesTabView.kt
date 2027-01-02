package com.classagent.app.ui

import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseKnowledgePoint
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.WrongQuestionItem
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle

private val COURSE_WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/**
 * Upgraded Tab 2: 课程 (evolves the former 课堂档案 into a multi-course learning hub).
 * List view -> tap any course -> rich Course Detail Hub with:
 *   1. 进度 (学到哪里 + chapter checklist)
 *   2. 待办 (per-course tasks, add/toggle/delete)
 *   3. 知识点 (mastery filter, cycle status, AI 拆解, add)
 *   4. 思维导图 (interactive expandable/collapsible tree)
 *   5. 档案与笔记 (linked recording archives + quick notes + AI quiz/feynman)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoursesTabView(
    courseHubs: List<CourseHub>,
    selectedCourseId: String?,
    onSelectCourse: (String?) -> Unit,
    onUpdateCourse: (CourseHub) -> Unit,
    onAddCourse: (name: String, teacher: String, room: String, day: Int) -> Unit,
    archives: List<ClassArchiveItem>,
    wrongQuestions: List<WrongQuestionItem>,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onRetryWrongQuestions: () -> Unit,
    onGenerateWeeklyReport: () -> Unit,
    onAskAi: (prompt: String, feynman: Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    val selectedCourse = courseHubs.firstOrNull { it.id == selectedCourseId }

    if (selectedCourse != null) {
        BackHandler(enabled = true) { onSelectCourse(null) }
        CourseDetailView(
            course = selectedCourse,
            archives = archives.filter {
                if (it.courseId != null) it.courseId == selectedCourse.id
                else it.courseName.equals(selectedCourse.name, ignoreCase = true)
            },
            onBack = { onSelectCourse(null) },
            onEdit = { edit -> courseHubs.editLatest(selectedCourse.id, edit)?.let(onUpdateCourse) },
            onOpenArchive = onOpenArchive,
            onAskAi = onAskAi,
            backdrop = backdrop,
            chromatic = chromatic,
            tokens = tokens,
            darkTheme = darkTheme,
            topPadding = topPadding,
            bottomPadding = bottomPadding,
        )
        return
    }

    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newTeacher by remember { mutableStateOf("") }
    var newRoom by remember { mutableStateOf("") }
    var newDay by remember { mutableIntStateOf(1) }

    val totalPendingTodos = courseHubs.sumOf { it.pendingTodoCount }
    val totalWeakPoints = courseHubs.sumOf { it.weakPointCount }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + Add course button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("课程", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        "${courseHubs.size} 门在修 · $totalPendingTodos 项待办 · $totalWeakPoints 个待巩固知识点",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = tokens.textSecondary,
                    )
                }
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { showAddForm = !showAddForm },
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (showAddForm || courseHubs.isEmpty()) (if (darkTheme) Color(0xFF363739) else Color.White) else tokens.accent,
                    tintAlpha = if (showAddForm || courseHubs.isEmpty()) 0.78f else 0.90f,
                    chromaticAberration = chromatic,
                ) {
                    Row(
                        modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (showAddForm) TablerIcons.X else TablerIcons.Plus,
                            contentDescription = "新建课程",
                            tint = if (showAddForm || courseHubs.isEmpty()) tokens.textPrimary else tokens.onAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            if (showAddForm) "收起" else "新建课程",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showAddForm || courseHubs.isEmpty()) tokens.textPrimary else tokens.onAccent,
                        )
                    }
                }
            }

            // Inline Add Course Card (zero native Android popup)
            AnimatedVisibility(visible = showAddForm) {
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("添加新课程", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        StyledInlineInput(newName, { newName = it }, "课程名称", tokens)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                StyledInlineInput(newTeacher, { newTeacher = it }, "任课教师", tokens)
                            }
                            Box(Modifier.weight(1f)) {
                                StyledInlineInput(newRoom, { newRoom = it }, "教室", tokens)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            COURSE_WEEKDAYS.forEachIndexed { idx, label ->
                                val dayNum = idx + 1
                                val active = newDay == dayNum
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignRadii.pill))
                                        .background(if (active) tokens.accent else tokens.surfaceElevated)
                                        .clickable { newDay = dayNum }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignRadii.control))
                                .background(if (newName.isNotBlank()) tokens.accent else tokens.surfaceElevated)
                                .clickable(enabled = newName.isNotBlank()) {
                                    onAddCourse(newName.trim(), newTeacher.trim(), newRoom.trim(), newDay)
                                    newName = ""
                                    newTeacher = ""
                                    newRoom = ""
                                    showAddForm = false
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "创建并加入课程列表",
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (newName.isNotBlank()) tokens.onAccent else tokens.textTertiary,
                            )
                        }
                    }
                }
            }

            // Quick Review Tools Strip (preserved from ArchivesTab)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ContentSurfaceCard(
                    tokens = tokens,
                    modifier = Modifier.weight(1f),
                    onClick = { onRetryWrongQuestions() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(TablerIcons.Book, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        Column {
                            Text("错题本重练", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Text("待重练 ${wrongQuestions.size} 道", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textSecondary)
                        }
                    }
                }
                ContentSurfaceCard(
                    tokens = tokens,
                    modifier = Modifier.weight(1f),
                    onClick = { onGenerateWeeklyReport() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(TablerIcons.ChartLine, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        Column {
                            Text("学习周报", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Text("一键生成复盘", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textSecondary)
                        }
                    }
                }
            }

            // Course Hub Cards
            Text(
                "在修课程",
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )

            if (courseHubs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(TablerIcons.Book, contentDescription = null, tint = tokens.textTertiary, modifier = Modifier.size(32.dp))
                    Text("暂无在修课程", style = MaterialTheme.typography.bodyLarge, color = tokens.textSecondary)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.accent)
                            .clickable { showAddForm = true }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            "新建课程",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.onAccent,
                        )
                    }
                }
            }

            courseHubs.forEach { course ->
                val relatedArchives = archives.count {
                    it.courseName.contains(course.name) || course.name.contains(it.courseName)
                }
                ContentSurfaceCard(
                    tokens = tokens,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectCourse(course.id) },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    course.name,
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                )
                                val metaParts = buildList {
                                    course.teacher.cleanMeta()?.let(::add)
                                    course.room.cleanMeta()?.let(::add)
                                    if (course.scheduleEnabled) {
                                        add("${COURSE_WEEKDAYS.getOrElse(course.scheduleDay - 1) { "周一" }} ${course.timeRange}")
                                    } else {
                                        add("原课次已撤销")
                                    }
                                }
                                Text(
                                    metaParts.joinToString(" · "),
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (course.examCountdown.isNotBlank()) {
                                MetaPill(course.examCountdown, tokens, highlight = false)
                            }
                        }

                        // Progress ("学到哪里")
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "学到：${course.currentChapterTitle}",
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${course.progressPercent}%",
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.accent,
                                )
                            }
                            CourseProgressBar(percent = course.progressPercent, tokens = tokens)
                        }

                        // Multi-feature stat pills
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MetaPill("待办 ${course.pendingTodoCount}", tokens, highlight = course.pendingTodoCount > 0)
                            MetaPill("知识点 ${course.knowledgePoints.size}", tokens, highlight = false)
                            if (course.weakPointCount > 0) {
                                MetaPill("待巩固 ${course.weakPointCount}", tokens, highlight = true)
                            }
                            MetaPill("导图节点 ${countMindMapNodes(course.mindMap)}", tokens, highlight = false)
                            if (relatedArchives > 0) {
                                MetaPill("录音 $relatedArchives 节", tokens, highlight = false)
                            }
                        }
                    }
                }
            }

            // Recent Classroom Recording Archives (preserved from former ArchivesTab)
            Text(
                "最近课堂录音档案",
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (archives.isEmpty()) {
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("暂无录音档案", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                    }
                }
            } else {
                archives.forEach { item ->
                    ContentSurfaceCard(
                        tokens = tokens,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenArchive(item) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.courseName, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.accent)
                                Text(item.topic, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                Text(
                                    "${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个时间轴标记",
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                    color = tokens.textSecondary,
                                )
                            }
                            if (item.hasPendingTodo) {
                                MetaPill("待办", tokens, highlight = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseDetailView(
    course: CourseHub,
    archives: List<ClassArchiveItem>,
    onBack: () -> Unit,
    onEdit: ((CourseHub) -> CourseHub) -> Unit,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onAskAi: (prompt: String, feynman: Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    // 0=进度, 1=待办, 2=知识点, 3=思维导图, 4=笔记
    var subTab by remember(course.id) { mutableIntStateOf(0) }
    val subTabs = remember { listOf("进度", "待办", "知识点", "思维导图", "笔记") }

    // Sub-tab local input states
    var todoDraft by remember { mutableStateOf("") }
    var todoDueDraft by remember { mutableStateOf("本周") }
    var showAddTodo by remember(course.id) { mutableStateOf(false) }
    var kpTitleDraft by remember { mutableStateOf("") }
    var kpSummaryDraft by remember { mutableStateOf("") }
    var kpFilter by remember { mutableStateOf<KnowledgeMastery?>(null) }
    var noteTitleDraft by remember { mutableStateOf("") }
    var noteContentDraft by remember { mutableStateOf("") }
    var notesSegment by remember(course.id) { mutableIntStateOf(0) }
    var showAddNote by remember(course.id) { mutableStateOf(false) }
    val collapsedNodes = remember(course.id) { mutableStateMapOf<String, Boolean>() }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Back bar + Ask AI (unified Liquid Glass chrome)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = onBack,
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (darkTheme) Color(0xFF363739) else Color.White,
                    tintAlpha = if (darkTheme) 0.72f else 0.74f,
                    chromaticAberration = chromatic,
                ) {
                    Box(
                        modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("← 返回课程", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    }
                }

                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { onAskAi("帮我梳理《${course.name}》当前学到的「${course.currentChapterTitle}」核心重点和易错点", false) },
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = tokens.accent,
                    tintAlpha = 0.90f,
                    chromaticAberration = chromatic,
                ) {
                    Row(
                        modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(TablerIcons.Sparkles, contentDescription = null, tint = tokens.onAccent, modifier = Modifier.size(15.dp))
                        Text("问小研", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.onAccent)
                    }
                }
            }

            // Hero Summary Card
            ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(course.name, fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            val detailMetaParts = buildList {
                                course.teacher.cleanMeta()?.let(::add)
                                course.room.cleanMeta()?.let(::add)
                                course.credit.cleanMeta()?.let(::add)
                            }
                            if (detailMetaParts.isNotEmpty()) {
                                Text(
                                    detailMetaParts.joinToString(" · "),
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    color = tokens.textSecondary,
                                )
                            }
                            Text(
                                if (course.scheduleEnabled) "${COURSE_WEEKDAYS.getOrElse(course.scheduleDay - 1) { "周一" }} ${course.timeRange} · ${course.semester}"
                                else "原课次已撤销 · ${course.semester}",
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                color = tokens.textTertiary,
                            )
                        }
                        if (course.examCountdown.isNotBlank()) {
                            MetaPill(course.examCountdown, tokens, highlight = true)
                        }
                    }

                    if (!course.scheduleEnabled) {
                        QuickAiChip("恢复原课次 · ${COURSE_WEEKDAYS.getOrElse(course.scheduleDay - 1) { "日期待定" }} ${course.timeRange}", tokens) {
                            onEdit { it.copy(scheduleEnabled = true) }
                        }
                    }
                    // Progress indicator
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "学到：${course.currentChapterTitle}",
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary,
                            )
                            Text(
                                "${course.progressPercent}% · ${course.chapters.count { it.completed }}/${course.chapters.size} 章",
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent,
                            )
                        }
                        CourseProgressBar(course.progressPercent, tokens)
                    }

                    // Quick AI study buttons
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickAiChip("随堂小测", tokens) {
                            onAskAi("请围绕《${course.name}》的「${course.currentChapterTitle}」出 3 道选择题考考我", false)
                        }
                        QuickAiChip("费曼自测", tokens) {
                            onAskAi("请用费曼教学法引导我复述《${course.name}》的「${course.currentChapterTitle}」", true)
                        }
                        QuickAiChip("复习薄弱点", tokens) {
                            val weak = course.knowledgePoints
                                .filter { it.mastery == KnowledgeMastery.WEAK || it.mastery == KnowledgeMastery.REVIEW }
                                .joinToString("、") { it.title }
                                .ifBlank { course.currentChapterTitle }
                            onAskAi("帮我重点复习《${course.name}》这些薄弱知识点：$weak", false)
                        }
                    }
                }
            }

            // Segmented Sub-Tab Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                subTabs.forEachIndexed { idx, label ->
                    val active = subTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(if (active) tokens.accent else tokens.surfaceElevated)
                            .border(0.6.dp, if (active) tokens.accent else tokens.border, RoundedCornerShape(DesignRadii.pill))
                            .clickable { subTab = idx }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = when (idx) {
                                1 -> "$label (${course.pendingTodoCount})"
                                2 -> "$label (${course.knowledgePoints.size})"
                                else -> label
                            },
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) tokens.onAccent else tokens.textPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }

            when (subTab) {
                // 1. 进度（学到哪里）
                0 -> {
                    ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("章节进度", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
                            course.chapters.forEach { ch ->
                                val isCurrent = !ch.completed && ch.id == course.chapters.firstOrNull { !it.completed }?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isCurrent) tokens.accent.copy(alpha = if (darkTheme) 0.18f else 0.10f)
                                            else Color.Transparent,
                                        )
                                        .clickable {
                                            onEdit { current ->
                                                current.copy(chapters = current.chapters.map {
                                                    if (it.id == ch.id) it.copy(completed = !it.completed) else it
                                                })
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (ch.completed) tokens.accent else Color.Transparent)
                                            .border(1.4.dp, if (ch.completed) tokens.accent else tokens.textTertiary, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (ch.completed) {
                                            Icon(TablerIcons.Check, contentDescription = null, tint = tokens.onAccent, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            ch.title,
                                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (ch.completed) tokens.textTertiary else tokens.textPrimary,
                                            textDecoration = if (ch.completed) TextDecoration.LineThrough else TextDecoration.None,
                                        )
                                        Text(
                                            if (isCurrent) "当前正在学习 · 约 ${ch.keyPointsCount} 个核心知识点" else "约 ${ch.keyPointsCount} 个知识点",
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = if (isCurrent) tokens.accent else tokens.textTertiary,
                                        )
                                    }
                                    if (isCurrent) {
                                        MetaPill("当前", tokens, highlight = true)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 待办（分组清单与圆角方形复选框样式）
                1 -> {
                    val pendingTodos = course.todos.filterNot { it.done }
                    val completedTodos = course.todos.filter { it.done }

                    // Section 1 header: • 追踪中  +
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(tokens.success),
                            )
                            Text(
                                "追踪中（${pendingTodos.size}）",
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.success,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(DesignTouchTargets.minTouch)
                                .clip(CircleShape)
                                .clickable { showAddTodo = !showAddTodo },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (showAddTodo) TablerIcons.X else TablerIcons.Plus,
                                contentDescription = "新增课程待办",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showAddTodo) {
                        ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("新增课程待办", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
                                StyledInlineInput(todoDraft, { todoDraft = it }, "例如：整理第三章习题证明过程", tokens)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) {
                                        StyledInlineInput(todoDueDraft, { todoDueDraft = it }, "截止时间", tokens)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = DesignTouchTargets.minTouch)
                                            .clip(RoundedCornerShape(DesignRadii.control))
                                            .background(if (todoDraft.isNotBlank()) tokens.accent else tokens.surfaceElevated)
                                            .clickable(enabled = todoDraft.isNotBlank()) {
                                                val newTodo = CourseTodoItem(
                                                    id = "todo-${System.currentTimeMillis()}",
                                                    title = todoDraft.trim(),
                                                    dueLabel = todoDueDraft.trim().ifBlank { "待定" },
                                                    done = false,
                                                    sourceHint = "手动添加",
                                                )
                                                onEdit { it.copy(todos = listOf(newTodo) + it.todos) }
                                                todoDraft = ""
                                                showAddTodo = false
                                            }
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "添加",
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (todoDraft.isNotBlank()) tokens.onAccent else tokens.textTertiary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (pendingTodos.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("当前没有待办，点右上角「+」添加。", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            pendingTodos.forEachIndexed { idx, todo ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, end = 0.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .border(1.6.dp, tokens.textTertiary, RoundedCornerShape(6.dp))
                                            .clickable {
                                                onEdit { current ->
                                                    current.copy(todos = current.todos.map {
                                                        if (it.id == todo.id) it.copy(done = true) else it
                                                    })
                                                }
                                            },
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            todo.title,
                                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                        )
                                        Text(
                                            "${todo.dueLabel} · ${todo.sourceHint}",
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            color = tokens.textSecondary,
                                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(DesignTouchTargets.minTouch)
                                            .clip(CircleShape)
                                            .clickable {
                                                onEdit { current -> current.copy(todos = current.todos.filterNot { it.id == todo.id }) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            TablerIcons.Trash,
                                            contentDescription = "删除待办",
                                            tint = tokens.textTertiary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                if (idx < pendingTodos.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 38.dp)
                                            .height(0.6.dp)
                                            .background(tokens.border),
                                    )
                                }
                            }
                        }
                    }

                    if (completedTodos.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent),
                            )
                            Text(
                                "已完成（${completedTodos.size}）",
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent,
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            completedTodos.forEachIndexed { idx, todo ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, end = 0.dp, top = 9.dp, bottom = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tokens.accent)
                                            .clickable {
                                                onEdit { current ->
                                                    current.copy(todos = current.todos.map {
                                                        if (it.id == todo.id) it.copy(done = false) else it
                                                    })
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(TablerIcons.Check, contentDescription = null, tint = tokens.onAccent, modifier = Modifier.size(14.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            todo.title,
                                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textTertiary,
                                            textDecoration = TextDecoration.LineThrough,
                                        )
                                        Text(
                                            "${todo.dueLabel} · ${todo.sourceHint}",
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = tokens.textTertiary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(DesignTouchTargets.minTouch)
                                            .clip(CircleShape)
                                            .clickable {
                                                onEdit { current -> current.copy(todos = current.todos.filterNot { it.id == todo.id }) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            TablerIcons.Trash,
                                            contentDescription = "删除待办",
                                            tint = tokens.textTertiary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                if (idx < completedTodos.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 38.dp)
                                            .height(0.6.dp)
                                            .background(tokens.border),
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. 知识点
                2 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChipPill("全部 (${course.knowledgePoints.size})", kpFilter == null, tokens) { kpFilter = null }
                        KnowledgeMastery.entries.forEach { m ->
                            val cnt = course.knowledgePoints.count { it.mastery == m }
                            FilterChipPill("${m.label} ($cnt)", kpFilter == m, tokens) { kpFilter = m }
                        }
                    }

                    val shownKps = remember(course.knowledgePoints, kpFilter) {
                        if (kpFilter == null) course.knowledgePoints else course.knowledgePoints.filter { it.mastery == kpFilter }
                    }
                    shownKps.forEach { kp ->
                        ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        kp.title,
                                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MasteryBadge(kp.mastery, tokens) {
                                        onEdit { current ->
                                            current.copy(knowledgePoints = current.knowledgePoints.map {
                                                if (it.id == kp.id) it.copy(mastery = it.mastery.next()) else it
                                            })
                                        }
                                    }
                                }
                                if (kp.summary.isNotBlank()) {
                                    Text(kp.summary, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary, lineHeight = MaterialTheme.typography.bodySmall.lineHeight)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = when (kp.importance) {
                                            3 -> "高频考点 · 点击右上标签切换掌握度"
                                            2 -> "重点 · 点击右上标签切换掌握度"
                                            else -> "了解 · 点击右上标签切换掌握度"
                                        },
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        color = tokens.textTertiary,
                                    )
                                    Text(
                                        "AI 拆解 →",
                                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                onAskAi("请详细拆解《${course.name}》里的知识点「${kp.title}」，并配一道例题", false)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Add new knowledge point
                    ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("添加知识点", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
                            StyledInlineInput(kpTitleDraft, { kpTitleDraft = it }, "知识点名称（如：B+ 树范围查询）", tokens)
                            StyledInlineInput(kpSummaryDraft, { kpSummaryDraft = it }, "一句话总结或公式（选填）", tokens)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = DesignTouchTargets.minTouch)
                                    .clip(RoundedCornerShape(DesignRadii.control))
                                    .background(if (kpTitleDraft.isNotBlank()) tokens.accent else tokens.surfaceElevated)
                                    .clickable(enabled = kpTitleDraft.isNotBlank()) {
                                        val added = CourseKnowledgePoint(
                                            id = "kp-${System.currentTimeMillis()}",
                                            title = kpTitleDraft.trim(),
                                            summary = kpSummaryDraft.trim(),
                                            mastery = KnowledgeMastery.LEARNING,
                                            importance = 2,
                                        )
                                        onEdit { it.copy(knowledgePoints = listOf(added) + it.knowledgePoints) }
                                        kpTitleDraft = ""
                                        kpSummaryDraft = ""
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "保存知识点",
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (kpTitleDraft.isNotBlank()) tokens.onAccent else tokens.textTertiary,
                                )
                            }
                        }
                    }
                }

                // 4. 思维导图（大纲树 + 可缩放拖拽画布 + 全部展开/收起 + 导出）
                3 -> {
                    val localCtx = LocalContext.current
                    var canvasMode by remember(course.id) { mutableStateOf(false) }
                    var mapScale by remember(course.id) { mutableFloatStateOf(0.68f) }
                    var mapOffset by remember(course.id) { mutableStateOf(Offset.Zero) }
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        mapScale = (mapScale * zoomChange).coerceIn(0.45f, 2.2f)
                        mapOffset += panChange
                    }
                    ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("课程思维导图", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                                    Text(
                                        if (canvasMode) "双指缩放 / 拖拽画布 · 点节点提问" else "点分支展开/收起 · 点节点提问",
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "导出",
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(DesignRadii.pill))
                                            .background(tokens.surfaceElevated)
                                            .clickable {
                                                val md = buildString {
                                                    fun dump(n: CourseMindMapNode, depth: Int) {
                                                        appendLine("${"  ".repeat(depth)}- ${n.title}（${n.mastery.label}）")
                                                        n.children.forEach { dump(it, depth + 1) }
                                                    }
                                                    dump(course.mindMap, 0)
                                                }
                                                AttachmentAndExportHelpers.shareMarkdown(localCtx, "${course.name} 思维导图", md)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                    Text(
                                        "对话生成",
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(DesignRadii.pill))
                                            .background(tokens.surfaceElevated)
                                            .clickable {
                                                onAskAi("请用层级结构画出《${course.name}》的知识思维导图", false)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilterChipPill("大纲树", !canvasMode, tokens) { canvasMode = false }
                                FilterChipPill("缩放画布", canvasMode, tokens) { canvasMode = true }
                                if (!canvasMode) {
                                    FilterChipPill("全部展开", false, tokens) { collapsedNodes.clear() }
                                    FilterChipPill("全部收起", false, tokens) {
                                        fun collapseAll(n: CourseMindMapNode) {
                                            if (n.children.isNotEmpty() && n.id != course.mindMap.id) {
                                                collapsedNodes[n.id] = true
                                            }
                                            n.children.forEach { collapseAll(it) }
                                        }
                                        collapseAll(course.mindMap)
                                    }
                                } else {
                                    FilterChipPill("重置视角", false, tokens) {
                                        mapScale = 0.68f
                                        mapOffset = Offset.Zero
                                    }
                                }
                            }

                            if (!canvasMode) {
                                MindMapTreeNodeView(
                                    node = course.mindMap,
                                    depth = 0,
                                    collapsedNodes = collapsedNodes,
                                    tokens = tokens,
                                    onToggle = { id -> collapsedNodes[id] = !(collapsedNodes[id] ?: false) },
                                    onAskNode = { title ->
                                        onAskAi("请结合《${course.name}》讲解思维导图节点「$title」", false)
                                    },
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(340.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clipToBounds()
                                        .background(if (darkTheme) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.025f))
                                        .border(0.6.dp, tokens.border, RoundedCornerShape(14.dp))
                                        .transformable(state = transformState)
                                        .padding(10.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .wrapContentSize(unbounded = true, align = Alignment.CenterStart)
                                            .graphicsLayer(
                                                scaleX = mapScale,
                                                scaleY = mapScale,
                                                translationX = mapOffset.x,
                                                translationY = mapOffset.y,
                                                transformOrigin = TransformOrigin(0f, 0.5f),
                                            ),
                                    ) {
                                        HorizontalMindMapNodeView(
                                            node = course.mindMap,
                                            tokens = tokens,
                                            onAskNode = { title ->
                                                onAskAi("请结合《${course.name}》讲解思维导图节点「$title」", false)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. 笔记与录音（"课程笔记 | 课堂录音" 双段胶囊切换）
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.background)
                            .border(0.8.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf("课程笔记 (${course.notes.size})", "课堂录音 (${archives.size})").forEachIndexed { idx, label ->
                            val active = notesSegment == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(DesignRadii.pill))
                                    .background(if (active) tokens.surface else Color.Transparent)
                                    .clickable { notesSegment = idx },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) tokens.textPrimary else tokens.textSecondary,
                                )
                            }
                        }
                    }

                    if (notesSegment == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("全部笔记", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Medium, color = tokens.textSecondary)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DesignRadii.pill))
                                    .clickable { showAddNote = !showAddNote }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    if (showAddNote) "收起" else "+ 新增笔记",
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accent,
                                )
                            }
                        }

                        AnimatedVisibility(visible = showAddNote) {
                            ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StyledInlineInput(noteTitleDraft, { noteTitleDraft = it }, "笔记标题", tokens)
                                    StyledInlineInput(noteContentDraft, { noteContentDraft = it }, "记录公式、口诀或老师补充内容", tokens)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = DesignTouchTargets.minTouch)
                                            .clip(RoundedCornerShape(DesignRadii.control))
                                            .background(if (noteTitleDraft.isNotBlank()) tokens.accent else tokens.surfaceElevated)
                                            .clickable(enabled = noteTitleDraft.isNotBlank()) {
                                                val added = CourseNoteItem(
                                                    id = "note-${System.currentTimeMillis()}",
                                                    title = noteTitleDraft.trim(),
                                                    content = noteContentDraft.trim(),
                                                    dateLabel = "刚刚",
                                                )
                                                onEdit { it.copy(notes = listOf(added) + it.notes) }
                                                noteTitleDraft = ""
                                                noteContentDraft = ""
                                                showAddNote = false
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "保存笔记",
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (noteTitleDraft.isNotBlank()) tokens.onAccent else tokens.textTertiary,
                                        )
                                    }
                                }
                            }
                        }

                        if (course.notes.isEmpty()) {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text("暂无课堂笔记，点右上角「+ 新增笔记」开始沉淀。", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                course.notes.forEachIndexed { idx, note ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(tokens.surfaceElevated)
                                                .border(0.6.dp, tokens.border, RoundedCornerShape(9.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "MD",
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.textSecondary,
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                note.title,
                                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                note.content,
                                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                                color = tokens.textSecondary,
                                                lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(note.dateLabel, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textTertiary)
                                        }
                                    }
                                    if (idx < course.notes.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 52.dp)
                                                .height(0.6.dp)
                                                .background(tokens.border),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        if (archives.isEmpty()) {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text("暂无关联该课程的录音档案。", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary)
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                archives.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenArchive(item) }
                                            .padding(horizontal = 4.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(tokens.accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                TablerIcons.Microphone,
                                                contentDescription = null,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(item.topic, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                            Text(
                                                "${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个标记",
                                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                                color = tokens.textSecondary,
                                            )
                                        }
                                        if (item.hasPendingTodo) {
                                            MetaPill("待办", tokens, highlight = true)
                                        }
                                    }
                                    if (idx < archives.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 52.dp)
                                                .height(0.6.dp)
                                                .background(tokens.border),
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

@Composable
private fun MindMapTreeNodeView(
    node: CourseMindMapNode,
    depth: Int,
    collapsedNodes: Map<String, Boolean>,
    tokens: DesignColorTokens,
    onToggle: (String) -> Unit,
    onAskNode: (String) -> Unit,
) {
    val isCollapsed = collapsedNodes[node.id] ?: false
    val hasChildren = node.children.isNotEmpty()
    val dotColor = masteryColor(node.mastery, tokens)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (depth * 18).dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (depth > 0) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(1.2.dp)
                        .background(tokens.border),
                )
                Spacer(Modifier.width(4.dp))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (depth == 0) tokens.accent.copy(alpha = 0.14f) else tokens.surfaceElevated)
                    .border(0.6.dp, tokens.border, RoundedCornerShape(10.dp))
                    .clickable {
                        if (hasChildren) onToggle(node.id) else onAskNode(node.title)
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = node.title,
                    fontSize = if (depth == 0) MaterialTheme.typography.bodyLarge.fontSize else MaterialTheme.typography.bodySmall.fontSize,
                    fontWeight = if (depth <= 1) FontWeight.SemiBold else FontWeight.Medium,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (hasChildren) {
                    Text(
                        text = if (isCollapsed) "+${node.children.size}" else "−",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textSecondary,
                    )
                } else {
                    Text(
                        text = "问",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.accent,
                        modifier = Modifier.clickable { onAskNode(node.title) },
                    )
                }
            }
        }
        if (hasChildren && !isCollapsed) {
            node.children.forEach { child ->
                MindMapTreeNodeView(
                    node = child,
                    depth = depth + 1,
                    collapsedNodes = collapsedNodes,
                    tokens = tokens,
                    onToggle = onToggle,
                    onAskNode = onAskNode,
                )
            }
        }
    }
}

@Composable
private fun CourseProgressBar(percent: Int, tokens: DesignColorTokens) {
    val clamped = (percent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(tokens.border.copy(alpha = 0.65f)),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(6.dp)
                    .clip(RoundedCornerShape(DesignRadii.pill))
                    .background(tokens.accent),
            )
        }
    }
}

@Composable
private fun MetaPill(text: String, tokens: DesignColorTokens, highlight: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(if (highlight) tokens.accent.copy(alpha = 0.14f) else tokens.surfaceElevated)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontWeight = FontWeight.Medium,
            color = if (highlight) tokens.accent else tokens.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, tokens: DesignColorTokens, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(if (selected) tokens.accent else tokens.surfaceElevated)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.onAccent else tokens.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickAiChip(label: String, tokens: DesignColorTokens, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(tokens.surfaceElevated)
            .border(0.6.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
    }
}

@Composable
private fun MasteryBadge(mastery: KnowledgeMastery, tokens: DesignColorTokens, onClick: () -> Unit) {
    val color = masteryColor(mastery, tokens)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(color.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(mastery.label, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun StyledInlineInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tokens: DesignColorTokens,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surfaceElevated)
            .border(0.6.dp, tokens.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun String.cleanMeta(): String? {
    val trimmed = trim()
    return if (trimmed.isBlank() || trimmed == "待补充" || trimmed == "教室待定" || trimmed == "任课教师" || trimmed == "待定") null else trimmed
}

private fun masteryColor(mastery: KnowledgeMastery, tokens: DesignColorTokens): Color = when (mastery) {
    KnowledgeMastery.MASTERED -> tokens.success
    KnowledgeMastery.LEARNING -> tokens.accent
    KnowledgeMastery.REVIEW -> tokens.warning
    KnowledgeMastery.WEAK -> tokens.danger
}

private fun countMindMapNodes(node: CourseMindMapNode): Int =
    1 + node.children.sumOf { countMindMapNodes(it) }

@Composable
private fun HorizontalMindMapNodeView(
    node: CourseMindMapNode,
    tokens: DesignColorTokens,
    onAskNode: (String) -> Unit,
) {
    val dotColor = masteryColor(node.mastery, tokens)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.surfaceElevated)
                .border(0.8.dp, dotColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable { onAskNode(node.title) }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                node.title,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
            )
        }
        if (node.children.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .height(1.2.dp)
                    .background(tokens.border),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                node.children.forEach { child ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height(1.2.dp)
                                .background(tokens.border),
                        )
                        HorizontalMindMapNodeView(child, tokens, onAskNode)
                    }
                }
            }
        }
    }
}
