package com.classagent.app.ui

import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.ReviewQueueItem
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.classagent.app.agent.trust.AutonomyLevel
import com.styropyr0.prismal.PrismalBackdrop

private enum class FeedCategory(val label: String) {
    IDEA("小研点子"),
    REVIEW("复习提醒"),
    FRONTIER("学科前沿"),
}

private data class LearningFeedItem(
    val id: String,
    val category: FeedCategory,
    val title: String,
    val body: String,
    val trustNote: String? = null,
    val timeAgo: String,
    val courseId: String? = null,
    val discussPrompt: String,
)

/**
 * Tab 4 — Personalized Learning Feed ("动态") using the OLED Dark & Clean Light design system.
 * Integrates:
 * 1. Ebbinghaus Spaced-Repetition Review Loop (1天 → 3天 → 7天) with retention metrics & check-off.
 * 2. Proactive Action Audit Log ("小研做了什么") with real one-tap Undo.
 * 3. Personalized proactive ideas & discipline frontier items.
 */
@Composable
fun FeedTabView(
    courseHubs: List<CourseHub>,
    wrongQuestionCount: Int,
    reviewQueue: List<ReviewQueueItem>,
    actionLogs: List<ActionLogItem>,
    autonomyLevel: AutonomyLevel = AutonomyLevel.STANDARD,
    agentPaused: Boolean = false,
    onChangeAutonomyLevel: (AutonomyLevel) -> Unit = {},
    onToggleAgentPaused: (Boolean) -> Unit = {},
    approvals: List<com.classagent.app.agent.runtime.StudyCommand>,
    onDecision: (String, Boolean) -> Unit,
    backendUrl: String,
    cloudOrigin: String,
    onCloudChange: (Boolean) -> Unit,
    onPracticeReviewItem: (ReviewQueueItem) -> Unit,
    onUndoActionLog: (logId: String) -> Unit,
    onDiscussInChat: (courseId: String?, prompt: String) -> Unit,
    onOpenCourse: (courseId: String) -> Unit,
    highlightLogId: String? = null,
    deepLinkCourseId: String? = null,
    deepLinkSignal: Int = 0,
    @Suppress("UNUSED_PARAMETER") backdrop: PrismalBackdrop,
    @Suppress("UNUSED_PARAMETER") chromatic: Float,
    tokens: DesignColorTokens,
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    // 0=全部, 1=遗忘曲线, 2=小研动作, 3=小研点子, 4=学科前沿
    var selectedFilter by remember { mutableIntStateOf(0) }
    val bookmarkedIds = remember { mutableStateMapOf<String, Boolean>() }
    var dismissedDeepLinkSignal by remember { mutableIntStateOf(-1) }
    LaunchedEffect(deepLinkSignal, highlightLogId) {
        if (deepLinkSignal > 0 && !highlightLogId.isNullOrBlank() && selectedFilter != 0 && selectedFilter != 2) {
            selectedFilter = 2
        }
    }
    val deepLinkCourse = remember(deepLinkSignal, deepLinkCourseId, courseHubs.toList()) {
        if (deepLinkSignal <= 0 || deepLinkCourseId.isNullOrBlank()) null
        else courseHubs.firstOrNull { it.id == deepLinkCourseId }
    }

    val (pendingCount, masteredCount, retentionPct) = LearningLoopEngine.computeRetentionStats(reviewQueue)

    val items = remember(courseHubs.toList(), wrongQuestionCount) {
        val list = mutableListOf<LearningFeedItem>()

        // Live review nudges from course weak points
        courseHubs.forEach { hub ->
            val weak = hub.knowledgePoints.firstOrNull { it.mastery == KnowledgeMastery.WEAK }
            if (weak != null) {
                list += LearningFeedItem(
                    id = "weak-${hub.id}-${weak.id}",
                    category = FeedCategory.REVIEW,
                    title = "《${hub.name}》薄弱点提醒：${weak.title}",
                    body = "${weak.summary.trim().trimEnd('。', '；', '.').ifBlank { "上节课标记了需重点巩固" }}。建议趁记忆曲线窗口做 5 分钟费曼自测 + 1 道针对性例题。",
                    timeAgo = "刚刚",
                    courseId = hub.id,
                    discussPrompt = "请针对《${hub.name}》的薄弱点「${weak.title}」带我快速回顾，并出 1 道巩固题",
                )
            }
        }

        // Proactive learning ideas with explicit trust cue (honest empty state when no courses yet)
        if (courseHubs.isNotEmpty()) {
            val firstCourse = courseHubs.first()
            list += LearningFeedItem(
                id = "idea-exam-sprint",
                category = FeedCategory.IDEA,
                title = "我可以帮你把近期重点课整理成考前速记清单",
                body = "自动汇总你在修的 ${courseHubs.size} 门课程待办、薄弱知识点与课堂录音标记，生成一页式复习清单与时间排期。",
                trustNote = "在写入你的笔记或日程前，我会先停下来等你点头确认，且每一步均可撤销。",
                timeAgo = "学习建议",
                courseId = firstCourse.id,
                discussPrompt = "帮我把目前在修课程的薄弱知识点和临近待办整理成一份本周考前速记清单",
            )
        } else {
            list += LearningFeedItem(
                id = "idea-first-step",
                category = FeedCategory.IDEA,
                title = "先导入课表或开始第一次课堂录音",
                body = "添加课程后，这里会按真实待办、薄弱知识点与到期复习生成提醒与复习建议。",
                timeAgo = "新手引导",
                discussPrompt = "帮我规划一下如何用好 Class Agent 整理第一周的课程和作业",
            )
        }

        // Study method references (plain user language, no technical jargon)
        list += LearningFeedItem(
            id = "news-rag-study",
            category = FeedCategory.FRONTIER,
            title = "关键词与语义结合查找课件",
            body = "同时匹配课程中的专业术语、公式与相近语义表达，查笔记和复习重点更准确。",
            timeAgo = "方法参考",
            discussPrompt = "怎么更快找到之前记在课程笔记里的重点内容？",
        )

        list += LearningFeedItem(
            id = "news-feynman-ai",
            category = FeedCategory.FRONTIER,
            title = "费曼教学法与主动回忆复习建议",
            body = "相较于反复被动浏览划重点，尝试用自己的话复述推导并接受追问，更容易提前暴露概念盲区与步骤遗漏。",
            timeAgo = "方法参考",
            discussPrompt = "我想用费曼教学法复习，你先挑一个我最薄弱的知识点让我讲给你听",
        )

        list
    }

    val filteredItems = remember(items, selectedFilter) {
        when (selectedFilter) {
            1, 2 -> emptyList()
            3 -> items.filter { it.category == FeedCategory.IDEA }
            4 -> items.filter { it.category == FeedCategory.FRONTIER }
            else -> items
        }
    }

    val showReviewSection = selectedFilter == 0 || selectedFilter == 1
    val showAuditSection = selectedFilter == 0 || selectedFilter == 2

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
            // Header + Trust Control Strip (One-tap Pause + 3-level Autonomy selector)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("动态", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        if (agentPaused) "已暂停自主行动 · 仅感知记录事件" else "自主模式：${autonomyLevel.shortLabel}",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = if (agentPaused) tokens.warning else tokens.textSecondary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.surface)
                            .border(0.8.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                            .clickable {
                                onDiscussInChat(null, "帮我定制我的每日学习动态，重点关注专业课程和学习兴趣")
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            TablerIcons.Plus,
                            contentDescription = "定制动态",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(if (agentPaused) tokens.warning.copy(alpha = 0.16f) else tokens.surface)
                            .border(
                                0.8.dp,
                                if (agentPaused) tokens.warning.copy(alpha = 0.55f) else tokens.border,
                                RoundedCornerShape(DesignRadii.pill),
                            )
                            .clickable { onToggleAgentPaused(!agentPaused) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            if (agentPaused) "恢复行动" else "一键暂停",
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (agentPaused) tokens.warning else tokens.textPrimary,
                        )
                    }
                }
            }

            if (deepLinkCourse != null && dismissedDeepLinkSignal != deepLinkSignal) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.accent.copy(alpha = 0.12f))
                        .border(0.8.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable {
                            dismissedDeepLinkSignal = deepLinkSignal
                            onOpenCourse(deepLinkCourse.id)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "来自提醒 · 打开《${deepLinkCourse.name}》",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "关闭",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = tokens.textSecondary,
                        modifier = Modifier
                            .clickable { dismissedDeepLinkSignal = deepLinkSignal }
                            .padding(start = 10.dp),
                    )
                }
            }

            // Three-tier Autonomy selector: 安静 / 标准 / 放手 (neutral segmented bar, no extra blue fill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignRadii.pill))
                    .background(tokens.surface)
                    .border(0.6.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AutonomyLevel.entries.forEach { level ->
                    val active = autonomyLevel == level
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(if (active) tokens.background else tokens.surface)
                            .clickable { onChangeAutonomyLevel(level) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            level.shortLabel,
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) tokens.accent else tokens.textSecondary,
                        )
                    }
                }
            }

            // Category filter text tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                listOf("全部", "遗忘曲线", "小研动作", "小研点子", "学科前沿").forEachIndexed { idx, label ->
                    val active = selectedFilter == idx
                    Column(
                        modifier = Modifier
                            .clickable { selectedFilter = idx }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (active) tokens.accent else tokens.textSecondary,
                        )
                        Box(
                            modifier = Modifier
                                .height(2.dp)
                                .fillMaxWidth()
                                .background(if (active) tokens.accent else androidx.compose.ui.graphics.Color.Transparent),
                        )
                    }
                }
            }

            if (showAuditSection) {
                val enabled = cloudOrigin == backendUrl && backendUrl.isNotBlank()
                if (!enabled) {
                    ContentSurfaceCard(tokens = tokens, cornerRadius = 18.dp) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("云端同步与智能规划", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = tokens.textPrimary)
                            Text(
                                "开启后将课程笔记、知识点和待办同步至云端服务。关闭后停止同步。",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                            )
                            androidx.compose.material3.TextButton(onClick = { onCloudChange(true) }) {
                                Text("同意并开启")
                            }
                        }
                    }
                }
                approvals.forEach { job ->
                    val call = job.call
                    val course = courseHubs.firstOrNull { it.id == call.params["courseId"] }
                    ContentSurfaceCard(tokens = tokens, cornerRadius = 18.dp) {
                        Column(Modifier.padding(14.dp)) {
                            Text("需要确认 · ${course?.name.orEmpty()}", color = tokens.textPrimary)
                            Text(call.reason, color = tokens.textSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            val details = listOf("title", "dueLabel", "topicTitle", "content").mapNotNull { call.params[it] }
                            Text(details.joinToString(" · ").take(240), color = tokens.textPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                            Row {
                                androidx.compose.material3.TextButton(
                                    enabled = !agentPaused && course != null,
                                    onClick = { onDecision(call.idempotencyKey, true) },
                                ) { Text("确认执行") }
                                androidx.compose.material3.TextButton(onClick = { onDecision(call.idempotencyKey, false) }) {
                                    Text("拒绝")
                                }
                            }
                        }
                    }
                }
            }
            // Empty state guidance when user has no courses and no actions yet
            if (courseHubs.isEmpty() && actionLogs.isEmpty() && reviewQueue.isEmpty()) {
                ContentSurfaceCard(tokens = tokens, cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("小研已就绪，等待你的第一条课程动态", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                        Text(
                            "请先在「课程表」导入 .ics 或新建课程，或直接开始随堂录音。完成后这里会展示自动整理的笔记、待办、遗忘曲线复习队列和可撤销审计日志。",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = tokens.textSecondary,
                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        )
                    }
                }
            }

            // SECTION A: Ebbinghaus Spaced-Repetition Review Loop (collapses to 1 row when all zero)
            if (showReviewSection) {
                if (pendingCount == 0 && masteredCount == 0 && reviewQueue.isEmpty()) {
                    ContentSurfaceCard(tokens = tokens, cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(TablerIcons.Brain, contentDescription = null, tint = tokens.textTertiary, modifier = Modifier.size(16.dp))
                            Text(
                                "遗忘曲线 · 暂无待复习项",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                            )
                        }
                    }
                } else {
                ContentSurfaceCard(tokens = tokens, cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(TablerIcons.Brain, contentDescription = null, tint = tokens.success, modifier = Modifier.size(17.dp))
                            Text(
                                "遗忘曲线复习队列",
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.tag))
                                .background(tokens.success.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                "1天 → 3天 → 7天",
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.success,
                            )
                        }
                    }

                    // Quantitative retention metrics row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.background.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RetentionMetricPill("待复习", "$pendingCount 项", tokens.warning, tokens)
                        RetentionMetricPill("已巩固", "$masteredCount 项", tokens.success, tokens)
                        RetentionMetricPill("复测完成率", "$retentionPct%", tokens.accent, tokens)
                    }

                    // Progress track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(tokens.border),
                    ) {
                        val fraction = (retentionPct / 100f).coerceIn(0.08f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(tokens.success),
                        )
                    }

                    if (reviewQueue.isEmpty()) {
                        Text(
                            "暂无待复习知识点。每次结束录音或做错随堂题后，错题会自动排入 1/3/7 天复习队列。",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = tokens.textSecondary,
                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            reviewQueue.forEach { item ->
                                val isMastered = item.stageIndex >= 3
                                val stageColor = when (item.stageIndex) {
                                    0 -> tokens.warning
                                    1 -> tokens.accent
                                    2 -> tokens.success
                                    else -> tokens.textTertiary
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(tokens.background.copy(alpha = 0.58f))
                                        .border(0.6.dp, tokens.border, RoundedCornerShape(14.dp))
                                        .padding(horizontal = 11.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Rounded-square checkbox to advance 1d → 3d → 7d → 已巩固
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isMastered) tokens.success else tokens.surface)
                                            .border(
                                                1.2.dp,
                                                if (isMastered) tokens.success else tokens.textSecondary.copy(alpha = 0.5f),
                                                RoundedCornerShape(6.dp),
                                            )
                                            .clickable(enabled = !isMastered) { onPracticeReviewItem(item) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isMastered) {
                                            Icon(
                                                TablerIcons.Check,
                                                contentDescription = "已巩固",
                                                tint = tokens.onAccent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(DesignRadii.tag))
                                                    .background(stageColor.copy(alpha = 0.14f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    LearningLoopEngine.reviewStageLabel(item.stageIndex),
                                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = stageColor,
                                                )
                                            }
                                            Text(
                                                item.courseName,
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = tokens.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            item.knowledgePointTitle,
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isMastered) tokens.textTertiary else tokens.textPrimary,
                                            textDecoration = if (isMastered) TextDecoration.LineThrough else TextDecoration.None,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            item.dueLabel + (item.lastReviewedLabel?.let { " · $it" } ?: ""),
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = tokens.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    if (!isMastered) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(DesignRadii.pill))
                                                .background(tokens.accent.copy(alpha = 0.14f))
                                                .clickable { onPracticeReviewItem(item) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                "重练",
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.accent,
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

            // SECTION B: Proactive Action Audit Log & Real One-Tap Undo ("小研做了什么")
            if (showAuditSection) {
                ContentSurfaceCard(tokens = tokens, cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(TablerIcons.Clock, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(17.dp))
                            Text(
                                "小研动作记录",
                                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                            )
                        }
                        Text(
                            "${actionLogs.size} 条记录",
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textSecondary,
                        )
                    }

                    if (actionLogs.isEmpty()) {
                        Text(
                            "暂无主动动作记录。当小研自动建待办、改课表或排复习队列时，这里会留痕并支持一键撤销。",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = tokens.textSecondary,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            actionLogs.take(if (selectedFilter == 2) 20 else 5).forEach { log ->
                                val isHighlighted = deepLinkSignal > 0 && !highlightLogId.isNullOrBlank() && log.id == highlightLogId
                                val statusColor = if (log.undone) tokens.textTertiary else tokens.success
                                val canUndo = !log.undone && log.actionType != "info" && !log.targetItemId.isNullOrBlank()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isHighlighted) tokens.accent.copy(alpha = 0.10f)
                                            else tokens.background.copy(alpha = 0.58f),
                                        )
                                        .border(
                                            if (isHighlighted) 1.2.dp else 0.6.dp,
                                            if (isHighlighted) tokens.accent else tokens.border,
                                            RoundedCornerShape(14.dp),
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(DesignRadii.tag))
                                                    .background(statusColor.copy(alpha = 0.14f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    if (log.undone) "已撤销" else if (log.actionType == "info") "记录" else "已执行",
                                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = statusColor,
                                                )
                                            }
                                            if (isHighlighted) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(DesignRadii.tag))
                                                        .background(tokens.accent.copy(alpha = 0.16f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                ) {
                                                    Text(
                                                        "来自提醒",
                                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = tokens.accent,
                                                    )
                                                }
                                            }
                                            Text(
                                                log.timestampLabel,
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = tokens.textTertiary,
                                            )
                                        }
                                        Text(
                                            log.title,
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (log.undone) tokens.textTertiary else tokens.textPrimary,
                                            textDecoration = if (log.undone) TextDecoration.LineThrough else TextDecoration.None,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            log.detail,
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = tokens.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                        )
                                        if (log.reason.isNotBlank()) {
                                            Text(
                                                "理由：${log.reason}",
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = tokens.accent,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                            )
                                        }
                                        if (log.resultSummary.isNotBlank()) {
                                            Text(
                                                "结果：${log.resultSummary}",
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                color = tokens.textTertiary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    if (canUndo) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(DesignRadii.pill))
                                                .background(tokens.surface)
                                                .border(0.8.dp, tokens.accent.copy(alpha = 0.45f), RoundedCornerShape(DesignRadii.pill))
                                                .clickable { onUndoActionLog(log.id) }
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                "撤销",
                                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.accent,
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

            // Editorial Feed items (小研点子 / 学科前沿)
            if (filteredItems.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    filteredItems.forEachIndexed { idx, item ->
                        val isBookmarked = bookmarkedIds[item.id] == true
                        val badgeColor = when (item.category) {
                            FeedCategory.IDEA -> tokens.warning
                            FeedCategory.REVIEW -> tokens.success
                            FeedCategory.FRONTIER -> tokens.accent
                        }
                        val badgeIcon = when (item.category) {
                            FeedCategory.IDEA -> TablerIcons.Sparkles
                            FeedCategory.REVIEW -> TablerIcons.Brain
                            FeedCategory.FRONTIER -> TablerIcons.ChartLine
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(badgeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(19.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(DesignRadii.tag))
                                            .background(badgeColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            item.category.label,
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = badgeColor,
                                        )
                                    }
                                    item.courseId?.let { cid ->
                                        Text(
                                            "查看课程",
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.accent,
                                            modifier = Modifier.clickable { onOpenCourse(cid) },
                                        )
                                    }
                                }
                                Text(
                                    item.title,
                                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.textPrimary,
                                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                                )
                                Text(
                                    item.body,
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                    color = tokens.textSecondary,
                                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                                )
                                item.trustNote?.let { note ->
                                    Text(
                                        note,
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        color = tokens.textTertiary,
                                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                                    )
                                }

                                Spacer(Modifier.height(2.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(DesignRadii.pill))
                                                .clickable { bookmarkedIds[item.id] = !isBookmarked }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                TablerIcons.BookmarkPlus,
                                                contentDescription = "收藏",
                                                tint = if (isBookmarked) tokens.accent else tokens.textSecondary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                if (isBookmarked) "已收藏" else "收藏",
                                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                                fontWeight = if (isBookmarked) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isBookmarked) tokens.accent else tokens.textSecondary,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(DesignRadii.pill))
                                                .clickable { onDiscussInChat(item.courseId, item.discussPrompt) }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                TablerIcons.MessageCircle,
                                                contentDescription = "讨论",
                                                tint = tokens.textSecondary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                "讨论",
                                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                                fontWeight = FontWeight.Medium,
                                                color = tokens.textSecondary,
                                            )
                                        }
                                    }
                                    Text(item.timeAgo, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textTertiary)
                                }
                            }
                        }

                        if (idx < filteredItems.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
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

@Composable
private fun RetentionMetricPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    tokens: DesignColorTokens,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = valueColor)
        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textSecondary)
    }
}
