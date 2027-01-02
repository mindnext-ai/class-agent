package com.classagent.app.ui

import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.AudioEvidenceRef
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseKnowledgePoint
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.LearningLoopEngine
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.QuizExplanation
import com.classagent.app.domain.model.QuizGradingRow
import com.classagent.app.domain.model.QuizQuestion
import com.classagent.app.domain.model.RapportMetrics
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import com.classagent.app.domain.model.buildCourseContextSummary
import com.classagent.app.domain.model.buildRagDocsFromCourses
import android.app.Activity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.res.Configuration
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import android.app.Activity as AndroidActivity
import android.view.WindowManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.classagent.app.R
import com.classagent.app.RecordingMarkerBus
import com.classagent.app.asr.OfflineZhAsrEngine
import com.classagent.app.asr.QuickVoiceRecorder
import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.SqlitePerceptionStore
import com.classagent.app.agent.runtime.AgentClockScheduler
import com.classagent.app.agent.runtime.AgentNotificationDispatcher
import com.classagent.app.agent.runtime.AgentOnboardingOverlay
import com.classagent.app.agent.runtime.AgentPrivacyAndUsageSection
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.ComposeAgentWorkspaceGateway
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.data.AgentLocalStore
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ChatHistoryItem
import com.classagent.app.data.ChatStreamEvent
import com.classagent.app.data.ClassAgentApiClient
import com.classagent.app.data.CourseScheduleItem
import com.classagent.app.data.IcsScheduleParser
import com.classagent.app.data.PersistedAgentState
import com.classagent.app.data.RagDocPayload
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.components.PrismalGlassMenu
import com.styropyr0.prismal.components.PrismalGlassMenuDivider
import com.styropyr0.prismal.components.PrismalGlassMenuItem
import com.styropyr0.prismal.components.PrismalGlassToggle
import com.styropyr0.prismal.interactive.PrismalPressRipple
import com.styropyr0.prismal.components.prismalMenuAnchor
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


@Composable
internal fun LiveRecordingBar(
    backdrop: PrismalBackdrop,
    durationLabel: String,
    inkColor: Color,
    chromatic: Float,
    onExpand: () -> Unit,
    onMarkConfused: () -> Unit,
    onMarkImportant: () -> Unit,
    onStop: () -> Unit,
) {
    PrismalGlassSurface(
        backdrop = backdrop,
        onClick = onExpand,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = { PrismalRoundedRectangle(20.dp) },
        blurRadius = 4.dp,
        tint = Color(0xFFDC2626),
        tintAlpha = 0.08f,
        chromaticAberration = chromatic,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626)),
            )
            Text(durationLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = inkColor)
            Spacer(Modifier.weight(1f))
            MiniActionChip("没听懂", Color(0xFFD97706), onMarkConfused)
            MiniActionChip("重要", Color(0xFF2563EB), onMarkImportant)
            MiniActionChip("结束", Color(0xFFDC2626), onStop)
        }
    }
}

