package com.classagent.app.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.CourseStateSummary
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.data.CourseScheduleItem
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.QuizQuestion
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.styropyr0.prismal.PrismalBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Calendar

private fun updateCourseWithBehaviorEvents(
    courseHubs: SnapshotStateList<CourseHub>,
    agentEventBus: AgentEventBus,
    updated: CourseHub,
) {
    val idx = courseHubs.indexOfFirst { it.id == updated.id }
    if (idx < 0) return
    val prev = courseHubs[idx]
    courseHubs[idx] = updated
    val bNow = System.currentTimeMillis()
    val bHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val prevDone = prev.todos.associate { it.id to it.done }
    updated.todos.forEach { t ->
        val wasDone = prevDone[t.id]
        if (wasDone == false && t.done) {
            agentEventBus.publish(
                AgentEvent(
                    id = "evt-todo-done-${t.id}-$bNow",
                    type = AgentEventType.TODO_COMPLETED,
                    courseId = updated.id,
                    courseName = updated.name,
                    payload = mapOf("todoId" to t.id, "title" to t.title),
                    timestampEpochMs = bNow,
                ),
                hourOfDay = bHour,
            )
        } else if (!t.done && t.dueLabel.contains("逾期")) {
            agentEventBus.publish(
                AgentEvent(
                    id = "evt-todo-overdue-${t.id}-$bNow",
                    type = AgentEventType.TODO_OVERDUE,
                    courseId = updated.id,
                    courseName = updated.name,
                    payload = mapOf("todoId" to t.id, "title" to t.title, "dueLabel" to t.dueLabel),
                    timestampEpochMs = bNow,
                ),
                hourOfDay = bHour,
            )
        }
    }
    if (updated.notes.size > prev.notes.size) {
        agentEventBus.publish(
            AgentEvent(
                id = "evt-note-add-${updated.id}-$bNow",
                type = AgentEventType.NOTE_ADDED,
                courseId = updated.id,
                courseName = updated.name,
                payload = mapOf("noteTitle" to (updated.notes.firstOrNull()?.title ?: "")),
                timestampEpochMs = bNow,
            ),
            hourOfDay = bHour,
        )
    }
}

