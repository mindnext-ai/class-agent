package com.classagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.PrismalGradientGlassPanel

/**
 * Edge-to-edge progressive Gaussian blur + soft color fade used at the top (status bar /
 * floating header) and bottom (floating composer + PrismalGlassBottomTabs).
 *
 * Uses `CompositingStrategy.Offscreen` + `BlendMode.DstIn` alpha mask over
 * [PrismalGradientGlassPanel] so the blur fades seamlessly from solid at the screen edge
 * to completely clear toward the middle without undefined reversed `smoothstep` bounds.
 */
@Composable
fun EdgeProgressiveBlur(
    backdrop: PrismalBackdrop,
    height: Dp,
    edgeColor: Color,
    isTop: Boolean,
    modifier: Modifier = Modifier,
    blurRadiusDp: Dp = 20.dp,
) {
    val blurMaskColors = if (isTop) {
        arrayOf(
            0.0f to Color.Black,
            0.42f to Color.Black.copy(alpha = 0.90f),
            0.72f to Color.Black.copy(alpha = 0.48f),
            1.0f to Color.Transparent,
        )
    } else {
        arrayOf(
            0.0f to Color.Transparent,
            0.30f to Color.Black.copy(alpha = 0.48f),
            0.60f to Color.Black.copy(alpha = 0.92f),
            1.0f to Color.Black,
        )
    }

    val scrimColors = if (isTop) {
        arrayOf(
            0.0f to edgeColor.copy(alpha = 0.56f),
            0.48f to edgeColor.copy(alpha = 0.30f),
            0.78f to edgeColor.copy(alpha = 0.08f),
            1.0f to Color.Transparent,
        )
    } else {
        arrayOf(
            0.0f to Color.Transparent,
            0.28f to edgeColor.copy(alpha = 0.14f),
            0.62f to edgeColor.copy(alpha = 0.42f),
            1.0f to edgeColor.copy(alpha = 0.68f),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        // Real blurred backdrop masked smoothly from opaque at screen edge to transparent inward
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(colorStops = blurMaskColors),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            if (isTop) {
                // Keep blurFadeStart < blurFadeEnd strictly (uniform blur across the strip, masked above by DstIn)
                PrismalGradientGlassPanel(
                    backdrop = backdrop,
                    height = height,
                    blurRadiusDp = blurRadiusDp,
                    refractionHeightDp = 0.dp,
                    refractionAmountDp = 0.dp,
                    refractionTopWeight = 0f,
                    refractionMiddleWeight = 0f,
                    refractionBottomWeight = 0f,
                    blurFadeStart = 0f,
                    blurFadeEnd = 0.001f,
                    tint = Color.Transparent,
                )
            } else {
                PrismalGradientGlassPanel(
                    backdrop = backdrop,
                    height = height,
                    blurRadiusDp = blurRadiusDp,
                    refractionHeightDp = 12.dp,
                    refractionAmountDp = 16.dp,
                    refractionTopWeight = 0f,
                    refractionMiddleWeight = 0f,
                    refractionBottomWeight = 0.22f,
                    blurFadeStart = 0f,
                    blurFadeEnd = 0.62f,
                    tint = Color.Transparent,
                )
            }
        }

        // Subtle matching edge scrim so floating header & system icons stay crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colorStops = scrimColors)),
        )
    }
}
