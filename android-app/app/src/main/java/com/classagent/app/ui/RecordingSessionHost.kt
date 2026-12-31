package com.classagent.app.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.asr.OfflineZhAsrEngine
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ChatHistoryItem
import com.classagent.app.data.ChatStreamEvent
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.RecordingAudioResult
import com.classagent.app.data.RagDocPayload
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.AudioEvidenceRef
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.RapportMetrics
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.classagent.app.domain.model.buildCourseContextSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

internal suspend fun processSavedRecordingAudio(
    context: Context,
    scope: CoroutineScope,
    saved: RecordingAudioResult,
    courseHubs: List<CourseHub>,
    selectedCourseHubId: String?,
    backendBaseUrl: String,
    feed: SnapshotStateList<ChatEntry>,
    listState: LazyListState,
    recordingPipeline: AgentRecordingPipeline,
) {
    val focusedHub = courseHubs.firstOrNull { it.id == selectedCourseHubId } ?: courseHubs.firstOrNull()
    val cId = focusedHub?.id ?: "general"
    val cName = focusedHub?.name ?: "课堂记录"
    val hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val isOnlineNow = cm?.activeNetwork != null
    val estDurationSec = (saved.byteCount / 32000f).coerceAtLeast(1f)
    val useOffline = OfflineZhAsrEngine.isModelBundled(context)

    val textAndMeta: Triple<String, Float, Pair<Long, Float>>? = if (useOffline) {
        val res = runCatching { OfflineZhAsrEngine.transcribePcmFile(context, saved.pcmFile) }
        val ok = res.getOrNull()
        if (ok != null && ok.text.isNotBlank()) Triple(ok.text, ok.durationSec, ok.elapsedMs to ok.rtf)
        else {
            recordingPipeline.onRecordingCompleted(
                courseId = cId,
                courseName = cName,
                topic = "随堂录音",
                transcript = null,
                durationSec = estDurationSec,
                errorReason = res.exceptionOrNull()?.message ?: "端侧离线转写结果为空",
                isOnline = isOnlineNow,
                hourOfDay = hourNow,
            )
            return
        }
    } else {
        val res = runCatching { ClassAgentApiClient.transcribeOfflineAudio(saved.pcmFile, baseUrl = backendBaseUrl) }
        val ok = res.getOrNull()
        if (ok != null && ok.text.isNotBlank()) Triple(ok.text, ok.durationSec, ok.elapsedMs to ok.rtf)
        else {
            recordingPipeline.onRecordingCompleted(
                courseId = cId,
                courseName = cName,
                topic = "随堂录音",
                transcript = null,
                durationSec = estDurationSec,
                errorReason = res.exceptionOrNull()?.message ?: if (!isOnlineNow) "当前离线，云端转写不可达" else "云端转写返回为空",
                isOnline = isOnlineNow,
                hourOfDay = hourNow,
            )
            return
        }
    }

    val (text, durationSec, timing) = textAndMeta ?: return
    val rtfStr = "%.3f".format(timing.second)
    val heading = if (useOffline) "端侧离线转写完成" else "云端转写完成"
    val timeLabel = if (useOffline) "离线本地" else "云端 ASR"
    feed.add(
        ChatEntry.AgentText(
            id = "asr-${if (useOffline) "local" else "cloud"}-${System.currentTimeMillis()}",
            text = "**$heading**（${"%.1f".format(durationSec)}s · 耗时 ${timing.first}ms · RTF $rtfStr）\n\n$text",
            timeLabel = timeLabel,
        ),
    )
    recordingPipeline.onRecordingCompleted(
        courseId = cId,
        courseName = cName,
        topic = "随堂录音",
        transcript = text,
        durationSec = durationSec,
        isOnline = isOnlineNow,
        hourOfDay = hourNow,
    )
    listState.animateScrollToItem(feed.lastIndex)
    scope.launch {
        ClassAgentApiClient.syncRagDocuments(
            documents = listOf(
                RagDocPayload(
                    docId = "transcript:${System.currentTimeMillis()}",
                    courseName = cName,
                    sourceKind = "transcript",
                    title = "课堂语音转写",
                    content = text,
                    citationLabel = "课堂录音转写",
                ),
            ),
            baseUrl = backendBaseUrl,
        )
    }
}

