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
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Unified Semantic Design Tokens aligned with design-agent.md (§2.4, §2.7, §4.2, §5.1).
 * Preserves a calm cool-slate palette while guaranteeing WCAG AA contrast in Light & Dark modes.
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
    pageBackdrop = Color(0xFFF7F7F7),
    surface = Color(0xFFF5F5F7),
    surfaceElevated = Color(0xFFEFEFF1),
    userBubble = Color(0xFFE8EEF7),
    border = Color(0xFFEBEBED),
    textPrimary = Color(0xFF111111),
    textSecondary = Color(0xFF6E6E73),
    textTertiary = Color(0xFF98989D),
    accent = Color(0xFF0060C2),
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFD93025),
    success = Color(0xFF2F9C59),
    warning = Color(0xFFC26D00),
)

val DarkDesignTokens = DesignColorTokens(
    background = Color(0xFF050505),
    pageBackdrop = Color(0xFF0E0E10),
    surface = Color(0xFF181818),
    surfaceElevated = Color(0xFF242426),
    userBubble = Color(0xFF1C2B4A),
    border = Color(0x17FFFFFF),
    textPrimary = Color(0xFFEDEDEF), // ~17.4:1 on #050505 (passes <= 17.6 anti-halation cap)
    textSecondary = Color(0xFFA1A1A6),
    textTertiary = Color(0xFF6E6E73),
    accent = Color(0xFF2563EB), // 5.18:1 with #FFFFFF onAccent, >= 3.4:1 on #181818 & #050505
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFFF453A),
    success = Color(0xFF34C759),
    warning = Color(0xFFFF9F0A),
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

private val TitleStyle = TextStyle(
    fontSize = 17.sp,
    fontWeight = FontWeight.Bold,
    lineHeight = 24.sp,
)

private val BodyStyle = TextStyle(
    fontSize = 16.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 24.sp,
)

private val SecondaryStyle = TextStyle(
    fontSize = 13.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 19.sp,
)

private val TagStyle = TextStyle(
    fontSize = 12.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 17.sp,
)

/**
 * Strict 4-tier global typography scale:
 * - Title: 17sp Bold
 * - Body: 16sp Regular, 1.5x line height (24sp)
 * - Secondary: 13sp
 * - Citation / Tag: 12sp
 */
val ClassAgentTypography = Typography(
    displayLarge = TitleStyle,
    displayMedium = TitleStyle,
    displaySmall = TitleStyle,
    headlineLarge = TitleStyle,
    headlineMedium = TitleStyle,
    headlineSmall = TitleStyle,
    titleLarge = TitleStyle,
    titleMedium = TitleStyle,
    titleSmall = TitleStyle,
    bodyLarge = BodyStyle,
    bodyMedium = BodyStyle,
    bodySmall = SecondaryStyle,
    labelLarge = SecondaryStyle,
    labelMedium = SecondaryStyle,
    labelSmall = TagStyle,
)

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
