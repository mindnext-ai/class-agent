package com.classagent.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import com.classagent.app.asr.RecordingFiles
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.classagent.app.RecordingMarkerBus
import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.SqlitePerceptionStore
import com.classagent.app.agent.runtime.AgentClockScheduler
import com.classagent.app.agent.runtime.AgentNotificationDispatcher
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.ComposeAgentWorkspaceGateway
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.data.CourseScheduleItem
import com.classagent.app.data.IcsScheduleParser
import com.classagent.app.data.PersistedAgentState
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.classagent.app.domain.model.buildRagDocsFromCourses
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
internal class ClassAgentRuntimeBundle(
    val courses: SnapshotStateList<CourseScheduleItem>,
    val courseHubs: SnapshotStateList<CourseHub>,
    val wrongQuestions: SnapshotStateList<WrongQuestionItem>,
    val feed: SnapshotStateList<ChatEntry>,
    val archives: SnapshotStateList<ClassArchiveItem>,
    val actionLogs: SnapshotStateList<ActionLogItem>,
    val reviewQueue: SnapshotStateList<ReviewQueueItem>,
    val memories: SnapshotStateList<MemoryItem>,
    val liveMarkers: SnapshotStateList<String>,
    val agentEventBus: AgentEventBus,
    val agentVerifier: AgentVerifier,
    val agentCoordinator: AgentRuntimeCoordinator,
    val recordingPipeline: AgentRecordingPipeline,
    val journalRevision: MutableLongState,
)

@Composable
internal fun rememberClassAgentRuntimeBundle(
    context: Context,
    initialState: PersistedAgentState,
    vm: ClassAgentViewModel,
    onShowToast: (String) -> Unit,
): ClassAgentRuntimeBundle {
    val courses = remember { mutableStateListOf<CourseScheduleItem>().apply { addAll(initialState.courses) } }
    val courseHubs = remember { mutableStateListOf<CourseHub>().apply { addAll(initialState.courseHubs) } }
    val wrongQuestions = remember { mutableStateListOf<WrongQuestionItem>().apply { addAll(initialState.wrongQuestions) } }
    val feed = remember {
        mutableStateListOf<ChatEntry>().apply {
            addAll(AgentSampleData.initialFeed())
            if (initialState.courses.isNotEmpty()) {
                val briefIdx = indexOfFirst { it is ChatEntry.ProactiveCard && it.kind == AgentCardKind.DAILY_BRIEF }
                if (briefIdx >= 0) set(briefIdx, IcsScheduleParser.buildDynamicBriefCard(initialState.courses))
            }
        }
    }
    val archives = remember { mutableStateListOf<ClassArchiveItem>().apply { addAll(initialState.archives) } }
    val actionLogs = remember { mutableStateListOf<ActionLogItem>().apply { addAll(initialState.actionLogs) } }
    val reviewQueue = remember { mutableStateListOf<ReviewQueueItem>().apply { addAll(initialState.reviewQueue) } }
    val memories = remember { mutableStateListOf<MemoryItem>().apply { addAll(initialState.memories) } }
    val liveMarkers = remember { mutableStateListOf<String>() }

    val agentPerceptionStore = remember { SqlitePerceptionStore(context.applicationContext) }
    DisposableEffect(agentPerceptionStore) {
        onDispose { agentPerceptionStore.close() }
    }
    val journalRevision = remember { mutableLongStateOf(0L) }
    val agentEventBus = remember { AgentEventBus(agentPerceptionStore) }
    val agentBudget = remember { AgentBudgetGovernor() }
    val agentGateway = remember {
        ComposeAgentWorkspaceGateway(
            courseHubs = courseHubs,
            reviewQueue = reviewQueue,
            feed = feed,
            measurements = agentEventBus,
            onNotify = { title, body, reason ->
                AgentNotificationDispatcher.postProactiveNotification(
                    context = context,
                    title = title,
                    body = body,
                    reason = reason,
                    paused = vm.current.agentPaused,
                )
            },
        )
    }
    val agentRegistry = remember { AgentToolRegistry(agentGateway) }
    val pipelineRef = remember { arrayOfNulls<AgentRecordingPipeline>(1) }
    val agentPlanner = remember {
        AgentPlanner(agentRegistry, agentBudget, llmClient = { instructions, snapshot ->
            val url = vm.current.backendBaseUrl
            if (pipelineRef[0]?.cloudOrigin != url || vm.current.agentPaused) null else {
                ClassAgentApiClient.requestPlan(instructions, snapshot, url)
                    ?.takeIf { pipelineRef[0]?.cloudOrigin == url && vm.current.backendBaseUrl == url }
            }
        })
    }
    val agentVerifier = remember { AgentVerifier(agentRegistry, agentBudget) }
    val agentCoordinator = remember {
        AgentRuntimeCoordinator(
            eventBus = agentEventBus,
            registry = agentRegistry,
            budget = agentBudget,
            planner = agentPlanner,
            verifier = agentVerifier,
            initialTrust = AgentTrustConfig(vm.current.autonomyLevel, vm.current.agentPaused),
        )
    }
    val recordingPipeline = remember {
        AgentRecordingPipeline(
            coordinator = agentCoordinator,
            onLogAction = { item -> actionLogs.add(0, item) },
            courses = courseHubs,
            reviews = reviewQueue,
            archives = archives,
            feed = feed,
            gateway = agentGateway,
            allowHomework = { vm.current.enableHomeworkPrompt },
            liveTrust = { AgentTrustConfig(vm.current.autonomyLevel, vm.current.agentPaused) },
            changed = { journalRevision.longValue++ },
            saved = initialState.agentLedger,
        )
    }
    pipelineRef[0] = recordingPipeline
    return remember {
        ClassAgentRuntimeBundle(
            courses = courses,
            courseHubs = courseHubs,
            wrongQuestions = wrongQuestions,
            feed = feed,
            archives = archives,
            actionLogs = actionLogs,
            reviewQueue = reviewQueue,
            memories = memories,
            liveMarkers = liveMarkers,
            agentEventBus = agentEventBus,
            agentVerifier = agentVerifier,
            agentCoordinator = agentCoordinator,
            recordingPipeline = recordingPipeline,
            journalRevision = journalRevision,
        )
    }
}