internal fun executeUndoActionLog(
    logId: String,
    actionLogs: SnapshotStateList<ActionLogItem>,
    courseHubs: SnapshotStateList<CourseHub>,
    reviewQueue: SnapshotStateList<ReviewQueueItem>,
    feed: SnapshotStateList<ChatEntry>,
): String? {
    val i = actionLogs.indexOfFirst { it.id == logId }
    if (i < 0) return null
    val log = actionLogs[i]
    if (log.undone) return null
    var rollbackNote = ""
    when (log.actionType) {
        "add_todo" -> {
            val targetId = log.targetItemId
            if (!targetId.isNullOrBlank()) {
                val cIdx = courseHubs.indexOfFirst { it.id == log.targetCourseId }
                    .takeIf { it >= 0 }
                    ?: courseHubs.indexOfFirst { hub -> hub.todos.any { it.id == targetId } }
                if (cIdx >= 0) {
                    val hub = courseHubs[cIdx]
                    val nextTodos = hub.todos.filterNot { it.id == targetId }
                    if (nextTodos.size != hub.todos.size) {
                        courseHubs[cIdx] = hub.copy(todos = nextTodos)
                        rollbackNote = "，已移除《${hub.name}》对应待办"
                    }
                }
            }
        }
        "add_schedule" -> {
            val targetId = log.targetItemId
            if (!targetId.isNullOrBlank() && courseHubs.removeAll { it.id == targetId }) {
                rollbackNote = "，已移除自动添加的课程"
            }
        }
        "enqueue_review" -> {
            val targetId = log.targetItemId
            if (!targetId.isNullOrBlank() && reviewQueue.removeAll { it.id == targetId }) {
                rollbackNote = "，已移出遗忘曲线队列"
            }
        }
        "generate_quiz" -> {
            val targetId = log.targetItemId
            if (!targetId.isNullOrBlank() && feed.removeAll { it.id == targetId }) {
                rollbackNote = "，已撤回课后巩固题卡片"
            }
        }
        "add_note" -> {
            val targetId = log.targetItemId
            if (!targetId.isNullOrBlank()) {
                val cIdx = courseHubs.indexOfFirst { hub -> hub.notes.any { it.id == targetId } }
                if (cIdx >= 0) {
                    val hub = courseHubs[cIdx]
                    val nextNotes = hub.notes.filterNot { it.id == targetId }
                    if (nextNotes.size != hub.notes.size) {
                        courseHubs[cIdx] = hub.copy(notes = nextNotes)
                        rollbackNote = "，已移除《${hub.name}》对应笔记"
                    }
                }
            }
        }
    }
    actionLogs[i] = log.copy(undone = true)
    return "已撤销「${log.title}」$rollbackNote"
}

