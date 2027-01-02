package com.classagent.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.StudyEvidence
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AudioEvidenceRef
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.QuizExplanation
import com.classagent.app.domain.model.QuizGradingRow
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.styropyr0.prismal.PrismalBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
internal fun ChatTabView(
    context: Context,
    scope: CoroutineScope,
    listState: LazyListState,
    chatNestedScroll: NestedScrollConnection,
    feed: SnapshotStateList<ChatEntry>,
    memories: SnapshotStateList<MemoryItem>,
    wrongQuestions: SnapshotStateList<WrongQuestionItem>,
    reviewQueue: SnapshotStateList<ReviewQueueItem>,
    courseHubs: SnapshotStateList<CourseHub>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    agentEventBus: AgentEventBus,
    recordingPipeline: AgentRecordingPipeline,
    soul: AgentSoulConfig,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
    chatTopPad: Dp,
    chatBottomPad: Dp,
    onSendUserMessage: (String) -> Unit,
    onSaveToCourse: (ChatEntry.AgentText) -> Unit,
    onPlayAudioEvidence: (AudioEvidenceRef) -> Unit,
    onHandleCardAction: (ChatEntry.ProactiveCard, AgentCardAction) -> Unit,
    onAcceptedIncrement: () -> Unit,
    onShowToast: (String) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .nestedScroll(chatNestedScroll),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = chatTopPad,
                bottom = chatBottomPad,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (feed.size <= 2) {
                item(key = "today-briefing-card") {
                    val cal = Calendar.getInstance()
                    val todayDay = when (cal.get(Calendar.DAY_OF_WEEK)) {
                        Calendar.MONDAY -> 1
                        Calendar.TUESDAY -> 2
                        Calendar.WEDNESDAY -> 3
                        Calendar.THURSDAY -> 4
                        Calendar.FRIDAY -> 5
                        Calendar.SATURDAY -> 6
                        Calendar.SUNDAY -> 7
                        else -> 1
                    }
                    val nextCourse = courseHubs
                        .filter { it.scheduleEnabled && it.scheduleDay == todayDay }
                        .minByOrNull { it.startSlot }
                    val pendingReviewCount = reviewQueue.count { it.stageIndex < 3 }
                    val cardBg = if (darkTheme) Color(0xFF1C1C1E) else Color(0xFFF3F4F6)
                    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "今日简报",
                            style = MaterialTheme.typography.titleMedium,
                            color = inkColor,
                        )
                        Text(
                            text = if (nextCourse != null) {
                                "下节课 · ${nextCourse.name}（${nextCourse.timeRange}）"
                            } else {
                                "下节课 · 今日无排课"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = subInkColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "待复习 · $pendingReviewCount 项",
                            style = MaterialTheme.typography.bodySmall,
                            color = subInkColor,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (feed.isEmpty()) {
                item(key = "chat-empty-state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            TablerIcons.MessageCircle,
                            contentDescription = null,
                            tint = subInkColor,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "直接提问或开始记录本节课",
                            style = MaterialTheme.typography.bodyLarge,
                            color = subInkColor,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentColor)
                                .clickable { onSendUserMessage("帮我梳理今天的课程重点") }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "梳理今日重点",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
            items(feed, key = { it.id }) { entry ->
                when (entry) {
                    is ChatEntry.UserMessage -> UserBubble(entry, darkTheme)
                    is ChatEntry.AgentText -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AgentBubble(
                            entry = entry,
                            backdrop = backdrop,
                            darkTheme = darkTheme,
                            inkColor = inkColor,
                            subInkColor = subInkColor,
                            accentColor = accentColor,
                            chromatic = chromatic,
                            onUiNodeClick = onSendUserMessage,
                            onShare = {
                                AttachmentAndExportHelpers.shareMarkdown(context, "${soul.agentName} · 学习笔记", entry.text)
                            },
                            onSaveToCourse = { onSaveToCourse(entry) },
                            onRetry = onSendUserMessage,
                            onPlayAudioEvidence = onPlayAudioEvidence,
                        )
                        entry.suggestedMemory?.let { memText ->
                            AutoMemoryChip(
                                candidateText = memText,
                                saved = entry.memorySaved,
                                darkTheme = darkTheme,
                                accentColor = accentColor,
                                subInkColor = subInkColor,
                                onSave = {
                                    val i = feed.indexOfFirst { it.id == entry.id }
                                    if (i >= 0) feed[i] = entry.copy(memorySaved = true)
                                    if (memories.none { it.content == memText }) {
                                        memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", MemoryType.PROFILE, memText, "对话自动提取", pinned = true))
                                        onAcceptedIncrement()
                                        Toast.makeText(context, "已存入长期记忆", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        }
                    }
                    is ChatEntry.ProactiveCard -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = entry.timeHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = subInkColor,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        ProactiveCardView(
                            entry = entry,
                            backdrop = backdrop,
                            darkTheme = darkTheme,
                            inkColor = inkColor,
                            subInkColor = subInkColor,
                            accentColor = accentColor,
                            onAction = { onHandleCardAction(entry, it) },
                            onUndo = {
                                val i = feed.indexOfFirst { it.id == entry.id }
                                if (i >= 0) feed[i] = entry.copy(handledLabel = null, canUndo = false)
                            },
                        )
                    }
                    is ChatEntry.QuizCard -> InteractiveQuizCardView(
                        entry = entry,
                        darkTheme = darkTheme,
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        accentColor = accentColor,
                        onSelectOption = { qId, optKey ->
                            val i = feed.indexOfFirst { it.id == entry.id }
                            val latest = feed.getOrNull(i) as? ChatEntry.QuizCard
                            if (latest != null && !latest.submitted) {
                                feed[i] = latest.copy(selectedAnswers = latest.selectedAnswers + (qId to optKey))
                            }
                        },
                        onOpenAnswerChange = { text ->
                            val i = feed.indexOfFirst { it.id == entry.id }
                            val latest = feed.getOrNull(i) as? ChatEntry.QuizCard
                            if (latest != null && !latest.submitted) feed[i] = latest.copy(openAnswer = text)
                        },
                        onSubmit = submit@{
                            val latest = feed.firstOrNull { it.id == entry.id } as? ChatEntry.QuizCard ?: return@submit
                            submitQuizCard(
                                entry = latest,
                                feed = feed,
                                wrongQuestions = wrongQuestions,
                                reviewQueue = reviewQueue,
                                courseHubs = courseHubs,
                                actionLogs = actionLogs,
                                agentEventBus = agentEventBus,
                                recordingPipeline = recordingPipeline,
                                onShowToast = onShowToast,
                            )
                            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                        },
                    )
                    is ChatEntry.QuizResultCard -> QuizGradingResultCardView(
                        entry = entry,
                        darkTheme = darkTheme,
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        accentColor = accentColor,
                        onAskFollowUp = onSendUserMessage,
                    )
                    is ChatEntry.FocusTimerCard -> FocusTimerCardView(
                        entry = entry,
                        darkTheme = darkTheme,
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        accentColor = accentColor,
                        onComplete = { taskTitle, mins ->
                            onAcceptedIncrement()
                            actionLogs.add(0, ActionLogItem("focus-${System.currentTimeMillis()}", "完成专注番茄钟", "$taskTitle（${mins} 分钟）"))
                            Toast.makeText(context, "专注完成！已记录到动作日志", Toast.LENGTH_SHORT).show()
                        },
                    )
                    is ChatEntry.WeeklyReportCard -> WeeklyReportCardView(
                        entry = entry,
                        darkTheme = darkTheme,
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        accentColor = accentColor,
                        onExport = {
                            val md = "默契分：${entry.rapportScore} 分\n已录课堂：${entry.archiveCount} 节\n长期记忆：${entry.memoryCount} 条\n待重练错题：${entry.wrongCount} 道\n\n${entry.summaryNote}"
                            AttachmentAndExportHelpers.shareMarkdown(context, "本周学习周报", md)
                        },
                    )
                }
            }
        }
    }
}

private fun submitQuizCard(
    entry: ChatEntry.QuizCard,
    feed: SnapshotStateList<ChatEntry>,
    wrongQuestions: SnapshotStateList<WrongQuestionItem>,
    reviewQueue: SnapshotStateList<ReviewQueueItem>,
    courseHubs: SnapshotStateList<CourseHub>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    agentEventBus: AgentEventBus,
    recordingPipeline: AgentRecordingPipeline,
    onShowToast: (String) -> Unit,
) {
    val i = feed.indexOfFirst { it.id == entry.id }
    if (i < 0 || (feed[i] as? ChatEntry.QuizCard)?.submitted != false) return
    if (!runCatching { recordingPipeline.submit(entry) }.getOrDefault(false)) {
        onShowToast("请完整作答，或检查题目、课程和复测轮次是否仍有效")
        return
    }
    feed[i] = entry.copy(submitted = true)
    val answerSummary = entry.questions.joinToString("、") { q -> entry.selectedAnswers[q.id] ?: "-" }
    val userBubbleText = buildString {
        append("已完成「${entry.title}」答案：$answerSummary。")
        if (entry.openAnswer.isNotBlank()) append("\n我的思路：${entry.openAnswer.trim()}")
        append("请批改。")
    }
    feed.add(ChatEntry.UserMessage("qa-${System.currentTimeMillis()}", userBubbleText, "现在"))
    val rows = entry.questions.map { q ->
        val userKey = entry.selectedAnswers[q.id] ?: "-"
        QuizGradingRow(q.index, userKey, q.correctKey, userKey == q.correctKey)
    }
    val wrongExplanations = entry.questions.mapNotNull { qq ->
        val userKey = entry.selectedAnswers[qq.id] ?: "-"
        if (userKey == qq.correctKey) return@mapNotNull null
        val wrongId = "wq-" + StudyEvidence.key(entry.courseId.orEmpty(), entry.sourceId, qq.prompt)
        if (wrongQuestions.none { it.id == wrongId }) {
            wrongQuestions.add(
                0,
                WrongQuestionItem(
                    id = wrongId,
                    quizTitle = entry.title,
                    prompt = qq.prompt,
                    options = qq.options,
                    correctKey = qq.correctKey,
                    explanation = qq.explanation,
                    nextReviewDays = 1,
                ),
            )
        }
        val correctLabel = qq.options.firstOrNull { it.key == qq.correctKey }?.label ?: ""
        QuizExplanation(qq.index, qq.prompt, userKey, qq.correctKey, correctLabel, qq.explanation)
    }
    if (wrongExplanations.isNotEmpty()) {
        onShowToast("已记录 ${wrongExplanations.size} 道错题，复测安排见动态")
    }
    val correctCount = rows.count { it.isCorrect }
    val accuracy = if (entry.questions.isNotEmpty()) correctCount.toDouble() / entry.questions.size else 0.0
    feed.add(
        ChatEntry.QuizResultCard(
            id = "qr-${System.currentTimeMillis()}",
            title = entry.title,
            correctCount = correctCount,
            totalCount = entry.questions.size,
            rows = rows,
            wrongExplanations = wrongExplanations,
        ),
    )
    actionLogs.add(
        0,
        ActionLogItem(
            id = "log-${System.currentTimeMillis()}",
            title = "批改随堂小测",
            detail = "${entry.title}：$correctCount/${entry.questions.size}",
            reason = if (entry.courseId == null) "未关联课程，仅批改" else "按题目和课程记录本次作答",
            resultSummary = "正确率 ${(accuracy * 100).toInt()}%",
        ),
    )
}
