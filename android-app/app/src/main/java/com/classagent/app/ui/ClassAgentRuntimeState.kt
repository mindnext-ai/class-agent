package com.classagent.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    val agentPerceptionStore = remember { SqlitePerceptionStore(context) }
    val agentEventBus = remember { AgentEventBus(agentPerceptionStore) }
    val agentBudget = remember { AgentBudgetGovernor() }
    val agentGateway = remember {
        ComposeAgentWorkspaceGateway(
            courseHubs = courseHubs,
            reviewQueue = reviewQueue,
            feed = feed,
            onNotify = { title, body, reason ->
                onShowToast("$title · $body")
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
    val agentPlanner = remember { AgentPlanner(agentRegistry, agentBudget) }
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
            onNotify = { title, body, reason ->
                onShowToast("$title · $body")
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
    LaunchedEffect(uiState.autonomyLevel, uiState.agentPaused) {
        bundle.agentCoordinator.updateTrustConfig(AgentTrustConfig(uiState.autonomyLevel, uiState.agentPaused))
        AgentNotificationDispatcher.syncPausedState(context, uiState.agentPaused)
    }
    LaunchedEffect(bundle.courseHubs.toList()) {
        AgentClockScheduler.rescheduleAll(context, bundle.courseHubs.toList())
    }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val count = bundle.recordingPipeline.replayOfflineActions(isOnline = true)
                    if (count > 0) vm.showToast("网络已恢复，已自动补执行 $count 项排队动作")
                }
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
    LaunchedEffect(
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
        AgentLocalStore.save(
            context,
            PersistedAgentState(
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
                cloudCallsMonthKey = currentMonthKey,
            ),
        )
    }
    LaunchedEffect(uiState.backendBaseUrl) {
        vm.setBackendHealth(ClassAgentApiClient.checkHealth(uiState.backendBaseUrl))
    }
    LaunchedEffect(bundle.courseHubs.toList(), uiState.backendBaseUrl) {
        val docs = buildRagDocsFromCourses(bundle.courseHubs.toList())
        ClassAgentApiClient.syncRagDocuments(documents = docs, replacePrefix = "hub:", baseUrl = uiState.backendBaseUrl)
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
