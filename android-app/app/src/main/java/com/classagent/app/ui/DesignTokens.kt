package com.classagent.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified Semantic Design Tokens aligned with design-agent.md (§2.4, §2.7, §4.2, §5.1).
 * Preserves the calm Muse cool-slate palette while guaranteeing WCAG AA contrast in Light & Dark modes.
 * Liquid Glass (PrismalGlassSurface) is strictly reserved for floating functional chrome (§3.2, §10.8);
 * scrolling content cards use solid [ContentSurfaceCard] backed by these semantic tokens.
 */
data class DesignColorTokens(
    val background: Color,
    val pageBackdrop: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val userBubble: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
)

val LightDesignTokens = DesignColorTokens(
    background = Color(0xFFFFFFFF),
    pageBackdrop = Color(0xFFF3F4F6),
    surface = Color(0xFFF4F6F8),
    surfaceElevated = Color(0xFFECEEF2),
    userBubble = Color(0xFFB8C0CC),
    border = Color(0xFFE5E7EB),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563), // > 6.5:1 on #FFFFFF and #F4F6F8
    textTertiary = Color(0xFF6B7280),
    accent = Color(0xFF4A5B73),
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFB91C1C),
    success = Color(0xFF15803D),
    warning = Color(0xFFB45309),
)

val DarkDesignTokens = DesignColorTokens(
    background = Color(0xFF0F172A),
    pageBackdrop = Color(0xFF0B1220),
    surface = Color(0xFF172235),
    surfaceElevated = Color(0xFF1E293B),
    userBubble = Color(0xFF334155),
    border = Color(0x22FFFFFF),
    textPrimary = Color(0xFFF1F5F9), // ~15.8:1 on #0F172A (> 5:1 and <= 17.6:1)
    textSecondary = Color(0xFFCBD5E1), // > 9:1 on #0F172A and #172235
    textTertiary = Color(0xFF94A3B8), // > 5.5:1 on #0F172A
    accent = Color(0xFF94A3B8),
    onAccent = Color(0xFF0F172A),
    danger = Color(0xFFF87171),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
)

object DesignRadii {
    val tag: Dp = 4.dp
    val media: Dp = 8.dp
    val card: Dp = 16.dp
    val control: Dp = 20.dp
    val sheet: Dp = 28.dp
    val pill: Dp = 999.dp
}

object DesignSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
}

object DesignTouchTargets {
    val minTouch: Dp = 44.dp
    val recommendedTouch: Dp = 48.dp
}

/**
 * Standard content-layer card using solid semantic tokens instead of persistent Liquid Glass.
 * Complies with design-agent.md §3.2 ("Liquid Glass 只用于功能层") & §10.8.
 */
@Composable
fun ContentSurfaceCard(
    tokens: DesignColorTokens,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = DesignRadii.card,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "cardPressScale",
    )
    val cardBg by animateColorAsState(
        targetValue = if (onClick != null && isPressed) tokens.surfaceElevated else tokens.surface,
        animationSpec = tween(durationMillis = 120),
        label = "cardPressBg",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(cardBg, shape)
            .border(width = 0.6.dp, color = tokens.border, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
        content = content,
    )
}
