package com.classagent.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Automated WCAG 2.1 & design-agent.md (§2.4, §2.5, §2.7, §2.10, §4.2) token audit tests.
 */
class DesignSpecAuditTest {

    private fun linearChannel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double {
        val argb = color.toArgb()
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * linearChannel(r) + 0.7152 * linearChannel(g) + 0.0722 * linearChannel(b)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    @Test
    fun lightTokensMeetWcagContrast() {
        val t = LightDesignTokens
        assertTrue("Light textPrimary/bg >= 4.5", contrastRatio(t.textPrimary, t.background) >= 4.5)
        assertTrue("Light textPrimary/surface >= 4.5", contrastRatio(t.textPrimary, t.surface) >= 4.5)
        assertTrue("Light textSecondary/bg >= 4.5", contrastRatio(t.textSecondary, t.background) >= 4.5)
        assertTrue("Light textSecondary/surface >= 4.5", contrastRatio(t.textSecondary, t.surface) >= 4.5)
        assertTrue("Light accent/bg >= 3.0", contrastRatio(t.accent, t.background) >= 3.0)
        assertTrue("Light accent/surface >= 3.0", contrastRatio(t.accent, t.surface) >= 3.0)
        assertTrue("Light onAccent/accent >= 4.5", contrastRatio(t.onAccent, t.accent) >= 4.5)
    }

    @Test
    fun darkTokensMeetWcagAndHarmonyContrastBounds() {
        val t = DarkDesignTokens
        val primaryOnBg = contrastRatio(t.textPrimary, t.background)
        val primaryOnSurface = contrastRatio(t.textPrimary, t.surface)
        assertTrue("Dark textPrimary/bg > 5.0 (was $primaryOnBg)", primaryOnBg > 5.0)
        assertTrue("Dark textPrimary/bg <= 17.6 (was $primaryOnBg)", primaryOnBg <= 17.6)
        assertTrue("Dark textPrimary/surface > 5.0 (was $primaryOnSurface)", primaryOnSurface > 5.0)
        assertTrue("Dark textSecondary/bg >= 4.5", contrastRatio(t.textSecondary, t.background) >= 4.5)
        assertTrue("Dark textSecondary/surface >= 4.5", contrastRatio(t.textSecondary, t.surface) >= 4.5)
        assertTrue("Dark accent/bg >= 3.0", contrastRatio(t.accent, t.background) >= 3.0)
        assertTrue("Dark accent/surface >= 3.0", contrastRatio(t.accent, t.surface) >= 3.0)
        assertTrue("Dark onAccent/accent >= 4.5", contrastRatio(t.onAccent, t.accent) >= 4.5)
    }

    @Test
    fun touchTargetsSpacingAndRadiiFollowUnifiedScale() {
        assertTrue("minTouch >= 44dp", DesignTouchTargets.minTouch >= 44.dp)
        assertTrue("recommendedTouch >= 48dp", DesignTouchTargets.recommendedTouch >= 48.dp)

        // Spacing must be multiples of 4dp
        listOf(DesignSpacing.xs, DesignSpacing.sm, DesignSpacing.md, DesignSpacing.lg, DesignSpacing.xl).forEach { sp ->
            assertTrue("spacing $sp must be multiple of 4dp", sp.value % 4f == 0f)
        }

        // Radii strictly ascending
        assertTrue(DesignRadii.tag < DesignRadii.media)
        assertTrue(DesignRadii.media < DesignRadii.card)
        assertTrue(DesignRadii.card < DesignRadii.control)
        assertTrue(DesignRadii.control < DesignRadii.sheet)
        assertTrue(DesignRadii.sheet < DesignRadii.pill)
    }
}
