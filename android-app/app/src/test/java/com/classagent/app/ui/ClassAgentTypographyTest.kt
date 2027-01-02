package com.classagent.app.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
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
}