@Composable
internal fun ClassAgentSecondaryTab(
    selectedTab: Int,
    context: Context,
    scope: CoroutineScope,
    listState: LazyListState,
    courseHubs: SnapshotStateList<CourseHub>,
    courses: SnapshotStateList<CourseScheduleItem>,
    archives: SnapshotStateList<ClassArchiveItem>,
    wrongQuestions: SnapshotStateList<WrongQuestionItem>,
    reviewQueue: SnapshotStateList<ReviewQueueItem>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    feed: SnapshotStateList<ChatEntry>,
    selectedCourseHubId: String?,
    autonomyLevel: AutonomyLevel,
    agentPaused: Boolean,
    agentEventBus: AgentEventBus,
    agentCoordinator: AgentRuntimeCoordinator,
    recordingPipeline: AgentRecordingPipeline,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    statusTop: Dp,
    navBottom: Dp,
    onSelectCourseHub: (String?) -> Unit,
    onSelectTab: (Int) -> Unit,
    onImportIcs: () -> Unit,
    onStartRecording: () -> Unit,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onSetFeynmanMode: () -> Unit,
    onSendUserMessage: (String) -> Unit,
    onModalSheetVisibleChanged: (Boolean) -> Unit,
    onChangeAutonomyLevel: (AutonomyLevel) -> Unit,
    onSetAgentPaused: (Boolean) -> Unit,
    onAcceptedIncrement: () -> Unit,
    onUndoActionLog: (String) -> Unit,
    onShowToast: (String) -> Unit,
) {
    when (selectedTab) {
        1 -> ScheduleTabView(
            courseHubs = courseHubs,
            importedCourses = courses,
            backdrop = backdrop,
            chromatic = chromatic,
            tokens = tokens,
            darkTheme = darkTheme,
            topPadding = statusTop + 8.dp,
            bottomPadding = navBottom + 104.dp,
            onImportIcs = onImportIcs,
            onOpenCourse = { course ->
                onSelectCourseHub(course.id)
                onSelectTab(2)
            },
            onStartCourseRecording = { course ->
                onSelectCourseHub(course.id)
                onSelectTab(0)
                onStartRecording()
                onShowToast("已开始《${course.name}》随堂录音")
            },
            onUpdateCourse = { updateCourseWithBehaviorEvents(courseHubs, agentEventBus, it) },
            onSaveCourse = { saved ->
                val idx = courseHubs.indexOfFirst { it.id == saved.id }
                if (idx >= 0) {
                    courseHubs[idx] = saved
                    onShowToast("已更新课程《${saved.name}》")
                } else {
                    courseHubs.add(0, saved)
                    actionLogs.add(
                        0,
                        ActionLogItem(
                            id = "log-sched-${System.currentTimeMillis()}",
                            title = "新增课程表日程",
                            detail = "《${saved.name}》${saved.timeRange}",
                            actionType = "add_schedule",
                            targetCourseId = saved.id,
                            targetItemId = saved.id,
                            timestampLabel = "刚刚",
                        ),
                    )
                    onShowToast("已添加课程《${saved.name}》")
                }
            },
            onDeleteCourse = { courseId ->
                val removed = courseHubs.firstOrNull { it.id == courseId }
                courseHubs.removeAll { it.id == courseId }
                if (selectedCourseHubId == courseId) onSelectCourseHub(null)
                if (removed != null) onShowToast("已删除课程《${removed.name}》")
            },
            onModalSheetVisibleChanged = onModalSheetVisibleChanged,
        )

        2 -> CoursesTabView(
            courseHubs = courseHubs,
            selectedCourseId = selectedCourseHubId,
            onSelectCourse = onSelectCourseHub,
            onUpdateCourse = { updateCourseWithBehaviorEvents(courseHubs, agentEventBus, it) },
            onAddCourse = { name, teacher, room, day ->
                val timeRange = when (day) {
                    1, 4 -> "14:00-15:40"
                    2 -> "10:00-11:40"
                    else -> "08:00-09:40"
                }
                val slotPair = when (day) {
                    1, 4 -> 6 to 7
                    2 -> 3 to 4
                    else -> 1 to 2
                }
                val created = CourseHub(
                    id = "course-${System.currentTimeMillis()}",
                    name = name,
                    teacher = teacher,
                    room = room,
                    scheduleDay = day,
                    startSlot = slotPair.first,
                    endSlot = slotPair.second,
                    timeRange = timeRange,
                    credit = "3.0 学分",
                    chapters = listOf(
                        CourseChapterItem("ch-${System.currentTimeMillis()}-1", "第 1 章 绪论与基础", false, 3),
                        CourseChapterItem("ch-${System.currentTimeMillis()}-2", "第 2 章 核心概念", false, 4),
                    ),
                    mindMap = CourseMindMapNode("mm-${System.currentTimeMillis()}", "$name 知识体系", KnowledgeMastery.LEARNING),
                )
                courseHubs.add(0, created)
                onSelectCourseHub(created.id)
                onShowToast("已创建课程《$name》")
            },
            archives = archives,
            wrongQuestions = wrongQuestions,
            onOpenArchive = onOpenArchive,
            onRetryWrongQuestions = {
                if (wrongQuestions.isNotEmpty()) {
                    val retryQs = wrongQuestions.take(5).mapIndexed { i, w ->
                        QuizQuestion("rq-${i + 1}", i + 1, w.prompt, w.options, w.correctKey, w.explanation)
                    }
                    feed.add(
                        ChatEntry.QuizCard(
                            id = "quiz-retry-${System.currentTimeMillis()}",
                            title = "错题本重练（${retryQs.size} 题）",
                            subtitle = "艾宾浩斯间隔复习 · 巩固薄弱点",
                            questions = retryQs,
                        ),
                    )
                    onSelectTab(0)
                    scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                }
            },
            onGenerateWeeklyReport = {
                onSelectTab(0)
                onSendUserMessage("生成本周学习周报")
            },
            onAskAi = { prompt, feynman ->
                if (feynman) onSetFeynmanMode()
                onSelectTab(0)
                onSendUserMessage(prompt)
            },
            backdrop = backdrop,
            chromatic = chromatic,
            tokens = tokens,
            darkTheme = darkTheme,
            topPadding = statusTop + 8.dp,
            bottomPadding = navBottom + 104.dp,
        )

        3 -> LibraryTabView(
            courseHubs = courseHubs,
            archives = archives,
            onAddNoteToCourse = { courseId, title, content ->
                val idx = courseHubs.indexOfFirst { it.id == courseId }
                if (idx >= 0) {
                    val c = courseHubs[idx]
                    val added = CourseNoteItem("note-${System.currentTimeMillis()}", title, content, "刚刚")
                    courseHubs[idx] = c.copy(notes = listOf(added) + c.notes)
                    agentEventBus.publish(
                        AgentEvent(
                            id = "evt-note-lib-${added.id}",
                            type = AgentEventType.NOTE_ADDED,
                            courseId = c.id,
                            courseName = c.name,
                            payload = mapOf("noteId" to added.id, "title" to title),
                            timestampEpochMs = System.currentTimeMillis(),
                        ),
                        hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
                    )
                    onShowToast("已存入《${c.name}》资料库")
                }
            },
            onOpenArchive = onOpenArchive,
            onAskAiAboutItem = { courseId, prompt ->
                if (courseId != null) onSelectCourseHub(courseId)
                onSelectTab(0)
                onSendUserMessage(prompt)
            },
            backdrop = backdrop,
            chromatic = chromatic,
            tokens = tokens,
            darkTheme = darkTheme,
            topPadding = statusTop + 12.dp,
            bottomPadding = navBottom + 104.dp,
        )

        else -> FeedTabView(
            courseHubs = courseHubs,
            wrongQuestionCount = wrongQuestions.size,
            reviewQueue = reviewQueue,
            actionLogs = actionLogs,
            autonomyLevel = autonomyLevel,
            agentPaused = agentPaused,
            onChangeAutonomyLevel = { level ->
                onChangeAutonomyLevel(level)
                onShowToast("已切换为「${level.label}」")
            },
            onToggleAgentPaused = { paused ->
                val wasPaused = agentPaused
                onSetAgentPaused(paused)
                agentCoordinator.updateTrustConfig(AgentTrustConfig(autonomyLevel, paused))
                if (wasPaused && !paused) {
                    scope.launch {
                        val nowMs = System.currentTimeMillis()
                        val hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                        val isOnlineNow = cm?.activeNetwork != null
                        val snap = agentEventBus.buildSnapshot(
                            courses = courseHubs.map {
                                CourseStateSummary(it.id, it.name, noteCount = it.notes.size, pendingTodoCount = it.pendingTodoCount)
                            },
                            remainingTodayCourses = 0,
                            upcomingDeadlines = courseHubs.flatMap { h -> h.todos.filter { !it.done }.map { "${h.name}: ${it.title}" } },
                            streakDays = 1,
                            dueReviewCount = reviewQueue.count { it.stageIndex < 3 },
                            nowEpochMs = nowMs,
                        )
                        val processed = recordingPipeline.resumeFromPause(snap, hourNow, false, isOnlineNow)
                        onShowToast(if (processed > 0) "已恢复自主行动并汇总处理 $processed 条事件" else "已恢复小研自主行动")
                    }
                } else {
                    onShowToast(if (paused) "已暂停自主行动（仅感知记录事件）" else "已恢复小研自主行动")
                }
            },
            onCompleteReviewRound = { reviewId ->
                val rIdx = reviewQueue.indexOfFirst { it.id == reviewId }
                if (rIdx >= 0) {
                    val updated = LearningLoopEngine.advanceReviewStage(reviewQueue[rIdx])
                    reviewQueue[rIdx] = updated
                    onAcceptedIncrement()
                    onShowToast(
                        if (updated.stageIndex >= 3) "已巩固「${updated.knowledgePointTitle}」，7天留存达标！"
                        else "已完成本轮复习，已推进至「${LearningLoopEngine.reviewStageLabel(updated.stageIndex)}」",
                    )
                }
            },
            onPracticeReviewItem = { item ->
                item.courseId?.let(onSelectCourseHub)
                feed.add(
                    ChatEntry.QuizCard(
                        id = "rq-quiz-${System.currentTimeMillis()}",
                        title = "遗忘曲线重练 · ${item.knowledgePointTitle}",
                        subtitle = "当前阶段：${LearningLoopEngine.reviewStageLabel(item.stageIndex)} · 《${item.courseName}》",
                        questions = listOf(
                            QuizQuestion("q-${item.id}", 1, item.questionPrompt, item.options, item.correctKey, item.explanation),
                        ),
                    ),
                )
                onSelectTab(0)
                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            },
            onUndoActionLog = onUndoActionLog,
            onDiscussInChat = { courseId, prompt ->
                if (courseId != null) onSelectCourseHub(courseId)
                onSelectTab(0)
                onSendUserMessage(prompt)
            },
            onOpenCourse = { courseId ->
                onSelectCourseHub(courseId)
                onSelectTab(2)
            },
            backdrop = backdrop,
            chromatic = chromatic,
            tokens = tokens,
            darkTheme = darkTheme,
            topPadding = statusTop + 12.dp,
            bottomPadding = navBottom + 104.dp,
        )
    }
}
