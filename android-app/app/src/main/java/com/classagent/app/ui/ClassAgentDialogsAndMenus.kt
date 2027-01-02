package com.classagent.app.ui

import android.content.Context
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.classagent.app.agent.runtime.AgentOnboardingOverlay
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.data.BackendHealth
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseKnowledgePoint
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.RapportMetrics
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.PrismalGlassMenu
import com.styropyr0.prismal.components.PrismalGlassMenuItem
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle

@Composable
internal fun BoxScope.ClassAgentOverlaysHost(
    context: Context,
    backdrop: PrismalBackdrop,
    contentBackdrop: PrismalBackdrop,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
    statusTop: Dp,
    navBottom: Dp,
    showSettingsOverlay: Boolean,
    onCloseSettings: () -> Unit,
    soul: AgentSoulConfig,
    backendHealth: BackendHealth,
    backendBaseUrl: String,
    onUpdateBackendUrl: (String) -> Unit,
    onRecheckBackend: () -> Unit,
    onSoulChange: (AgentSoulConfig) -> Unit,
    memories: List<MemoryItem>,
    onAddMemory: (MemoryType, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onForgetMemory: (String) -> Unit,
    rapport: RapportMetrics,
    chromaticEnabled: Boolean,
    enableClassReminder: Boolean,
    enableDailyBrief: Boolean,
    enableHomeworkPrompt: Boolean,
    actionLogs: List<ActionLogItem>,
    onToggleDark: (Boolean) -> Unit,
    onToggleChromatic: (Boolean) -> Unit,
    onToggleClassReminder: (Boolean) -> Unit,
    onToggleDailyBrief: (Boolean) -> Unit,
    onToggleHomeworkPrompt: (Boolean) -> Unit,
    onUndoLog: (String) -> Unit,
    monthlyCloudCalls: Int,
    onExportAllData: () -> Unit,
    onDeleteAllData: () -> Unit,
    showAttachMenu: Boolean,
    attachMenuAnchorBounds: Rect,
    onDismissAttachMenu: () -> Unit,
    onLaunchCamera: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onLaunchFilePicker: () -> Unit,
    topToastMessage: String?,
    saveToCourseEntry: ChatEntry.AgentText?,
    saveTargetKind: String,
    courseHubs: List<CourseHub>,
    onSelectSaveTargetKind: (String) -> Unit,
    onSaveEntryToCourse: (ChatEntry.AgentText, CourseHub) -> Unit,
    onDismissSaveToCourse: () -> Unit,
    selectedArchiveDetail: ClassArchiveItem?,
    onDeleteArchive: (ClassArchiveItem) -> Unit,
    onPlayArchive: (ClassArchiveItem) -> Unit,
    onRetryAsr: () -> Unit,
    onDismissArchiveDetail: () -> Unit,
    showConsentDialog: Boolean,
    hasLocalAsr: Boolean,
    onAcceptConsentAndStart: (Boolean) -> Unit,
    onDismissConsent: () -> Unit,
    showLiveSheet: Boolean,
    isRecording: Boolean,
    recordingSeconds: Int,
    liveMarkers: List<String>,
    onDismissLiveSheet: () -> Unit,
    onStopRecording: () -> Unit,
    onboardingCompleted: Boolean,
    autonomyLevel: AutonomyLevel,
    onImportIcs: () -> Unit,
    onQuickAddCourse: (String, Int, String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectAutonomy: (AutonomyLevel) -> Unit,
    onFinishOnboarding: () -> Unit,
    showSearchDialog: Boolean,
    onDismissSearch: () -> Unit,
    activeAudioEvidence: Pair<ClassArchiveItem, Int>?,
    onAskAudioFollowUp: (String) -> Unit,
    onDismissAudioEvidence: () -> Unit,
) {
    val confirmClear = remember { androidx.compose.runtime.mutableStateOf(false) }
    val pendingDelete = remember { androidx.compose.runtime.mutableStateOf<ClassArchiveItem?>(null) }
    if (confirmClear.value || pendingDelete.value != null) {
        val item = pendingDelete.value
        fun dismissDelete() {
            confirmClear.value = false
            pendingDelete.value = null
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = ::dismissDelete,
            title = { Text(if (item == null) "清空本地资料" else "删除本机录音") },
            text = {
                Text(
                    if (item == null) {
                        "将删除本机课程资料、记忆、错题、复习清单、行动日志和所有原音（包括待转写片段）。此操作无法撤销，不含云端数据。"
                    } else {
                        "将删除《${item.courseName}》${item.dateLabel}的原音和档案。此操作无法撤销，不含笔记、作业或云端数据。"
                    },
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    dismissDelete()
                    if (item == null) onDeleteAllData() else onDeleteArchive(item)
                }) { Text("确认删除") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = ::dismissDelete) { Text("保留") }
            },
        )
    }
    // Full-screen Settings overlay (accessed from SideDrawer & Mode Popover)
    AnimatedVisibility(
        visible = showSettingsOverlay,
        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 8 },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
        ) {
            ProfileTab(
                soul = soul,
                backendHealth = backendHealth,
                backendBaseUrl = backendBaseUrl,
                onUpdateBackendUrl = onUpdateBackendUrl,
                onRecheckBackend = onRecheckBackend,
                onSoulChange = onSoulChange,
                memories = memories,
                onAddMemory = onAddMemory,
                onTogglePin = onTogglePin,
                onForgetMemory = onForgetMemory,
                rapport = rapport,
                backdrop = backdrop,
                tokens = tokens,
                inkColor = inkColor,
                subInkColor = subInkColor,
                accentColor = accentColor,
                darkTheme = darkTheme,
                chromaticEnabled = chromaticEnabled,
                enableClassReminder = enableClassReminder,
                enableDailyBrief = enableDailyBrief,
                enableHomeworkPrompt = enableHomeworkPrompt,
                actionLogs = actionLogs,
                onToggleDark = onToggleDark,
                onToggleChromatic = onToggleChromatic,
                onToggleClassReminder = onToggleClassReminder,
                onToggleDailyBrief = onToggleDailyBrief,
                onToggleHomeworkPrompt = onToggleHomeworkPrompt,
                onUndoLog = onUndoLog,
                monthlyCloudCalls = monthlyCloudCalls,
                onExportAllData = onExportAllData,
                onDeleteAllData = { confirmClear.value = true },
                topPadding = statusTop + 60.dp,
                bottomPadding = navBottom + 32.dp,
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(tokens.background.copy(alpha = 0.92f))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = onCloseSettings,
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (darkTheme) Color(0xFF363739) else Color.White,
                    tintAlpha = if (darkTheme) 0.72f else 0.78f,
                    chromaticAberration = chromatic,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("← 返回", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                    }
                }
                Text(
                    "设置 · 灵魂与记忆",
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                )
            }
        }
    }

    PrismalGlassMenu(
        expanded = showAttachMenu,
        onDismissRequest = onDismissAttachMenu,
        anchorBounds = attachMenuAnchorBounds,
        backdrop = contentBackdrop,
        width = 172.dp,
        scrimColor = Color.Transparent,
        surfaceColor = if (darkTheme) Color(0xFF1C1C1E).copy(alpha = 0.84f) else Color.White.copy(alpha = 0.72f),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            dialogWindow?.setDimAmount(0f)
        }
        val menuTextColor = if (darkTheme) Color.White else Color(0xFF0F172A)
        val menuScale = remember(showAttachMenu) { Animatable(0.86f) }
        val menuAlpha = remember(showAttachMenu) { Animatable(0f) }
        LaunchedEffect(showAttachMenu) {
            if (showAttachMenu) {
                menuAlpha.animateTo(1f, tween(110))
            }
        }
        LaunchedEffect(showAttachMenu) {
            if (showAttachMenu) {
                menuScale.animateTo(
                    1f,
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
        }
        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = menuScale.value
                scaleY = menuScale.value
                alpha = menuAlpha.value
            },
        ) {
            PrismalGlassMenuItem(
                text = "相机",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Camera, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    onDismissAttachMenu()
                    runCatching { onLaunchCamera() }
                        .onFailure { Toast.makeText(context, "当前设备无法打开相机", Toast.LENGTH_SHORT).show() }
                },
            )
            PrismalGlassMenuItem(
                text = "照片",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Photo, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    onDismissAttachMenu()
                    onLaunchPhotoPicker()
                },
            )
            PrismalGlassMenuItem(
                text = "文件",
                textColor = menuTextColor,
                selectedColor = accentColor,
                leadingIcon = { Icon(TablerIcons.Paperclip, contentDescription = null, tint = menuTextColor, modifier = Modifier.size(20.dp)) },
                onClick = {
                    onDismissAttachMenu()
                    onLaunchFilePicker()
                },
            )
        }
    }

    topToastMessage?.let { msg ->
        PrismalGlassSurface(
            backdrop = contentBackdrop,
            shape = { PrismalRoundedRectangle(999.dp) },
            blurRadius = 6.dp,
            tint = if (darkTheme) Color(0xFF363739) else Color.White,
            tintAlpha = if (darkTheme) 0.85f else 0.90f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusTop + 86.dp),
        ) {
            Text(
                text = msg,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.Medium,
                color = inkColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }

    PrismalGlassModalDialog(
        visible = saveToCourseEntry != null,
        backdrop = contentBackdrop,
        darkTheme = darkTheme,
        title = "存入课程",
        inkColor = inkColor,
        onDismissRequest = onDismissSaveToCourse,
        buttons = {
            GlassDialogButton("取消", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onDismissSaveToCourse()
            }
        },
    ) {
        if (saveToCourseEntry != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("note" to "存为笔记", "kp" to "存为知识点", "todo" to "存为待办").forEach { (kind, label) ->
                    val active = saveTargetKind == kind
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(if (active) accentColor else subInkColor.copy(alpha = 0.14f))
                            .clickable { onSelectSaveTargetKind(kind) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            label,
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Color.White else inkColor,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                courseHubs.forEach { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                            .clickable { onSaveEntryToCourse(saveToCourseEntry, c) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("《${c.name}》", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Medium, color = inkColor)
                        Text("选择", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                }
            }
        }
    }

    PrismalGlassModalDialog(
        visible = selectedArchiveDetail != null,
        backdrop = contentBackdrop,
        darkTheme = darkTheme,
        title = selectedArchiveDetail?.let { "${it.courseName} · ${it.topic}" } ?: "",
        inkColor = inkColor,
        onDismissRequest = onDismissArchiveDetail,
        buttons = {
            selectedArchiveDetail?.let { item ->
                GlassDialogButton("删除本机录音", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    pendingDelete.value = item
                }
            }
            GlassDialogButton("关闭", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onDismissArchiveDetail()
            }
        },
    ) {
        selectedArchiveDetail?.let { item ->
            if (!item.audioFilePath.isNullOrBlank()) {
                GlassDialogButton("回放原音", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                    onPlayArchive(item)
                }
                if (item.topic.endsWith("待转写")) {
                    GlassDialogButton("重试转写", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                        onRetryAsr()
                    }
                }
            }
            Text("日期：${item.dateLabel}  ·  时长：${item.durationLabel}", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInkColor)
            Text("快捷标记数：${item.markerCount} 条${if (item.hasPendingTodo) "（含待办）" else ""}", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = inkColor)
            Text(
                "删除本机录音与档案不会删除已生成的笔记、作业或云端索引。",
                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                color = subInkColor,
                lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
            )
        }
    }

    PrismalGlassModalDialog(
        visible = showConsentDialog,
        backdrop = contentBackdrop,
        darkTheme = darkTheme,
        title = "录音与隐私说明",
        inkColor = inkColor,
        onDismissRequest = onDismissConsent,
        buttons = {
            GlassDialogButton("取消", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onDismissConsent()
            }
            GlassDialogButton(if (hasLocalAsr) "本机转写" else "仅录音", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onAcceptConsentAndStart(false)
            }
        },
    ) {
        Text(
            if (hasLocalAsr) {
                "请在取得课堂录音许可后开始。原音存于本机，端侧模型转写。文本同步和规划以云端设置为准。"
            } else {
                "请先取得课堂录音许可。仅录音将原音保存在本机，不转写。选择云转写会把本节录音分段发送至 $backendBaseUrl，断网后在重连或下次打开时继续。"
            },
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            color = inkColor.copy(alpha = 0.88f),
            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
        )
        if (!hasLocalAsr) {
            GlassDialogButton("同意云转写并录音", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onAcceptConsentAndStart(true)
            }
        }
    }

    PrismalGlassModalDialog(
        visible = showLiveSheet && isRecording,
        backdrop = contentBackdrop,
        darkTheme = darkTheme,
        title = "正在记录课堂 · ${formatDuration(recordingSeconds)}",
        inkColor = inkColor,
        onDismissRequest = onDismissLiveSheet,
        buttons = {
            GlassDialogButton("收起", isPrimary = false, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onDismissLiveSheet()
            }
            GlassDialogButton("结束录音", isPrimary = true, darkTheme = darkTheme, inkColor = inkColor, accentColor = accentColor) {
                onStopRecording()
            }
        },
    ) {
        Text(
            "实时字幕将于流式 ASR 接入后在此滚动显示。当前已支持锁屏通知栏与耳机按键（单击=重要，双击=没听懂）。",
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            color = subInkColor,
            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
        )
        if (liveMarkers.isNotEmpty()) {
            liveMarkers.take(5).forEach { Text("• $it", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = inkColor) }
        }
    }

    if (!onboardingCompleted) {
        AgentOnboardingOverlay(
            tokens = tokens,
            selectedAutonomy = autonomyLevel,
            onImportIcs = onImportIcs,
            onQuickAddCourse = onQuickAddCourse,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onSelectAutonomy = onSelectAutonomy,
            onFinish = onFinishOnboarding,
        )
    }

    if (showSearchDialog) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissSearch,
                ),
        )
    }

    activeAudioEvidence?.let { (arch, tsSec) ->
        AudioEvidencePlayerSheet(
            archive = arch,
            initialTimestampSec = tsSec,
            tokens = tokens,
            darkTheme = darkTheme,
            backdrop = contentBackdrop,
            chromatic = chromatic,
            onAskFollowUp = onAskAudioFollowUp,
            onDismiss = onDismissAudioEvidence,
        )
    }
}

