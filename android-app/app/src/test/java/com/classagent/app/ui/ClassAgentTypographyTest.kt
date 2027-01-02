package com.classagent.app.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AgentSoulEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassAgentTypographyTest {
    @Test
    fun typographyUsesStrictlyFourFontSizesAndOnePointFiveBodyLineHeight() {
        val allowedSizes = setOf(17.sp, 16.sp, 13.sp, 12.sp)
        val styles = listOf(
            ClassAgentTypography.displayLarge,
            ClassAgentTypography.displayMedium,
            ClassAgentTypography.displaySmall,
            ClassAgentTypography.headlineLarge,
            ClassAgentTypography.headlineMedium,
            ClassAgentTypography.headlineSmall,
            ClassAgentTypography.titleLarge,
            ClassAgentTypography.titleMedium,
            ClassAgentTypography.titleSmall,
            ClassAgentTypography.bodyLarge,
            ClassAgentTypography.bodyMedium,
            ClassAgentTypography.bodySmall,
            ClassAgentTypography.labelLarge,
            ClassAgentTypography.labelMedium,
            ClassAgentTypography.labelSmall,
        )
        assertTrue(styles.all { it.fontSize in allowedSizes })
        assertEquals(17.sp, ClassAgentTypography.titleMedium.fontSize)
        assertEquals(FontWeight.Bold, ClassAgentTypography.titleMedium.fontWeight)
        assertEquals(16.sp, ClassAgentTypography.bodyLarge.fontSize)
        assertEquals(FontWeight.Normal, ClassAgentTypography.bodyLarge.fontWeight)
        assertEquals(24.sp, ClassAgentTypography.bodyLarge.lineHeight)
        assertEquals(13.sp, ClassAgentTypography.bodySmall.fontSize)
        assertEquals(12.sp, ClassAgentTypography.labelSmall.fontSize)
    }

    @Test
    fun newUserRapportStartsAtZeroWithNoFeedback() {
        val rapport = AgentSoulEngine.computeRapport(emptyList(), accepted = 0, undone = 0, dismissed = 0)
        assertEquals(0, rapport.score)
        assertEquals(0, rapport.acceptanceRatePercent)
        assertFalse(rapport.hasFeedback)
    }

    @Test
    fun offlineFallbackCopyIsDeclarativeWithoutTemplateGreeting() {
        val reply = AgentSoulEngine.craftReply("测试", AgentSoulConfig(userCallName = "小明"), emptyList())
        assertEquals("暂时连不上云端服务，检查网络后重试", reply.first)
    }
}