internal fun finishRecordingLocally(
    recordingSeconds: Int,
    liveMarkers: List<String>,
    courseHubs: List<CourseHub>,
    selectedCourseHubId: String?,
    archives: SnapshotStateList<ClassArchiveItem>,
    feed: SnapshotStateList<ChatEntry>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    onStopService: () -> Unit,
) {
    val elapsed = formatDuration(recordingSeconds)
    val count = liveMarkers.size
    val now = Calendar.getInstance()
    val dateLabel = "${now.get(Calendar.MONTH) + 1}月${now.get(Calendar.DAY_OF_MONTH)}日"
    val focusedHub = courseHubs.firstOrNull { it.id == selectedCourseHubId } ?: courseHubs.firstOrNull()
    val activeCourseName = focusedHub?.name ?: "数据结构"
    val archiveId = "rec-${System.currentTimeMillis()}"
    val topicLabel = "现场录音 · $count 个标记（含课后小测）"
    val sampleSegs = listOf(
        AudioTranscriptSegment(0, "课堂开场", "本节《$activeCourseName》现场录音已开始，共捕获 $count 个重点标记。"),
        AudioTranscriptSegment((recordingSeconds / 2).coerceAtLeast(1), "核心片段", "老师重点强调了本节核心推导步骤与易错边界条件。"),
    )
    onStopService()
    archives.add(
        0,
        ClassArchiveItem(
            id = archiveId,
            courseName = activeCourseName,
            topic = topicLabel,
            dateLabel = dateLabel,
            durationLabel = elapsed,
            markerCount = count,
            hasPendingTodo = count > 0,
            durationSeconds = recordingSeconds.coerceAtLeast(60),
            transcriptSegments = sampleSegs,
        ),
    )
    val quizId = "post-quiz-${System.currentTimeMillis()}"
    feed.add(
        ChatEntry.ProactiveCard(
            id = "sum-${System.currentTimeMillis()}",
            kind = AgentCardKind.CLASS_SUMMARY,
            badge = "刚刚结束 · $elapsed",
            title = "《$activeCourseName》录音已存档，并自动生成 3 道课后巩固题",
            body = "共捕获 $count 个手动/快捷标记。完成下方 3 题检测，答错的知识点将自动按 1天 / 3天 / 7天 排入遗忘曲线复习队列。",
            timeHint = "课后闭环已触发",
            actions = listOf(
                AgentCardAction("open_archives", "查看课程资料", isPrimary = true),
                AgentCardAction("dismiss", "知道了"),
            ),
        ),
    )
    feed.add(
        ChatEntry.QuizCard(
            id = quizId,
            title = "《$activeCourseName》课后 3 题巩固",
            subtitle = "答错的知识点将按 1天 → 3天 → 7天 自动排入遗忘曲线",
            questions = LearningLoopEngine.buildPostClassQuizQuestions(activeCourseName, topicLabel),
        ),
    )
    actionLogs.add(
        0,
        ActionLogItem(
            id = "log-quiz-${System.currentTimeMillis()}",
            title = "自动生成课后 3 道巩固题",
            detail = "《$activeCourseName》· 答错自动排入 1/3/7 天遗忘曲线",
            actionType = "generate_quiz",
            targetCourseId = focusedHub?.id,
            targetItemId = quizId,
            timestampLabel = "刚刚",
        ),
    )
}

