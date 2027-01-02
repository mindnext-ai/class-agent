package com.classagent.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.classagent.app.RecordingMarkerBus
import com.classagent.app.asr.OfflineZhAsrEngine
import com.classagent.app.asr.QuickVoiceRecorder
import com.classagent.app.asr.RecordingFiles
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.data.IcsScheduleParser
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.agent.runtime.StudyEvidence
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ClassAgentComposeApp(
    onRequestStartRecording: (courseId: String, name: String, backend: String, onDenied: () -> Unit) -> Unit,
    onStopRecording: () -> Unit,
    openTabRequest: Int = -1,
    openTabSignal: Int = 0,
    highlightLogId: String? = null,
    deepLinkCourseId: String? = null,
    onRequestNotificationPermission: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val initialState = rememberRecoveredState() ?: return
    ClassAgentApiClient.initialize(context.applicationContext)
    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val vm: ClassAgentViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ClassAgentViewModel(initialState, currentMonthKey) as T
        },
    )
    val uiState by vm.uiState.collectAsState()
    val trackedState = uiState

    var selectedTab by VmStateProp({ trackedState.selectedTab.let { vm.current.selectedTab } }, { vm.selectTab(it) })
    var hideTabBarForModal by VmStateProp({ trackedState.hideTabBarForModal.let { vm.current.hideTabBarForModal } }, { vm.setHideTabBarForModal(it) })
    var darkThemeOverride by VmStateProp({ trackedState.darkThemeOverride.let { vm.current.darkThemeOverride } }, { vm.setDarkThemeOverride(it) })
    var chromaticEnabled by VmStateProp({ trackedState.chromaticEnabled.let { vm.current.chromaticEnabled } }, { vm.setChromaticEnabled(it) })
    var enableClassReminder by VmStateProp({ trackedState.enableClassReminder.let { vm.current.enableClassReminder } }, { vm.setEnableClassReminder(it) })
    var enableDailyBrief by VmStateProp({ trackedState.enableDailyBrief.let { vm.current.enableDailyBrief } }, { vm.setEnableDailyBrief(it) })
    var enableHomeworkPrompt by VmStateProp({ trackedState.enableHomeworkPrompt.let { vm.current.enableHomeworkPrompt } }, { vm.setEnableHomeworkPrompt(it) })
    var isRecording by VmStateProp({ trackedState.isRecording.let { vm.current.isRecording } }, { vm.setRecording(it) })
    var agentAvatarState by VmStateProp({ trackedState.agentAvatarState.let { vm.current.agentAvatarState } }, { vm.setAgentAvatarState(it) })
    val recordingSeconds = trackedState.recordingSeconds
    var showLiveSheet by VmStateProp({ trackedState.showLiveSheet.let { vm.current.showLiveSheet } }, { vm.setShowLiveSheet(it) })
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
    var selectedCourseHubId by VmStateProp({ trackedState.selectedCourseHubId.let { vm.current.selectedCourseHubId } }, { vm.setSelectedCourseHubId(it) })
    var saveToCourseEntry by VmStateProp({ trackedState.saveToCourseEntry.let { vm.current.saveToCourseEntry } }, { vm.setSaveToCourseEntry(it) })
    var saveTargetKind by VmStateProp({ trackedState.saveTargetKind.let { vm.current.saveTargetKind } }, { vm.setSaveTargetKind(it) })
    var isQuickVoiceRecording by VmStateProp({ trackedState.isQuickVoiceRecording.let { vm.current.isQuickVoiceRecording } }, { vm.setQuickVoiceRecording(it) })
    var soul by VmStateProp({ trackedState.soul.let { vm.current.soul } }, { vm.setSoul(it) })
    var studyModeEnabled by VmStateProp({ trackedState.studyModeEnabled.let { vm.current.studyModeEnabled } }, { vm.setStudyModeEnabled(it) })
    var feynmanModeEnabled by VmStateProp({ trackedState.feynmanModeEnabled.let { vm.current.feynmanModeEnabled } }, { vm.setFeynmanModeEnabled(it) })
    var autonomyLevel by VmStateProp({ trackedState.autonomyLevel.let { vm.current.autonomyLevel } }, { vm.setAutonomyLevel(it) })
    var agentPaused by VmStateProp({ trackedState.agentPaused.let { vm.current.agentPaused } }, { vm.setAgentPaused(it) })
    var onboardingCompleted by VmStateProp({ trackedState.onboardingCompleted.let { vm.current.onboardingCompleted } }, { if (it) vm.completeOnboarding() })
    val monthlyCloudCalls = trackedState.monthlyCloudCalls
    var backendBaseUrl by VmStateProp({ trackedState.backendBaseUrl.let { vm.current.backendBaseUrl } }, { vm.updateBackendBaseUrl(it) })
    var selectedArchiveDetail by VmStateProp({ trackedState.selectedArchiveDetail.let { vm.current.selectedArchiveDetail } }, { vm.setSelectedArchiveDetail(it) })
    var activeAudioEvidence by VmStateProp({ trackedState.activeAudioEvidence.let { vm.current.activeAudioEvidence } }, { vm.setActiveAudioEvidence(it) })
    var backendHealth by VmStateProp({ trackedState.backendHealth.let { vm.current.backendHealth } }, { vm.setBackendHealth(it) })
    val acceptedCount = trackedState.acceptedCount
    val undoneCount = trackedState.undoneCount
    val dismissedCount = trackedState.dismissedCount
    val isAiStreaming = trackedState.isAiStreaming
    var userScrolledUp by VmStateProp({ trackedState.userScrolledUp.let { vm.current.userScrolledUp } }, { vm.setUserScrolledUp(it) })

    LaunchedEffect(openTabSignal) { if (openTabRequest in 0..4) selectedTab = openTabRequest }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = darkThemeOverride ?: systemDark
    val bundle = rememberClassAgentRuntimeBundle(context, initialState, vm) { topToastMessage = it }
    val listState = rememberLazyListState()
    val quickVoiceRecorder = remember {
        QuickVoiceRecorder(context.applicationContext) {
            scope.launch {
                isQuickVoiceRecording = false
                agentAvatarState = AgentAvatarState.IDLE
                topToastMessage = "语音录制中断，请重试"
            }
        }
    }
    val localAsr = remember(context) { OfflineZhAsrEngine.isModelBundled(context) }
    var voiceAuthorized by remember(backendBaseUrl) { mutableStateOf(false) }
    var voiceConsentDialog by remember(backendBaseUrl) { mutableStateOf(false) }
    if (voiceConsentDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { voiceConsentDialog = false },
            title = { androidx.compose.material3.Text("授权快捷语音转写") },
            text = { androidx.compose.material3.Text("本次使用期间，快捷语音会发往 $backendBaseUrl 转写。授权后再次长按即可开始。") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { voiceAuthorized = true; voiceConsentDialog = false }) {
                    androidx.compose.material3.Text("允许")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { voiceConsentDialog = false }) {
                    androidx.compose.material3.Text("取消")
                }
            },
        )
    }
    DisposableEffect(context, selectedTab, showSettingsOverlay, backendBaseUrl) {
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        fun cancelVoice() {
            quickVoiceRecorder.close()
            if (vm.current.isQuickVoiceRecording) {
                vm.setQuickVoiceRecording(false)
                vm.setAgentAvatarState(AgentAvatarState.IDLE)
            }
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) cancelVoice()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            cancelVoice()
        }
    }
    val rapport = AgentSoulEngine.computeRapport(bundle.memories, acceptedCount, undoneCount, dismissedCount)

    ClassAgentSideEffects(context, scope, bundle, vm, uiState, currentMonthKey, listState)

    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val showScrollToBottom by remember {
        derivedStateOf {
            if (selectedTab != 0 || bundle.feed.isEmpty()) return@derivedStateOf false
            if (userScrolledUp) return@derivedStateOf canScrollForward
            if (isAiStreaming) return@derivedStateOf false
            canScrollForward
        }
    }
    LaunchedEffect(canScrollForward) { if (!canScrollForward) userScrolledUp = false }
    val chatNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 4f) userScrolledUp = true
                return Offset.Zero
            }
        }
    }
    suspend fun scrollToAbsoluteBottom() {
        val lastIdx = bundle.feed.lastIndex
        if (lastIdx < 0) return
        listState.animateScrollToItem(lastIdx)
        repeat(45) {
            withFrameNanos { }
            if (userScrolledUp) return
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return
            val remaining = (lastVisible.offset + lastVisible.size) - (info.viewportEndOffset - info.afterContentPadding)
            if (remaining <= 1) return
            listState.scrollBy((remaining * 0.28f).coerceIn(2f, remaining.toFloat()))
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
                val remaining = (lastVisible.offset + lastVisible.size) - (info.viewportEndOffset - info.afterContentPadding)
                if (remaining > 1) runCatching { listState.scrollBy((remaining * 0.24f).coerceIn(1.5f, remaining.toFloat())) }
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        topToastMessage = if (granted) "已授予麦克风权限，可长按输入框语音提问" else "需要麦克风权限才能使用语音提问"
    }
    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = AttachmentAndExportHelpers.queryDisplayName(context, uri, "已选图片")
            pendingAttachment = PendingAttachment(label = name, isImage = true)
            Toast.makeText(context, "已附加图片名称：$name（当前暂不支持直接解析图片像素内容）", Toast.LENGTH_SHORT).show()
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            pendingAttachment = PendingAttachment(label = "相机拍照.jpg", isImage = true, previewBitmap = bitmap)
            Toast.makeText(context, "已附加照片名称（当前暂不支持直接解析图片像素内容）", Toast.LENGTH_SHORT).show()
        }
    }
    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = AttachmentAndExportHelpers.queryDisplayName(context, uri, "已选文件")
            val excerpt = AttachmentAndExportHelpers.readTextExcerpt(context, uri, name)
            pendingAttachment = PendingAttachment(label = name, isImage = false, textExcerpt = excerpt)
            val tip = if (excerpt != null) "已读取文本摘录：${name}（${excerpt.length} 字）" else "已附加文件名：$name（暂不支持解析此二进制文件正文）"
            Toast.makeText(context, tip, Toast.LENGTH_SHORT).show()
        }
    }
    val icsPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            }.onSuccess { raw ->
                val parsed = IcsScheduleParser.parse(raw)
                if (parsed.isNotEmpty()) {
                    bundle.courses.clear()
                    bundle.courses.addAll(parsed)
                    val mergedHubs = IcsScheduleParser.mergeIntoCourseHubs(bundle.courseHubs.toList(), parsed)
                    bundle.courseHubs.clear()
                    bundle.courseHubs.addAll(mergedHubs)
                    val briefIdx = bundle.feed.indexOfFirst { it is ChatEntry.ProactiveCard && it.kind == AgentCardKind.DAILY_BRIEF }
                    val newBrief = IcsScheduleParser.buildDynamicBriefCard(parsed)
                    if (briefIdx >= 0) bundle.feed[briefIdx] = newBrief else bundle.feed.add(0, newBrief)
                    bundle.actionLogs.add(0, ActionLogItem("ics-${System.currentTimeMillis()}", "导入课程表（.ics）", "共同步 ${parsed.size} 节课程至课表（${mergedHubs.size} 门课程）"))
                    Toast.makeText(context, "已导入 ${parsed.size} 节课程并合并至课表", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "未在文件中识别到课程事件（VEVENT）", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { Toast.makeText(context, "读取 .ics 文件失败", Toast.LENGTH_SHORT).show() }
        }
    }

    val tokens = remember(darkTheme) { if (darkTheme) DarkDesignTokens else LightDesignTokens }
    val reduceMotion = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val backdrop = rememberPrismalGlassLayer()
    val contentBackdrop = rememberPrismalGlassLayer()
    val backdropPainter = remember(darkTheme) { AmbientBackdropPainter(darkTheme) }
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
        if (imeVisible && selectedTab == 0 && bundle.feed.isNotEmpty()) listState.animateScrollToItem(bundle.feed.lastIndex)
    }

    val inkColor = tokens.textPrimary
    val subInkColor = tokens.textSecondary
    val accentColor = tokens.accent
    val chromatic = if (chromaticEnabled) 0.25f else 0f

    fun startRecordingFlow() {
        if (isQuickVoiceRecording || isRecording) {
            topToastMessage = "请先结束当前录音"
            return
        }
        showConsentDialog = true
    }
    fun undoActionLog(logId: String) {
        val i = bundle.actionLogs.indexOfFirst { it.id == logId }
        if (i >= 0 && bundle.actionLogs[i].actionType == "verified_write") {
            val old = bundle.actionLogs[i]
            if (!old.undone && bundle.recordingPipeline.undo(logId)) {
                bundle.actionLogs[i] = old.copy(undone = true, resultSummary = "变更已撤销")
                vm.incrementUndone()
                topToastMessage = "已撤销本次变更"
            } else {
                topToastMessage = "目标已变更或已作答，保留现有资料"
            }
            return
        }
        executeUndoActionLog(logId, bundle.actionLogs, bundle.courseHubs, bundle.reviewQueue, bundle.feed)?.let {
            vm.incrementUndone()
            topToastMessage = it
        } ?: run { topToastMessage = "原记录已变更或无法撤销，未修改任何资料" }
    }
    fun openAudioEvidence(archiveId: String?, timestampSec: Int, fallbackCourseName: String? = null) {
        val target = if (archiveId != null) bundle.archives.firstOrNull { it.id == archiveId }
        else bundle.archives.singleOrNull { it.courseName == fallbackCourseName }
        if (target != null) activeAudioEvidence = target to timestampSec.coerceIn(0, target.durationSeconds.coerceAtLeast(1))
        else topToastMessage = "暂无可回听的课堂录音档案"
    }
    fun stopRecordingFlow() {
        onStopRecording()
        showLiveSheet = false
        topToastMessage = "正在封存原音"
    }
    LaunchedEffect(Unit) {
        RecordingMarkerBus.status.collect { status ->
            isRecording = status.recording
            if (!status.recording) showLiveSheet = false
            status.message?.let { topToastMessage = it }
        }
    }
    LaunchedEffect(backendBaseUrl) {
        RecordingMarkerBus.rescan.collect {
            val pending = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                RecordingFiles.pending(context.noBackupFilesDir)
            }
            pending.forEach { saved ->
                if (saved.wavFile.isFile) archiveSavedRecording(saved, bundle.archives, saved.markerCount)
            }
            pending.forEach { saved ->
                processSavedRecordingAudio(context, saved, backendBaseUrl, bundle) { topToastMessage = it }
            }
        }
    }
    fun sendUserMessage(overrideText: String? = null) {
        val attached = if (overrideText == null) pendingAttachment else null
        val rawQ = (overrideText ?: inputText).trim()
        if (rawQ.isEmpty() && attached == null) return
        if (overrideText == null) { inputText = ""; pendingAttachment = null }
        dispatchUserChatMessage(rawQ, attached, vm, scope, listState, bundle.feed, bundle.archives, bundle.memories, bundle.wrongQuestions, bundle.courseHubs, rapport) { scrollToAbsoluteBottom() }
    }
    fun handleCardAction(entry: ChatEntry.ProactiveCard, action: AgentCardAction) {
        executeCardAction(entry, action, bundle.feed, bundle.courseHubs, bundle.actionLogs, bundle.reviewQueue, scope, listState, { selectedTab = it }, { vm.incrementAccepted() }, { vm.incrementDismissed() }) { topToastMessage = it }
    }
    fun launchVoiceQuery() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            topToastMessage = "请先授予麦克风权限后再长按语音提问"
            return
        }
        if (!isQuickVoiceRecording) {
            if (!localAsr && !voiceAuthorized) {
                voiceConsentDialog = true
                return
            }
            if (quickVoiceRecorder.start()) {
                isQuickVoiceRecording = true
                agentAvatarState = AgentAvatarState.RECORDING
                topToastMessage = "正在聆听（Paraformer-zh）· 再次长按结束"
            } else topToastMessage = "麦克风初始化失败，请重试"
        } else {
            isQuickVoiceRecording = false
            agentAvatarState = AgentAvatarState.THINKING
            topToastMessage = "正在识别语音…"
            scope.launch {
                val pcmFile = quickVoiceRecorder.stopAndGetFile()
                val recognized = try {
                    when {
                        pcmFile == null -> null
                        localAsr -> OfflineZhAsrEngine.transcribePcmFile(context, pcmFile)?.text
                        voiceAuthorized -> ClassAgentApiClient.transcribeOfflineAudio(pcmFile, baseUrl = backendBaseUrl)?.text
                        else -> null
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                } catch (_: LinkageError) {
                    null
                } finally {
                    pcmFile?.delete()
                }
                agentAvatarState = AgentAvatarState.IDLE
                if (!recognized.isNullOrBlank()) {
                    inputText = if (inputText.isBlank()) recognized else "$inputText $recognized"
                    topToastMessage = "已识别：${recognized.take(18)}"
                } else topToastMessage = "未检测到有效语音，请重试"
            }
        }
    }

    val baseConfig = LocalConfiguration.current
    val effectiveConfig = remember(baseConfig, darkTheme) {
        Configuration(baseConfig).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (darkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }
    val hostView = LocalView.current
    SideEffect {
        val window = (hostView.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, hostView)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
    }

    val drawerProgress by animateFloatAsState(
        targetValue = if (showSearchDialog) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 280, easing = LinearEasing),
        label = "drawerLinearProgress",
    )
    val focusPillExtra = if (selectedCourseHubId != null) 40.dp else 0.dp
    val attachmentExtra = if (pendingAttachment != null) 46.dp else 0.dp
    BackHandler(enabled = showSettingsOverlay) { showSettingsOverlay = false }
    BackHandler(enabled = showSearchDialog && !showSettingsOverlay) { showSearchDialog = false }

    val drawerSearchResults = if (searchQuery.trim().isEmpty()) emptyList()
    else buildList {
        val q = searchQuery.trim()
        bundle.feed.forEach { entry ->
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
        bundle.memories.filter { it.content.contains(q, true) }.forEach { add("记忆：${it.content}") }
    }.take(8)
    val drawerWidthPx = with(LocalDensity.current) { baseConfig.screenWidthDp.dp.toPx() * 0.80f }

    CompositionLocalProvider(LocalConfiguration provides effectiveConfig) {
        MaterialTheme(typography = ClassAgentTypography) {
            Box(modifier = Modifier.fillMaxSize().background(if (darkTheme) Color(0xFF0A0A0C) else Color(0xFFECECEE))) {
            if (drawerProgress > 0.001f) {
                GlassSideDrawerContent(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.80f)
                        .graphicsLayer { translationX = -drawerWidthPx * (1f - drawerProgress) * 0.22f },
                    darkTheme = darkTheme,
                    agentName = soul.agentName,
                    selectedTab = selectedTab,
                    wrongCount = bundle.wrongQuestions.size,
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
                                val item = StudyEvidence.retryItem(
                                    bundle.reviewQueue, bundle.wrongQuestions.map { it.id }.toSet(),
                                    bundle.courseHubs.map { it.id }.toSet(),
                                )
                                if (item != null) {
                                    val card = StudyEvidence.practice(item, System.currentTimeMillis())
                                    val index = bundle.feed.indexOfFirst {
                                        it is ChatEntry.QuizCard && !it.submitted &&
                                            (it.id == card.id || it.id.startsWith("practice-${item.id}-${item.attempt}-early-"))
                                    }
                                    if (index < 0) bundle.feed.add(card)
                                    val target = if (index < 0) bundle.feed.lastIndex else index
                                    scope.launch { listState.animateScrollToItem(target) }
                                } else if (bundle.wrongQuestions.isNotEmpty()) {
                                    val qs = bundle.wrongQuestions.take(5).mapIndexed { i, w ->
                                        com.classagent.app.domain.model.QuizQuestion(
                                            w.id, i + 1, w.prompt, w.options, w.correctKey, w.explanation,
                                        )
                                    }
                                    bundle.feed.add(
                                        ChatEntry.QuizCard(
                                            "local-${System.currentTimeMillis()}", "错题自由练习",
                                            "未关联有效复测轮次 · 只批改，不调整掌握度", qs,
                                        ),
                                    )
                                    scope.launch { listState.animateScrollToItem(bundle.feed.lastIndex) }
                                } else Toast.makeText(context, "错题本目前是空的", Toast.LENGTH_SHORT).show()
                            }
                            "weekly_report" -> sendUserMessage("生成本周学习周报")
                            "openui_dashboard" -> sendUserMessage("请用 ```openui 生成一个学习状态互动看板，包含 StatGrid、Tabs（内含 DonutChart 学科时间占比、BarChart 本周每日专注、LineChart 正确率趋势）、Timeline 今晚规划、SliderCalc 每日复习时长滑块、Accordion 常见疑问、以及可点击 Button")
                            "pomodoro" -> sendUserMessage("陪我开启 25 分钟番茄钟")
                            "mindmap" -> sendUserMessage("用思维导图梳理一下微分中值定理家族")
                            "quiz_python" -> sendUserMessage("用 3 道选择题测试一下我的 Python")
                            "study_mode" -> {
                                studyModeEnabled = true; feynmanModeEnabled = false
                                Toast.makeText(context, "已切换为陪学引导模式", Toast.LENGTH_SHORT).show()
                            }
                            "feynman_mode" -> {
                                feynmanModeEnabled = true; studyModeEnabled = false
                                Toast.makeText(context, "已切换为费曼教学模式", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onOpenSettings = { showSettingsOverlay = true },
                    onDismiss = { showSearchDialog = false },
                )
            }

            val mainCornerRadius = (28f * drawerProgress).dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val widthPx = size.width
                        translationX = widthPx * 0.80f * drawerProgress
                        val scale = 1f - 0.06f * drawerProgress
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(
                        if (drawerProgress > 0.01f) Modifier.shadow(elevation = (18f * drawerProgress).dp, shape = RoundedCornerShape(mainCornerRadius), clip = false)
                        else Modifier,
                    )
                    .clip(RoundedCornerShape(mainCornerRadius))
                    .background(tokens.background)
                    .then(
                        if (drawerProgress > 0.01f) Modifier.border(
                            0.6.dp,
                            if (darkTheme) Color.White.copy(alpha = 0.14f * drawerProgress) else Color.Black.copy(alpha = 0.09f * drawerProgress),
                            RoundedCornerShape(mainCornerRadius),
                        ) else Modifier,
                    )
                    .pointerInput(showSearchDialog) {
                        if (showSearchDialog) {
                            detectDragGestures { _, dragAmount -> if (dragAmount.x < -28f) showSearchDialog = false }
                        }
                    },
            ) {
                Box(modifier = Modifier.fillMaxSize().prismalGlassLayer(contentBackdrop)) {
                    Canvas(modifier = Modifier.fillMaxSize().prismalGlassLayer(backdrop)) {
                        backdropPainter.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density)
                    }
                    if (selectedTab == 0) {
                        ChatTabView(
                            context = context, scope = scope, listState = listState, chatNestedScroll = chatNestedScroll,
                            feed = bundle.feed, memories = bundle.memories, wrongQuestions = bundle.wrongQuestions,
                            reviewQueue = bundle.reviewQueue, courseHubs = bundle.courseHubs, actionLogs = bundle.actionLogs,
                            agentEventBus = bundle.agentEventBus, recordingPipeline = bundle.recordingPipeline, soul = soul,
                            backdrop = backdrop, darkTheme = darkTheme, inkColor = inkColor, subInkColor = subInkColor,
                            accentColor = accentColor, chromatic = chromatic,
                            chatTopPad = statusTop + if (isRecording) 152.dp else 98.dp,
                            chatBottomPad = imeBottomAnimated + (if (imeVisible) 92.dp else 164.dp) + focusPillExtra + attachmentExtra,
                            onSendUserMessage = { sendUserMessage(it) },
                            onSaveToCourse = { saveToCourseEntry = it },
                            onPlayAudioEvidence = { ev -> openAudioEvidence(ev.archiveId, ev.timestampSec, ev.courseName) },
                            onHandleCardAction = ::handleCardAction,
                            onAcceptedIncrement = { vm.incrementAccepted() },
                            onShowToast = { topToastMessage = it },
                        )
                    } else {
                        ClassAgentSecondaryTab(
                            selectedTab = selectedTab, context = context, scope = scope, listState = listState,
                            courseHubs = bundle.courseHubs, courses = bundle.courses, archives = bundle.archives,
                            wrongQuestions = bundle.wrongQuestions, reviewQueue = bundle.reviewQueue,
                            actionLogs = bundle.actionLogs, feed = bundle.feed, selectedCourseHubId = selectedCourseHubId,
                            autonomyLevel = autonomyLevel, agentPaused = agentPaused, agentEventBus = bundle.agentEventBus,
                            agentCoordinator = bundle.agentCoordinator, recordingPipeline = bundle.recordingPipeline,
                            approvals = remember(bundle.journalRevision.longValue) { bundle.recordingPipeline.approvals },
                            cloudOrigin = bundle.recordingPipeline.cloudOrigin, backendUrl = backendBaseUrl,
                            backdrop = backdrop, chromatic = chromatic, tokens = tokens, darkTheme = darkTheme,
                            statusTop = statusTop, navBottom = navBottom,
                            onSelectCourseHub = { selectedCourseHubId = it }, onSelectTab = { selectedTab = it },
                            onImportIcs = { icsPickerLauncher.launch(arrayOf("text/calendar", "*/*")) },
                            onStartRecording = ::startRecordingFlow, onOpenArchive = { selectedArchiveDetail = it },
                            onSetFeynmanMode = { feynmanModeEnabled = true; studyModeEnabled = false },
                            onSendUserMessage = { sendUserMessage(it) },
                            onModalSheetVisibleChanged = { hideTabBarForModal = it },
                            onChangeAutonomyLevel = { autonomyLevel = it }, onSetAgentPaused = { agentPaused = it },
                            onAcceptedIncrement = { vm.incrementAccepted() }, onUndoActionLog = ::undoActionLog,
                            onShowToast = { topToastMessage = it },
                            highlightLogId = highlightLogId,
                            deepLinkCourseId = deepLinkCourseId,
                            deepLinkSignal = openTabSignal,
                        )
                    }
                }

                ClassAgentTopHeader(
                    contentBackdrop = contentBackdrop, scope = scope, selectedTab = selectedTab, statusTop = statusTop,
                    bgColor = tokens.background, darkTheme = darkTheme, chromaticEnabled = chromaticEnabled, chromatic = chromatic,
                    inkColor = inkColor, subInkColor = subInkColor, accentColor = accentColor, soul = soul,
                    isRecording = isRecording, agentAvatarState = agentAvatarState, recordingSeconds = recordingSeconds,
                    studyModeEnabled = studyModeEnabled, feynmanModeEnabled = feynmanModeEnabled, isMuted = isMuted,
                    showModeMenu = showModeMenu, modeMenuAnchorBounds = modeMenuAnchorBounds,
                    onModeMenuAnchorChanged = { modeMenuAnchorBounds = it }, onOpenSearch = { showSearchDialog = true },
                    onTapAvatar = { showSettingsOverlay = true }, onOpenModeMenu = { showModeMenu = true },
                    onDismissModeMenu = { showModeMenu = false },
                    onSelectMode = { study, feynman, toast -> studyModeEnabled = study; feynmanModeEnabled = feynman; showModeMenu = false; topToastMessage = toast },
                    onOpenSettings = { showSettingsOverlay = true },
                    onToggleMute = { isMuted = !isMuted; topToastMessage = if (isMuted) "已开启课堂静音" else "已恢复声音提醒" },
                    onExpandLiveSheet = { showLiveSheet = true },
                    onMarkConfused = {
                        RecordingMarkerBus.mark()
                        val stamp = formatDuration(recordingSeconds)
                        bundle.liveMarkers.add(0, "[$stamp] 没听懂 · 应用内")
                        bundle.feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「没听懂」，课后我会自动帮你挑出这段重点。", "刚刚", stamp))
                        scope.launch { listState.animateScrollToItem(bundle.feed.lastIndex) }
                    },
                    onMarkImportant = {
                        RecordingMarkerBus.mark()
                        val stamp = formatDuration(recordingSeconds)
                        bundle.liveMarkers.add(0, "[$stamp] 重要 · 应用内")
                        bundle.feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「重要」，课后会优先归入重点清单。", "刚刚", stamp))
                        scope.launch { listState.animateScrollToItem(bundle.feed.lastIndex) }
                    },
                    onStopRecording = ::stopRecordingFlow,
                )

                ClassAgentBottomChrome(
                    contentBackdrop = contentBackdrop, selectedTab = selectedTab, onSelectTab = { selectedTab = it },
                    imeVisible = imeVisible, imeBottomAnimated = imeBottomAnimated, hideTabBarForModal = hideTabBarForModal,
                    showSettingsOverlay = showSettingsOverlay, hasActiveAudioEvidence = activeAudioEvidence != null,
                    focusPillExtra = focusPillExtra, attachmentExtra = attachmentExtra, bgColor = tokens.background,
                    darkTheme = darkTheme, chromaticEnabled = chromaticEnabled, chromatic = chromatic,
                    inkColor = inkColor, subInkColor = subInkColor, accentColor = accentColor,
                    showScrollToBottom = showScrollToBottom,
                    onScrollToBottom = { userScrolledUp = false; if (!isAiStreaming) scope.launch { scrollToAbsoluteBottom() } },
                    focusedCourseObj = bundle.courseHubs.firstOrNull { it.id == selectedCourseHubId },
                    onClearFocusCourse = { selectedCourseHubId = null; topToastMessage = "已切回跨课程检索" },
                    pendingAttachment = pendingAttachment, onClearAttachment = { pendingAttachment = null },
                    inputText = inputText, onInputChange = { inputText = it }, onSend = { sendUserMessage() },
                    onOpenAttachMenu = { showAttachMenu = true }, onAttachAnchorChanged = { attachMenuAnchorBounds = it },
                    onLongPressVoiceQuery = ::launchVoiceQuery, isRecording = isRecording,
                    onToggleRecording = { if (isRecording) stopRecordingFlow() else startRecordingFlow() },
                    studyModeEnabled = studyModeEnabled, feynmanModeEnabled = feynmanModeEnabled,
                    onToggleStudyMode = {
                        vm.cycleLearningMode()
                        topToastMessage = when {
                            vm.current.studyModeEnabled -> "已开启陪学引导模式"
                            vm.current.feynmanModeEnabled -> "已切换为费曼教学模式"
                            else -> "已切回普通对话模式"
                        }
                    },
                )

                ClassAgentOverlaysHost(
                    context = context, backdrop = backdrop, contentBackdrop = contentBackdrop, tokens = tokens,
                    darkTheme = darkTheme, inkColor = inkColor, subInkColor = subInkColor, accentColor = accentColor,
                    chromatic = chromatic, statusTop = statusTop, navBottom = navBottom,
                    showSettingsOverlay = showSettingsOverlay, onCloseSettings = { showSettingsOverlay = false },
                    soul = soul, backendHealth = backendHealth, backendBaseUrl = backendBaseUrl,
                    onUpdateBackendUrl = { newUrl ->
                        val cleaned = newUrl.trim().trimEnd('/')
                        if (cleaned.startsWith("https://")) {
                            if (cleaned != backendBaseUrl) bundle.recordingPipeline.setCloudOrigin("")
                            backendBaseUrl = cleaned
                            scope.launch { backendHealth = ClassAgentApiClient.checkHealth(cleaned) }
                            Toast.makeText(context, "已保存服务地址并重连", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(context, "为保障传输安全，地址需以 https:// 开头", Toast.LENGTH_SHORT).show()
                    },
                    onRecheckBackend = { scope.launch { backendHealth = ClassAgentApiClient.checkHealth(backendBaseUrl) } },
                    onSoulChange = { soul = it }, memories = bundle.memories,
                    onAddMemory = { type, content -> bundle.memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", type, content, "你设定", pinned = true)) },
                    onTogglePin = { id -> val i = bundle.memories.indexOfFirst { it.id == id }; if (i >= 0) bundle.memories[i] = bundle.memories[i].copy(pinned = !bundle.memories[i].pinned) },
                    onForgetMemory = { id -> bundle.memories.removeAll { it.id == id } }, rapport = rapport,
                    chromaticEnabled = chromaticEnabled, enableClassReminder = enableClassReminder,
                    enableDailyBrief = enableDailyBrief, enableHomeworkPrompt = enableHomeworkPrompt,
                    actionLogs = bundle.actionLogs, onToggleDark = { darkThemeOverride = it },
                    onToggleChromatic = { chromaticEnabled = it }, onToggleClassReminder = { enableClassReminder = it },
                    onToggleDailyBrief = { enableDailyBrief = it }, onToggleHomeworkPrompt = { enableHomeworkPrompt = it },
                    onUndoLog = ::undoActionLog, monthlyCloudCalls = monthlyCloudCalls,
                    onExportAllData = {
                        val exportText = "Class Agent 数据导出\n课程数：${bundle.courseHubs.size}\n记忆条数：${bundle.memories.size}\n录音档案数：${bundle.archives.size}\n复习队列数：${bundle.reviewQueue.size}\n审计日志数：${bundle.actionLogs.size}\n本月云端调用次数：$monthlyCloudCalls"
                        AttachmentAndExportHelpers.shareMarkdown(context, "Class Agent 全部数据摘要", exportText)
                    },
                    onDeleteAllData = {
                        if (isRecording || !RecordingFiles.removeAll(context.noBackupFilesDir)) {
                            topToastMessage = "原音清理未完成，请确认已停录后重试"
                        } else {
                            val previousOrigin = bundle.recordingPipeline.cloudOrigin
                            bundle.courseHubs.clear(); bundle.courses.clear(); bundle.memories.clear(); bundle.archives.clear()
                            bundle.recordingPipeline.clear()
                            bundle.agentEventBus.clear()
                            bundle.reviewQueue.clear(); bundle.wrongQuestions.clear(); bundle.actionLogs.clear()
                            bundle.feed.removeAll { it.id.startsWith("asr-rec-") }
                            if (previousOrigin.isNotBlank()) {
                                topToastMessage = "本地数据已清空，正在同步清理云端索引…"
                                scope.launch {
                                    val hubOk = ClassAgentApiClient.syncRagDocuments(
                                        documents = emptyList(),
                                        replacePrefix = "hub:",
                                        baseUrl = previousOrigin,
                                    )
                                    val txOk = ClassAgentApiClient.syncRagDocuments(
                                        documents = emptyList(),
                                        replacePrefix = "transcript:",
                                        baseUrl = previousOrigin,
                                    )
                                    topToastMessage = if (hubOk && txOk) {
                                        "本地数据与云端索引已清空"
                                    } else {
                                        "本地已清空，但云端索引清理未完成，请检查网络后重试"
                                    }
                                }
                            } else {
                                topToastMessage = "本地课程、感知库与录音已清空"
                            }
                        }
                    },
                    showAttachMenu = showAttachMenu, attachMenuAnchorBounds = attachMenuAnchorBounds,
                    onDismissAttachMenu = { showAttachMenu = false },
                    onLaunchCamera = { cameraLauncher.launch(null) },
                    onLaunchPhotoPicker = { imagePickerLauncher.launch("image/*") },
                    onLaunchFilePicker = { filePickerLauncher.launch(arrayOf("*/*")) },
                    topToastMessage = topToastMessage, saveToCourseEntry = saveToCourseEntry,
                    saveTargetKind = saveTargetKind, courseHubs = bundle.courseHubs,
                    onSelectSaveTargetKind = { saveTargetKind = it },
                    onSaveEntryToCourse = { entry, course ->
                        val idx = bundle.courseHubs.indexOfFirst { it.id == course.id }
                        if (idx >= 0) {
                            val (updated, kindLabel) = applySaveEntryToCourse(entry, course, saveTargetKind)
                            bundle.courseHubs[idx] = updated
                            topToastMessage = "已存入《${course.name}》· $kindLabel"
                        }
                        saveToCourseEntry = null
                    },
                    onDismissSaveToCourse = { saveToCourseEntry = null }, selectedArchiveDetail = selectedArchiveDetail,
                    onPlayArchive = { item ->
                        selectedArchiveDetail = null
                        openAudioEvidence(item.id, 0)
                    },
                    onRetryAsr = {
                        selectedArchiveDetail = null
                        RecordingMarkerBus.requestRescan()
                    },
                    onDeleteArchive = { item ->
                        if (!RecordingFiles.remove(context.noBackupFilesDir, item.id)) {
                            topToastMessage = "原音删除失败，已保留档案"
                        } else {
                            bundle.archives.removeAll { it.id == item.id }
                            bundle.feed.removeAll { it.id == "asr-${item.id}" }
                            bundle.actionLogs.add(0, ActionLogItem("del-${System.currentTimeMillis()}", "删除本机录音", "${item.courseName} · ${item.topic}"))
                            selectedArchiveDetail = null
                            topToastMessage = "已删除本机录音与档案"
                        }
                    },
                    onDismissArchiveDetail = { selectedArchiveDetail = null }, showConsentDialog = showConsentDialog,
                    hasLocalAsr = localAsr,
                    onAcceptConsentAndStart = { cloud ->
                        showConsentDialog = false
                        val course = bundle.courseHubs.firstOrNull { it.id == vm.current.selectedCourseHubId }
                            ?: bundle.courseHubs.singleOrNull()
                        bundle.liveMarkers.clear()
                        onRequestStartRecording(
                            course?.id ?: "general",
                            course?.name ?: "未关联课程",
                            when {
                                cloud -> backendBaseUrl
                                localAsr -> "device"
                                else -> ""
                            },
                        ) { topToastMessage = "无法启动录音，请检查麦克风权限" }
                    },
                    onDismissConsent = { showConsentDialog = false }, showLiveSheet = showLiveSheet,
                    isRecording = isRecording, recordingSeconds = recordingSeconds, liveMarkers = bundle.liveMarkers,
                    onDismissLiveSheet = { showLiveSheet = false }, onStopRecording = ::stopRecordingFlow,
                    onboardingCompleted = onboardingCompleted, autonomyLevel = autonomyLevel,
                    onImportIcs = { icsPickerLauncher.launch(arrayOf("text/calendar", "*/*")) },
                    onQuickAddCourse = { name, dayOfWeek, timeRange ->
                        val (startSlot, endSlot) = IcsScheduleParser.inferSlotPair(timeRange)
                        bundle.courseHubs.add(
                            0,
                            CourseHub(
                                id = "course-${System.currentTimeMillis()}",
                                name = name,
                                teacher = "",
                                room = "",
                                scheduleDay = dayOfWeek.coerceIn(1, 7),
                                startSlot = startSlot,
                                endSlot = endSlot,
                                timeRange = timeRange,
                                credit = "3.0 学分",
                                mindMap = CourseMindMapNode("mm-${System.currentTimeMillis()}", "$name 知识框架"),
                            ),
                        )
                        topToastMessage = "已添加课程《$name》"
                    },
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onSelectAutonomy = { autonomyLevel = it }, onFinishOnboarding = { onboardingCompleted = true },
                    showSearchDialog = showSearchDialog, onDismissSearch = { showSearchDialog = false },
                    activeAudioEvidence = activeAudioEvidence,
                    onAskAudioFollowUp = { prompt -> activeAudioEvidence = null; selectedTab = 0; sendUserMessage(prompt) },
                    onDismissAudioEvidence = { activeAudioEvidence = null },
                )
            }
        }
        }
    }
}
