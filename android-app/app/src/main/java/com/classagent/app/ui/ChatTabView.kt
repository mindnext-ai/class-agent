package com.classagent.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.verification.AgentVerifier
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
    agentVerifier: AgentVerifier,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                            fontSize = 11.sp,
                            color = subInkColor.copy(alpha = 0.72f),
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
                            if (i >= 0) {
                                val updated = entry.selectedAnswers.toMutableMap().apply { put(qId, optKey) }
                                feed[i] = entry.copy(selectedAnswers = updated)
                            }
                        },
                        onOpenAnswerChange = { text ->
                            val i = feed.indexOfFirst { it.id == entry.id }
                            if (i >= 0) feed[i] = entry.copy(openAnswer = text)
                        },
                        onSubmit = {
                            submitQuizCard(
                                entry = entry,
                                feed = feed,
                                wrongQuestions = wrongQuestions,
                                reviewQueue = reviewQueue,
                                courseHubs = courseHubs,
                                actionLogs = actionLogs,
                                agentEventBus = agentEventBus,
                                agentVerifier = agentVerifier,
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
    agentVerifier: AgentVerifier,
    onShowToast: (String) -> Unit,
) {
    val i = feed.indexOfFirst { it.id == entry.id }
    if (i < 0) return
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
        if (wrongQuestions.none { it.prompt == qq.prompt }) {
            wrongQuestions.add(
                0,
                WrongQuestionItem(
                    id = "wq-${System.currentTimeMillis()}-${qq.index}",
                    quizTitle = entry.title,
                    prompt = qq.prompt,
                    options = qq.options,
                    correctKey = qq.correctKey,
                    explanation = qq.explanation,
                    nextReviewDays = 1,
                ),
            )
        }
        if (reviewQueue.none { it.questionPrompt == qq.prompt }) {
            val matchedHub = courseHubs.firstOrNull { entry.title.contains(it.name) }
            val rqId = "rq-${System.currentTimeMillis()}-${qq.index}"
            val cName = matchedHub?.name ?: entry.title.take(6)
            reviewQueue.add(
                0,
                ReviewQueueItem(
                    id = rqId,
                    courseId = matchedHub?.id,
                    courseName = cName,
                    knowledgePointTitle = qq.prompt.take(18).trimEnd('？', '?'),
                    questionPrompt = qq.prompt,
                    options = qq.options,
                    correctKey = qq.correctKey,
                    explanation = qq.explanation,
                    stageIndex = 0,
                    dueLabel = "1天轮 · 明天到期",
                    completedCount = 0,
                ),
            )
            actionLogs.add(
                0,
                ActionLogItem(
                    id = "log-rq-${System.currentTimeMillis()}-${qq.index}",
                    title = "错题排入遗忘曲线",
                    detail = "《$cName》${qq.prompt.take(16)}… → 1天轮",
                    actionType = "enqueue_review",
                    targetCourseId = matchedHub?.id,
                    targetItemId = rqId,
                    timestampLabel = "刚刚",
                ),
            )
        }
        val correctLabel = qq.options.firstOrNull { it.key == qq.correctKey }?.label ?: ""
        QuizExplanation(qq.index, qq.prompt, userKey, qq.correctKey, correctLabel, qq.explanation)
    }
    if (wrongExplanations.isNotEmpty()) {
        onShowToast("已将 ${wrongExplanations.size} 道错题按 1/3/7 天排入遗忘曲线复习队列")
    }
    val correctCount = rows.count { it.isCorrect }
    val accuracy = if (entry.questions.isNotEmpty()) correctCount.toDouble() / entry.questions.size else 0.0
    val matchedHub = courseHubs.firstOrNull { entry.title.contains(it.name) } ?: courseHubs.firstOrNull()
    val qNowMs = System.currentTimeMillis()
    val qHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    entry.questions.forEach { qq ->
        val ok = (entry.selectedAnswers[qq.id] ?: "-") == qq.correctKey
        val updatedMastery = agentEventBus.recordMasteryOutcome(
            courseId = matchedHub?.id ?: "general",
            courseName = matchedHub?.name ?: entry.title,
            topicId = qq.id,
            topicTitle = qq.prompt.take(16).trimEnd('？', '?'),
            isCorrect = ok,
            nowEpochMs = qNowMs,
            hourOfDay = qHour,
        )
        agentVerifier.recordReviewOutcome(entry.id, accuracy)
        if (!ok) {
            actionLogs.add(
                0,
                ActionLogItem(
                    id = "log-mastery-${qNowMs}-${qq.index}",
                    title = "更新掌握度 · 排入薄弱复习",
                    detail = "《${matchedHub?.name ?: "当前课程"}》${qq.prompt.take(14)}…",
                    actionType = "info",
                    targetCourseId = matchedHub?.id,
                    timestampLabel = "刚刚",
                    reason = "答题错误，掌握度调整至 ${"%.2f".format(updatedMastery.mastery)}（低于 0.50 进入薄弱复习）",
                    resultSummary = "已更新端侧快照并排入 1 天轮",
                ),
            )
        }
    }
    agentEventBus.publish(
        AgentEvent(
            id = "evt-quiz-$qNowMs",
            type = AgentEventType.QUIZ_COMPLETED,
            courseId = matchedHub?.id ?: "",
            courseName = matchedHub?.name ?: entry.title,
            payload = mapOf("accuracy" to "%.2f".format(accuracy), "total" to entry.questions.size.toString()),
            timestampEpochMs = qNowMs,
        ),
        hourOfDay = qHour,
    )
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
            reason = "测验完成触发掌握度与复习闭环更新",
            resultSummary = "正确率 ${(accuracy * 100).toInt()}%",
        ),
    )
}