internal fun applySaveEntryToCourse(
    entry: ChatEntry.AgentText,
    course: CourseHub,
    targetKind: String,
): Pair<CourseHub, String> {
    val cleanText = entry.text.replace(Regex("[#*`]"), "").trim()
    val title = cleanText.lineSequence().firstOrNull()?.take(24)?.ifBlank { "AI 学习沉淀" } ?: "AI 学习沉淀"
    val updated = when (targetKind) {
        "kp" -> course.copy(
            knowledgePoints = listOf(
                CourseKnowledgePoint(
                    id = "kp-ai-${System.currentTimeMillis()}",
                    title = title,
                    summary = cleanText.take(180),
                    mastery = KnowledgeMastery.LEARNING,
                    importance = 2,
                ),
            ) + course.knowledgePoints,
        )
        "todo" -> course.copy(
            todos = listOf(
                CourseTodoItem(
                    id = "todo-ai-${System.currentTimeMillis()}",
                    title = title,
                    dueLabel = "本周",
                    done = false,
                    sourceHint = "源自对话",
                ),
            ) + course.todos,
        )
        else -> course.copy(
            notes = listOf(
                CourseNoteItem(
                    id = "note-ai-${System.currentTimeMillis()}",
                    title = title,
                    content = cleanText.take(600),
                    dateLabel = "刚刚",
                ),
            ) + course.notes,
        )
    }
    val kindLabel = when (targetKind) {
        "kp" -> "知识点"
        "todo" -> "待办"
        else -> "笔记"
    }
    return updated to kindLabel
}
