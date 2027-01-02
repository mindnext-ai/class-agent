package com.classagent.app.ui

import androidx.lifecycle.ViewModel
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.data.CourseScheduleItem
import com.classagent.app.data.PersistedAgentState
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AgentAvatarState {
    IDLE,
    THINKING,
    TYPING,
    RECORDING,
}

data class ClassAgentUiState(
    val selectedTab: Int = 0, // 0=对话, 1=课程表, 2=课程, 3=资料, 4=动态
    val hideTabBarForModal: Boolean = false,
    val darkThemeOverride: Boolean? = null,
    val chromaticEnabled: Boolean = true,
    val enableClassReminder: Boolean = true,
    val enableDailyBrief: Boolean = true,
    val enableHomeworkPrompt: Boolean = true,
    val isRecording: Boolean = false,
    val agentAvatarState: AgentAvatarState = AgentAvatarState.IDLE,
    val recordingSeconds: Int = 0,
    val showLiveSheet: Boolean = false,
    val consentAccepted: Boolean = false,
    val showConsentDialog: Boolean = false,
    val showAttachMenu: Boolean = false,
    val showModeMenu: Boolean = false,
    val pendingAttachment: PendingAttachment? = null,
    val showSearchDialog: Boolean = false,
    val showSettingsOverlay: Boolean = false,
    val searchQuery: String = "",
    val isMuted: Boolean = false,
    val inputText: String = "",
    val topToastMessage: String? = null,
    val selectedCourseHubId: String? = null,
    val saveToCourseEntry: ChatEntry.AgentText? = null,
    val saveTargetKind: String = "note", // "note" | "kp" | "todo"
    val isQuickVoiceRecording: Boolean = false,
    val soul: AgentSoulConfig = AgentSoulConfig(),
    val studyModeEnabled: Boolean = false,
    val feynmanModeEnabled: Boolean = false,
    val autonomyLevel: AutonomyLevel = AutonomyLevel.STANDARD,
    val agentPaused: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val monthlyCloudCalls: Int = 0,
    val cloudCallsMonthKey: String = "",
    val backendBaseUrl: String = ClassAgentApiClient.DEFAULT_BASE_URL,
    val selectedArchiveDetail: ClassArchiveItem? = null,
    val activeAudioEvidence: Pair<ClassArchiveItem, Int>? = null,
    val backendHealth: BackendHealth = BackendHealth(ok = false, modelSummary = "正在检测后端……"),
    val acceptedCount: Int = 0,
    val undoneCount: Int = 0,
    val dismissedCount: Int = 0,
    val isAiStreaming: Boolean = false,
    val userScrolledUp: Boolean = false,
    val courseList: List<CourseScheduleItem> = emptyList(),
)

/**
 * Single StateFlow state holder for ClassAgentComposeApp.
 * Pure Kotlin / AndroidX ViewModel so state transitions are unit-testable on the JVM.
 */
