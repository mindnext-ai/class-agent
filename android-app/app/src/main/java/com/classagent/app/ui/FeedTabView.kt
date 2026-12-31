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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Tab 4 — Personalized Learning Feed & Proactive Ideas ("动态") matching Muse Screenshots 3 & 4.
 * Combines live weak-point/todo nudges from courseHubs with proactive ideas & discipline news.
 */
@Composable
fun FeedTabView(
    courseHubs: List<CourseHub>,
    wrongQuestionCount: Int,
    onDiscussInChat: (courseId: String?, prompt: String) -> Unit,
    onOpenCourse: (courseId: String) -> Unit,
    @Suppress("UNUSED_PARAMETER") backdrop: PrismalBackdrop,
    @Suppress("UNUSED_PARAMETER") chromatic: Float,
    tokens: DesignColorTokens,
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    var selectedFilter by remember { mutableIntStateOf(0) } // 0=全部, 1=小研点子, 2=复习提醒, 3=学科前沿
    val bookmarkedIds = remember { mutableStateMapOf<String, Boolean>() }

    val items = remember(courseHubs, wrongQuestionCount) {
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

        // Proactive Muse-style Ideas with explicit trust cue
        val firstCourse = courseHubs.firstOrNull()
        list += LearningFeedItem(
            id = "idea-exam-sprint",
            category = FeedCategory.IDEA,
            title = "我可以帮你把近期重点课整理成考前速记清单",
            body = "自动汇总你在修的 ${courseHubs.size} 门课程待办、薄弱知识点与课堂录音标记，生成一页式复习清单与时间排期。",
            trustNote = "在写入你的笔记或日程前，我会先停下来等你点头确认。",
            timeAgo = "15分钟",
            courseId = firstCourse?.id,
            discussPrompt = "帮我把目前在修课程的薄弱知识点和临近待办整理成一份本周考前速记清单",
        )

        list += LearningFeedItem(
            id = "idea-contest",
            category = FeedCategory.IDEA,
            title = "我可以备齐软件创新大赛的作品说明与演示提纲",
            body = "结合当前端侧离线 ASR（Paraformer-zh）与云端 Hybrid RAG（BAAI/bge-m3）架构，整理核心技术亮点、对比数据与答辩 FAQ。",
            trustNote = "仅生成草稿，不会替你提交任何报名或修改仓库。",
            timeAgo = "1小时",
            discussPrompt = "帮我整理一份软件创新大赛作品说明骨架，突出端侧离线语音与混合 RAG 检索亮点",
        )

        if (wrongQuestionCount > 0) {
            list += LearningFeedItem(
                id = "review-wrong-book",
                category = FeedCategory.REVIEW,
                title = "错题本里还有 $wrongQuestionCount 道待重练题目",
                body = "按艾宾浩斯间隔复习规律，重练一次错题可将 7 天留存率从 35% 提升至 78%。",
                timeAgo = "今天",
                discussPrompt = "从错题本里帮我出一组重练题，并按薄弱原因逐题拆解",
            )
        }

        // Curated discipline & AI learning frontier items
        list += LearningFeedItem(
            id = "news-rag-study",
            category = FeedCategory.FRONTIER,
            title = "向量混合检索（BM25 + Dense RRF）在课程问答中的最佳实践",
            body = "实测表明：针对中文理工科术语，先做 FTS5 字符二元切词召回，再融合 bge-m3 向量语义与相似度门限，能显著减少无关幻觉。",
            timeAgo = "30分钟",
            discussPrompt = "用通俗例子讲讲 BM25 + 向量 RRF 融合排序为什么比纯向量检索更适合查课件？",
        )

        list += LearningFeedItem(
            id = "news-feynman-ai",
            category = FeedCategory.FRONTIER,
            title = "费曼教学法 + 主动回忆：期末高分复习研究速览",
            body = "认知科学对比实验显示，比起反复划重点，向他人（或 AI）口述推导并回答追问，在算法与高数证明题上得分平均高出 21%。",
            timeAgo = "2小时",
            discussPrompt = "我想用费曼教学法复习，你先挑一个我最薄弱的知识点让我讲给你听",
        )

        list
    }

    val filteredItems = remember(items, selectedFilter) {
        when (selectedFilter) {
            1 -> items.filter { it.category == FeedCategory.IDEA }
            2 -> items.filter { it.category == FeedCategory.REVIEW }
            3 -> items.filter { it.category == FeedCategory.FRONTIER }
            else -> items
        }
    }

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
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("动态", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                Text(
                    "结合在修课程与薄弱点生成的学习动态与小研点子",
                    fontSize = 12.5.sp,
                    color = tokens.textSecondary,
                )
            }

            // Muse Screenshot 4 customization prompt bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignRadii.pill))
                    .background(tokens.surface)
                    .border(0.8.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                    .clickable {
                        onDiscussInChat(null, "帮我定制我的每日学习动态，重点关注数据结构、高数、AI 工具和学科竞赛")
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(TablerIcons.Sparkles, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                Text(
                    "为我打造一个关于专业与兴趣的动态板块…",
                    fontSize = 13.5.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Category filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("全部", "小研点子", "复习提醒", "学科前沿").forEachIndexed { idx, label ->
                    val active = selectedFilter == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(if (active) tokens.accent else tokens.surface)
                            .clickable { selectedFilter = idx }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) tokens.onAccent else tokens.textSecondary,
                        )
                    }
                }
            }

            // Muse Screenshot 3 & 4 editorial feed items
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
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor,
                                    )
                                }
                                item.courseId?.let { cid ->
                                    Text(
                                        "查看课程",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.accent,
                                        modifier = Modifier.clickable { onOpenCourse(cid) },
                                    )
                                }
                            }
                            Text(
                                item.title,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary,
                                lineHeight = 22.sp,
                            )
                            Text(
                                item.body,
                                fontSize = 13.5.sp,
                                color = tokens.textSecondary,
                                lineHeight = 20.sp,
                            )
                            item.trustNote?.let { note ->
                                Text(
                                    note,
                                    fontSize = 12.sp,
                                    color = tokens.textTertiary,
                                    lineHeight = 17.sp,
                                )
                            }

                            Spacer(Modifier.height(2.dp))

                            // Action row: Bookmark / Discuss / Relative time (Muse Screenshot 4)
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
                                            fontSize = 12.5.sp,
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
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textSecondary,
                                        )
                                    }
                                }
                                Text(item.timeAgo, fontSize = 11.5.sp, color = tokens.textTertiary)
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
