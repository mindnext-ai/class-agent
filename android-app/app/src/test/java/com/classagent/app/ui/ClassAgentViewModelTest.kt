package com.classagent.app.ui

import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.data.BackendHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassAgentViewModelTest {

    @Test
    fun selectTabUpdatesValidRangeAndIgnoresInvalid() {
        val vm = ClassAgentViewModel()
        vm.setHideTabBarForModal(true)
        vm.selectTab(2)
        assertEquals(2, vm.current.selectedTab)
        assertFalse(vm.current.hideTabBarForModal)

        vm.selectTab(99)
        assertEquals(2, vm.current.selectedTab)
        vm.selectTab(-1)
        assertEquals(2, vm.current.selectedTab)
    }

    @Test
    fun cycleLearningModeTransitionsNormalStudyFeynmanNormal() {
        val vm = ClassAgentViewModel()
        assertFalse(vm.current.studyModeEnabled)
        assertFalse(vm.current.feynmanModeEnabled)

        vm.cycleLearningMode()
        assertTrue(vm.current.studyModeEnabled)
        assertFalse(vm.current.feynmanModeEnabled)

        vm.cycleLearningMode()
        assertFalse(vm.current.studyModeEnabled)
        assertTrue(vm.current.feynmanModeEnabled)

        vm.cycleLearningMode()
        assertFalse(vm.current.studyModeEnabled)
        assertFalse(vm.current.feynmanModeEnabled)
    }

    @Test
    fun updateBackendBaseUrlRejectsPlaintextHttp() {
        val vm = ClassAgentViewModel()
        val before = vm.current.backendBaseUrl
        assertFalse(vm.updateBackendBaseUrl("http://198.51.100.10:8001/api/v1"))
        assertEquals(before, vm.current.backendBaseUrl)
    }

    @Test
    fun updateBackendBaseUrlAcceptsAndTrimsHttps() {
        val vm = ClassAgentViewModel()
        assertTrue(vm.updateBackendBaseUrl("  https://api.example.com/api/v1/  "))
        assertEquals("https://api.example.com/api/v1", vm.current.backendBaseUrl)
    }

    @Test
    fun recordingToggleResetsSecondsOnStop() {
        val vm = ClassAgentViewModel()
        vm.setRecording(true)
        vm.setRecordingSeconds(125)
        assertTrue(vm.current.isRecording)
        assertEquals(125, vm.current.recordingSeconds)

        vm.setRecording(false)
        assertFalse(vm.current.isRecording)
        assertEquals(0, vm.current.recordingSeconds)
    }

    @Test
    fun recordingSecondsClampsNegativeValuesToZero() {
        val vm = ClassAgentViewModel()
        vm.setRecordingSeconds(-42)
        assertEquals(0, vm.current.recordingSeconds)
    }

    @Test
    fun autonomyPauseAndOnboardingTransitionsWork() {
        val vm = ClassAgentViewModel()
        vm.setAutonomyLevel(AutonomyLevel.AUTONOMOUS)
        vm.setAgentPaused(true)
        vm.completeOnboarding()
        assertEquals(AutonomyLevel.AUTONOMOUS, vm.current.autonomyLevel)
        assertTrue(vm.current.agentPaused)
        assertTrue(vm.current.onboardingCompleted)
    }

    @Test
    fun countersIncrementIndependently() {
        val vm = ClassAgentViewModel()
        vm.incrementAccepted()
        vm.incrementAccepted()
        vm.incrementUndone()
        vm.incrementDismissed()
        vm.incrementMonthlyCloudCalls()
        assertEquals(2, vm.current.acceptedCount)
        assertEquals(1, vm.current.undoneCount)
        assertEquals(1, vm.current.dismissedCount)
        assertEquals(1, vm.current.monthlyCloudCalls)
    }

    @Test
    fun incrementMonthlyCloudCallsResetsOnMonthRollover() {
        val vm = ClassAgentViewModel()
        vm.incrementMonthlyCloudCalls("2026-12")
        vm.incrementMonthlyCloudCalls("2026-12")
        assertEquals(2, vm.current.monthlyCloudCalls)
        assertEquals("2026-12", vm.current.cloudCallsMonthKey)

        vm.incrementMonthlyCloudCalls("2027-01")
        assertEquals(1, vm.current.monthlyCloudCalls)
        assertEquals("2027-01", vm.current.cloudCallsMonthKey)
    }

    @Test
    fun toastAndOverlayFlagsUpdateAndClear() {
        val vm = ClassAgentViewModel()
        vm.showToast("保存成功")
        vm.setShowSettingsOverlay(true)
        vm.setShowSearchDialog(true)
        assertEquals("保存成功", vm.current.topToastMessage)
        assertTrue(vm.current.showSettingsOverlay)
        assertTrue(vm.current.showSearchDialog)

        vm.showToast(null)
        assertNull(vm.current.topToastMessage)
    }

    @Test
    fun backendHealthAndStreamingStateReflectUpdates() {
        val vm = ClassAgentViewModel()
        vm.setBackendHealth(BackendHealth(ok = true, modelSummary = "FastAPI 在线"))
        vm.setAiStreaming(true)
        vm.setAgentAvatarState(AgentAvatarState.TYPING)
        assertTrue(vm.current.backendHealth.ok)
        assertTrue(vm.current.isAiStreaming)
        assertEquals(AgentAvatarState.TYPING, vm.current.agentAvatarState)
    }
}
