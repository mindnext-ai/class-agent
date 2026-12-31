package com.classagent.app.ui

import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.AudioEvidenceRef
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseKnowledgePoint
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.QuizExplanation
import com.classagent.app.domain.model.QuizGradingRow
import com.classagent.app.domain.model.QuizQuestion
import com.classagent.app.domain.model.RapportMetrics
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.classagent.app.domain.model.buildCourseContextSummary
import com.classagent.app.domain.model.buildRagDocsFromCourses
import android.app.Activity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.res.Configuration
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import android.app.Activity as AndroidActivity
import android.view.WindowManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.R
import com.classagent.app.RecordingMarkerBus
import com.classagent.app.asr.OfflineZhAsrEngine
import com.classagent.app.asr.QuickVoiceRecorder
import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.SqlitePerceptionStore
import com.classagent.app.agent.runtime.AgentClockScheduler
import com.classagent.app.agent.runtime.AgentNotificationDispatcher
import com.classagent.app.agent.runtime.AgentOnboardingOverlay
import com.classagent.app.agent.runtime.AgentPrivacyAndUsageSection
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.ComposeAgentWorkspaceGateway
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ChatHistoryItem
import com.classagent.app.data.ChatStreamEvent
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.data.CourseScheduleItem
import com.classagent.app.data.IcsScheduleParser
import com.classagent.app.data.PersistedAgentState
import com.classagent.app.data.RagDocPayload
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.components.PrismalGlassMenu
import com.styropyr0.prismal.components.PrismalGlassMenuDivider
import com.styropyr0.prismal.components.PrismalGlassMenuItem
import com.styropyr0.prismal.components.PrismalGlassToggle
import com.styropyr0.prismal.interactive.PrismalPressRipple
import com.styropyr0.prismal.components.prismalMenuAnchor
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun ClassAgentComposeApp(
    onRequestStartRecording: (onStarted: () -> Unit, onDenied: () -> Unit) -> Unit,
    onStopRecording: () -> Unit,
    openTabRequest: Int = -1,
    openTabSignal: Int = 0,
    onRequestNotificationPermission: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val initialState = remember { AgentLocalStore.load(context) }
    val currentMonthKey = remember {
        java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    }
    val vm: ClassAgentViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ClassAgentViewModel(initialState, currentMonthKey) as T
        },
    )
    val uiState by vm.uiState.collectAsState()
    val trackedState = uiState

    var selectedTab by VmStateProp({ trackedState.selectedTab.let { vm.current.selectedTab } }, { vm.selectTab(it) }) // 0=对话, 1=课程表, 2=课程, 3=资料, 4=动态
    LaunchedEffect(openTabSignal) {
        if (openTabRequest in 0..4) {
            selectedTab = openTabRequest
        }
    }
    var hideTabBarForModal by VmStateProp({ trackedState.hideTabBarForModal.let { vm.current.hideTabBarForModal } }, { vm.setHideTabBarForModal(it) })
    LaunchedEffect(selectedTab) {
        if (selectedTab != 1) hideTabBarForModal = false
    }
    val systemDark = isSystemInDarkTheme()
    var darkThemeOverride by VmStateProp({ trackedState.darkThemeOverride.let { vm.current.darkThemeOverride } }, { vm.setDarkThemeOverride(it) })
    val darkTheme = darkThemeOverride ?: systemDark
    var chromaticEnabled by VmStateProp({ trackedState.chromaticEnabled.let { vm.current.chromaticEnabled } }, { vm.setChromaticEnabled(it) })
    var enableClassReminder by VmStateProp({ trackedState.enableClassReminder.let { vm.current.enableClassReminder } }, { vm.setEnableClassReminder(it) })
    var enableDailyBrief by VmStateProp({ trackedState.enableDailyBrief.let { vm.current.enableDailyBrief } }, { vm.setEnableDailyBrief(it) })
    var enableHomeworkPrompt by VmStateProp({ trackedState.enableHomeworkPrompt.let { vm.current.enableHomeworkPrompt } }, { vm.setEnableHomeworkPrompt(it) })

    var isRecording by VmStateProp({ trackedState.isRecording.let { vm.current.isRecording } }, { vm.setRecording(it) })
    var agentAvatarState by VmStateProp({ trackedState.agentAvatarState.let { vm.current.agentAvatarState } }, { vm.setAgentAvatarState(it) })
    var recordingSeconds by VmStateProp({ trackedState.recordingSeconds.let { vm.current.recordingSeconds } }, { vm.setRecordingSeconds(it) })
    var showLiveSheet by VmStateProp({ trackedState.showLiveSheet.let { vm.current.showLiveSheet } }, { vm.setShowLiveSheet(it) })
    var consentAccepted by VmStateProp({ trackedState.consentAccepted.let { vm.current.consentAccepted } }, { vm.setConsentAccepted(it) })
    var showConsentDialog by VmStateProp({ trackedState.showConsentDialog.let { vm.current.showConsentDialog } }, { vm.setShowConsentDialog(it) })
    var showAttachMenu by VmStateProp({ trackedState.showAttachMenu.let { vm.current.showAttachMenu } }, { vm.setShowAttachMenu(it) })
    var attachMenuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var showModeMenu by VmStateProp({ trackedState.showModeMenu.let { vm.current.showModeMenu } }, { vm.setShowModeMenu(it) })
    var modeMenuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var pendingAttachment by VmStateProp({ trackedState.pendingAttachment.let { vm.current.pendingAttachment } }, { vm.setPendingAttachment(it) })
    var showSearchDialog by VmStateProp({ trackedState.showSearchDialog.let { vm.current.showSearchDialog } }, { vm.setShowSearchDialog(it) })
    var showSettingsOverlay by VmStateProp({ trackedState.showSettingsOverlay.let { vm.current.showSettingsOverlay } }, { vm.setShowSettingsOverlay(it) })
    var searchQuery by VmStateProp({ trackedState.searchQuery.let { vm.current.searchQuery } }, { vm.setSearchQuery(it) })
    var isMuted by VmStateProp({ trackedState.isMuted.let { vm.current.isMuted } }, { vm.setMuted(it) })
    var inputText by VmStateProp({ trackedState.inputText.let { vm.current.inputText } }, { vm.setInputText(it) })
    var topToastMessage by VmStateProp({ trackedState.topToastMessage.let { vm.current.topToastMessage } }, { vm.showToast(it) })
    LaunchedEffect(topToastMessage) {
        if (topToastMessage != null) {
            kotlinx.coroutines.delay(1700L)
            topToastMessage = null
        }
    }

    val courses = remember { mutableStateListOf<CourseScheduleItem>().apply { addAll(initialState.courses) } }
    val courseHubs = remember { mutableStateListOf<CourseHub>().apply { addAll(initialState.courseHubs) } }
    var selectedCourseHubId by VmStateProp({ trackedState.selectedCourseHubId.let { vm.current.selectedCourseHubId } }, { vm.setSelectedCourseHubId(it) })
    var saveToCourseEntry by VmStateProp({ trackedState.saveToCourseEntry.let { vm.current.saveToCourseEntry } }, { vm.setSaveToCourseEntry(it) })
    var saveTargetKind by VmStateProp({ trackedState.saveTargetKind.let { vm.current.saveTargetKind } }, { vm.setSaveTargetKind(it) }) // "note" | "kp" | "todo"
    val quickVoiceRecorder = remember { QuickVoiceRecorder(context) }
    var isQuickVoiceRecording by VmStateProp({ trackedState.isQuickVoiceRecording.let { vm.current.isQuickVoiceRecording } }, { vm.setQuickVoiceRecording(it) })
    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            topToastMessage = "已授予麦克风权限，可长按输入框语音提问"
        } else {
            topToastMessage = "需要麦克风权限才能使用语音提问"
        }
    }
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
    var soul by VmStateProp({ trackedState.soul.let { vm.current.soul } }, { vm.setSoul(it) })
    var studyModeEnabled by VmStateProp({ trackedState.studyModeEnabled.let { vm.current.studyModeEnabled } }, { vm.setStudyModeEnabled(it) })
    var feynmanModeEnabled by VmStateProp({ trackedState.feynmanModeEnabled.let { vm.current.feynmanModeEnabled } }, { vm.setFeynmanModeEnabled(it) })
    var autonomyLevel by VmStateProp({ trackedState.autonomyLevel.let { vm.current.autonomyLevel } }, { vm.setAutonomyLevel(it) })
    var agentPaused by VmStateProp({ trackedState.agentPaused.let { vm.current.agentPaused } }, { vm.setAgentPaused(it) })
    var onboardingCompleted by VmStateProp({ trackedState.onboardingCompleted.let { vm.current.onboardingCompleted } }, { if (it) vm.completeOnboarding() })
    var monthlyCloudCalls by VmStateProp({ trackedState.monthlyCloudCalls.let { vm.current.monthlyCloudCalls } }, { vm.incrementMonthlyCloudCalls() })
    val agentPerceptionStore = remember { SqlitePerceptionStore(context) }
    val agentEventBus = remember { AgentEventBus(agentPerceptionStore) }
    val agentBudget = remember { AgentBudgetGovernor() }
    val agentGateway = remember {
        ComposeAgentWorkspaceGateway(
            courseHubs = courseHubs,
            reviewQueue = reviewQueue,
            feed = feed,
            onNotify = { title, body, reason ->
                topToastMessage = "$title · $body"
                AgentNotificationDispatcher.postProactiveNotification(
                    context = context,
                    title = title,
                    body = body,
                    reason = reason,
                    paused = agentPaused,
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
            initialTrust = AgentTrustConfig(autonomyLevel, agentPaused),
        )
    }
    val recordingPipeline = remember {
        AgentRecordingPipeline(
            coordinator = agentCoordinator,
            onLogAction = { item -> actionLogs.add(0, item) },
            onNotify = { title, body, reason ->
                topToastMessage = "$title · $body"
                AgentNotificationDispatcher.postProactiveNotification(
                    context = context,
                    title = title,
                    body = body,
                    reason = reason,
                    paused = agentPaused,
                )
            },
        )
    }
    LaunchedEffect(autonomyLevel, agentPaused) {
        agentCoordinator.updateTrustConfig(AgentTrustConfig(autonomyLevel, agentPaused))
        AgentNotificationDispatcher.syncPausedState(context, agentPaused)
    }
    LaunchedEffect(courseHubs.toList()) {
        AgentClockScheduler.rescheduleAll(context, courseHubs.toList())
    }
    DisposableEffect(context) {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                scope.launch {
                    val count = recordingPipeline.replayOfflineActions(isOnline = true)
                    if (count > 0) {
                        topToastMessage = "网络已恢复，已自动补执行 $count 项排队动作"
                    }
                }
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }
    var backendBaseUrl by VmStateProp({ trackedState.backendBaseUrl.let { vm.current.backendBaseUrl } }, { vm.updateBackendBaseUrl(it) })
    var selectedArchiveDetail by VmStateProp({ trackedState.selectedArchiveDetail.let { vm.current.selectedArchiveDetail } }, { vm.setSelectedArchiveDetail(it) })
    var activeAudioEvidence by VmStateProp({ trackedState.activeAudioEvidence.let { vm.current.activeAudioEvidence } }, { vm.setActiveAudioEvidence(it) })
    var backendHealth by VmStateProp({ trackedState.backendHealth.let { vm.current.backendHealth } }, { vm.setBackendHealth(it) })
    var acceptedCount by VmStateProp({ trackedState.acceptedCount.let { vm.current.acceptedCount } }, { vm.incrementAccepted() })
    var undoneCount by VmStateProp({ trackedState.undoneCount.let { vm.current.undoneCount } }, { vm.incrementUndone() })
    var dismissedCount by VmStateProp({ trackedState.dismissedCount.let { vm.current.dismissedCount } }, { vm.incrementDismissed() })
    val rapport = AgentSoulEngine.computeRapport(memories, acceptedCount, undoneCount, dismissedCount)
    val liveMarkers = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()
    var isAiStreaming by VmStateProp({ trackedState.isAiStreaming.let { vm.current.isAiStreaming } }, { vm.setAiStreaming(it) })
    var userScrolledUp by VmStateProp({ trackedState.userScrolledUp.let { vm.current.userScrolledUp } }, { vm.setUserScrolledUp(it) })
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val showScrollToBottom by remember {
        derivedStateOf {
            if (selectedTab != 0 || feed.isEmpty()) return@derivedStateOf false
            if (userScrolledUp) return@derivedStateOf canScrollForward
            if (isAiStreaming) return@derivedStateOf false
            canScrollForward
        }
    }

    LaunchedEffect(canScrollForward) {
        if (!canScrollForward) {
            userScrolledUp = false
        }
    }

    val chatNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 4f) {
                    userScrolledUp = true
                }
                return Offset.Zero
            }
        }
    }

    suspend fun scrollToAbsoluteBottom() {
        val lastIdx = feed.lastIndex
        if (lastIdx < 0) return
        listState.animateScrollToItem(lastIdx)
        repeat(45) {
            withFrameNanos { }
            if (userScrolledUp) return
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return
            val viewportBottom = info.viewportEndOffset - info.afterContentPadding
            val remaining = (lastVisible.offset + lastVisible.size) - viewportBottom
            if (remaining <= 1) return
            val step = (remaining * 0.28f).coerceIn(2f, remaining.toFloat())
            listState.scrollBy(step)
        }
    }

    LaunchedEffect(isAiStreaming, userScrolledUp) {
        if (!isAiStreaming || userScrolledUp) return@LaunchedEffect
        while (isActive && isAiStreaming && !userScrolledUp) {
            withFrameNanos { }
            if (userScrolledUp || listState.isScrollInProgress) continue
            val info = listState.layoutInfo
            val lastIdx = info.totalItemsCount - 1
            if (lastIdx < 0) continue
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: continue
            if (lastVisible.index < lastIdx) {
                runCatching { listState.scrollBy(72f) }
            } else {
                val viewportBottom = info.viewportEndOffset - info.afterContentPadding
                val remaining = (lastVisible.offset + lastVisible.size) - viewportBottom
                if (remaining > 1) {
                    val step = (remaining * 0.24f).coerceIn(1.5f, remaining.toFloat())
                    runCatching { listState.scrollBy(step) }
                }
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val name = AttachmentAndExportHelpers.queryDisplayName(context, uri, "已选图片")
            pendingAttachment = PendingAttachment(label = name, isImage = true)
            Toast.makeText(context, "已添加图片：$name", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            pendingAttachment = PendingAttachment(label = "相机拍照.jpg", isImage = true, previewBitmap = bitmap)
            Toast.makeText(context, "已拍摄照片，输入问题后发送", Toast.LENGTH_SHORT).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val name = AttachmentAndExportHelpers.queryDisplayName(context, uri, "已选文件")
            pendingAttachment = PendingAttachment(label = name, isImage = false)
            Toast.makeText(context, "已添加文件：$name", Toast.LENGTH_SHORT).show()
        }
    }

    val voiceQueryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    val icsPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.onSuccess { raw ->
                val parsed = IcsScheduleParser.parse(raw)
                if (parsed.isNotEmpty()) {
                    courses.clear()
                    courses.addAll(parsed)
                    val briefIdx = feed.indexOfFirst { it is ChatEntry.ProactiveCard && it.kind == AgentCardKind.DAILY_BRIEF }
                    val newBrief = IcsScheduleParser.buildDynamicBriefCard(parsed)
                    if (briefIdx >= 0) feed[briefIdx] = newBrief else feed.add(0, newBrief)
                    actionLogs.add(0, ActionLogItem("ics-${System.currentTimeMillis()}", "导入课程表（.ics）", "共同步 ${parsed.size} 节课程"))
                    Toast.makeText(context, "已导入 ${parsed.size} 节课程，今日简报已更新", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "未在文件中识别到课程事件（VEVENT）", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "读取 .ics 文件失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Auto-persist core Agent state whenever Soul, Memories, Archives, Courses, WrongQuestions, Logs, Study Mode, or Rapport change
    LaunchedEffect(
        soul,
        memories.toList(),
        archives.toList(),
        courses.toList(),
        courseHubs.toList(),
        wrongQuestions.toList(),
        actionLogs.toList(),
        reviewQueue.toList(),
        acceptedCount,
        undoneCount,
        dismissedCount,
        studyModeEnabled,
        backendBaseUrl,
        autonomyLevel,
        agentPaused,
        onboardingCompleted,
        monthlyCloudCalls,
    ) {
        AgentLocalStore.save(
            context,
            PersistedAgentState(
                soul = soul,
                memories = memories.toList(),
                archives = archives.toList(),
                actionLogs = actionLogs.toList(),
                acceptedCount = acceptedCount,
                undoneCount = undoneCount,
                dismissedCount = dismissedCount,
                studyModeEnabled = studyModeEnabled,
                backendBaseUrl = backendBaseUrl,
                courses = courses.toList(),
                wrongQuestions = wrongQuestions.toList(),
                courseHubs = courseHubs.toList(),
                reviewQueue = reviewQueue.toList(),
                autonomyLevelKey = autonomyLevel.key,
                agentPaused = agentPaused,
                onboardingCompleted = onboardingCompleted,
                monthlyCloudCalls = monthlyCloudCalls,
                cloudCallsMonthKey = currentMonthKey,
            ),
        )
    }

    LaunchedEffect(backendBaseUrl) {
        backendHealth = ClassAgentApiClient.checkHealth(backendBaseUrl)
    }

    // Auto-sync course hubs (chapters, todos, knowledge points, notes, mind map) to Hybrid RAG index
    LaunchedEffect(courseHubs.toList(), backendBaseUrl) {
        val docs = buildRagDocsFromCourses(courseHubs.toList())
        ClassAgentApiClient.syncRagDocuments(
            documents = docs,
            replacePrefix = "hub:",
            baseUrl = backendBaseUrl,
        )
    }

    // Live timer while recording
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0
            while (isRecording) {
                delay(1000)
                recordingSeconds += 1
            }
        }
    }

    // Direct native Kotlin event stream from RecordingForegroundService (notification & headset buttons)
    LaunchedEffect(Unit) {
        RecordingMarkerBus.events.collect { event ->
            val label = if (event.signalType == "confused") "没听懂" else "重要"
            val src = if (event.source == "headset") "耳机" else "通知栏"
            val stamp = formatDuration(recordingSeconds)
            liveMarkers.add(0, "[$stamp] $label · $src")
            feed.add(
                ChatEntry.AgentText(
                    id = "mk-${System.currentTimeMillis()}",
                    text = "已帮你打点「$label」（来源：$src）",
                    timeLabel = "刚刚",
                    citationLabel = stamp,
                ),
            )
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        }
    }

    val tokens = remember(darkTheme) { if (darkTheme) DarkDesignTokens else LightDesignTokens }
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val backdrop = rememberPrismalGlassLayer()
    val contentBackdrop = rememberPrismalGlassLayer()
    val backdropPainter = remember(darkTheme) { AmbientBackdropPainter(darkTheme) }
    val bgColor = tokens.background
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottomRaw = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val imeVisible = imeBottomRaw > navBottom + 24.dp
    val imeBottomAnimated by animateDpAsState(
        targetValue = if (imeVisible) imeBottomRaw else navBottom,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 180, easing = LinearEasing),
        label = "imeLinearLift",
    )
    LaunchedEffect(imeVisible) {
        if (imeVisible && selectedTab == 0 && feed.isNotEmpty()) {
            listState.animateScrollToItem(feed.lastIndex)
        }
    }
    // Calm cool-slate palette backed by WCAG-verified DesignColorTokens
    val inkColor = tokens.textPrimary
    val subInkColor = tokens.textSecondary
    val accentColor = tokens.accent
    val chromatic = if (chromaticEnabled) 0.25f else 0f

    fun startRecordingFlow() {
        if (!consentAccepted) {
            showConsentDialog = true
        } else {
            onRequestStartRecording(
                {
                    isRecording = true
                    liveMarkers.clear()
                },
                { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
            )
        }
    }

    fun undoActionLog(logId: String) {
        val i = actionLogs.indexOfFirst { it.id == logId }
        if (i < 0) return
        val log = actionLogs[i]
        if (log.undone) return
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
                if (!targetId.isNullOrBlank()) {
                    val removed = courseHubs.removeAll { it.id == targetId }
                    if (removed) rollbackNote = "，已移除自动添加的课程"
                }
            }
            "enqueue_review" -> {
                val targetId = log.targetItemId
                if (!targetId.isNullOrBlank()) {
                    val removed = reviewQueue.removeAll { it.id == targetId }
                    if (removed) rollbackNote = "，已移出遗忘曲线队列"
                }
            }
            "generate_quiz" -> {
                val targetId = log.targetItemId
                if (!targetId.isNullOrBlank()) {
                    val removed = feed.removeAll { it.id == targetId }
                    if (removed) rollbackNote = "，已撤回课后巩固题卡片"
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
        undoneCount += 1
        topToastMessage = "已撤销「${log.title}」$rollbackNote"
    }

    fun openAudioEvidence(archiveId: String?, timestampSec: Int, fallbackCourseName: String? = null) {
        val target = archives.firstOrNull { it.id == archiveId }
            ?: fallbackCourseName?.let { name -> archives.firstOrNull { it.courseName.contains(name) || name.contains(it.courseName) } }
            ?: archives.firstOrNull()
        if (target != null) {
            activeAudioEvidence = target to timestampSec.coerceIn(0, target.durationSeconds.coerceAtLeast(1))
        } else {
            topToastMessage = "暂无可回听的课堂录音档案"
        }
    }

    fun stopRecordingFlow() {
        val elapsed = formatDuration(recordingSeconds)
        val count = liveMarkers.size
        val now = java.util.Calendar.getInstance()
        val dateLabel = "${now.get(java.util.Calendar.MONTH) + 1}月${now.get(java.util.Calendar.DAY_OF_MONTH)}日"
        val focusedHub = courseHubs.firstOrNull { it.id == selectedCourseHubId } ?: courseHubs.firstOrNull()
        val activeCourseName = focusedHub?.name ?: "数据结构"
        val archiveId = "rec-${System.currentTimeMillis()}"
        val topicLabel = "现场录音 · $count 个标记（含课后小测）"
        val sampleSegs = listOf(
            AudioTranscriptSegment(0, "课堂开场", "本节《$activeCourseName》现场录音已开始，共捕获 $count 个重点标记。"),
            AudioTranscriptSegment((recordingSeconds / 2).coerceAtLeast(1), "核心片段", "老师重点强调了本节核心推导步骤与易错边界条件。"),
        )
        onStopRecording()
        isRecording = false
        showLiveSheet = false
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
        topToastMessage = "已结束录音并自动生成 3 道课后巩固题"
        scope.launch { listState.animateScrollToItem(feed.lastIndex) }
    }

    // Collect saved 16kHz PCM recordings: prefer on-device offline ASR when bundled, else cloud backend ASR.
    // Routes BOTH success AND transcription failures into the real 5-layer AgentRecordingPipeline.
    LaunchedEffect(Unit) {
        RecordingMarkerBus.audioFiles.collect { saved ->
            val focusedHub = courseHubs.firstOrNull { it.id == selectedCourseHubId } ?: courseHubs.firstOrNull()
            val cId = focusedHub?.id ?: "general"
            val cName = focusedHub?.name ?: "课堂记录"
            val nowCal = java.util.Calendar.getInstance()
            val hourNow = nowCal.get(java.util.Calendar.HOUR_OF_DAY)
            val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val isOnlineNow = cm?.activeNetwork != null
            val estDurationSec = (saved.byteCount / 32000f).coerceAtLeast(1f)

            if (OfflineZhAsrEngine.isModelBundled(context)) {
                val res = runCatching {
                    OfflineZhAsrEngine.transcribePcmFile(context, saved.pcmFile)
                }
                val okRes = res.getOrNull()
                if (okRes != null && okRes.text.isNotBlank()) {
                    val rtfStr = "%.3f".format(okRes.rtf)
                    feed.add(
                        ChatEntry.AgentText(
                            id = "asr-${System.currentTimeMillis()}",
                            text = "**端侧离线转写完成**（${"%.1f".format(okRes.durationSec)}s · 耗时 ${okRes.elapsedMs}ms · RTF $rtfStr）\n\n${okRes.text}",
                            timeLabel = "离线本地",
                        ),
                    )
                    recordingPipeline.onRecordingCompleted(
                        courseId = cId,
                        courseName = cName,
                        topic = "随堂录音",
                        transcript = okRes.text,
                        durationSec = okRes.durationSec,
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
                                    content = okRes.text,
                                    citationLabel = "课堂录音转写",
                                ),
                            ),
                            baseUrl = backendBaseUrl,
                        )
                    }
                } else {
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
                }
            } else {
                val res = runCatching {
                    ClassAgentApiClient.transcribeOfflineAudio(
                        pcmFile = saved.pcmFile,
                        baseUrl = backendBaseUrl,
                    )
                }
                val okRes = res.getOrNull()
                if (okRes != null && okRes.text.isNotBlank()) {
                    val rtfStr = "%.3f".format(okRes.rtf)
                    feed.add(
                        ChatEntry.AgentText(
                            id = "asr-cloud-${System.currentTimeMillis()}",
                            text = "**云端转写完成**（${"%.1f".format(okRes.durationSec)}s · 耗时 ${okRes.elapsedMs}ms · RTF $rtfStr）\n\n${okRes.text}",
                            timeLabel = "云端 ASR",
                        ),
                    )
                    recordingPipeline.onRecordingCompleted(
                        courseId = cId,
                        courseName = cName,
                        topic = "随堂录音",
                        transcript = okRes.text,
                        durationSec = okRes.durationSec,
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
                                    content = okRes.text,
                                    citationLabel = "课堂录音转写",
                                ),
                            ),
                            baseUrl = backendBaseUrl,
                        )
                    }
                } else {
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
                }
            }
        }
    }

    fun sendUserMessage(overrideText: String? = null) {
        val attached = if (overrideText == null) pendingAttachment else null
        val rawQ = (overrideText ?: inputText).trim()
        if (rawQ.isEmpty() && attached == null) return
        val q = if (rawQ.isEmpty() && attached != null) "请帮我分析这份${if (attached.isImage) "图片" else "文件"}：${attached.label}" else rawQ
        if (overrideText == null) {
            inputText = ""
            pendingAttachment = null
        }

        // Capture multi-turn conversation history BEFORE appending the new turn
        // Include FULL quiz questions, options, user answers, and wrong explanations so the Agent can explain accurately!
        val historyTurns = feed.mapNotNull { entry ->
            when (entry) {
                is ChatEntry.UserMessage -> ChatHistoryItem("user", entry.text)
                is ChatEntry.AgentText -> entry.text.removeSuffix("▍").takeIf { it.isNotBlank() }?.let { ChatHistoryItem("assistant", it) }
                is ChatEntry.QuizCard -> {
                    val detail = buildString {
                        appendLine("已生成互动小测《${entry.title}》：")
                        entry.questions.forEach { qq ->
                            appendLine("${qq.index}. ${qq.prompt}")
                            val opts = qq.options.joinToString(" | ") { "${it.key}.${it.label}" }
                            appendLine("选项：$opts")
                            appendLine("正确答案：${qq.correctKey}；解析：${qq.explanation}")
                            entry.selectedAnswers[qq.id]?.let { appendLine("用户选择：$it") }
                        }
                        if (entry.openAnswer.isNotBlank()) {
                            appendLine("用户思路解释（${entry.openPrompt ?: "开放作答"}）：${entry.openAnswer}")
                        }
                    }.trim()
                    ChatHistoryItem("assistant", detail)
                }
                is ChatEntry.QuizResultCard -> {
                    val detail = buildString {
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
                    }.trim()
                    ChatHistoryItem("assistant", detail)
                }
                else -> null
            }
        }.takeLast(12)

        feed.add(
            ChatEntry.UserMessage(
                id = "u-${System.currentTimeMillis()}",
                text = q,
                timeLabel = "现在",
                attachmentLabel = attached?.label,
            ),
        )

        // Creative Widget 1: Weekly Learning Report card
        if (CreativeIntentHelpers.wantsWeeklyReport(q)) {
            val note = "${soul.userCallName}，这周已记录 ${archives.size} 节课堂、攒下 ${memories.size} 条长期记忆，当前默契 ${rapport.score} 分（${rapport.level}）。${if (wrongQuestions.isNotEmpty()) "还有 ${wrongQuestions.size} 道错题在错题本里等你重练，晚上状态最好时顺手清掉吧。" else "错题本目前清零，状态超稳！"}"
            feed.add(
                ChatEntry.WeeklyReportCard(
                    id = "wk-${System.currentTimeMillis()}",
                    agentName = soul.agentName,
                    rapportScore = rapport.score,
                    archiveCount = archives.size,
                    memoryCount = memories.size,
                    wrongCount = wrongQuestions.size,
                    summaryNote = note,
                ),
            )
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            return
        }

        // Creative Widget 2: Live in-chat Focus Pomodoro Timer
        CreativeIntentHelpers.detectFocusTimer(q)?.let { (taskTitle, totalSec) ->
            feed.add(
                ChatEntry.FocusTimerCard(
                    id = "tm-${System.currentTimeMillis()}",
                    taskTitle = taskTitle,
                    totalSeconds = totalSec,
                ),
            )
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            return
        }

        // Creative Feature 3: Auto-memory suggestion chip extracted from user message
        val candidateMem = CreativeIntentHelpers.extractMemoryCandidate(q)?.takeIf { cand ->
            memories.none { it.content == cand }
        }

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
                feed[idx] = ChatEntry.AgentText(
                    id = replyId,
                    text = displayText,
                    timeLabel = label,
                    citationLabel = citation,
                    audioEvidence = evidence,
                    suggestedMemory = candidateMem,
                    failedRetryPrompt = retryPrompt,
                )
            }
        }

        scope.launch {
            userScrolledUp = false
            isAiStreaming = true
            agentAvatarState = AgentAvatarState.THINKING
            val focusedCourse = courseHubs.firstOrNull { it.id == selectedCourseHubId }?.name
            val l1Context = buildCourseContextSummary(courseHubs.toList(), focusedCourse)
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
                            if (nextLen < rawBuffer.length && Character.isHighSurrogate(rawBuffer[nextLen - 1])) {
                                nextLen++
                            }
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
                    soul = soul,
                    memories = memories.toList(),
                    history = historyTurns,
                    studyMode = studyModeEnabled,
                    feynmanMode = feynmanModeEnabled,
                    focusedCourseName = focusedCourse,
                    courseContext = l1Context,
                    baseUrl = backendBaseUrl,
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
                                monthlyCloudCalls += 1
                                backendHealth = BackendHealth(ok = true, modelSummary = "FastAPI 在线 · ${event.model}")
                            }
                            if (!receivedAny) updateReply("▍")
                        }
                        is ChatStreamEvent.Delta -> {
                            receivedAny = true
                            agentAvatarState = AgentAvatarState.TYPING
                            // Strip leading whitespace/newlines from first chunk; append to VSync-paced reveal buffer
                            val chunk = if (rawBuffer.isEmpty()) event.text.trimStart() else event.text
                            if (chunk.isNotEmpty()) {
                                rawBuffer.append(chunk)
                            }
                        }
                        is ChatStreamEvent.UiCard -> {
                            event.quizCard?.let { card ->
                                receivedQuizCard = true
                                receivedAny = true
                                agentAvatarState = AgentAvatarState.TYPING
                                networkDone = true
                                revealJob.cancel()
                                if (rawBuffer.isNotEmpty()) {
                                    updateReply(rawBuffer.toString())
                                } else {
                                    feed.removeAll { it.id == replyId }
                                }
                                feed.add(card)
                            }
                        }
                        is ChatStreamEvent.Done -> {
                            networkDone = true
                        }
                    }
                }
            } finally {
                networkDone = true
                if (!receivedAny && !receivedQuizCard) {
                    revealJob.cancel()
                    val (reply, citation) = AgentSoulEngine.craftReply(q, soul, memories)
                    val ev = LearningLoopEngine.resolveAudioEvidence(reply, citation, q, archives)
                    timeLabel = "网络不太稳定 · 本地兜底"
                    citationLabel = citation
                    updateReply(reply, evidence = ev, retryPrompt = q)
                } else if (rawBuffer.isNotEmpty()) {
                    // Let remaining buffered characters finish gliding smoothly before stripping cursor
                    revealJob.join()
                    val finalReply = rawBuffer.toString()
                    val ev = LearningLoopEngine.resolveAudioEvidence(finalReply, citationLabel, q, archives)
                    updateReply(finalReply, evidence = ev)
                } else if (receivedQuizCard) {
                    revealJob.cancel()
                    feed.removeAll { it.id == replyId }
                } else {
                    revealJob.cancel()
                }
                agentAvatarState = AgentAvatarState.IDLE
                isAiStreaming = false
                if (!userScrolledUp) {
                    scope.launch { scrollToAbsoluteBottom() }
                }
            }
        }
    }

    fun handleCardAction(entry: ChatEntry.ProactiveCard, action: AgentCardAction) {
        val idx = feed.indexOfFirst { it.id == entry.id }
        if (idx < 0) return
        when (action.id) {
            "open_archives" -> selectedTab = 2
            "add_calendar" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已写入日历与待办（可撤销）", canUndo = true)
                val targetHubIdx = courseHubs.indexOfFirst { entry.title.contains(it.name) }
                var addedTodoId: String? = null
                var addedCourseId: String? = null
                if (targetHubIdx >= 0) {
                    val hub = courseHubs[targetHubIdx]
                    addedTodoId = "todo-auto-${System.currentTimeMillis()}"
                    addedCourseId = hub.id
                    val newTodo = CourseTodoItem(
                        id = addedTodoId,
                        title = entry.title.replace("还没完成", "").trim(),
                        dueLabel = "明天 23:59",
                        done = false,
                        sourceHint = "小研自动创建",
                    )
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
                topToastMessage = "已写入待办，可在「动态」页一键撤销"
            }
            "mark_done" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已标记完成", canUndo = true)
                actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "标记待办完成", entry.title))
            }
            "plan_evening" -> {
                acceptedCount += 1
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
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已生成随堂小测", canUndo = false)
                feed.add(QuizSampleData.lagrangeQuiz())
                actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "发起随堂复习小测", "拉格朗日中值定理（3 题）"))
                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            }
            "play_source" -> openAudioEvidence(archiveId = "a1", timestampSec = 2538, fallbackCourseName = "数据结构")
            "snooze" -> {
                dismissedCount += 1
                feed[idx] = entry.copy(handledLabel = "已延后至今晚 20:00 提醒", canUndo = true)
                if (memories.none { it.content.contains("晚间 20:00") }) {
                    memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", MemoryType.HABIT, "偏好把临时提醒延后到晚间 20:00", "互动学习"))
                }
            }
            "dismiss" -> {
                dismissedCount += 1
                feed[idx] = entry.copy(handledLabel = "已阅", canUndo = false)
            }
        }
    }

    fun launchVoiceQuery() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            topToastMessage = "请先授予麦克风权限后再长按语音提问"
            return
        }
        if (!isQuickVoiceRecording) {
            if (quickVoiceRecorder.start()) {
                isQuickVoiceRecording = true
                agentAvatarState = AgentAvatarState.RECORDING
                topToastMessage = "正在聆听（Paraformer-zh）· 再次长按结束"
            } else {
                topToastMessage = "麦克风初始化失败，请重试"
            }
        } else {
            isQuickVoiceRecording = false
            agentAvatarState = AgentAvatarState.THINKING
            topToastMessage = "正在识别语音…"
            scope.launch {
                val pcmFile = quickVoiceRecorder.stopAndGetFile()
                val recognized = if (pcmFile != null) {
                    if (OfflineZhAsrEngine.isModelBundled(context)) {
                        runCatching { OfflineZhAsrEngine.transcribePcmFile(context, pcmFile)?.text }.getOrNull()
                    } else {
                        runCatching { ClassAgentApiClient.transcribeOfflineAudio(pcmFile, baseUrl = backendBaseUrl)?.text }.getOrNull()
                    }
                } else null
                agentAvatarState = AgentAvatarState.IDLE
                if (!recognized.isNullOrBlank()) {
                    inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
                    topToastMessage = "已识别：${recognized.take(18)}"
                } else {
                    topToastMessage = "未检测到有效语音，请重试"
                }
            }
        }
    }

    // Ensure in-app darkTheme toggle drives isSystemInDarkTheme() inside all PrismalAGSL components
    val baseConfig = LocalConfiguration.current
    val themedConfig = remember(baseConfig, darkTheme) {
        Configuration(baseConfig).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (darkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }

    val rootView = LocalView.current
    SideEffect {
        val window = (rootView.context as? AndroidActivity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, rootView)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalConfiguration provides themedConfig) {
    // Linear drawer push reveal: 0f = closed, 1f = drawer open & main screen rounded + pushed right
    val drawerProgress by animateFloatAsState(
        targetValue = if (showSearchDialog) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 240, easing = LinearEasing),
        label = "drawerLinearProgress",
    )
    val drawerSearchResults = if (searchQuery.trim().isEmpty()) emptyList()
    else buildList {
        val q = searchQuery.trim()
        feed.forEach { entry ->
            when (entry) {
                is ChatEntry.ProactiveCard -> if (entry.title.contains(q, true) || entry.body.contains(q, true)) add("卡片：${entry.title}")
                is ChatEntry.AgentText -> if (entry.text.contains(q, true)) add("回复：${entry.text.take(40)}")
                is ChatEntry.UserMessage -> if (entry.text.contains(q, true)) add("提问：${entry.text}")
                is ChatEntry.QuizCard -> if (entry.title.contains(q, true)) add("小测：${entry.title}")
                is ChatEntry.QuizResultCard -> if (entry.title.contains(q, true)) add("批改：${entry.title}")
                is ChatEntry.FocusTimerCard -> if (entry.taskTitle.contains(q, true)) add("专注：${entry.taskTitle}")
                is ChatEntry.WeeklyReportCard -> add("本周学习周报")
            }
        }
        memories.filter { it.content.contains(q, true) }.forEach { add("记忆：${it.content}") }
    }.take(8)

    val hasFocusedCourse = courseHubs.any { it.id == selectedCourseHubId }
    val focusPillExtra = if (hasFocusedCourse) 44.dp else 0.dp
    val attachmentExtra = if (pendingAttachment != null) 60.dp else 0.dp

    BackHandler(enabled = showSettingsOverlay) {
        showSettingsOverlay = false
    }
    BackHandler(enabled = showSearchDialog) {
        showSearchDialog = false
    }
    BackHandler(enabled = showModeMenu) {
        showModeMenu = false
    }
    BackHandler(enabled = showAttachMenu) {
        showAttachMenu = false
    }

    val drawerOuterBg = if (darkTheme) Color(0xFF050505) else Color(0xFFF7F7F7)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(drawerOuterBg),
    ) {
        val drawerWidthPx = with(LocalDensity.current) { (maxWidth * 0.80f).toPx() }
        val mainCornerRadius = (28f * drawerProgress).dp

        // Layer 0: Side drawer revealed underneath the main screen
        if (drawerProgress > 0.001f) {
            GlassSideDrawerContent(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.80f)
                    .graphicsLayer {
                        translationX = -drawerWidthPx * (1f - drawerProgress) * 0.22f
                    },
                darkTheme = darkTheme,
                agentName = soul.agentName,
                selectedTab = selectedTab,
                wrongCount = wrongQuestions.size,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                searchResults = drawerSearchResults,
                inkColor = inkColor,
                subInkColor = subInkColor,
                accentColor = accentColor,
                onSelectTab = { selectedTab = it },
                onQuickAction = { action ->
                    selectedTab = 0
                    when (action) {
                        "retry_wrong" -> {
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
                                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                            } else {
                                Toast.makeText(context, "错题本目前是空的", Toast.LENGTH_SHORT).show()
                            }
                        }
                        "weekly_report" -> sendUserMessage("生成本周学习周报")
                        "openui_dashboard" -> sendUserMessage("请用 ```openui 生成一个学习状态互动看板，包含 StatGrid、Tabs（内含 DonutChart 学科时间占比、BarChart 本周每日专注、LineChart 正确率趋势）、Timeline 今晚规划、SliderCalc 每日复习时长滑块、Accordion 常见疑问、以及可点击 Button")
                        "pomodoro" -> sendUserMessage("陪我开启 25 分钟番茄钟")
                        "mindmap" -> sendUserMessage("用思维导图梳理一下微分中值定理家族")
                        "quiz_python" -> sendUserMessage("用 3 道选择题测试一下我的 Python")
                        "study_mode" -> {
                            studyModeEnabled = true
                            feynmanModeEnabled = false
                            Toast.makeText(context, "已切换为陪学引导模式", Toast.LENGTH_SHORT).show()
                        }
                        "feynman_mode" -> {
                            feynmanModeEnabled = true
                            studyModeEnabled = false
                            Toast.makeText(context, "已切换为费曼教学模式", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenSettings = { showSettingsOverlay = true },
                onDismiss = { showSearchDialog = false },
            )
        }

        // Layer 1+: Main screen pushes right linearly & rounds its corners (0dp -> 28dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = drawerWidthPx * drawerProgress
                    shape = RoundedCornerShape(mainCornerRadius)
                    clip = drawerProgress > 0.001f
                    shadowElevation = if (drawerProgress > 0.001f) 18.dp.toPx() * drawerProgress else 0f
                }
                .then(
                    if (drawerProgress > 0.001f) {
                        Modifier.border(
                            width = 0.6.dp,
                            color = if (darkTheme) Color.White.copy(alpha = 0.14f * drawerProgress)
                            else Color.Black.copy(alpha = 0.09f * drawerProgress),
                            shape = RoundedCornerShape(mainCornerRadius),
                        )
                    } else Modifier,
                ),
        ) {
        // Layer 1: Recorded scrolling content layer (plain background + scrollable pages)
        // EdgeProgressiveBlur & floating bottom dock sample THIS layer so cards/text
        // visibly blur and fade underneath the status bar, header, and bottom dock.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .prismalGlassLayer(contentBackdrop),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .prismalGlassLayer(backdrop),
            ) {
                backdropPainter.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density)
            }

            when (selectedTab) {
                0 -> {
                    val chatTopPad = statusTop + if (isRecording) 152.dp else 98.dp
                    val chatBottomPad = imeBottomAnimated + (if (imeVisible) 92.dp else 164.dp) + focusPillExtra + attachmentExtra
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
                                        onUiNodeClick = { prompt -> sendUserMessage(prompt) },
                                        onShare = {
                                            AttachmentAndExportHelpers.shareMarkdown(context, "${soul.agentName} · 学习笔记", entry.text)
                                        },
                                        onSaveToCourse = { saveToCourseEntry = entry },
                                        onRetry = { prompt -> sendUserMessage(prompt) },
                                        onPlayAudioEvidence = { ev ->
                                            openAudioEvidence(ev.archiveId, ev.timestampSec, ev.courseName)
                                        },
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
                                                if (i >= 0) {
                                                    feed[i] = entry.copy(memorySaved = true)
                                                }
                                                if (memories.none { it.content == memText }) {
                                                    memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", MemoryType.PROFILE, memText, "对话自动提取", pinned = true))
                                                    acceptedCount += 1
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
                                        onAction = { handleCardAction(entry, it) },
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
                                        if (i >= 0) {
                                            feed[i] = entry.copy(openAnswer = text)
                                        }
                                    },
                                    onSubmit = {
                                        val i = feed.indexOfFirst { it.id == entry.id }
                                        if (i >= 0) {
                                            feed[i] = entry.copy(submitted = true)
                                            val answerSummary = entry.questions.joinToString("、") { q -> entry.selectedAnswers[q.id] ?: "-" }
                                            val userBubbleText = buildString {
                                                append("已完成「${entry.title}」答案：$answerSummary。")
                                                if (entry.openAnswer.isNotBlank()) {
                                                    append("\n我的思路：${entry.openAnswer.trim()}")
                                                }
                                                append("请批改。")
                                            }
                                            feed.add(
                                                ChatEntry.UserMessage(
                                                    id = "qa-${System.currentTimeMillis()}",
                                                    text = userBubbleText,
                                                    timeLabel = "现在",
                                                ),
                                            )
                                            val rows = entry.questions.map { q ->
                                                val userKey = entry.selectedAnswers[q.id] ?: "-"
                                                QuizGradingRow(q.index, userKey, q.correctKey, userKey == q.correctKey)
                                            }
                                            val wrongExplanations = entry.questions.mapNotNull { qq ->
                                                val userKey = entry.selectedAnswers[qq.id] ?: "-"
                                                if (userKey == qq.correctKey) null
                                                else {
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
                                            }
                                            if (wrongExplanations.isNotEmpty()) {
                                                topToastMessage = "已将 ${wrongExplanations.size} 道错题按 1/3/7 天排入遗忘曲线复习队列"
                                            }
                                            val correctCount = rows.count { it.isCorrect }
                                            val accuracy = if (entry.questions.isNotEmpty()) correctCount.toDouble() / entry.questions.size else 0.0
                                            val matchedHub = courseHubs.firstOrNull { entry.title.contains(it.name) } ?: courseHubs.firstOrNull()
                                            val qNowMs = System.currentTimeMillis()
                                            val qHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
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
                                                com.classagent.app.agent.perception.AgentEvent(
                                                    id = "evt-quiz-$qNowMs",
                                                    type = com.classagent.app.agent.perception.AgentEventType.QUIZ_COMPLETED,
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
                                            actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "批改随堂小测", "${entry.title}：$correctCount/${entry.questions.size}", reason = "测验完成触发掌握度与复习闭环更新", resultSummary = "正确率 ${(accuracy * 100).toInt()}%"))
                                            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                                        }
                                    },
                                )
                                is ChatEntry.QuizResultCard -> QuizGradingResultCardView(
                                    entry = entry,
                                    darkTheme = darkTheme,
                                    inkColor = inkColor,
                                    subInkColor = subInkColor,
                                    accentColor = accentColor,
                                    onAskFollowUp = { followUp -> sendUserMessage(followUp) },
                                )
                                is ChatEntry.FocusTimerCard -> FocusTimerCardView(
                                    entry = entry,
                                    darkTheme = darkTheme,
                                    inkColor = inkColor,
                                    subInkColor = subInkColor,
                                    accentColor = accentColor,
                                    onComplete = { taskTitle, mins ->
                                        acceptedCount += 1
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

                1 -> ScheduleTabView(
                    courseHubs = courseHubs,
                    importedCourses = courses,
                    backdrop = backdrop,
                    chromatic = chromatic,
                    tokens = tokens,
                    darkTheme = darkTheme,
                    topPadding = statusTop + 8.dp,
                    bottomPadding = navBottom + 104.dp,
                    onImportIcs = { icsPickerLauncher.launch(arrayOf("text/calendar", "*/*")) },
                    onOpenCourse = { course ->
                        selectedCourseHubId = course.id
                        selectedTab = 2
                    },
                    onStartCourseRecording = { course ->
                        selectedCourseHubId = course.id
                        selectedTab = 0
                        startRecordingFlow()
                        topToastMessage = "已开始《${course.name}》随堂录音"
                    },
                    onUpdateCourse = { updated ->
                        val idx = courseHubs.indexOfFirst { it.id == updated.id }
                        if (idx >= 0) {
                            val prev = courseHubs[idx]
                            courseHubs[idx] = updated
                            val bNow = System.currentTimeMillis()
                            val bHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                            val prevDone = prev.todos.associate { it.id to it.done }
                            updated.todos.forEach { t ->
                                val wasDone = prevDone[t.id]
                                if (wasDone == false && t.done) {
                                    agentEventBus.publish(
                                        com.classagent.app.agent.perception.AgentEvent(
                                            id = "evt-todo-done-${t.id}-$bNow",
                                            type = com.classagent.app.agent.perception.AgentEventType.TODO_COMPLETED,
                                            courseId = updated.id,
                                            courseName = updated.name,
                                            payload = mapOf("todoId" to t.id, "title" to t.title),
                                            timestampEpochMs = bNow,
                                        ),
                                        hourOfDay = bHour,
                                    )
                                } else if (!t.done && t.dueLabel.contains("逾期")) {
                                    agentEventBus.publish(
                                        com.classagent.app.agent.perception.AgentEvent(
                                            id = "evt-todo-overdue-${t.id}-$bNow",
                                            type = com.classagent.app.agent.perception.AgentEventType.TODO_OVERDUE,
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
                                    com.classagent.app.agent.perception.AgentEvent(
                                        id = "evt-note-add-${updated.id}-$bNow",
                                        type = com.classagent.app.agent.perception.AgentEventType.NOTE_ADDED,
                                        courseId = updated.id,
                                        courseName = updated.name,
                                        payload = mapOf("noteTitle" to (updated.notes.firstOrNull()?.title ?: "")),
                                        timestampEpochMs = bNow,
                                    ),
                                    hourOfDay = bHour,
                                )
                            }
                        }
                    },
                    onSaveCourse = { saved ->
                        val idx = courseHubs.indexOfFirst { it.id == saved.id }
                        if (idx >= 0) {
                            courseHubs[idx] = saved
                            topToastMessage = "已更新课程《${saved.name}》"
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
                            topToastMessage = "已添加课程《${saved.name}》"
                        }
                    },
                    onDeleteCourse = { courseId ->
                        val removed = courseHubs.firstOrNull { it.id == courseId }
                        courseHubs.removeAll { it.id == courseId }
                        if (selectedCourseHubId == courseId) selectedCourseHubId = null
                        if (removed != null) topToastMessage = "已删除课程《${removed.name}》"
                    },
                    onModalSheetVisibleChanged = { hideTabBarForModal = it },
                )

                2 -> CoursesTabView(
                    courseHubs = courseHubs,
                    selectedCourseId = selectedCourseHubId,
                    onSelectCourse = { selectedCourseHubId = it },
                    onUpdateCourse = { updated ->
                        val idx = courseHubs.indexOfFirst { it.id == updated.id }
                        if (idx >= 0) {
                            val prev = courseHubs[idx]
                            courseHubs[idx] = updated
                            val bNow = System.currentTimeMillis()
                            val bHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                            val prevDone = prev.todos.associate { it.id to it.done }
                            updated.todos.forEach { t ->
                                val wasDone = prevDone[t.id]
                                if (wasDone == false && t.done) {
                                    agentEventBus.publish(
                                        com.classagent.app.agent.perception.AgentEvent(
                                            id = "evt-todo-done-${t.id}-$bNow",
                                            type = com.classagent.app.agent.perception.AgentEventType.TODO_COMPLETED,
                                            courseId = updated.id,
                                            courseName = updated.name,
                                            payload = mapOf("todoId" to t.id, "title" to t.title),
                                            timestampEpochMs = bNow,
                                        ),
                                        hourOfDay = bHour,
                                    )
                                } else if (!t.done && t.dueLabel.contains("逾期")) {
                                    agentEventBus.publish(
                                        com.classagent.app.agent.perception.AgentEvent(
                                            id = "evt-todo-overdue-${t.id}-$bNow",
                                            type = com.classagent.app.agent.perception.AgentEventType.TODO_OVERDUE,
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
                                    com.classagent.app.agent.perception.AgentEvent(
                                        id = "evt-note-add-${updated.id}-$bNow",
                                        type = com.classagent.app.agent.perception.AgentEventType.NOTE_ADDED,
                                        courseId = updated.id,
                                        courseName = updated.name,
                                        payload = mapOf("noteTitle" to (updated.notes.firstOrNull()?.title ?: "")),
                                        timestampEpochMs = bNow,
                                    ),
                                    hourOfDay = bHour,
                                )
                            }
                        }
                    },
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
                            mindMap = CourseMindMapNode(
                                id = "mm-${System.currentTimeMillis()}",
                                title = "$name 知识体系",
                                mastery = KnowledgeMastery.LEARNING,
                            ),
                        )
                        courseHubs.add(0, created)
                        selectedCourseHubId = created.id
                        topToastMessage = "已创建课程《$name》"
                    },
                    archives = archives,
                    wrongQuestions = wrongQuestions,
                    onOpenArchive = { selectedArchiveDetail = it },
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
                            selectedTab = 0
                            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                        }
                    },
                    onGenerateWeeklyReport = {
                        selectedTab = 0
                        sendUserMessage("生成本周学习周报")
                    },
                    onAskAi = { prompt, feynman ->
                        if (feynman) {
                            feynmanModeEnabled = true
                            studyModeEnabled = false
                        }
                        selectedTab = 0
                        sendUserMessage(prompt)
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
                            val added = CourseNoteItem(
                                id = "note-${System.currentTimeMillis()}",
                                title = title,
                                content = content,
                                dateLabel = "刚刚",
                            )
                            courseHubs[idx] = c.copy(notes = listOf(added) + c.notes)
                            val nNow = System.currentTimeMillis()
                            agentEventBus.publish(
                                com.classagent.app.agent.perception.AgentEvent(
                                    id = "evt-note-lib-${added.id}",
                                    type = com.classagent.app.agent.perception.AgentEventType.NOTE_ADDED,
                                    courseId = c.id,
                                    courseName = c.name,
                                    payload = mapOf("noteId" to added.id, "title" to title),
                                    timestampEpochMs = nNow,
                                ),
                                hourOfDay = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
                            )
                            topToastMessage = "已存入《${c.name}》资料库"
                        }
                    },
                    onOpenArchive = { selectedArchiveDetail = it },
                    onAskAiAboutItem = { courseId, prompt ->
                        if (courseId != null) selectedCourseHubId = courseId
                        selectedTab = 0
                        sendUserMessage(prompt)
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
                        autonomyLevel = level
                        topToastMessage = "已切换为「${level.label}」"
                    },
                    onToggleAgentPaused = { paused ->
                        val wasPaused = agentPaused
                        agentPaused = paused
                        agentCoordinator.updateTrustConfig(AgentTrustConfig(autonomyLevel, paused))
                        if (wasPaused && !paused) {
                            scope.launch {
                                val nowMs = System.currentTimeMillis()
                                val hourNow = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                                val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                                val isOnlineNow = cm?.activeNetwork != null
                                val snap = agentEventBus.buildSnapshot(
                                    courses = courseHubs.map {
                                        com.classagent.app.agent.perception.CourseStateSummary(
                                            courseId = it.id,
                                            courseName = it.name,
                                            noteCount = it.notes.size,
                                            pendingTodoCount = it.pendingTodoCount,
                                        )
                                    },
                                    remainingTodayCourses = 0,
                                    upcomingDeadlines = courseHubs.flatMap { h -> h.todos.filter { !it.done }.map { "${h.name}: ${it.title}" } },
                                    streakDays = 1,
                                    dueReviewCount = reviewQueue.count { it.stageIndex < 3 },
                                    nowEpochMs = nowMs,
                                )
                                val processed = recordingPipeline.resumeFromPause(snap, hourNow, false, isOnlineNow)
                                topToastMessage = if (processed > 0) "已恢复自主行动并汇总处理 $processed 条事件" else "已恢复小研自主行动"
                            }
                        } else {
                            topToastMessage = if (paused) "已暂停自主行动（仅感知记录事件）" else "已恢复小研自主行动"
                        }
                    },
                    onCompleteReviewRound = { reviewId ->
                        val rIdx = reviewQueue.indexOfFirst { it.id == reviewId }
                        if (rIdx >= 0) {
                            val updated = LearningLoopEngine.advanceReviewStage(reviewQueue[rIdx])
                            reviewQueue[rIdx] = updated
                            acceptedCount += 1
                            topToastMessage = if (updated.stageIndex >= 3) {
                                "已巩固「${updated.knowledgePointTitle}」，7天留存达标！"
                            } else {
                                "已完成本轮复习，已推进至「${LearningLoopEngine.reviewStageLabel(updated.stageIndex)}」"
                            }
                        }
                    },
                    onPracticeReviewItem = { item ->
                        item.courseId?.let { selectedCourseHubId = it }
                        feed.add(
                            ChatEntry.QuizCard(
                                id = "rq-quiz-${System.currentTimeMillis()}",
                                title = "遗忘曲线重练 · ${item.knowledgePointTitle}",
                                subtitle = "当前阶段：${LearningLoopEngine.reviewStageLabel(item.stageIndex)} · 《${item.courseName}》",
                                questions = listOf(
                                    QuizQuestion(
                                        id = "q-${item.id}",
                                        index = 1,
                                        prompt = item.questionPrompt,
                                        options = item.options,
                                        correctKey = item.correctKey,
                                        explanation = item.explanation,
                                    ),
                                ),
                            ),
                        )
                        selectedTab = 0
                        scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                    },
                    onUndoActionLog = { logId -> undoActionLog(logId) },
                    onDiscussInChat = { courseId, prompt ->
                        if (courseId != null) selectedCourseHubId = courseId
                        selectedTab = 0
                        sendUserMessage(prompt)
                    },
                    onOpenCourse = { courseId ->
                        selectedCourseHubId = courseId
                        selectedTab = 2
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

        // Layer 2: Top progressive Gaussian blur + floating 3-part Agent header (Tab 0)
        EdgeProgressiveBlur(
            backdrop = contentBackdrop,
            height = statusTop + if (selectedTab == 0 && isRecording) 160.dp else if (selectedTab == 0) 120.dp else 22.dp,
            edgeColor = bgColor,
            isTop = true,
            blurRadiusDp = 20.dp,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (selectedTab == 0) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    // Left: circular liquid-glass Search button
                    PrismalGlassSurface(
                        backdrop = contentBackdrop,
                        onClick = { showSearchDialog = true },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(44.dp),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        blurRadius = 10.dp,
                        tint = if (darkTheme) Color(0xFF363739) else Color.White,
                        tintAlpha = if (darkTheme) 0.72f else 0.70f,
                        chromaticAberration = if (chromaticEnabled) 0.25f else 0f,
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = TablerIcons.Search,
                                contentDescription = "搜索",
                                tint = inkColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    // Center: state-driven animated mascot avatar + overlapping clean white name/status pill
                    val effectiveAvatarState = if (isRecording && agentAvatarState == AgentAvatarState.IDLE) {
                        AgentAvatarState.RECORDING
                    } else {
                        agentAvatarState
                    }
                    val avatarRes = when (effectiveAvatarState) {
                        AgentAvatarState.IDLE -> R.raw.avatar_idle
                        AgentAvatarState.THINKING -> R.raw.avatar_thinking
                        AgentAvatarState.TYPING -> R.raw.avatar_typing
                        AgentAvatarState.RECORDING -> R.raw.avatar_listening
                    }
                    val pillText = when (effectiveAvatarState) {
                        AgentAvatarState.IDLE -> soul.agentName
                        AgentAvatarState.THINKING -> "思考中…"
                        AgentAvatarState.TYPING -> "输入中…"
                        AgentAvatarState.RECORDING -> "听课中"
                    }

                    // Keep the outer circle 100% still — animation comes strictly from the GIF frames itself
                    // Per user design reference: circular avatar sits ON TOP OF the rounded name pill
                    val avatarBorderColor = if (darkTheme) Color(0xFF333436) else Color.White
                    val currentDensity = LocalDensity.current
                    val chromeDensity = remember(currentDensity) {
                        Density(currentDensity.density, currentDensity.fontScale.coerceAtMost(1.05f))
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clickable { selectedTab = 2 },
                    ) {
                        Box(contentAlignment = Alignment.BottomCenter) {
                            // Layer 0 (under): rounded name/status pill tucked gently beneath avatar
                            CompositionLocalProvider(LocalDensity provides chromeDensity) {
                                Box(
                                    modifier = Modifier
                                        .shadow(3.dp, RoundedCornerShape(999.dp))
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (darkTheme) Color(0xFF333436) else Color.White)
                                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 5.dp),
                                ) {
                                    Text(
                                        text = pillText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (effectiveAvatarState == AgentAvatarState.IDLE) inkColor else accentColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                            // Layer 1 (top): circular animated mascot avatar kisses only top blank cap of pill
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 23.dp)
                                    .size(56.dp)
                                    .shadow(4.dp, CircleShape, clip = false)
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color(0xFF181818) else Color.White)
                                    .border(1.5.dp, avatarBorderColor, CircleShape),
                            ) {
                                Crossfade(targetState = avatarRes, animationSpec = tween(200), label = "avatar-swap") { resId ->
                                    NativeAnimatedAvatar(
                                        resId = resId,
                                        contentDescription = soul.agentName,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    // Right: dual-icon liquid-glass capsule powered directly by official PrismalPressRipple
                    // (exact same spring curve, jelly glow ripple, drag stretch & rebound as Search button)
                    val capsuleRipple = remember(scope) {
                        PrismalPressRipple(scope, intensity = 1f)
                    }
                    PrismalGlassSurface(
                        backdrop = contentBackdrop,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .height(44.dp)
                            .graphicsLayer {
                                val p = capsuleRipple.pressProgress
                                val ox = capsuleRipple.offset.x
                                val oy = capsuleRipple.offset.y
                                val absX = kotlin.math.abs(ox)
                                val absY = kotlin.math.abs(oy)
                                scaleX = 1f + 0.08f * p + (absX / 1200f).coerceAtMost(0.14f)
                                scaleY = 1f + 0.05f * p + (absY / 900f).coerceAtMost(0.12f)
                                translationX = (ox * 0.18f).coerceIn(-22f, 22f)
                                translationY = (oy * 0.16f).coerceIn(-14f, 14f)
                            }
                            .then(capsuleRipple.gestureModifier),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        blurRadius = 10.dp,
                        tint = if (darkTheme) Color(0xFF363739) else Color.White,
                        tintAlpha = if (darkTheme) 0.72f else 0.70f,
                        chromaticAberration = if (chromaticEnabled) 0.25f else 0f,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp))
                                .then(capsuleRipple.modifier)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .prismalMenuAnchor { modeMenuAnchorBounds = it }
                                    .clip(CircleShape)
                                    .clickable { showModeMenu = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                val hasActiveMode = studyModeEnabled || feynmanModeEnabled
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "学习模式",
                                    tint = if (hasActiveMode) accentColor else inkColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (hasActiveMode) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 6.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        isMuted = !isMuted
                                        topToastMessage = if (isMuted) "已开启课堂静音播报" else "已恢复声音提醒"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isMuted) TablerIcons.VolumeOff else TablerIcons.Volume,
                                    contentDescription = if (isMuted) "已静音" else "声音提醒",
                                    tint = if (isMuted) subInkColor else inkColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isRecording,
                    enter = fadeIn() + slideInVertically(),
                    exit = fadeOut() + slideOutVertically(),
                ) {
                    LiveRecordingBar(
                        backdrop = contentBackdrop,
                        durationLabel = formatDuration(recordingSeconds),
                        inkColor = inkColor,
                        chromatic = chromatic,
                        onExpand = { showLiveSheet = true },
                        onMarkConfused = {
                            val stamp = formatDuration(recordingSeconds)
                            liveMarkers.add(0, "[$stamp] 没听懂 · 应用内")
                            feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「没听懂」，课后我会自动帮你挑出这段重点。", "刚刚", stamp))
                            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                        },
                        onMarkImportant = {
                            val stamp = formatDuration(recordingSeconds)
                            liveMarkers.add(0, "[$stamp] 重要 · 应用内")
                            feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「重要」，课后会优先归入重点清单。", "刚刚", stamp))
                            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                        },
                        onStop = { stopRecordingFlow() },
                    )
                }
            }
        }

        // Official PrismalAGSL morphing liquid-glass dropdown popover for learning modes
        val modePopoverYOffsetPx = with(LocalDensity.current) { 16.dp.toPx() }
        val adjustedModeAnchor = if (modeMenuAnchorBounds == Rect.Zero) {
            Rect.Zero
        } else {
            Rect(
                left = modeMenuAnchorBounds.left,
                top = modeMenuAnchorBounds.top + modePopoverYOffsetPx,
                right = modeMenuAnchorBounds.right,
                bottom = modeMenuAnchorBounds.bottom + modePopoverYOffsetPx,
            )
        }
        PrismalGlassMenu(
            expanded = showModeMenu,
            onDismissRequest = { showModeMenu = false },
            anchorBounds = adjustedModeAnchor,
            backdrop = contentBackdrop,
            width = 176.dp,
            scrimColor = Color.Transparent,
            surfaceColor = if (darkTheme) Color(0xFF242426).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.80f),
        ) {
            // Clear Android Dialog's default FLAG_DIM_BEHIND so the page behind stays bright & crisp
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                dialogWindow?.setDimAmount(0f)
            }
            val menuTextColor = if (darkTheme) Color(0xFFF5F5F7) else Color(0xFF111111)
            PrismalGlassMenuItem(
                text = "普通对话",
                selected = !studyModeEnabled && !feynmanModeEnabled,
                textColor = menuTextColor,
                selectedColor = accentColor,
                onClick = {
                    studyModeEnabled = false
                    feynmanModeEnabled = false
                    showModeMenu = false
                    topToastMessage = "已切回普通对话模式"
                },
            )
            PrismalGlassMenuItem(
                text = "陪学引导",
                selected = studyModeEnabled,
                textColor = menuTextColor,
                selectedColor = accentColor,
                onClick = {
                    studyModeEnabled = true
                    feynmanModeEnabled = false
                    showModeMenu = false
                    topToastMessage = "已开启陪学引导模式"
                },
            )
            PrismalGlassMenuItem(
                text = "费曼教学",
                selected = feynmanModeEnabled,
                textColor = menuTextColor,
                selectedColor = accentColor,
                onClick = {
                    studyModeEnabled = false
                    feynmanModeEnabled = true
                    showModeMenu = false
                    topToastMessage = "已开启费曼教学模式"
                },
            )
            PrismalGlassMenuDivider()
            PrismalGlassMenuItem(
                text = "灵魂与记忆设置",
                textColor = menuTextColor,
                selectedColor = accentColor,
                onClick = {
                    showModeMenu = false
                    showSettingsOverlay = true
                },
            )
        }

        // Layer 3: Bottom progressive Gaussian blur + floating composer (Tab 0) & 3-Tab dock
        // Smoothly lifts linearly with the soft keyboard and hides TabBar while typing
        if (!hideTabBarForModal && !showSettingsOverlay && activeAudioEvidence == null) {
            EdgeProgressiveBlur(
                backdrop = contentBackdrop,
                height = imeBottomAnimated + (if (selectedTab == 0 && !imeVisible) 176.dp else if (selectedTab == 0) 92.dp else 118.dp) + (if (selectedTab == 0) focusPillExtra + attachmentExtra else 0.dp),
                edgeColor = bgColor,
                isTop = false,
                blurRadiusDp = 22.dp,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = imeBottomAnimated),
        ) {
            AnimatedVisibility(
                visible = showScrollToBottom,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp),
            ) {
                PrismalGlassSurface(
                    backdrop = contentBackdrop,
                    onClick = {
                        userScrolledUp = false
                        if (!isAiStreaming) {
                            scope.launch { scrollToAbsoluteBottom() }
                        }
                    },
                    modifier = Modifier.size(40.dp),
                    shape = { PrismalRoundedRectangle(20.dp) },
                    blurRadius = 10.dp,
                    tint = if (darkTheme) Color(0xFF1D2F45) else Color.White,
                    tintAlpha = if (darkTheme) 0.92f else 0.86f,
                    chromaticAberration = if (darkTheme) 0.015f else 0.010f,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            TablerIcons.ArrowDown,
                            contentDescription = "回到底部",
                            tint = if (darkTheme) Color.White else inkColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (selectedTab == 0) {
                val focusedCourseObj = courseHubs.firstOrNull { it.id == selectedCourseHubId }
                if (focusedCourseObj != null) {
                    PrismalGlassSurface(
                        backdrop = contentBackdrop,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                            .height(34.dp),
                        shape = { PrismalRoundedRectangle(17.dp) },
                        blurRadius = 10.dp,
                        tint = if (darkTheme) Color(0xFF242426) else Color.White,
                        tintAlpha = if (darkTheme) 0.78f else 0.82f,
                        chromaticAberration = if (darkTheme) 0.015f else 0.010f,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(TablerIcons.Book, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
                            Text(
                                "聚焦：《${focusedCourseObj.name}》",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        selectedCourseHubId = null
                                        topToastMessage = "已切回跨课程检索"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    TablerIcons.X,
                                    contentDescription = "取消聚焦",
                                    tint = subInkColor,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
                pendingAttachment?.let { att ->
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (darkTheme) Color(0xFF242426) else Color.White)
                            .border(0.6.dp, if (darkTheme) Color.White.copy(alpha = 0.10f) else Color(0xFFEBEBED), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (att.previewBitmap != null) {
                            Image(
                                bitmap = att.previewBitmap.asImageBitmap(),
                                contentDescription = att.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                        } else {
                            Icon(
                                imageVector = if (att.isImage) TablerIcons.Photo else TablerIcons.Paperclip,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(att.label, fontSize = 12.sp, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { pendingAttachment = null },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TablerIcons.X,
                                contentDescription = "移除附件",
                                tint = subInkColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                ComposerBar(
                    backdrop = contentBackdrop,
                    darkTheme = darkTheme,
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    onSend = { sendUserMessage() },
                    onOpenAttachMenu = { showAttachMenu = true },
                    onAttachAnchorChanged = { attachMenuAnchorBounds = it },
                    onLongPressVoiceQuery = { launchVoiceQuery() },
                    isRecording = isRecording,
                    onToggleRecording = { if (isRecording) stopRecordingFlow() else startRecordingFlow() },
                    studyModeEnabled = studyModeEnabled,
                    feynmanModeEnabled = feynmanModeEnabled,
                    onToggleStudyMode = {
                        // Single sleek capsule cycles: Normal -> 陪学 (Study Mode) -> 费曼 (Feynman Mode) -> Normal
                        when {
                            !studyModeEnabled && !feynmanModeEnabled -> {
                                studyModeEnabled = true
                                feynmanModeEnabled = false
                                topToastMessage = "已开启陪学引导模式"
                            }
                            studyModeEnabled -> {
                                studyModeEnabled = false
                                feynmanModeEnabled = true
                                topToastMessage = "已切换为费曼教学模式"
                            }
                            else -> {
                                studyModeEnabled = false
                                feynmanModeEnabled = false
                                topToastMessage = "已切回普通对话模式"
                            }
                        }
                    },
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    chromatic = chromatic,
                )
            }

            val tabIcons = listOf(TablerIcons.MessageCircle, TablerIcons.Clock, TablerIcons.Book, TablerIcons.Folder, TablerIcons.Sparkles)
            val tabLabels = remember { listOf("对话", "课程表", "课程", "资料", "动态") }

            if (!imeVisible && !hideTabBarForModal && !showSettingsOverlay && activeAudioEvidence == null) {
                val baseDensity = LocalDensity.current
                val tabChromeDensity = remember(baseDensity) {
                    Density(baseDensity.density, baseDensity.fontScale.coerceAtMost(1.20f))
                }
                CompositionLocalProvider(LocalDensity provides tabChromeDensity) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                ) {
                    PrismalGlassBottomTabs(
                    selectedTabIndex = { selectedTab },
                    onTabSelected = { selectedTab = it },
                    backdrop = contentBackdrop,
                    tabsCount = tabLabels.size,
                    tintDropletContent = true,
                    dropletContentTint = accentColor,
                    specular = { PrismalSpecular.Ambient },
                    blurRadius = 6.dp,
                    refractionHeight = 16.dp,
                    refractionAmount = 80.dp,
                    dropletChromaticAberration = if (chromaticEnabled) 0.45f else 0f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    tabLabels.forEachIndexed { index, label ->
                        val highlighted = LocalPrismalBottomTabHighlightedIndex.current()
                        val active = highlighted == index
                        val itemColor = if (active) accentColor else subInkColor
                        PrismalGlassBottomTab(onClick = { selectedTab = index }) {
                            Icon(
                                imageVector = tabIcons[index],
                                contentDescription = label,
                                modifier = Modifier.size(19.dp),
                                tint = itemColor,
                            )
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = itemColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
                }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }

        // Full-screen Settings overlay (former "我的" tab, now inside SideDrawer ⚙ & Mode Popover)
        AnimatedVisibility(
            visible = showSettingsOverlay,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 8 },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.background)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
            ) {
                ProfileTab(
                    soul = soul,
                    backendHealth = backendHealth,
                    backendBaseUrl = backendBaseUrl,
                    onUpdateBackendUrl = { newUrl ->
                        val cleaned = newUrl.trim().trimEnd('/')
                        if (cleaned.startsWith("https://")) {
                            backendBaseUrl = cleaned
                            scope.launch { backendHealth = ClassAgentApiClient.checkHealth(cleaned) }
                            Toast.makeText(context, "已保存后端地址并重连", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "为保障传输安全，地址需以 https:// 开头", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRecheckBackend = { scope.launch { backendHealth = ClassAgentApiClient.checkHealth(backendBaseUrl) } },
                    onSoulChange = { soul = it },
                    memories = memories,
                    onAddMemory = { type, content ->
                        memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", type, content, "你设定", pinned = true))
                    },
                    onTogglePin = { id ->
                        val i = memories.indexOfFirst { it.id == id }
                        if (i >= 0) memories[i] = memories[i].copy(pinned = !memories[i].pinned)
                    },
                    onForgetMemory = { id -> memories.removeAll { it.id == id } },
                    rapport = rapport,
                    backdrop = backdrop,
                    tokens = tokens,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                    chromaticEnabled = chromaticEnabled,
                    enableClassReminder = enableClassReminder,
                    enableDailyBrief = enableDailyBrief,
                    enableHomeworkPrompt = enableHomeworkPrompt,
                    actionLogs = actionLogs,
                    onToggleDark = { darkThemeOverride = it },
                    onToggleChromatic = { chromaticEnabled = it },
                    onToggleClassReminder = { enableClassReminder = it },
                    onToggleDailyBrief = { enableDailyBrief = it },
                    onToggleHomeworkPrompt = { enableHomeworkPrompt = it },
                    onUndoLog = { logId -> undoActionLog(logId) },
                    monthlyCloudCalls = monthlyCloudCalls,
                    onExportAllData = {
                        val exportText = buildString {
                            appendLine("Class Agent 数据导出")
                            appendLine("课程数：${courseHubs.size}")
                            appendLine("记忆条数：${memories.size}")
                            appendLine("录音档案数：${archives.size}")
                            appendLine("复习队列数：${reviewQueue.size}")
                            appendLine("审计日志数：${actionLogs.size}")
                            appendLine("本月云端调用次数：$monthlyCloudCalls")
                        }
                        AttachmentAndExportHelpers.shareMarkdown(context, "Class Agent 全部数据摘要", exportText)
                    },
                    onDeleteAllData = {
                        courseHubs.clear()
                        courses.clear()
                        memories.clear()
                        archives.clear()
                        reviewQueue.clear()
                        wrongQuestions.clear()
                        actionLogs.clear()
                        topToastMessage = "已清空全部本地学习数据"
                    },
                    topPadding = statusTop + 60.dp,
                    bottomPadding = navBottom + 32.dp,
                )

                // Top bar inside Settings overlay: 44dp Liquid Glass back pill + title
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(tokens.background.copy(alpha = 0.92f))
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrismalGlassSurface(
                        backdrop = backdrop,
                        onClick = { showSettingsOverlay = false },
                        modifier = Modifier.height(DesignTouchTargets.minTouch),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        blurRadius = 10.dp,
                        tint = if (darkTheme) Color(0xFF363739) else Color.White,
                        tintAlpha = if (darkTheme) 0.72f else 0.78f,
                        chromaticAberration = chromatic,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("← 返回", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                        }
                    }
                    Text(
                        "设置 · 灵魂与记忆",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                    )
                }
            }
        }

        // Official PrismalAGSL morphing liquid-glass popover anchored directly ABOVE the '+' button
        PrismalGlassMenu(
            expanded = showAttachMenu,
            onDismissRequest = { showAttachMenu = false },
            anchorBounds = attachMenuAnchorBounds,
            backdrop = contentBackdrop,
            width = 172.dp,
            scrimColor = Color.Transparent,
            surfaceColor = if (darkTheme) Color(0xFF1C1C1E).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.72f),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                dialogWindow?.setDimAmount(0f)
            }
            val menuTextColor = if (darkTheme) Color.White else Color(0xFF0F172A)
            PrismalGlassMenuItem(
                text = "相机",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Camera, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    showAttachMenu = false
                    runCatching { cameraLauncher.launch(null) }
                        .onFailure { Toast.makeText(context, "当前设备无法打开相机", Toast.LENGTH_SHORT).show() }
                },
            )
            PrismalGlassMenuItem(
                text = "照片",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Photo, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    showAttachMenu = false
                    imagePickerLauncher.launch("image/*")
                },
            )
            PrismalGlassMenuItem(
                text = "文件",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Paperclip, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    showAttachMenu = false
                    filePickerLauncher.launch(arrayOf("*/*"))
                },
            )
        }

        // Subtle top in-app glass toast pill (replaces system Android Toast that covered the bottom TabBar)
        topToastMessage?.let { msg ->
            PrismalGlassSurface(
                backdrop = contentBackdrop,
                shape = { PrismalRoundedRectangle(999.dp) },
                blurRadius = 6.dp,
                tint = if (darkTheme) Color(0xFF363739) else Color.White,
                tintAlpha = if (darkTheme) 0.85f else 0.90f,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTop + 86.dp),
            ) {
                Text(
                    text = msg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = inkColor,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        // Layer 4: In-app liquid-glass modal dialogs (replacing remaining native Android AlertDialogs)

        PrismalGlassModalDialog(
            visible = saveToCourseEntry != null,
            backdrop = contentBackdrop,
            darkTheme = darkTheme,
            title = "存入课程",
            inkColor = inkColor,
            onDismissRequest = { saveToCourseEntry = null },
            buttons = {
                GlassDialogButton("取消", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    saveToCourseEntry = null
                }
            },
        ) {
            val targetEntry = saveToCourseEntry
            if (targetEntry != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("note" to "存为笔记", "kp" to "存为知识点", "todo" to "存为待办").forEach { (kind, label) ->
                        val active = saveTargetKind == kind
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(if (active) accentColor else subInkColor.copy(alpha = 0.14f))
                                .clickable { saveTargetKind = kind }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) Color.White else inkColor,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    courseHubs.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                                .clickable {
                                    val cleanText = targetEntry.text.replace(Regex("[#*`]"), "").trim()
                                    val title = cleanText.lineSequence().firstOrNull()?.take(24)?.ifBlank { "AI 学习沉淀" } ?: "AI 学习沉淀"
                                    val idx = courseHubs.indexOfFirst { it.id == c.id }
                                    if (idx >= 0) {
                                        val updated = when (saveTargetKind) {
                                            "kp" -> c.copy(
                                                knowledgePoints = listOf(
                                                    CourseKnowledgePoint(
                                                        id = "kp-ai-${System.currentTimeMillis()}",
                                                        title = title,
                                                        summary = cleanText.take(180),
                                                        mastery = KnowledgeMastery.LEARNING,
                                                        importance = 2,
                                                    ),
                                                ) + c.knowledgePoints,
                                            )
                                            "todo" -> c.copy(
                                                todos = listOf(
                                                    CourseTodoItem(
                                                        id = "todo-ai-${System.currentTimeMillis()}",
                                                        title = title,
                                                        dueLabel = "本周",
                                                        done = false,
                                                        sourceHint = "源自对话",
                                                    ),
                                                ) + c.todos,
                                            )
                                            else -> c.copy(
                                                notes = listOf(
                                                    CourseNoteItem(
                                                        id = "note-ai-${System.currentTimeMillis()}",
                                                        title = title,
                                                        content = cleanText.take(600),
                                                        dateLabel = "刚刚",
                                                    ),
                                                ) + c.notes,
                                            )
                                        }
                                        courseHubs[idx] = updated
                                        val kindLabel = when (saveTargetKind) {
                                            "kp" -> "知识点"
                                            "todo" -> "待办"
                                            else -> "笔记"
                                        }
                                        topToastMessage = "已存入《${c.name}》· $kindLabel"
                                    }
                                    saveToCourseEntry = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("《${c.name}》", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = inkColor)
                            Text("选择", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                        }
                    }
                }
            }
        }

        PrismalGlassModalDialog(
            visible = selectedArchiveDetail != null,
            backdrop = contentBackdrop,
            darkTheme = darkTheme,
            title = selectedArchiveDetail?.let { "${it.courseName} · ${it.topic}" } ?: "",
            inkColor = inkColor,
            onDismissRequest = { selectedArchiveDetail = null },
            buttons = {
                selectedArchiveDetail?.let { item ->
                    GlassDialogButton("删除此节课", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                        archives.removeAll { it.id == item.id }
                        actionLogs.add(0, ActionLogItem("del-${System.currentTimeMillis()}", "删除单节课数据", "${item.courseName} · ${item.topic}"))
                        selectedArchiveDetail = null
                        Toast.makeText(context, "已彻底删除该节课记录", Toast.LENGTH_SHORT).show()
                    }
                }
                GlassDialogButton("关闭", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    selectedArchiveDetail = null
                }
            },
        ) {
            selectedArchiveDetail?.let { item ->
                Text("日期：${item.dateLabel}  ·  时长：${item.durationLabel}", fontSize = 13.sp, color = subInkColor)
                Text("快捷标记数：${item.markerCount} 条${if (item.hasPendingTodo) "（含待办）" else ""}", fontSize = 13.sp, color = inkColor)
                Text(
                    "隐私说明：该节课堂记录默认仅保存在本机/个人授权空间内，可随时一键删除全部关联数据。",
                    fontSize = 12.sp,
                    color = subInkColor,
                    lineHeight = 18.sp,
                )
            }
        }

        PrismalGlassModalDialog(
            visible = showConsentDialog,
            backdrop = contentBackdrop,
            darkTheme = darkTheme,
            title = "录音与隐私说明",
            inkColor = inkColor,
            onDismissRequest = { showConsentDialog = false },
            buttons = {
                GlassDialogButton("取消", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    showConsentDialog = false
                }
                GlassDialogButton("已知晓并开始", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    consentAccepted = true
                    showConsentDialog = false
                    onRequestStartRecording(
                        {
                            isRecording = true
                            liveMarkers.clear()
                        },
                        { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
                    )
                }
            },
        ) {
            Text(
                "录音仅用于本节课实时转写、重点标记与复习问答，传输全程加密且默认仅本人可见。请在开始前确认已征得授课教师同意；可随时一键删除单节课全部数据。",
                fontSize = 13.5.sp,
                color = inkColor.copy(alpha = 0.88f),
                lineHeight = 20.sp,
            )
        }

        PrismalGlassModalDialog(
            visible = showLiveSheet && isRecording,
            backdrop = contentBackdrop,
            darkTheme = darkTheme,
            title = "正在记录课堂 · ${formatDuration(recordingSeconds)}",
            inkColor = inkColor,
            onDismissRequest = { showLiveSheet = false },
            buttons = {
                GlassDialogButton("收起", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    showLiveSheet = false
                }
                GlassDialogButton("结束录音", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    stopRecordingFlow()
                }
            },
        ) {
            Text(
                "实时字幕将于 DashScope 流式 ASR 接入后在此滚动显示。当前已支持锁屏通知栏与耳机按键（单击=重要，双击=没听懂）。",
                fontSize = 13.sp,
                color = subInkColor,
                lineHeight = 19.sp,
            )
            if (liveMarkers.isNotEmpty()) {
                liveMarkers.take(5).forEach { Text("• $it", fontSize = 13.sp, color = inkColor) }
            }
        }

        if (!onboardingCompleted) {
            AgentOnboardingOverlay(
                tokens = tokens,
                selectedAutonomy = autonomyLevel,
                onImportIcs = { icsPickerLauncher.launch(arrayOf("text/calendar", "*/*")) },
                onQuickAddCourse = { name, timeRange ->
                    val isoDay = com.classagent.app.agent.runtime.ClockScheduleCalculator.calendarDayToIso(
                        java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK),
                    )
                    courseHubs.add(
                        0,
                        CourseHub(
                            id = "course-${System.currentTimeMillis()}",
                            name = name,
                            teacher = "待补充",
                            room = "待补充",
                            scheduleDay = isoDay,
                            startSlot = 1,
                            endSlot = 2,
                            timeRange = timeRange,
                            credit = "3.0 学分",
                            mindMap = CourseMindMapNode("mm-${System.currentTimeMillis()}", "$name 知识框架"),
                        ),
                    )
                    topToastMessage = "已添加课程《$name》"
                },
                onRequestNotificationPermission = onRequestNotificationPermission,
                onSelectAutonomy = { autonomyLevel = it },
                onFinish = { onboardingCompleted = true },
            )
        }

        // Transparent tap-to-close catcher over the peeking rounded main screen while drawer is open
        if (showSearchDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showSearchDialog = false },
                    ),
            )
        }

        activeAudioEvidence?.let { (arch, tsSec) ->
            AudioEvidencePlayerSheet(
                archive = arch,
                initialTimestampSec = tsSec,
                tokens = tokens,
                darkTheme = darkTheme,
                backdrop = contentBackdrop,
                chromatic = chromatic,
                onAskFollowUp = { prompt ->
                    activeAudioEvidence = null
                    selectedTab = 0
                    sendUserMessage(prompt)
                },
                onDismiss = { activeAudioEvidence = null },
            )
        }
    }
    }
    }
}

@Composable
private fun LiveRecordingBar(
    backdrop: PrismalBackdrop,
    durationLabel: String,
    inkColor: Color,
    chromatic: Float,
    onExpand: () -> Unit,
    onMarkConfused: () -> Unit,
    onMarkImportant: () -> Unit,
    onStop: () -> Unit,
) {
    PrismalGlassSurface(
        backdrop = backdrop,
        onClick = onExpand,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = { PrismalRoundedRectangle(20.dp) },
        blurRadius = 4.dp,
        tint = Color(0xFFDC2626),
        tintAlpha = 0.08f,
        chromaticAberration = chromatic,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626)),
            )
            Text(durationLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = inkColor)
            Spacer(Modifier.weight(1f))
            MiniActionChip("没听懂", Color(0xFFD97706), onMarkConfused)
            MiniActionChip("重要", Color(0xFF2563EB), onMarkImportant)
            MiniActionChip("结束", Color(0xFFDC2626), onStop)
        }
    }
}

