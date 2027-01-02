package com.classagent.app.ui

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.classagent.app.R
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.CourseHub
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassMenu
import com.styropyr0.prismal.components.PrismalGlassMenuDivider
import com.styropyr0.prismal.components.PrismalGlassMenuItem
import com.styropyr0.prismal.components.prismalMenuAnchor
import com.styropyr0.prismal.interactive.PrismalPressRipple
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.CoroutineScope

@Composable
internal fun BoxScope.ClassAgentTopHeader(
    contentBackdrop: PrismalBackdrop,
    scope: CoroutineScope,
    selectedTab: Int,
    statusTop: Dp,
    bgColor: Color,
    darkTheme: Boolean,
    chromaticEnabled: Boolean,
    chromatic: Float,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    soul: AgentSoulConfig,
    isRecording: Boolean,
    agentAvatarState: AgentAvatarState,
    recordingSeconds: Int,
    studyModeEnabled: Boolean,
    feynmanModeEnabled: Boolean,
    isMuted: Boolean,
    showModeMenu: Boolean,
    modeMenuAnchorBounds: Rect,
    onModeMenuAnchorChanged: (Rect) -> Unit,
    onOpenSearch: () -> Unit,
    onTapAvatar: () -> Unit,
    onOpenModeMenu: () -> Unit,
    onDismissModeMenu: () -> Unit,
    onSelectMode: (study: Boolean, feynman: Boolean, toast: String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMute: () -> Unit,
    onExpandLiveSheet: () -> Unit,
    onMarkConfused: () -> Unit,
    onMarkImportant: () -> Unit,
    onStopRecording: () -> Unit,
) {
    EdgeProgressiveBlur(
        backdrop = contentBackdrop,
        height = statusTop + if (selectedTab == 0 && isRecording) 164.dp else if (selectedTab == 0) 128.dp else 22.dp,
        edgeColor = bgColor,
        isTop = true,
        blurRadiusDp = 24.dp,
        modifier = Modifier.align(Alignment.TopCenter),
    )

    if (selectedTab == 0) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                PrismalGlassSurface(
                    backdrop = contentBackdrop,
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 12.dp,
                    tint = if (darkTheme) Color(0xFF363739) else Color.White,
                    tintAlpha = if (darkTheme) 0.72f else 0.70f,
                    chromaticAberration = if (chromaticEnabled) 0.25f else 0f,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        // Two stacked horizontal bars with rounded ends (preserves search action)
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val strokeWidth = 2.2.dp.toPx()
                            val startX = 1.dp.toPx()
                            val endX = size.width - 1.dp.toPx()
                            val topY = size.height * 0.34f
                            val bottomY = size.height * 0.66f
                            drawLine(
                                color = inkColor,
                                start = Offset(startX, topY),
                                end = Offset(endX, topY),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = inkColor,
                                start = Offset(startX, bottomY),
                                end = Offset(endX, bottomY),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }

                val effectiveAvatarState = if (isRecording && agentAvatarState == AgentAvatarState.IDLE) {
                    AgentAvatarState.RECORDING
                } else {
                    agentAvatarState
                }
                val avatarRes = when (effectiveAvatarState) {
                    AgentAvatarState.IDLE -> R.raw.avatar_idle
                    AgentAvatarState.THINKING -> R.raw.avatar_thinking
                    AgentAvatarState.TYPING -> R.raw.avatar_typing
                    AgentAvatarState.RECORDING -> R.raw.avatar_listening
                }
                val pillText = when (effectiveAvatarState) {
                    AgentAvatarState.IDLE -> soul.agentName
                    AgentAvatarState.THINKING -> "思考中…"
                    AgentAvatarState.TYPING -> "输入中…"
                    AgentAvatarState.RECORDING -> "听课中"
                }

                val avatarBorderColor = if (darkTheme) Color(0xFF333436) else Color.White
                val currentDensity = LocalDensity.current
                val chromeDensity = remember(currentDensity) {
                    Density(currentDensity.density, currentDensity.fontScale.coerceAtMost(1.05f))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { onTapAvatar() },
                ) {
                    Box(contentAlignment = Alignment.BottomCenter) {
                        CompositionLocalProvider(LocalDensity provides chromeDensity) {
                            Row(
                                modifier = Modifier
                                    .shadow(3.dp, RoundedCornerShape(999.dp))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (darkTheme) Color(0xFF333436) else Color.White)
                                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = pillText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (effectiveAvatarState == AgentAvatarState.IDLE) inkColor else accentColor,
                                    maxLines = 1,
                                )
                                if (effectiveAvatarState == AgentAvatarState.IDLE && (studyModeEnabled || feynmanModeEnabled)) {
                                    Text(
                                        text = if (feynmanModeEnabled) "费曼" else "陪学",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(bottom = 23.dp)
                                .size(56.dp)
                                .shadow(4.dp, CircleShape, clip = false)
                                .clip(CircleShape)
                                .background(if (darkTheme) Color(0xFF181818) else Color.White)
                                .border(1.5.dp, avatarBorderColor, CircleShape),
                        ) {
                            Crossfade(targetState = avatarRes, animationSpec = tween(200), label = "avatar-swap") { resId ->
                                NativeAnimatedAvatar(
                                    resId = resId,
                                    contentDescription = soul.agentName,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }

                val capsuleRipple = remember(scope) { PrismalPressRipple(scope, intensity = 1f) }
                PrismalGlassSurface(
                    backdrop = contentBackdrop,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(44.dp)
                        .graphicsLayer {
                            val p = capsuleRipple.pressProgress
                            val ox = capsuleRipple.offset.x
                            val oy = capsuleRipple.offset.y
                            val absX = kotlin.math.abs(ox)
                            val absY = kotlin.math.abs(oy)
                            scaleX = 1f + 0.08f * p + (absX / 1200f).coerceAtMost(0.14f)
                            scaleY = 1f + 0.05f * p + (absY / 900f).coerceAtMost(0.12f)
                            translationX = (ox * 0.18f).coerceIn(-22f, 22f)
                            translationY = (oy * 0.16f).coerceIn(-14f, 14f)
                        }
                        .then(capsuleRipple.gestureModifier),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (darkTheme) Color(0xFF363739) else Color.White,
                    tintAlpha = if (darkTheme) 0.72f else 0.70f,
                    chromaticAberration = if (chromaticEnabled) 0.25f else 0f,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .then(capsuleRipple.modifier)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .prismalMenuAnchor { onModeMenuAnchorChanged(it) }
                                .clip(CircleShape)
                                .clickable { onOpenModeMenu() },
                            contentAlignment = Alignment.Center,
                        ) {
                            val hasActiveMode = studyModeEnabled || feynmanModeEnabled
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "学习模式",
                                tint = if (hasActiveMode) accentColor else inkColor,
                                modifier = Modifier.size(20.dp),
                            )
                            if (hasActiveMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { onToggleMute() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isMuted) TablerIcons.VolumeOff else TablerIcons.Volume,
                                contentDescription = if (isMuted) "已静音" else "声音提醒",
                                tint = if (isMuted) subInkColor else inkColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isRecording,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
            ) {
                LiveRecordingBar(
                    backdrop = contentBackdrop,
                    durationLabel = formatDuration(recordingSeconds),
                    inkColor = inkColor,
                    chromatic = chromatic,
                    onExpand = onExpandLiveSheet,
                    onMarkConfused = onMarkConfused,
                    onMarkImportant = onMarkImportant,
                    onStop = onStopRecording,
                )
            }
        }
    }

    val modePopoverYOffsetPx = with(LocalDensity.current) { 16.dp.toPx() }
    val adjustedModeAnchor = if (modeMenuAnchorBounds == Rect.Zero) {
        Rect.Zero
    } else {
        Rect(
            left = modeMenuAnchorBounds.left,
            top = modeMenuAnchorBounds.top + modePopoverYOffsetPx,
            right = modeMenuAnchorBounds.right,
            bottom = modeMenuAnchorBounds.bottom + modePopoverYOffsetPx,
        )
    }
    PrismalGlassMenu(
        expanded = showModeMenu,
        onDismissRequest = onDismissModeMenu,
        anchorBounds = adjustedModeAnchor,
        backdrop = contentBackdrop,
        width = 176.dp,
        scrimColor = Color.Transparent,
        surfaceColor = if (darkTheme) Color(0xFF242426).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.80f),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            dialogWindow?.setDimAmount(0f)
        }
        val menuTextColor = if (darkTheme) Color(0xFFF5F5F7) else Color(0xFF111111)
        PrismalGlassMenuItem(
            text = "普通对话",
            selected = !studyModeEnabled && !feynmanModeEnabled,
            textColor = menuTextColor,
            selectedColor = accentColor,
            onClick = { onSelectMode(false, false, "已切回普通对话模式") },
        )
        PrismalGlassMenuItem(
            text = "陪学引导",
            selected = studyModeEnabled,
            textColor = menuTextColor,
            selectedColor = accentColor,
            onClick = { onSelectMode(true, false, "已开启陪学引导模式") },
        )
        PrismalGlassMenuItem(
            text = "费曼教学",
            selected = feynmanModeEnabled,
            textColor = menuTextColor,
            selectedColor = accentColor,
            onClick = { onSelectMode(false, true, "已开启费曼教学模式") },
        )
    }
}

@Composable
internal fun BoxScope.ClassAgentBottomChrome(
    contentBackdrop: PrismalBackdrop,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    imeVisible: Boolean,
    imeBottomAnimated: Dp,
    hideTabBarForModal: Boolean,
    showSettingsOverlay: Boolean,
    hasActiveAudioEvidence: Boolean,
    focusPillExtra: Dp,
    attachmentExtra: Dp,
    bgColor: Color,
    darkTheme: Boolean,
    chromaticEnabled: Boolean,
    chromatic: Float,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    showScrollToBottom: Boolean,
    onScrollToBottom: () -> Unit,
    focusedCourseObj: CourseHub?,
    onClearFocusCourse: () -> Unit,
    pendingAttachment: PendingAttachment?,
    onClearAttachment: () -> Unit,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenAttachMenu: () -> Unit,
    onAttachAnchorChanged: (Rect) -> Unit,
    onLongPressVoiceQuery: () -> Unit,
    isRecording: Boolean,
    onToggleRecording: () -> Unit,
    studyModeEnabled: Boolean,
    feynmanModeEnabled: Boolean,
    onToggleStudyMode: () -> Unit,
) {
    if (!hideTabBarForModal && !showSettingsOverlay && !hasActiveAudioEvidence) {
        EdgeProgressiveBlur(
            backdrop = contentBackdrop,
            height = imeBottomAnimated + (if (selectedTab == 0 && !imeVisible) 176.dp else if (selectedTab == 0) 92.dp else 118.dp) + (if (selectedTab == 0) focusPillExtra + attachmentExtra else 0.dp),
            edgeColor = bgColor,
            isTop = false,
            blurRadiusDp = 22.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(bottom = imeBottomAnimated),
    ) {
        AnimatedVisibility(
            visible = showScrollToBottom,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 8.dp),
        ) {
            PrismalGlassSurface(
                backdrop = contentBackdrop,
                onClick = onScrollToBottom,
                modifier = Modifier.size(40.dp),
                shape = { PrismalRoundedRectangle(20.dp) },
                blurRadius = 10.dp,
                tint = if (darkTheme) Color(0xFF1D2F45) else Color.White,
                tintAlpha = if (darkTheme) 0.92f else 0.86f,
                chromaticAberration = if (darkTheme) 0.015f else 0.010f,
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        TablerIcons.ArrowDown,
                        contentDescription = "回到底部",
                        tint = if (darkTheme) Color.White else inkColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (selectedTab == 0) {
            if (focusedCourseObj != null) {
                PrismalGlassSurface(
                    backdrop = contentBackdrop,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                        .height(34.dp),
                    shape = { PrismalRoundedRectangle(17.dp) },
                    blurRadius = 10.dp,
                    tint = if (darkTheme) Color(0xFF242426) else Color.White,
                    tintAlpha = if (darkTheme) 0.78f else 0.82f,
                    chromaticAberration = if (darkTheme) 0.015f else 0.010f,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(TablerIcons.Book, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
                        Text(
                            "聚焦：《${focusedCourseObj.name}》",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { onClearFocusCourse() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                TablerIcons.X,
                                contentDescription = "取消聚焦",
                                tint = subInkColor,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
            pendingAttachment?.let { att ->
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (darkTheme) Color(0xFF242426) else Color.White)
                        .border(0.6.dp, if (darkTheme) Color.White.copy(alpha = 0.10f) else Color(0xFFEBEBED), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (att.previewBitmap != null) {
                        Image(
                            bitmap = att.previewBitmap.asImageBitmap(),
                            contentDescription = att.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                    } else {
                        Icon(
                            imageVector = if (att.isImage) TablerIcons.Photo else TablerIcons.Paperclip,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(att.label, style = MaterialTheme.typography.labelSmall, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onClearAttachment() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TablerIcons.X,
                            contentDescription = "移除附件",
                            tint = subInkColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            ComposerBar(
                backdrop = contentBackdrop,
                darkTheme = darkTheme,
                inputText = inputText,
                onInputChange = onInputChange,
                onSend = onSend,
                onOpenAttachMenu = onOpenAttachMenu,
                onAttachAnchorChanged = onAttachAnchorChanged,
                onLongPressVoiceQuery = onLongPressVoiceQuery,
                isRecording = isRecording,
                onToggleRecording = onToggleRecording,
                studyModeEnabled = studyModeEnabled,
                feynmanModeEnabled = feynmanModeEnabled,
                onToggleStudyMode = onToggleStudyMode,
                inkColor = inkColor,
                subInkColor = subInkColor,
                accentColor = accentColor,
                chromatic = chromatic,
            )
        }

        val tabIcons = listOf(TablerIcons.MessageCircle, TablerIcons.Clock, TablerIcons.Book, TablerIcons.Folder, TablerIcons.Sparkles)
        val tabLabels = remember { listOf("对话", "课程表", "课程", "资料", "动态") }
        val currentSelectedTab = rememberUpdatedState(selectedTab)

        if (!imeVisible && !hideTabBarForModal && !showSettingsOverlay && !hasActiveAudioEvidence) {
            val baseDensity = LocalDensity.current
            val tabChromeDensity = remember(baseDensity) {
                Density(baseDensity.density, baseDensity.fontScale.coerceAtMost(1.20f))
            }
            CompositionLocalProvider(LocalDensity provides tabChromeDensity) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                ) {
                    PrismalGlassBottomTabs(
                        selectedTabIndex = { currentSelectedTab.value },
                        onTabSelected = onSelectTab,
                        backdrop = contentBackdrop,
                        tabsCount = tabLabels.size,
                        tintDropletContent = true,
                        dropletContentTint = accentColor,
                        specular = { PrismalSpecular.Ambient },
                        blurRadius = 6.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 80.dp,
                        dropletChromaticAberration = if (chromaticEnabled) 0.45f else 0f,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        tabLabels.forEachIndexed { index, label ->
                            val highlighted = LocalPrismalBottomTabHighlightedIndex.current()
                            val active = highlighted == index
                            val itemColor = if (active) accentColor else subInkColor
                            PrismalGlassBottomTab(onClick = { onSelectTab(index) }) {
                                Icon(
                                    imageVector = tabIcons[index],
                                    contentDescription = label,
                                    modifier = Modifier.size(19.dp),
                                    tint = itemColor,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = itemColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}