@Composable
internal fun ProactiveCardView(
    entry: ChatEntry.ProactiveCard,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onAction: (AgentCardAction) -> Unit,
    onUndo: () -> Unit,
) {
    // Strict dual-tone design: neutral frosted-gray card surface + single accent blue for emphasis.
    val cardBg = if (darkTheme) Color(0xFF181818) else Color(0xFFF5F5F7)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val chipPrimaryBg = accentColor.copy(alpha = if (darkTheme) 0.20f else 0.10f)
    val chipNeutralBg = if (darkTheme) Color(0xFF2C2C2E) else Color.White

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBg)
            .border(0.5.dp, hairline, RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = TablerIcons.Sparkles,
                    contentDescription = null,
                    tint = subInkColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "主动推送 · ${entry.badge}",
                    style = MaterialTheme.typography.labelSmall,
                    color = subInkColor,
                )
            }
            Text(entry.title, style = MaterialTheme.typography.titleMedium, color = inkColor)
            Text(entry.body, style = MaterialTheme.typography.bodyLarge, color = inkColor.copy(alpha = 0.88f))

            if (entry.handledLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(TablerIcons.CircleCheck, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Text(entry.handledLabel, style = MaterialTheme.typography.labelSmall, color = accentColor)
                    if (entry.canUndo) {
                        Text(
                            "撤销",
                            style = MaterialTheme.typography.labelSmall,
                            color = subInkColor,
                            modifier = Modifier.clickable { onUndo() },
                        )
                    }
                }
            } else {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entry.actions.forEach { action ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (action.isPrimary) chipPrimaryBg else chipNeutralBg)
                                .border(
                                    0.5.dp,
                                    if (action.isPrimary) accentColor.copy(alpha = 0.14f) else hairline,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { onAction(action) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                action.label,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (action.isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (action.isPrimary) accentColor else inkColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UserBubble(entry: ChatEntry.UserMessage, darkTheme: Boolean) {
    // Light mode palette: muted cool blue-gray slate with crisp dark ink
    val bubbleBg = if (darkTheme) Color(0xFF1C2B4A) else Color(0xFFE8EEF7)
    val bubbleInk = if (darkTheme) Color(0xFFF5F5F7) else Color(0xFF111111)
    val chipBg = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.45f)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 316.dp)
                .clip(RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
                .background(bubbleBg)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!entry.attachmentLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(TablerIcons.Paperclip, contentDescription = null, tint = bubbleInk, modifier = Modifier.size(13.dp))
                    Text(entry.attachmentLabel, color = bubbleInk, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(entry.text, color = bubbleInk, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgentBubble(
    entry: ChatEntry.AgentText,
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
    onUiNodeClick: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onSaveToCourse: (() -> Unit)? = null,
    onRetry: ((String) -> Unit)? = null,
    onPlayAudioEvidence: ((AudioEvidenceRef) -> Unit)? = null,
) {
    // Neutral mist-gray AI bubble surface
    val bubbleBg = if (darkTheme) Color(0xFF242424) else Color(0xFFF3F4F6)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.04f)
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var showActionMenu by remember { mutableStateOf(false) }
    val isStreaming = entry.text.endsWith("▍")
    // Rich, multi-line, or code/UI-card replies expand full content width
    // so cards & code blocks breathe comfortably; short 1-line replies wrap naturally.
    val isRichOrLong = isStreaming || entry.text.contains("```") || entry.text.contains('\n') || entry.text.length > 26
    val hasLongPressActions = !isStreaming && entry.failedRetryPrompt == null
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Box {
            Box(
                modifier = Modifier
                    .then(if (isRichOrLong) Modifier.fillMaxWidth() else Modifier.wrapContentWidth())
                    .clip(RoundedCornerShape(20.dp))
                    .background(bubbleBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                    .then(
                        if (hasLongPressActions) {
                            Modifier.combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showActionMenu = true
                                },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(
                        horizontal = if (isRichOrLong) 20.dp else 18.dp,
                        vertical = if (isRichOrLong) 16.dp else 14.dp,
                    ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MarkdownText(
                        markdown = entry.text,
                        textColor = inkColor,
                        accentColor = accentColor,
                        darkTheme = darkTheme,
                        onUiNodeClick = onUiNodeClick,
                    )
                    val audioEv = if (!isStreaming) entry.audioEvidence else null
                    if (audioEv != null && onPlayAudioEvidence != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                .clickable { onPlayAudioEvidence(audioEv) }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                TablerIcons.PlayerPlay,
                                contentDescription = "跳听原声",
                                tint = inkColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                "跳听录音 ${audioEv.timestampLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColor,
                            )
                            Text(
                                "· ${audioEv.courseName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = subInkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isStreaming || entry.citationLabel != null || entry.failedRetryPrompt != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isStreaming) {
                                Text(
                                    entry.timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = subInkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else if (entry.failedRetryPrompt != null && onRetry != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (darkTheme) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f))
                                        .clickable { onRetry(entry.failedRetryPrompt) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(TablerIcons.Refresh, contentDescription = "重试", tint = inkColor, modifier = Modifier.size(13.dp))
                                    Text("重试", style = MaterialTheme.typography.labelSmall, color = inkColor)
                                }
                            } else if (entry.citationLabel != null) {
                                Text(
                                    "出处 · ${entry.citationLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = subInkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showActionMenu,
                onDismissRequest = { showActionMenu = false },
            ) {
                if (onSaveToCourse != null) {
                    DropdownMenuItem(
                        text = { Text("存入课程", style = MaterialTheme.typography.bodySmall) },
                        onClick = {
                            showActionMenu = false
                            onSaveToCourse()
                        },
                    )
                }
                if (onShare != null) {
                    DropdownMenuItem(
                        text = { Text("导出", style = MaterialTheme.typography.bodySmall) },
                        onClick = {
                            showActionMenu = false
                            onShare()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("复制", style = MaterialTheme.typography.bodySmall) },
                    onClick = {
                        showActionMenu = false
                        clipboard.setText(AnnotatedString(entry.text))
                        Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                    },
                )
                DropdownMenuItem(
                    text = { Text("朗读", style = MaterialTheme.typography.bodySmall) },
                    onClick = {
                        showActionMenu = false
                        val ev = entry.audioEvidence
                        if (ev != null && onPlayAudioEvidence != null) {
                            onPlayAudioEvidence(ev)
                        } else {
                            Toast.makeText(context, "暂无可朗读语音", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComposerBar(
    backdrop: PrismalBackdrop,
    darkTheme: Boolean,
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
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
) {
    val barTint = if (darkTheme) Color(0xFF1F1F1F) else Color.White
    val barBorder = if (darkTheme) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Heavy-blur composer pill; long-pressing anywhere on the pill triggers quick voice query
        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .border(0.5.dp, barBorder, RoundedCornerShape(26.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressVoiceQuery()
                    },
                ),
            shape = { PrismalRoundedRectangle(26.dp) },
            blurRadius = 28.dp,
            tint = barTint,
            tintAlpha = if (darkTheme) 0.84f else 0.82f,
            chromaticAberration = 0f,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 2.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Left '+' button: 48dp touch target wrapping 32dp visual circle
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .prismalMenuAnchor { onAttachAnchorChanged(it) }
                        .clip(CircleShape)
                        .clickable { onOpenAttachMenu() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TablerIcons.Plus,
                            contentDescription = "添加附件",
                            tint = inkColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressVoiceQuery()
                            },
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            when {
                                feynmanModeEnabled -> "用自己的话讲给我听……"
                                studyModeEnabled -> "说说卡在哪里……"
                                else -> "发消息或长按说话……"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = subInkColor,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = inkColor),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (inputText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .clickable { onSend() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TablerIcons.Send, contentDescription = "发送", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                } else {
                    // Clean inline classroom recording trigger inside composer pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isRecording) accentColor.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onToggleRecording() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isRecording) TablerIcons.PlayerStop else TablerIcons.Microphone,
                            contentDescription = if (isRecording) "结束录音" else "课堂录音",
                            tint = if (isRecording) accentColor else inkColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (isRecording) "结束" else "录音",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isRecording) accentColor else inkColor,
                        )
                    }
                }
            }
        }
    }
}


@Composable
internal fun MiniActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(0.8.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

internal fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