class ClassAgentViewModel(
    initialState: PersistedAgentState = defaultInitialState(),
    currentMonthKey: String = defaultMonthKey(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ClassAgentUiState(
            soul = initialState.soul,
            enableClassReminder = initialState.enableClassReminder,
            enableDailyBrief = initialState.enableDailyBrief,
            enableHomeworkPrompt = initialState.enableHomeworkPrompt,
            studyModeEnabled = initialState.studyModeEnabled,
            autonomyLevel = AutonomyLevel.fromKey(initialState.autonomyLevelKey),
            agentPaused = initialState.agentPaused,
            onboardingCompleted = initialState.onboardingCompleted || initialState.courseHubs.isNotEmpty(),
            monthlyCloudCalls = if (initialState.cloudCallsMonthKey == currentMonthKey) initialState.monthlyCloudCalls else 0,
            cloudCallsMonthKey = currentMonthKey,
            backendBaseUrl = initialState.backendBaseUrl,
            acceptedCount = initialState.acceptedCount,
            undoneCount = initialState.undoneCount,
            dismissedCount = initialState.dismissedCount,
            courseList = initialState.courses,
        ),
    )
    val uiState: StateFlow<ClassAgentUiState> = _uiState.asStateFlow()

    val current: ClassAgentUiState get() = _uiState.value

    fun selectTab(tab: Int) {
        if (tab !in 0..4) return
        _uiState.update {
            it.copy(
                selectedTab = tab,
                hideTabBarForModal = if (tab != 1) false else it.hideTabBarForModal,
            )
        }
    }

    fun setHideTabBarForModal(hide: Boolean) = _uiState.update { it.copy(hideTabBarForModal = hide) }
    fun setDarkThemeOverride(dark: Boolean?) = _uiState.update { it.copy(darkThemeOverride = dark) }
    fun setChromaticEnabled(enabled: Boolean) = _uiState.update { it.copy(chromaticEnabled = enabled) }
    fun setEnableClassReminder(enabled: Boolean) = _uiState.update { it.copy(enableClassReminder = enabled) }
    fun setEnableDailyBrief(enabled: Boolean) = _uiState.update { it.copy(enableDailyBrief = enabled) }
    fun setEnableHomeworkPrompt(enabled: Boolean) = _uiState.update { it.copy(enableHomeworkPrompt = enabled) }

    fun setRecording(recording: Boolean) = _uiState.update {
        it.copy(
            isRecording = recording,
            recordingSeconds = if (!recording) 0 else it.recordingSeconds,
        )
    }

    fun setAgentAvatarState(state: AgentAvatarState) = _uiState.update { it.copy(agentAvatarState = state) }
    fun setRecordingSeconds(seconds: Int) = _uiState.update { it.copy(recordingSeconds = seconds.coerceAtLeast(0)) }
    fun setShowLiveSheet(show: Boolean) = _uiState.update { it.copy(showLiveSheet = show) }
    fun setConsentAccepted(accepted: Boolean) = _uiState.update { it.copy(consentAccepted = accepted) }
    fun setShowConsentDialog(show: Boolean) = _uiState.update { it.copy(showConsentDialog = show) }
    fun setShowAttachMenu(show: Boolean) = _uiState.update { it.copy(showAttachMenu = show) }
    fun setShowModeMenu(show: Boolean) = _uiState.update { it.copy(showModeMenu = show) }
    fun setPendingAttachment(attachment: PendingAttachment?) = _uiState.update { it.copy(pendingAttachment = attachment) }
    fun setShowSearchDialog(show: Boolean) = _uiState.update { it.copy(showSearchDialog = show) }
    fun setShowSettingsOverlay(show: Boolean) = _uiState.update { it.copy(showSettingsOverlay = show) }
    fun setSearchQuery(query: String) = _uiState.update { it.copy(searchQuery = query) }
    fun setMuted(muted: Boolean) = _uiState.update { it.copy(isMuted = muted) }
    fun setInputText(text: String) = _uiState.update { it.copy(inputText = text) }
    fun showToast(message: String?) = _uiState.update { it.copy(topToastMessage = message) }
    fun setSelectedCourseHubId(id: String?) = _uiState.update { it.copy(selectedCourseHubId = id) }
    fun setSaveToCourseEntry(entry: ChatEntry.AgentText?) = _uiState.update { it.copy(saveToCourseEntry = entry) }
    fun setSaveTargetKind(kind: String) = _uiState.update { it.copy(saveTargetKind = kind) }
    fun setQuickVoiceRecording(recording: Boolean) = _uiState.update { it.copy(isQuickVoiceRecording = recording) }
    fun setSoul(soul: AgentSoulConfig) = _uiState.update { it.copy(soul = soul) }
    fun setStudyModeEnabled(enabled: Boolean) = _uiState.update { it.copy(studyModeEnabled = enabled) }
    fun setFeynmanModeEnabled(enabled: Boolean) = _uiState.update { it.copy(feynmanModeEnabled = enabled) }

    fun cycleLearningMode() {
        _uiState.update { s ->
            when {
                !s.studyModeEnabled && !s.feynmanModeEnabled -> s.copy(studyModeEnabled = true, feynmanModeEnabled = false)
                s.studyModeEnabled && !s.feynmanModeEnabled -> s.copy(studyModeEnabled = false, feynmanModeEnabled = true)
                else -> s.copy(studyModeEnabled = false, feynmanModeEnabled = false)
            }
        }
    }

    fun setAutonomyLevel(level: AutonomyLevel) = _uiState.update { it.copy(autonomyLevel = level) }
    fun setAgentPaused(paused: Boolean) = _uiState.update { it.copy(agentPaused = paused) }
    fun completeOnboarding() = _uiState.update { it.copy(onboardingCompleted = true) }
    fun incrementMonthlyCloudCalls(nowMonthKey: String = defaultMonthKey()) = _uiState.update { state ->
        if (state.cloudCallsMonthKey != nowMonthKey) {
            state.copy(monthlyCloudCalls = 1, cloudCallsMonthKey = nowMonthKey)
        } else {
            state.copy(monthlyCloudCalls = state.monthlyCloudCalls + 1)
        }
    }

    fun updateBackendBaseUrl(rawUrl: String): Boolean {
        val cleaned = rawUrl.trim().trimEnd('/')
        if (!cleaned.startsWith("https://")) return false
        _uiState.update { it.copy(backendBaseUrl = cleaned) }
        return true
    }

    fun setSelectedArchiveDetail(archive: ClassArchiveItem?) = _uiState.update { it.copy(selectedArchiveDetail = archive) }
    fun setActiveAudioEvidence(evidence: Pair<ClassArchiveItem, Int>?) = _uiState.update { it.copy(activeAudioEvidence = evidence) }
    fun setBackendHealth(health: BackendHealth) = _uiState.update { it.copy(backendHealth = health) }
    fun incrementAccepted() = _uiState.update { it.copy(acceptedCount = it.acceptedCount + 1) }
    fun incrementUndone() = _uiState.update { it.copy(undoneCount = it.undoneCount + 1) }
    fun incrementDismissed() = _uiState.update { it.copy(dismissedCount = it.dismissedCount + 1) }
    fun setAiStreaming(streaming: Boolean) = _uiState.update { it.copy(isAiStreaming = streaming) }
    fun setUserScrolledUp(scrolledUp: Boolean) = _uiState.update { it.copy(userScrolledUp = scrolledUp) }

    companion object {
        private fun defaultMonthKey(): String =
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

        private fun defaultInitialState(): PersistedAgentState = PersistedAgentState(
            soul = AgentSoulConfig(),
            memories = emptyList(),
            archives = emptyList(),
            actionLogs = emptyList(),
            acceptedCount = 0,
            undoneCount = 0,
            dismissedCount = 0,
            studyModeEnabled = false,
            backendBaseUrl = "https://localhost/api/v1",
            courses = emptyList(),
            wrongQuestions = emptyList(),
            courseHubs = emptyList(),
            reviewQueue = emptyList(),
            autonomyLevelKey = AutonomyLevel.STANDARD.key,
            agentPaused = false,
            onboardingCompleted = false,
            monthlyCloudCalls = 0,
            cloudCallsMonthKey = "",
        )
    }
}

/**
 * Property delegate bridging local Compose variable syntax to ClassAgentViewModel StateFlow.
 */
internal class VmStateProp<T>(
    private val read: () -> T,
    private val write: (T) -> Unit,
) {
    operator fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = read()
    operator fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) = write(value)
}
