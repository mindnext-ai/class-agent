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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
internal fun ArchivesTab(
    archives: List<ClassArchiveItem>,
    courses: List<CourseScheduleItem>,
    wrongQuestions: List<WrongQuestionItem>,
    onImportIcs: () -> Unit,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onRetryWrongQuestions: () -> Unit,
    onGenerateWeeklyReport: () -> Unit,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    val cardBg = if (darkTheme) Color(0xFF181818) else Color(0xFFF5F5F7)
    val hairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
    val todayCourses = courses.filter { it.dateKey == IcsScheduleParser.todayKey() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("课堂档案", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = inkColor)
        Text("按课程归档录音、时间轴标记与课表安排（点击卡片可查看详情或一键删除）", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInkColor)

        // Calm dual-tone .ics timetable import card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("课程表（.ics）", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                        Text(
                            if (courses.isEmpty()) "尚未导入，导入后首页将按真实课表推送简报"
                            else "已同步 ${courses.size} 节课 · 今日 ${todayCourses.size} 节",
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            color = subInkColor,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                            .clickable { onImportIcs() }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(if (courses.isEmpty()) "导入课表" else "重新导入", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                }
                if (todayCourses.isNotEmpty()) {
                    todayCourses.take(3).forEach { c ->
                        Text(
                            text = "${c.startTime}  《${c.title}》${if (c.location.isNotBlank()) " · ${c.location}" else ""}",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = inkColor.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        // Wrong-Question Notebook + Weekly Report quick actions row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                    .clickable(enabled = wrongQuestions.isNotEmpty()) { onRetryWrongQuestions() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("错题本（${wrongQuestions.size}）", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                Text(
                    if (wrongQuestions.isEmpty()) "答错自动收录" else "点击重练薄弱题",
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    color = if (wrongQuestions.isEmpty()) subInkColor else accentColor,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                    .clickable { onGenerateWeeklyReport() }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("本周学习周报", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                Text("一键生成成长卡片", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = accentColor)
            }
        }

        if (archives.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("暂无课堂记录，点击对话页底部「录音」开始记录", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInkColor)
            }
        } else {
            archives.forEach { item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
                        .clickable { onOpenArchive(item) }
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.courseName, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                            Spacer(Modifier.weight(1f))
                            if (item.hasPendingTodo) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text("含待办", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                                }
                            }
                        }
                        Text(item.topic, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                        Text("${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个标记", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileTab(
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
    backdrop: PrismalBackdrop,
    tokens: DesignColorTokens,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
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
    monthlyCloudCalls: Int = 0,
    onExportAllData: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("我的", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = inkColor)

        var showDeveloperOptions by remember { mutableStateOf(false) }
        var draftUrl by remember(backendBaseUrl) { mutableStateOf(backendBaseUrl) }
        val cardBg = if (darkTheme) Color(0xFF1E293B) else Color(0xFFF3F4F6)
        val hairline = if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)

        // Cloud connection status card (no URLs or technical jargon)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(cardBg)
                .border(0.5.dp, hairline, RoundedCornerShape(18.dp))
                .clickable { onRecheckBackend() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (backendHealth.ok) accentColor else subInkColor.copy(alpha = 0.5f)),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (backendHealth.ok) "云端服务已连接" else "云端服务未连接",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = inkColor,
                    )
                    Text(
                        "点击重试",
                        style = MaterialTheme.typography.labelSmall,
                        color = subInkColor,
                    )
                }
            }
        }

        SoulAndMemoryCards(
            soul = soul,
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
        )

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("主动服务授权", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                SettingToggleRow("课前课后、作业与复习提醒", enableClassReminder, onToggleClassReminder, backdrop, subInkColor)
                SettingToggleRow("每日学习日结（约 21:00）", enableDailyBrief, onToggleDailyBrief, backdrop, subInkColor)
                SettingToggleRow("下课自动提取待办确认", enableHomeworkPrompt, onToggleHomeworkPrompt, backdrop, subInkColor)
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("外观与显示", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = inkColor)
                SettingToggleRow("深色外观", darkTheme, onToggleDark, backdrop, subInkColor)
                SettingToggleRow("RGB 棱镜色散", chromaticEnabled, onToggleChromatic, backdrop, subInkColor)
            }
        }

        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("小研动作记录", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = inkColor)
                if (actionLogs.isEmpty()) {
                    Text(
                        text = "暂无主动执行记录，触发日程或待办后会记录在这里，支持一键撤销。",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = subInkColor,
                    )
                } else {
                    actionLogs.take(6).forEach { log ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Medium, color = inkColor)
                                Text(if (log.undone) "已撤销" else log.detail, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                            }
                            if (!log.undone) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = DesignTouchTargets.minTouch, minHeight = 40.dp)
                                        .clip(RoundedCornerShape(DesignRadii.media))
                                        .clickable { onUndoLog(log.id) }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "撤销",
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        AgentPrivacyAndUsageSection(
            tokens = tokens,
            monthlyCloudCalls = monthlyCloudCalls,
            onExportAllData = onExportAllData,
            onDeleteAllData = onDeleteAllData,
        )

        // Developer options (collapsed by default so service URLs stay out of normal UI)
        ContentSurfaceCard(
            tokens = tokens,
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = DesignRadii.card,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDeveloperOptions = !showDeveloperOptions },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("开发者选项", style = MaterialTheme.typography.bodySmall, color = subInkColor)
                    Text(
                        if (showDeveloperOptions) "收起" else "展开",
                        style = MaterialTheme.typography.labelSmall,
                        color = subInkColor,
                    )
                }
                if (showDeveloperOptions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (darkTheme) Color(0xFF141416) else Color.White)
                                .border(0.5.dp, hairline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            BasicTextField(
                                value = draftUrl,
                                onValueChange = { draftUrl = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelSmall.copy(color = inkColor),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(tokens.surfaceElevated)
                                .clickable {
                                    onUpdateBackendUrl(draftUrl)
                                    showDeveloperOptions = false
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("保存", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = inkColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    textColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = MaterialTheme.typography.bodyLarge.fontSize, color = textColor, modifier = Modifier.weight(1f))
        PrismalGlassToggle(selected = { checked }, onSelect = onCheckedChange, backdrop = backdrop)
    }
}