@Composable
private fun ProactiveCardView(
    entry: ChatEntry.ProactiveCard,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onAction: (AgentCardAction) -> Unit,
    onUndo: () -> Unit,
) {
    // Strict dual-tone design: neutral frosted-gray card surface + single accent blue for emphasis.
    val cardBg = if (darkTheme) Color(0xFF181818) else Color(0xFFF5F5F7)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val chipPrimaryBg = accentColor.copy(alpha = if (darkTheme) 0.20f else 0.10f)
    val chipNeutralBg = if (darkTheme) Color(0xFF2C2C2E) else Color.White

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.5.dp, hairline, RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = TablerIcons.Sparkles,
                    contentDescription = null,
                    tint = subInkColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "主动推送 · ${entry.badge}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = subInkColor,
                )
            }
            Text(entry.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor, lineHeight = 22.sp)
            Text(entry.body, fontSize = 14.sp, color = inkColor.copy(alpha = 0.84f), lineHeight = 21.sp)

            if (entry.handledLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(TablerIcons.CircleCheck, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Text(entry.handledLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = accentColor)
                    if (entry.canUndo) {
                        Text(
                            "撤销",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = subInkColor,
                            modifier = Modifier.clickable { onUndo() },
                        )
                    }
                }
            } else {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entry.actions.forEach { action ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (action.isPrimary) chipPrimaryBg else chipNeutralBg)
                                .border(
                                    0.5.dp,
                                    if (action.isPrimary) accentColor.copy(alpha = 0.14f) else hairline,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { onAction(action) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                action.label,
                                fontSize = 13.sp,
                                fontWeight = if (action.isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (action.isPrimary) accentColor else inkColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubble(entry: ChatEntry.UserMessage, darkTheme: Boolean) {
    // Light mode palette: muted cool blue-gray slate with crisp dark ink
    val bubbleBg = if (darkTheme) Color(0xFF1C2B4A) else Color(0xFFE8EEF7)
    val bubbleInk = if (darkTheme) Color(0xFFF5F5F7) else Color(0xFF111111)
    val chipBg = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.45f)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 304.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                .background(bubbleBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (!entry.attachmentLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(TablerIcons.Paperclip, contentDescription = null, tint = bubbleInk, modifier = Modifier.size(13.dp))
                    Text(entry.attachmentLabel, color = bubbleInk, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(entry.text, color = bubbleInk, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun AgentBubble(
    entry: ChatEntry.AgentText,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
    onUiNodeClick: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onSaveToCourse: (() -> Unit)? = null,
    onRetry: ((String) -> Unit)? = null,
    onPlayAudioEvidence: ((AudioEvidenceRef) -> Unit)? = null,
) {
    // Neutral mist-gray AI bubble surface
    val bubbleBg = if (darkTheme) Color(0xFF242424) else Color(0xFFF3F4F6)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
    // Rich, multi-line, or code/UI-card replies expand full content width
    // so cards & code blocks breathe comfortably; short 1-line replies wrap naturally.
    val isRichOrLong = entry.text.endsWith("▍") || entry.text.contains("```") || entry.text.contains('\n') || entry.text.length > 26
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Box(
            modifier = Modifier
                .then(if (isRichOrLong) Modifier.fillMaxWidth() else Modifier.wrapContentWidth())
                .clip(RoundedCornerShape(20.dp))
                .background(bubbleBg)
                .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                .padding(
                    horizontal = if (isRichOrLong) 16.dp else 14.dp,
                    vertical = if (isRichOrLong) 14.dp else 11.dp,
                ),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MarkdownText(
                    markdown = entry.text,
                    textColor = inkColor,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    onUiNodeClick = onUiNodeClick,
                )
                val isStreaming = entry.text.endsWith("▍")
                val audioEv = if (!isStreaming) entry.audioEvidence else null
                if (audioEv != null && onPlayAudioEvidence != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                            .border(0.9.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(DesignRadii.pill))
                            .clickable { onPlayAudioEvidence(audioEv) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            TablerIcons.PlayerPlay,
                            contentDescription = "跳听原声",
                            tint = accentColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            "跳听录音 ${audioEv.timestampLabel}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                        )
                        Text(
                            "· ${audioEv.courseName}",
                            fontSize = 11.sp,
                            color = subInkColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isStreaming || entry.citationLabel != null || entry.failedRetryPrompt != null || (onShare != null && entry.text.length > 18)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isStreaming) {
                            Text(
                                entry.timeLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = accentColor,
                            )
                        } else if (entry.citationLabel != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(TablerIcons.WaveSine, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                                Text("出处 · ${entry.citationLabel}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (entry.failedRetryPrompt != null && onRetry != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(accentColor.copy(alpha = 0.14f))
                                    .clickable { onRetry(entry.failedRetryPrompt) }
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(TablerIcons.Refresh, contentDescription = "重试", tint = accentColor, modifier = Modifier.size(13.dp))
                                Text("重试", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                            }
                        }
                        if (onSaveToCourse != null && !isStreaming && entry.text.length > 18) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSaveToCourse() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(TablerIcons.BookmarkPlus, contentDescription = "存入课程", tint = accentColor, modifier = Modifier.size(13.dp))
                                Text("存入课程", fontSize = 11.sp, color = accentColor)
                            }
                        }
                        if (onShare != null && !isStreaming && entry.text.length > 18) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onShare() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(TablerIcons.Share, contentDescription = "导出笔记", tint = subInkColor, modifier = Modifier.size(13.dp))
                                Text("导出", fontSize = 11.sp, color = subInkColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ComposerBar(
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenAttachMenu: () -> Unit,
    onAttachAnchorChanged: (Rect) -> Unit,
    onLongPressVoiceQuery: () -> Unit,
    isRecording: Boolean,
    onToggleRecording: () -> Unit,
    studyModeEnabled: Boolean,
    feynmanModeEnabled: Boolean,
    onToggleStudyMode: () -> Unit,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
) {
    val barTint = if (darkTheme) Color(0xFF1F1F1F) else Color.White
    val barBorder = if (darkTheme) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Heavy-blur composer pill; long-pressing anywhere on the pill triggers quick voice query
        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .border(0.5.dp, barBorder, RoundedCornerShape(25.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressVoiceQuery()
                    },
                ),
            shape = { PrismalRoundedRectangle(25.dp) },
            blurRadius = 28.dp,
            tint = barTint,
            tintAlpha = if (darkTheme) 0.84f else 0.82f,
            chromaticAberration = 0f,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Left '+' button: pick image, take photo, or attach file (anchors popover above)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .prismalMenuAnchor { onAttachAnchorChanged(it) }
                        .clip(CircleShape)
                        .background(if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6))
                        .clickable { onOpenAttachMenu() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = TablerIcons.Plus,
                        contentDescription = "添加图片/文件/拍照",
                        tint = inkColor,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressVoiceQuery()
                            },
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            when {
                                feynmanModeEnabled -> "用自己的话讲给我听……"
                                studyModeEnabled -> "说说卡在哪里……"
                                else -> "发消息或长按说话……"
                            },
                            fontSize = 14.5.sp,
                            color = subInkColor,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        singleLine = true,
                        textStyle = TextStyle(color = inkColor, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (inputText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .clickable { onSend() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TablerIcons.Send, contentDescription = "发送", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                } else {
                    // Clean inline classroom recording trigger inside composer pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isRecording) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onToggleRecording() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isRecording) TablerIcons.PlayerStop else TablerIcons.Microphone,
                            contentDescription = if (isRecording) "结束录音" else "课堂录音",
                            tint = if (isRecording) accentColor else inkColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (isRecording) "结束" else "录音",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isRecording) accentColor else inkColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivesTab(
    archives: List<ClassArchiveItem>,
    courses: List<CourseScheduleItem>,
    wrongQuestions: List<WrongQuestionItem>,
    onImportIcs: () -> Unit,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onRetryWrongQuestions: () -> Unit,
    onGenerateWeeklyReport: () -> Unit,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    val cardBg = if (darkTheme) Color(0xFF181818) else Color(0xFFF5F5F7)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val todayCourses = courses.filter { it.dateKey == IcsScheduleParser.todayKey() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("课堂档案", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = inkColor)
        Text("按课程归档录音、时间轴标记与课表安排（点击卡片可查看详情或一键删除）", fontSize = 13.sp, color = subInkColor)

        // Calm dual-tone .ics timetable import card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("课程表（.ics）", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                        Text(
                            if (courses.isEmpty()) "尚未导入，导入后首页将按真实课表推送简报"
                            else "已同步 ${courses.size} 节课 · 今日 ${todayCourses.size} 节",
                            fontSize = 12.sp,
                            color = subInkColor,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                            .clickable { onImportIcs() }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(if (courses.isEmpty()) "导入课表" else "重新导入", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                }
                if (todayCourses.isNotEmpty()) {
                    todayCourses.take(3).forEach { c ->
                        Text(
                            text = "${c.startTime}  《${c.title}》${if (c.location.isNotBlank()) " · ${c.location}" else ""}",
                            fontSize = 12.5.sp,
                            color = inkColor.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        // Wrong-Question Notebook + Weekly Report quick actions row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                    .clickable(enabled = wrongQuestions.isNotEmpty()) { onRetryWrongQuestions() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("错题本（${wrongQuestions.size}）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                Text(
                    if (wrongQuestions.isEmpty()) "答错自动收录" else "点击重练薄弱题",
                    fontSize = 12.sp,
                    color = if (wrongQuestions.isEmpty()) subInkColor else accentColor,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                    .clickable { onGenerateWeeklyReport() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("本周学习周报", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                Text("一键生成成长卡片", fontSize = 12.sp, color = accentColor)
            }
        }

        if (archives.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("暂无课堂记录，点击对话页底部「录音」开始记录", fontSize = 13.sp, color = subInkColor)
            }
        } else {
            archives.forEach { item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                        .clickable { onOpenArchive(item) }
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.courseName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                            Spacer(Modifier.weight(1f))
                            if (item.hasPendingTodo) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("含待办", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                                }
                            }
                        }
                        Text(item.topic, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                        Text("${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个标记", fontSize = 12.sp, color = subInkColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTab(
    soul: AgentSoulConfig,
    backendHealth: BackendHealth,
    backendBaseUrl: String,
    onUpdateBackendUrl: (String) -> Unit,
    onRecheckBackend: () -> Unit,
    onSoulChange: (AgentSoulConfig) -> Unit,
    memories: List<MemoryItem>,
    onAddMemory: (MemoryType, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onForgetMemory: (String) -> Unit,
    rapport: RapportMetrics,
    backdrop: PrismalBackdrop,
    tokens: DesignColorTokens,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    chromaticEnabled: Boolean,
    enableClassReminder: Boolean,
    enableDailyBrief: Boolean,
    enableHomeworkPrompt: Boolean,
    actionLogs: List<ActionLogItem>,
    onToggleDark: (Boolean) -> Unit,
    onToggleChromatic: (Boolean) -> Unit,
    onToggleClassReminder: (Boolean) -> Unit,
    onToggleDailyBrief: (Boolean) -> Unit,
    onToggleHomeworkPrompt: (Boolean) -> Unit,
    onUndoLog: (String) -> Unit,
    monthlyCloudCalls: Int = 0,
    onExportAllData: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("我的", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = inkColor)

        var editingUrl by remember { mutableStateOf(false) }
        var draftUrl by remember(backendBaseUrl) { mutableStateOf(backendBaseUrl) }
        val cardBg = if (darkTheme) Color(0xFF1E293B) else Color(0xFFF3F4F6)
        val hairline = if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)

        // Unified calm dual-tone backend status + editable URL card (great for real-phone LAN testing)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                .clickable { if (!editingUrl) onRecheckBackend() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (backendHealth.ok) accentColor else subInkColor.copy(alpha = 0.5f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(backendHealth.modelSummary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                        Text("点击重连 · $backendBaseUrl", fontSize = 12.sp, color = subInkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        text = if (editingUrl) "收起" else "地址",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        modifier = Modifier.clickable { editingUrl = !editingUrl },
                    )
                }
                if (editingUrl) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (darkTheme) Color(0xFF141416) else Color.White)
                                .border(0.5.dp, hairline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            BasicTextField(
                                value = draftUrl,
                                onValueChange = { draftUrl = it },
                                singleLine = true,
                                textStyle = TextStyle(color = inkColor, fontSize = 12.sp),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.12f))
                                .clickable {
                                    onUpdateBackendUrl(draftUrl)
                                    editingUrl = false
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("保存", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                        }
                    }
                }
            }
        }

        SoulAndMemoryCards(
            soul = soul,
            onSoulChange = onSoulChange,
            memories = memories,
            onAddMemory = onAddMemory,
            onTogglePin = onTogglePin,
            onForgetMemory = onForgetMemory,
            rapport = rapport,
            backdrop = backdrop,
            tokens = tokens,
            inkColor = inkColor,
            subInkColor = subInkColor,
            accentColor = accentColor,
        )

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("主动服务授权", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                SettingToggleRow("课前预习与作业提醒", enableClassReminder, onToggleClassReminder, backdrop, subInkColor)
                SettingToggleRow("每日晨间简报（07:30）", enableDailyBrief, onToggleDailyBrief, backdrop, subInkColor)
                SettingToggleRow("下课自动提取待办确认", enableHomeworkPrompt, onToggleHomeworkPrompt, backdrop, subInkColor)
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("外观与渲染（PrismalAGSL ${PrismalGlass.pipeline}）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                SettingToggleRow("深色外观", darkTheme, onToggleDark, backdrop, subInkColor)
                SettingToggleRow("RGB 棱镜色散", chromaticEnabled, onToggleChromatic, backdrop, subInkColor)
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Agent 主动动作日志", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                if (actionLogs.isEmpty()) {
                    Text(
                        text = "暂无主动执行记录，触发日程或待办后会记录在这里，支持一键撤销。",
                        fontSize = 12.sp,
                        color = subInkColor,
                    )
                } else {
                    actionLogs.take(6).forEach { log ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = inkColor)
                                Text(if (log.undone) "已撤销" else log.detail, fontSize = 12.sp, color = subInkColor)
                            }
                            if (!log.undone) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = DesignTouchTargets.minTouch, minHeight = 40.dp)
                                        .clip(RoundedCornerShape(DesignRadii.media))
                                        .clickable { onUndoLog(log.id) }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "撤销",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        AgentPrivacyAndUsageSection(
            tokens = tokens,
            monthlyCloudCalls = monthlyCloudCalls,
            onExportAllData = onExportAllData,
            onDeleteAllData = onDeleteAllData,
        )
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    textColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 14.sp, color = textColor, modifier = Modifier.weight(1f))
        PrismalGlassToggle(selected = { checked }, onSelect = onCheckedChange, backdrop = backdrop)
    }
}

@Composable
private fun MiniActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(0.8.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