internal fun executeCardAction(
    entry: ChatEntry.ProactiveCard,
    action: AgentCardAction,
    feed: SnapshotStateList<ChatEntry>,
    courseHubs: SnapshotStateList<CourseHub>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    memories: SnapshotStateList<MemoryItem>,
    soul: AgentSoulConfig,
    scope: CoroutineScope,
    listState: LazyListState,
    onSelectTab: (Int) -> Unit,
    onAcceptedIncrement: () -> Unit,
    onDismissedIncrement: () -> Unit,
    onOpenAudioEvidence: (String?, Int, String?) -> Unit,
    onShowToast: (String) -> Unit,
) {
    val idx = feed.indexOfFirst { it.id == entry.id }
    if (idx < 0) return
    when (action.id) {
        "open_archives" -> onSelectTab(2)
        "add_calendar" -> {
            onAcceptedIncrement()
            feed[idx] = entry.copy(handledLabel = "已写入日历与待办（可撤销）", canUndo = true)
            val targetHubIdx = courseHubs.indexOfFirst { entry.title.contains(it.name) }
            var addedTodoId: String? = null
            var addedCourseId: String? = null
            if (targetHubIdx >= 0) {
                val hub = courseHubs[targetHubIdx]
                addedTodoId = "todo-auto-${System.currentTimeMillis()}"
                addedCourseId = hub.id
                val newTodo = CourseTodoItem(addedTodoId, entry.title.replace("还没完成", "").trim(), "明天 23:59", false, "小研自动创建")
                courseHubs[targetHubIdx] = hub.copy(todos = listOf(newTodo) + hub.todos)
            }
            actionLogs.add(
                0,
                ActionLogItem(
                    id = "log-${System.currentTimeMillis()}",
                    title = "写入日历并创建待办",
                    detail = entry.title,
                    actionType = if (addedTodoId != null) "add_todo" else "add_calendar",
                    targetCourseId = addedCourseId,
                    targetItemId = addedTodoId,
                    timestampLabel = "刚刚",
                ),
            )
            onShowToast("已写入待办，可在「动态」页一键撤销")
        }
        "mark_done" -> {
            onAcceptedIncrement()
            feed[idx] = entry.copy(handledLabel = "已标记完成", canUndo = true)
            actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "标记待办完成", entry.title))
        }
        "plan_evening" -> {
            onAcceptedIncrement()
            feed[idx] = entry.copy(handledLabel = "已生成今晚计划", canUndo = false)
            val callPrefix = soul.userCallName.trim().takeIf { it.isNotEmpty() && it != "你" }?.let { "${it}，" } ?: ""
            feed.add(
                ChatEntry.AgentText(
                    id = "plan-${System.currentTimeMillis()}",
                    text = "${callPrefix}好嘞，已帮你排好今晚：\n• 19:30–20:30《数据结构》实验报告二\n• 20:35–20:45 回顾「拉格朗日中值定理」\n随时可以让我调整时间。",
                    timeLabel = "刚刚",
                ),
            )
            actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "生成今晚学习计划", "已安排 2 项任务"))
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        }
        "start_review" -> {
            onAcceptedIncrement()
            feed[idx] = entry.copy(handledLabel = "已生成随堂小测", canUndo = false)
            feed.add(QuizSampleData.lagrangeQuiz())
            actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "发起随堂复习小测", "拉格朗日中值定理（3 题）"))
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        }
        "play_source" -> onOpenAudioEvidence("a1", 2538, "数据结构")
        "snooze" -> {
            onDismissedIncrement()
            feed[idx] = entry.copy(handledLabel = "已延后至今晚 20:00 提醒", canUndo = true)
            if (memories.none { it.content.contains("晚间 20:00") }) {
                memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", MemoryType.HABIT, "偏好把临时提醒延后到晚间 20:00", "互动学习"))
            }
        }
        "dismiss" -> {
            onDismissedIncrement()
            feed[idx] = entry.copy(handledLabel = "已阅", canUndo = false)
        }
    }
}

