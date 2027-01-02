package com.classagent.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle

/**
 * In-app liquid-glass modal dialog rendered directly over [backdrop] without launching
 * a native Android Dialog window (no system lavender surface, no FLAG_DIM_BEHIND graying).
 */
@Composable
fun PrismalGlassModalDialog(
    visible: Boolean,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    title: String,
    inkColor: Color,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = visible) {
        onDismissRequest()
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier.fillMaxSize(),
    ) {
        // Transparent click-outside catcher — keeps background bright & crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            val border = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f)
            val glassTint = if (darkTheme) Color(0xFF1C1C1E) else Color.White

            PrismalGlassSurface(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .animateEnterExit(
                        enter = scaleIn(initialScale = 0.94f, animationSpec = tween(200)),
                        exit = scaleOut(targetScale = 0.94f, animationSpec = tween(150)),
                    )
                    .border(0.8.dp, border, RoundedCornerShape(28.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}, // absorb taps inside modal
                    ),
                shape = { PrismalRoundedRectangle(28.dp) },
                blurRadius = 24.dp,
                tint = glassTint,
                tintAlpha = if (darkTheme) 0.72f else 0.70f,
                chromaticAberration = 0.18f,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = inkColor,
                    )
                    content()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        buttons()
                    }
                }
            }
        }
    }
}

@Composable
fun GlassDialogButton(
    label: String,
    isPrimary: Boolean,
    darkTheme: Boolean,
    inkColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                when {
                    isPrimary -> accentColor
                    darkTheme -> Color.White.copy(alpha = 0.10f)
                    else -> Color.Black.copy(alpha = 0.06f)
                },
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            fontWeight = FontWeight.SemiBold,
            color = if (isPrimary) Color.White else inkColor,
        )
    }
}