@Composable
internal fun ClassAgentSideEffects(
    context: Context,
    scope: CoroutineScope,
    bundle: ClassAgentRuntimeBundle,
    vm: ClassAgentViewModel,
    uiState: ClassAgentUiState,
    currentMonthKey: String,
    listState: LazyListState,
) {
    val committed = remember { mutableStateOf<PersistedAgentState?>(null) }
    LaunchedEffect(uiState.autonomyLevel, uiState.agentPaused) {
        bundle.agentCoordinator.updateTrustConfig(AgentTrustConfig(uiState.autonomyLevel, uiState.agentPaused))
        AgentNotificationDispatcher.syncPausedState(context, uiState.agentPaused, uiState.autonomyLevel.key)
    }
    LaunchedEffect(bundle) {
        while (true) {
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                bundle.recordingPipeline.reconcile(cm?.activeNetwork != null)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                vm.showToast("学习事件尚未提交，将再次检查")
            }
            delay(60_000)
        }
    }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    RecordingMarkerBus.requestRescan()
                    // Reactivate pending facts through the same policy, never replay tools directly.
                    try {
                        bundle.recordingPipeline.replayOfflineActions(isOnline = true)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        vm.showToast("已保留待处理任务，稍后重试")
                    }
                }
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
    LaunchedEffect(
        bundle.journalRevision.longValue,
        bundle.feed.filterIsInstance<ChatEntry.QuizCard>().filter { it.courseId != null && !it.submitted },
        uiState.enableHomeworkPrompt,
        uiState.enableDailyBrief,
        uiState.enableClassReminder,
        uiState.soul,
        bundle.memories.toList(),
        bundle.archives.toList(),
        bundle.courses.toList(),
        bundle.courseHubs.toList(),
        bundle.wrongQuestions.toList(),
        bundle.actionLogs.toList(),
        bundle.reviewQueue.toList(),
        uiState.acceptedCount,
        uiState.undoneCount,
        uiState.dismissedCount,
        uiState.studyModeEnabled,
        uiState.backendBaseUrl,
        uiState.autonomyLevel,
        uiState.agentPaused,
        uiState.onboardingCompleted,
        uiState.monthlyCloudCalls,
    ) {
        val saved = PersistedAgentState(
            soul = uiState.soul,
            memories = bundle.memories.toList(),
            archives = bundle.archives.toList(),
            actionLogs = bundle.actionLogs.toList(),
            acceptedCount = uiState.acceptedCount,
            undoneCount = uiState.undoneCount,
            dismissedCount = uiState.dismissedCount,
            studyModeEnabled = uiState.studyModeEnabled,
            backendBaseUrl = uiState.backendBaseUrl,
            courses = bundle.courses.toList(),
            wrongQuestions = bundle.wrongQuestions.toList(),
            courseHubs = bundle.courseHubs.toList(),
            reviewQueue = bundle.reviewQueue.toList(),
            autonomyLevelKey = uiState.autonomyLevel.key,
            agentPaused = uiState.agentPaused,
            onboardingCompleted = uiState.onboardingCompleted,
            monthlyCloudCalls = uiState.monthlyCloudCalls,
            cloudCallsMonthKey = uiState.cloudCallsMonthKey.ifBlank { currentMonthKey },
            agentLedger = bundle.recordingPipeline.serialize(),
            enableHomeworkPrompt = uiState.enableHomeworkPrompt,
            enableClassReminder = uiState.enableClassReminder,
            enableDailyBrief = uiState.enableDailyBrief,
        )
        val result = withContext(Dispatchers.IO) { AgentLocalStore.save(context, saved) }
        if (result.isFailure) {
            committed.value = null
            vm.showToast("本地保存失败，已保留上一版，未同步变更")
            return@LaunchedEffect
        }
        committed.value = saved
        runCatching {
            bundle.recordingPipeline.acknowledgeSaved()
            withContext(Dispatchers.IO) {
                RecordingFiles.acknowledge(
                    context.noBackupFilesDir,
                    saved.archives.filter {
                        it.audioFilePath != null &&
                            (it.transcriptSegments.isNotEmpty() || it.topic == "未检测到语音" || it.topic == "本机录音")
                    }.map { it.id },
                )
            }
        }.onFailure { vm.showToast("存档已写入，等待确认处理进度") }
    }
    val state = committed.value
    val scheduleSig = state?.let { RuntimeSyncSignatures.scheduleSignature(it.courseHubs, it.reviewQueue) }
    LaunchedEffect(scheduleSig) {
        if (state != null) {
            withContext(Dispatchers.IO) {
                AgentClockScheduler.rescheduleAll(context, state.courseHubs, state.reviewQueue)
            }
        }
    }
    LaunchedEffect(uiState.backendBaseUrl) {
        vm.setBackendHealth(ClassAgentApiClient.checkHealth(uiState.backendBaseUrl))
    }
    val origin = remember(bundle.journalRevision.longValue) { bundle.recordingPipeline.cloudOrigin }
    val ragSig = state?.let { RuntimeSyncSignatures.ragSignature(it.courseHubs) }
    LaunchedEffect(ragSig, state?.backendBaseUrl, origin, uiState.agentPaused) {
        if (state == null || state.agentPaused || uiState.agentPaused || origin.isBlank() ||
            state.backendBaseUrl != origin || state.courseHubs.isEmpty()
        ) return@LaunchedEffect
        delay(750L)
        val docs = withContext(Dispatchers.Default) { buildRagDocsFromCourses(state.courseHubs) }
        if (docs.isNotEmpty() && !ClassAgentApiClient.syncRagDocuments(documents = docs, replacePrefix = "hub:", baseUrl = origin)) {
            vm.showToast("云端索引未更新，本机资料已保存")
        }
    }
    LaunchedEffect(uiState.isRecording) {
        if (uiState.isRecording) {
            vm.setRecordingSeconds(0)
            while (vm.current.isRecording) {
                delay(1000)
                vm.setRecordingSeconds(vm.current.recordingSeconds + 1)
            }
        }
    }
    LaunchedEffect(Unit) {
        RecordingMarkerBus.events.collect { event ->
            val label = if (event.signalType == "confused") "没听懂" else "重要"
            val src = if (event.source == "headset") "耳机" else "通知栏"
            val stamp = formatDuration(vm.current.recordingSeconds)
            bundle.liveMarkers.add(0, "[$stamp] $label · $src")
            bundle.feed.add(
                ChatEntry.AgentText(
                    id = "mk-${System.currentTimeMillis()}",
                    text = "已帮你打点「$label」（来源：$src）",
                    timeLabel = "刚刚",
                    citationLabel = stamp,
                ),
            )
            scope.launch { listState.animateScrollToItem(bundle.feed.lastIndex) }
        }
    }
    LaunchedEffect(uiState.topToastMessage) {
        if (uiState.topToastMessage != null) {
            delay(1700L)
            vm.showToast(null)
        }
    }
}