internal fun dispatchUserChatMessage(
    rawInput: String,
    attached: PendingAttachment?,
    vm: ClassAgentViewModel,
    scope: CoroutineScope,
    listState: LazyListState,
    feed: SnapshotStateList<ChatEntry>,
    archives: List<ClassArchiveItem>,
    memories: List<MemoryItem>,
    wrongQuestions: List<WrongQuestionItem>,
    courseHubs: List<CourseHub>,
    rapport: RapportMetrics,
    scrollToBottom: suspend () -> Unit,
) {
    val state = vm.current
    val q = if (rawInput.isEmpty() && attached != null) {
        "请帮我分析这份${if (attached.isImage) "图片" else "文件"}：${attached.label}"
    } else rawInput

    val historyTurns = feed.mapNotNull { entry ->
        when (entry) {
            is ChatEntry.UserMessage -> ChatHistoryItem("user", entry.text)
            is ChatEntry.AgentText -> entry.text.removeSuffix("▍").takeIf { it.isNotBlank() }?.let { ChatHistoryItem("assistant", it) }
            is ChatEntry.QuizCard -> ChatHistoryItem(
                "assistant",
                buildString {
                    appendLine("已生成互动小测《${entry.title}》：")
                    entry.questions.forEach { qq ->
                        appendLine("${qq.index}. ${qq.prompt}")
                        appendLine("选项：${qq.options.joinToString(" | ") { "${it.key}.${it.label}" }}")
                        appendLine("正确答案：${qq.correctKey}；解析：${qq.explanation}")
                        entry.selectedAnswers[qq.id]?.let { appendLine("用户选择：$it") }
                    }
                    if (entry.openAnswer.isNotBlank()) appendLine("用户思路解释（${entry.openPrompt ?: "开放作答"}）：${entry.openAnswer}")
                }.trim(),
            )
            is ChatEntry.QuizResultCard -> ChatHistoryItem(
                "assistant",
                buildString {
                    appendLine("已批改《${entry.title}》：得分 ${entry.correctCount}/${entry.totalCount}")
                    entry.rows.forEach { r ->
                        appendLine("第${r.index}题：用户选 ${r.userKey}，正确 ${r.correctKey}（${if (r.isCorrect) "正确" else "错误"}）")
                    }
                    if (entry.wrongExplanations.isNotEmpty()) {
                        appendLine("错题详情：")
                        entry.wrongExplanations.forEach { ex ->
                            appendLine("第${ex.index}题 ${ex.prompt} -> 正确 ${ex.correctKey}.${ex.correctLabel}（用户选 ${ex.userKey}）；解析：${ex.detail}")
                        }
                    }
                }.trim(),
            )
            else -> null
        }
    }.takeLast(12)

    feed.add(ChatEntry.UserMessage("u-${System.currentTimeMillis()}", q, "现在", attached?.label))

    if (CreativeIntentHelpers.wantsWeeklyReport(q)) {
        val note = "${state.soul.userCallName}，这周已记录 ${archives.size} 节课堂、攒下 ${memories.size} 条长期记忆，当前默契 ${rapport.score} 分（${rapport.level}）。${if (wrongQuestions.isNotEmpty()) "还有 ${wrongQuestions.size} 道错题在错题本里等你重练，晚上状态最好时顺手清掉吧。" else "错题本目前清零，状态超稳！"}"
        feed.add(ChatEntry.WeeklyReportCard("wk-${System.currentTimeMillis()}", state.soul.agentName, rapport.score, archives.size, memories.size, wrongQuestions.size, note))
        scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        return
    }
    CreativeIntentHelpers.detectFocusTimer(q)?.let { (taskTitle, totalSec) ->
        feed.add(ChatEntry.FocusTimerCard("tm-${System.currentTimeMillis()}", taskTitle, totalSec))
        scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        return
    }
    val candidateMem = CreativeIntentHelpers.extractMemoryCandidate(q)?.takeIf { cand -> memories.none { it.content == cand } }
    val replyId = "a-${System.currentTimeMillis()}"
    val rawBuffer = StringBuilder()
    var networkDone = false
    var displayedLen = 0
    var timeLabel = "正在检索课程资料…"
    var citationLabel: String? = null
    var receivedAny = false
    var receivedQuizCard = false
    feed.add(ChatEntry.AgentText(replyId, "▍", timeLabel, null, suggestedMemory = candidateMem))

    fun updateReply(
        displayText: String,
        label: String = timeLabel,
        citation: String? = citationLabel,
        evidence: AudioEvidenceRef? = null,
        retryPrompt: String? = null,
    ) {
        val idx = feed.indexOfFirst { it.id == replyId }
        if (idx >= 0) {
            feed[idx] = ChatEntry.AgentText(replyId, displayText, label, citation, evidence, candidateMem, failedRetryPrompt = retryPrompt)
        }
    }

    scope.launch {
        vm.setUserScrolledUp(false)
        vm.setAiStreaming(true)
        vm.setAgentAvatarState(AgentAvatarState.THINKING)
        val focusedCourse = courseHubs.firstOrNull { it.id == state.selectedCourseHubId }?.name
        val l1Context = buildCourseContextSummary(courseHubs, focusedCourse)
        val revealJob = launch {
            var lastRevealNs = 0L
            while (isActive && (!networkDone || displayedLen < rawBuffer.length)) {
                val frameNs = withFrameNanos { it }
                val backlog = rawBuffer.length - displayedLen
                if (backlog > 0) {
                    val elapsedMs = if (lastRevealNs == 0L) 100L else (frameNs - lastRevealNs) / 1_000_000L
                    val stepChars = when {
                        networkDone && backlog > 20 -> (backlog / 5).coerceAtLeast(4)
                        backlog <= 6 -> if (elapsedMs >= 20L) 1 else 0
                        backlog <= 20 -> if (elapsedMs >= 14L) 1 else 0
                        backlog <= 60 -> (backlog / 12).coerceAtLeast(2)
                        else -> (backlog / 8).coerceAtLeast(5)
                    }
                    if (stepChars > 0) {
                        var nextLen = (displayedLen + stepChars).coerceAtMost(rawBuffer.length)
                        if (nextLen < rawBuffer.length && Character.isHighSurrogate(rawBuffer[nextLen - 1])) nextLen++
                        displayedLen = nextLen
                        lastRevealNs = frameNs
                        updateReply(rawBuffer.substring(0, displayedLen) + "▍")
                    }
                }
            }
        }
        try {
            ClassAgentApiClient.streamChat(
                question = q,
                soul = state.soul,
                memories = memories,
                history = historyTurns,
                studyMode = state.studyModeEnabled,
                feynmanMode = state.feynmanModeEnabled,
                focusedCourseName = focusedCourse,
                courseContext = l1Context,
                baseUrl = state.backendBaseUrl,
            ).collect { event ->
                when (event) {
                    is ChatStreamEvent.Meta -> {
                        val isCloud = event.provider == "llm_strong" || event.provider == "llm_fast"
                        citationLabel = event.citationLabel
                        timeLabel = when {
                            !event.citationLabel.isNullOrBlank() -> "已参考 ${event.citationLabel} · 生成中"
                            isCloud -> event.model
                            else -> "后端联调"
                        }
                        if (isCloud) {
                            vm.incrementMonthlyCloudCalls()
                            vm.setBackendHealth(BackendHealth(ok = true, modelSummary = "FastAPI 在线 · ${event.model}"))
                        }
                        if (!receivedAny) updateReply("▍")
                    }
                    is ChatStreamEvent.Delta -> {
                        receivedAny = true
                        vm.setAgentAvatarState(AgentAvatarState.TYPING)
                        val chunk = if (rawBuffer.isEmpty()) event.text.trimStart() else event.text
                        if (chunk.isNotEmpty()) rawBuffer.append(chunk)
                    }
                    is ChatStreamEvent.UiCard -> event.quizCard?.let { card ->
                        receivedQuizCard = true
                        receivedAny = true
                        vm.setAgentAvatarState(AgentAvatarState.TYPING)
                        networkDone = true
                        revealJob.cancel()
                        if (rawBuffer.isNotEmpty()) updateReply(rawBuffer.toString()) else feed.removeAll { it.id == replyId }
                        feed.add(card)
                    }
                    is ChatStreamEvent.Done -> networkDone = true
                }
            }
        } finally {
            networkDone = true
            if (!receivedAny && !receivedQuizCard) {
                revealJob.cancel()
                val (reply, citation) = AgentSoulEngine.craftReply(q, state.soul, memories)
                val ev = LearningLoopEngine.resolveAudioEvidence(reply, citation, q, archives)
                timeLabel = "网络不太稳定 · 本地兜底"
                citationLabel = citation
                updateReply(reply, evidence = ev, retryPrompt = q)
            } else if (rawBuffer.isNotEmpty()) {
                revealJob.join()
                val finalReply = rawBuffer.toString()
                updateReply(finalReply, evidence = LearningLoopEngine.resolveAudioEvidence(finalReply, citationLabel, q, archives))
            } else if (receivedQuizCard) {
                revealJob.cancel()
                feed.removeAll { it.id == replyId }
            } else {
                revealJob.cancel()
            }
            vm.setAgentAvatarState(AgentAvatarState.IDLE)
            vm.setAiStreaming(false)
            if (!vm.current.userScrolledUp) scope.launch { scrollToBottom() }
        }
    }
}
