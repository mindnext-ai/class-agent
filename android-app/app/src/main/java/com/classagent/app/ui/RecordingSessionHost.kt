package com.classagent.app.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import com.classagent.app.asr.OfflineZhAsrEngine
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ChatHistoryItem
import com.classagent.app.data.ChatStreamEvent
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.asr.RecordingAudioResult
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.AudioEvidenceRef
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.RapportMetrics
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.classagent.app.domain.model.buildCourseContextSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

private var activeChatJob: Job? = null
private var activeChatTurnSeq: Long = 0L

/** Persist/display the real file before ASR. The sidecar owns pending delivery until durable save. */
internal fun archiveSavedRecording(
    saved: RecordingAudioResult,
    archives: SnapshotStateList<ClassArchiveItem>,
    markerCount: Int,
) {
    if (archives.any { it.id == saved.sessionId }) return
    val date = Calendar.getInstance().apply { timeInMillis = saved.startedAt }
    val seconds = ((saved.byteCount + 31999L) / 32000L).toInt().coerceAtLeast(1)
    archives.add(
        0,
        ClassArchiveItem(
            id = saved.sessionId,
            courseId = saved.courseId,
            courseName = saved.courseName,
            topic = if (saved.backend.isBlank()) "本机录音" else "原音已保留 · 待转写",
            dateLabel = "${date.get(Calendar.MONTH) + 1}月${date.get(Calendar.DAY_OF_MONTH)}日",
            durationLabel = formatDuration(seconds),
            markerCount = markerCount,
            hasPendingTodo = false,
            durationSeconds = seconds,
            audioFilePath = saved.wavFile.absolutePath,
        ),
    )
}

internal suspend fun processSavedRecordingAudio(
    context: Context,
    saved: RecordingAudioResult,
    backendBaseUrl: String,
    bundle: ClassAgentRuntimeBundle,
    onMessage: (String) -> Unit,
) {
    val archive = bundle.archives.firstOrNull { it.id == saved.sessionId } ?: return
    if (saved.backend.isBlank() || archive.transcriptSegments.isNotEmpty() || archive.topic == "未检测到语音") return
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val isOnline = cm?.activeNetwork != null
    val offline = OfflineZhAsrEngine.isModelBundled(context)
    if (!offline && (saved.backend != backendBaseUrl || !isOnline)) {
        onMessage("原音已保留，连接录制时授权的服务器后可继续转写")
        return
    }
    val windows = try {
        if (offline) {
            OfflineZhAsrEngine.transcribePcmFile(context, saved.wavFile)?.windows
        } else {
            ClassAgentApiClient.transcribeOfflineAudio(saved.wavFile, baseUrl = backendBaseUrl)?.windows
        }
    } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }
    // The archive can be deleted while the network or decoder is active.
    val index = bundle.archives.indexOfFirst { it.id == saved.sessionId }
    if (index < 0 || !saved.wavFile.isFile) return
    if (windows == null) {
        onMessage("转写未完成，原音与已处理片段保留在本机")
        return
    }
    if (windows.isEmpty()) {
        bundle.archives[index] = archive.copy(topic = "未检测到语音")
        onMessage("未检测到语音，已保留原音")
        return
    }
    val text = windows.joinToString("\n") { it.text }
    val duration = saved.byteCount / 32000f
    val entryId = "asr-${saved.sessionId}"
    if (bundle.feed.none { it.id == entryId }) {
        bundle.feed.add(
            ChatEntry.AgentText(
                id = entryId,
                text = "《${saved.courseName}》\n\n$text",
                timeLabel = if (offline) "端侧转写" else "云端转写",
            ),
        )
    }
    if (bundle.courseHubs.any { it.id == saved.courseId }) {
        val decision = bundle.recordingPipeline.onRecordingCompleted(
            courseId = saved.courseId,
            courseName = saved.courseName,
            topic = "随堂录音",
            transcript = text,
            durationSec = duration,
            isOnline = isOnline,
            hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            sessionId = saved.sessionId,
            recordedAt = saved.startedAt,
        )
        if (!decision.succeeded) {
            onMessage(decision.summary)
            return // Keep the ASR checkpoints pending for a safe, idempotent delivery retry.
        }
    } else {
        onMessage("未关联有效课程，已保留原音和转写，未写入其他课程")
    }
    val committed = bundle.archives.indexOfFirst { it.id == saved.sessionId }
    if (committed >= 0) {
        bundle.archives[committed] = archive.copy(
            topic = "课堂录音 · 已转写",
            transcriptSegments = windows.map {
                AudioTranscriptSegment(it.offsetSec, "课堂原音", it.text)
            },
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
            if (!courseHubs.undoPrimarySchedule(log)) return null
            rollbackNote = "，已移除原课次，保留课程资料"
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
    if (rollbackNote.isEmpty()) return null
    actionLogs[i] = log.copy(undone = true)
    return "已撤销「${log.title}」$rollbackNote"
}


internal fun executeCardAction(
    entry: ChatEntry.ProactiveCard,
    action: AgentCardAction,
    feed: SnapshotStateList<ChatEntry>,
    courseHubs: SnapshotStateList<CourseHub>,
    actionLogs: SnapshotStateList<ActionLogItem>,
    reviewQueue: List<ReviewQueueItem>,
    scope: CoroutineScope,
    listState: LazyListState,
    onSelectTab: (Int) -> Unit,
    onAcceptedIncrement: () -> Unit,
    onDismissedIncrement: () -> Unit,
    onShowToast: (String) -> Unit,
) {
    val idx = feed.indexOfFirst { it.id == entry.id }
    if (idx < 0) return
    when (action.id) {
        "open_archives" -> onSelectTab(2)
        "plan_evening" -> {
            val tasks = com.classagent.app.agent.runtime.StudyEvidence.evening(
                courseHubs, reviewQueue, System.currentTimeMillis(),
            )
            if (tasks.isEmpty()) {
                onShowToast("没有未完成待办或到期复习")
                return
            }
            onAcceptedIncrement()
            feed[idx] = entry.copy(handledLabel = "已列出今晚建议", canUndo = false)
            feed.add(
                ChatEntry.AgentText(
                    id = "plan-${System.currentTimeMillis()}",
                    text = tasks.joinToString("\n• ", prefix = "今晚建议，未写入日历\n• "),
                    timeLabel = "刚刚",
                ),
            )
            actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "生成今晚建议", tasks.joinToString("、")))
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        }
        "start_review" -> onSelectTab(1)
        "dismiss" -> {
            onDismissedIncrement()
            feed[idx] = entry.copy(handledLabel = "已阅", canUndo = false)
        }
        else -> onShowToast("此卡片缺少可核验的操作对象，请从课程页操作")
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
    val excerpt = attached?.textExcerpt?.takeIf { it.isNotBlank() }
    val q = when {
        rawInput.isEmpty() && attached != null && excerpt == null -> {
            feed.add(ChatEntry.UserMessage("u-${System.currentTimeMillis()}", attached.label, "现在", attached.label))
            feed.add(
                ChatEntry.AgentText(
                    id = "att-${System.currentTimeMillis()}",
                    text = "当前暂不支持直接解析「${attached.label}」的正文或图片内容，请粘贴相关文字或描述你的具体问题。",
                    timeLabel = "本地提示",
                ),
            )
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            return
        }
        rawInput.isEmpty() && excerpt != null ->
            "请结合附件《${attached.label}》内容进行整理和答疑：\n\n$excerpt"
        rawInput.isNotEmpty() && excerpt != null ->
            "$rawInput\n\n【附件《${attached.label}》摘录】\n$excerpt"
        else -> rawInput
    }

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
        val note = "${state.soul.userCallName}，累计已记录 ${archives.size} 节课堂、攒下 ${memories.size} 条长期记忆，当前默契 ${rapport.score} 分（${rapport.level}）。${if (wrongQuestions.isNotEmpty()) "还有 ${wrongQuestions.size} 道错题在错题本里等你重练，晚上状态最好时顺手清掉吧。" else "错题本目前清零，状态超稳！"}"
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
    var interruptedReason: String? = null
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

    activeChatJob?.cancel()
    val myTurn = ++activeChatTurnSeq
    activeChatJob = scope.launch {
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
                focusedCourseId = state.selectedCourseHubId,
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
                        feed.add(card.copy(courseId = state.selectedCourseHubId))
                    }
                    is ChatStreamEvent.Interrupted -> {
                        interruptedReason = event.reason
                        networkDone = true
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
                timeLabel = interruptedReason ?: "网络不太稳定 · 本地兜底"
                citationLabel = citation
                updateReply(reply, evidence = ev, retryPrompt = q)
            } else if (rawBuffer.isNotEmpty()) {
                if (isActive && interruptedReason == null) revealJob.join() else revealJob.cancel()
                val finalReply = rawBuffer.toString()
                if (interruptedReason != null || !isActive) {
                    timeLabel = interruptedReason ?: "已取消 · 内容可能不完整"
                    updateReply(
                        finalReply,
                        label = timeLabel,
                        evidence = LearningLoopEngine.resolveAudioEvidence(finalReply, citationLabel, q, archives),
                        retryPrompt = q,
                    )
                } else {
                    updateReply(finalReply, evidence = LearningLoopEngine.resolveAudioEvidence(finalReply, citationLabel, q, archives))
                }
            } else if (receivedQuizCard) {
                revealJob.cancel()
                feed.removeAll { it.id == replyId }
            } else {
                revealJob.cancel()
            }
            if (activeChatTurnSeq == myTurn) {
                vm.setAgentAvatarState(AgentAvatarState.IDLE)
                vm.setAiStreaming(false)
                if (!vm.current.userScrolledUp) scope.launch { scrollToBottom() }
            }
        }
    }
}
