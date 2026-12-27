package com.classagent.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.RecordingMarkerBus
import com.classagent.app.data.BackendHealth
import com.classagent.app.data.ClassAgentApiClient
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.components.PrismalGlassToggle
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ClassAgentComposeApp(
    onRequestStartRecording: (onStarted: () -> Unit, onDenied: () -> Unit) -> Unit,
    onStopRecording: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=对话, 1=课堂档案, 2=我的
    var darkTheme by remember { mutableStateOf(false) }
    var chromaticEnabled by remember { mutableStateOf(true) }
    var enableClassReminder by remember { mutableStateOf(true) }
    var enableDailyBrief by remember { mutableStateOf(true) }
    var enableHomeworkPrompt by remember { mutableStateOf(true) }

    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var showLiveSheet by remember { mutableStateOf(false) }
    var consentAccepted by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }

    val feed = remember { mutableStateListOf<ChatEntry>().apply { addAll(AgentSampleData.initialFeed()) } }
    val archives = remember { mutableStateListOf<ClassArchiveItem>().apply { addAll(AgentSampleData.initialArchives()) } }
    val actionLogs = remember { mutableStateListOf<ActionLogItem>().apply { addAll(AgentSampleData.initialLogs()) } }
    val memories = remember { mutableStateListOf<MemoryItem>().apply { addAll(AgentSoulEngine.initialMemories()) } }
    var soul by remember { mutableStateOf(AgentSoulConfig()) }
    var backendHealth by remember { mutableStateOf(BackendHealth(ok = false, modelSummary = "正在检测后端……")) }
    var acceptedCount by remember { mutableIntStateOf(3) }
    var undoneCount by remember { mutableIntStateOf(0) }
    var dismissedCount by remember { mutableIntStateOf(1) }
    val rapport = AgentSoulEngine.computeRapport(memories, acceptedCount, undoneCount, dismissedCount)
    val liveMarkers = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        backendHealth = ClassAgentApiClient.checkHealth()
    }

    // Live timer while recording
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0
            while (isRecording) {
                delay(1000)
                recordingSeconds += 1
            }
        }
    }

    // Direct native Kotlin event stream from RecordingForegroundService (notification & headset buttons)
    LaunchedEffect(Unit) {
        RecordingMarkerBus.events.collect { event ->
            val label = if (event.signalType == "confused") "没听懂" else "重要"
            val src = if (event.source == "headset") "耳机" else "通知栏"
            val stamp = formatDuration(recordingSeconds)
            liveMarkers.add(0, "[$stamp] $label · $src")
            feed.add(
                ChatEntry.AgentText(
                    id = "mk-${System.currentTimeMillis()}",
                    text = "已帮你打点「$label」（来源：$src）",
                    timeLabel = "刚刚",
                    citationLabel = stamp,
                ),
            )
            scope.launch { listState.animateScrollToItem(feed.lastIndex) }
        }
    }

    val backdrop = rememberPrismalGlassLayer()
    val backdropPainter = remember(darkTheme) { AmbientBackdropPainter(darkTheme) }
    val inkColor = if (darkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val subInkColor = if (darkTheme) Color(0xB8E2E8F0) else Color(0xB8334155)
    val accentColor = if (darkTheme) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val chromatic = if (chromaticEnabled) 0.25f else 0f

    fun startRecordingFlow() {
        if (!consentAccepted) {
            showConsentDialog = true
        } else {
            onRequestStartRecording(
                {
                    isRecording = true
                    liveMarkers.clear()
                },
                { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
            )
        }
    }

    fun stopRecordingFlow() {
        val elapsed = formatDuration(recordingSeconds)
        val count = liveMarkers.size
        onStopRecording()
        isRecording = false
        showLiveSheet = false
        feed.add(
            ChatEntry.ProactiveCard(
                id = "sum-${System.currentTimeMillis()}",
                kind = AgentCardKind.CLASS_SUMMARY,
                badge = "刚刚结束 · $elapsed",
                title = "已收到本节课堂录音，正在整理重点与待办",
                body = "共捕获 $count 个手动/快捷标记。精转完成后我会把知识点、作业截止和复习提醒直接发到这个对话里。",
                timeHint = "待 Pass 2 精转",
                actions = listOf(
                    AgentCardAction("open_archives", "查看课堂档案", isPrimary = true),
                    AgentCardAction("dismiss", "好的"),
                ),
            ),
        )
        actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "结束课堂录音", "时长 $elapsed，标记 $count 条"))
        scope.launch { listState.animateScrollToItem(feed.lastIndex) }
    }

    fun sendUserMessage() {
        val q = inputText.trim()
        if (q.isEmpty()) return
        inputText = ""
        feed.add(ChatEntry.UserMessage("u-${System.currentTimeMillis()}", q, "现在"))
        scope.launch {
            listState.animateScrollToItem(feed.lastIndex)
            val remote = ClassAgentApiClient.sendChat(q, soul, memories.toList())
            if (remote != null) {
                backendHealth = BackendHealth(ok = true, modelSummary = "FastAPI 在线 · ${remote.model}")
                feed.add(
                    ChatEntry.AgentText(
                        id = "a-${System.currentTimeMillis()}",
                        text = remote.answer,
                        timeLabel = if (remote.provider == "llm_strong") remote.model else "后端联调",
                        citationLabel = remote.citationLabel,
                    ),
                )
            } else {
                val (reply, citation) = AgentSoulEngine.craftReply(q, soul, memories)
                feed.add(ChatEntry.AgentText("a-${System.currentTimeMillis()}", reply, "本地演示", citation))
            }
            listState.animateScrollToItem(feed.lastIndex)
        }
    }

    fun handleCardAction(entry: ChatEntry.ProactiveCard, action: AgentCardAction) {
        val idx = feed.indexOfFirst { it.id == entry.id }
        if (idx < 0) return
        when (action.id) {
            "open_archives" -> selectedTab = 1
            "add_calendar" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已写入日历（可撤销）", canUndo = true)
                actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "写入系统日历", entry.title))
            }
            "mark_done" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已标记完成", canUndo = true)
                actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "标记待办完成", entry.title))
            }
            "plan_evening" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已生成今晚计划", canUndo = false)
                feed.add(
                    ChatEntry.AgentText(
                        id = "plan-${System.currentTimeMillis()}",
                        text = "${soul.userCallName}，已按「${soul.preset.label}」风格排好今晚：\n• 19:30–20:30《数据结构》实验报告二\n• 20:35–20:45 回顾「拉格朗日中值定理」\n随时可以让我调整时间。",
                        timeLabel = "刚刚",
                    ),
                )
                actionLogs.add(0, ActionLogItem("log-${System.currentTimeMillis()}", "生成今晚学习计划", "已安排 2 项任务"))
                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            }
            "start_review" -> {
                acceptedCount += 1
                feed[idx] = entry.copy(handledLabel = "已开始回顾", canUndo = false)
                feed.add(
                    ChatEntry.AgentText(
                        id = "rev-msg-${System.currentTimeMillis()}",
                        text = "先看关键原句：「若函数在闭区间连续、开区间可导，则至少存在一点导数等于平均变化率。」需要我出 2 道随堂巩固题吗？",
                        timeLabel = "刚刚",
                        citationLabel = "28:14",
                    ),
                )
                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
            }
            "play_source" -> Toast.makeText(context, "将在接入精转音频后跳转 [42:18] 回听", Toast.LENGTH_SHORT).show()
            "snooze" -> {
                dismissedCount += 1
                feed[idx] = entry.copy(handledLabel = "已延后至今晚 20:00 提醒", canUndo = true)
                if (memories.none { it.content.contains("晚间 20:00 提醒") }) {
                    memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", MemoryType.HABIT, "偏好把临时提醒延后到晚间 20:00 提醒", "互动学习"))
                }
            }
            "dismiss" -> {
                dismissedCount += 1
                feed[idx] = entry.copy(handledLabel = "已阅", canUndo = false)
            }
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("录音与隐私说明") },
            text = {
                Text("录音仅用于本节课实时转写、重点标记与复习问答，传输全程加密且默认仅本人可见。请在开始前确认已征得授课教师同意；可随时一键删除单节课全部数据。")
            },
            confirmButton = {
                TextButton(onClick = {
                    consentAccepted = true
                    showConsentDialog = false
                    onRequestStartRecording(
                        {
                            isRecording = true
                            liveMarkers.clear()
                        },
                        { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
                    )
                }) { Text("已知晓并开始") }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("取消") }
            },
        )
    }

    if (showLiveSheet && isRecording) {
        AlertDialog(
            onDismissRequest = { showLiveSheet = false },
            title = { Text("正在记录课堂 · ${formatDuration(recordingSeconds)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("实时字幕将于 DashScope 流式 ASR 接入后在此滚动显示。当前已支持锁屏通知栏与耳机按键（单击=重要，双击=没听懂）。")
                    if (liveMarkers.isNotEmpty()) {
                        liveMarkers.take(5).forEach { Text("• $it", fontSize = 13.sp) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { stopRecordingFlow() }) { Text("结束录音", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { showLiveSheet = false }) { Text("收起") }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Plain solid background (no orbs/ribbons)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .prismalGlassLayer(backdrop),
        ) {
            backdropPainter.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            when (selectedTab) {
                0 -> {
                    // Top minimal Agent header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "学习 Agent",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(soul.agentName, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = inkColor)
                            Text(
                                if (isRecording) "正在听课记录 · 可随时提问或打点"
                                else "${soul.preset.label} · ${rapport.level}（${rapport.score} 分）· 记住 ${rapport.totalMemories} 件事",
                                fontSize = 12.sp,
                                color = if (isRecording) Color(0xFFDC2626) else subInkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Expandable live recording capsule ("灵动条") while recording
                    AnimatedVisibility(
                        visible = isRecording,
                        enter = fadeIn() + slideInVertically(),
                        exit = fadeOut() + slideOutVertically(),
                    ) {
                        LiveRecordingBar(
                            backdrop = backdrop,
                            durationLabel = formatDuration(recordingSeconds),
                            inkColor = inkColor,
                            chromatic = chromatic,
                            onExpand = { showLiveSheet = true },
                            onMarkConfused = {
                                val stamp = formatDuration(recordingSeconds)
                                liveMarkers.add(0, "[$stamp] 没听懂 · 应用内")
                                feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「没听懂」，课后我会自动帮你挑出这段重点。", "刚刚", stamp))
                                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                            },
                            onMarkImportant = {
                                val stamp = formatDuration(recordingSeconds)
                                liveMarkers.add(0, "[$stamp] 重要 · 应用内")
                                feed.add(ChatEntry.AgentText("mk-${System.currentTimeMillis()}", "已标记「重要」，课后会优先归入重点清单。", "刚刚", stamp))
                                scope.launch { listState.animateScrollToItem(feed.lastIndex) }
                            },
                            onStop = { stopRecordingFlow() },
                        )
                    }

                    // Main conversational feed with proactive Agent cards
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(feed, key = { it.id }) { entry ->
                            when (entry) {
                                is ChatEntry.UserMessage -> UserBubble(entry, accentColor)
                                is ChatEntry.AgentText -> AgentBubble(entry, backdrop, inkColor, subInkColor, accentColor, chromatic)
                                is ChatEntry.ProactiveCard -> ProactiveCardView(
                                    entry = entry,
                                    backdrop = backdrop,
                                    inkColor = inkColor,
                                    subInkColor = subInkColor,
                                    accentColor = accentColor,
                                    chromatic = chromatic,
                                    onAction = { handleCardAction(entry, it) },
                                    onUndo = {
                                        val i = feed.indexOfFirst { it.id == entry.id }
                                        if (i >= 0) feed[i] = entry.copy(handledLabel = null, canUndo = false)
                                    },
                                )
                            }
                        }
                    }

                    // Bottom glass composer bar with right-side Classroom Recording button
                    ComposerBar(
                        backdrop = backdrop,
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        onSend = { sendUserMessage() },
                        isRecording = isRecording,
                        onToggleRecording = { if (isRecording) stopRecordingFlow() else startRecordingFlow() },
                        inkColor = inkColor,
                        subInkColor = subInkColor,
                        accentColor = accentColor,
                        chromatic = chromatic,
                    )
                }

                1 -> ArchivesTab(
                    archives = archives,
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    chromatic = chromatic,
                )

                else -> ProfileTab(
                    soul = soul,
                    backendHealth = backendHealth,
                    onRecheckBackend = { scope.launch { backendHealth = ClassAgentApiClient.checkHealth() } },
                    onSoulChange = { soul = it },
                    memories = memories,
                    onAddMemory = { type, content ->
                        memories.add(0, MemoryItem("m-${System.currentTimeMillis()}", type, content, "你设定", pinned = true))
                    },
                    onTogglePin = { id ->
                        val i = memories.indexOfFirst { it.id == id }
                        if (i >= 0) memories[i] = memories[i].copy(pinned = !memories[i].pinned)
                    },
                    onForgetMemory = { id -> memories.removeAll { it.id == id } },
                    rapport = rapport,
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                    chromaticEnabled = chromaticEnabled,
                    enableClassReminder = enableClassReminder,
                    enableDailyBrief = enableDailyBrief,
                    enableHomeworkPrompt = enableHomeworkPrompt,
                    actionLogs = actionLogs,
                    onToggleDark = { darkTheme = it },
                    onToggleChromatic = { chromaticEnabled = it },
                    onToggleClassReminder = { enableClassReminder = it },
                    onToggleDailyBrief = { enableDailyBrief = it },
                    onToggleHomeworkPrompt = { enableHomeworkPrompt = it },
                    onUndoLog = { logId ->
                        val i = actionLogs.indexOfFirst { it.id == logId }
                        if (i >= 0) {
                            actionLogs[i] = actionLogs[i].copy(undone = true)
                            undoneCount += 1
                        }
                    },
                )
            }

            // Minimal 3-Tab PrismalGlassBottomTabs (对话 / 课堂档案 / 我的)
            val tabIcons = remember {
                listOf(Icons.Rounded.ChatBubbleOutline, Icons.Rounded.FolderOpen, Icons.Rounded.PersonOutline)
            }
            val tabLabels = remember { listOf("对话", "课堂档案", "我的") }

            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .fillMaxWidth(),
            ) {
                PrismalGlassBottomTabs(
                    selectedTabIndex = { selectedTab },
                    onTabSelected = { selectedTab = it },
                    backdrop = backdrop,
                    tabsCount = tabLabels.size,
                    tintDropletContent = true,
                    dropletContentTint = accentColor,
                    specular = { PrismalSpecular.Ambient },
                    blurRadius = 3.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 24.dp,
                    dropletChromaticAberration = if (chromaticEnabled) 0.45f else 0f,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    tabLabels.forEachIndexed { index, label ->
                        val highlighted = LocalPrismalBottomTabHighlightedIndex.current()
                        val active = highlighted == index
                        val itemColor = if (active) accentColor else subInkColor
                        PrismalGlassBottomTab(onClick = { selectedTab = index }) {
                            Icon(
                                imageVector = tabIcons[index],
                                contentDescription = label,
                                modifier = Modifier.size(20.dp),
                                tint = itemColor,
                            )
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = itemColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveRecordingBar(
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
            Text(durationLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = inkColor)
            Spacer(Modifier.weight(1f))
            MiniActionChip("没听懂", Color(0xFFD97706), onMarkConfused)
            MiniActionChip("重要", Color(0xFF2563EB), onMarkImportant)
            MiniActionChip("结束", Color(0xFFDC2626), onStop)
        }
    }
}

@Composable
private fun ProactiveCardView(
    entry: ChatEntry.ProactiveCard,
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
    onAction: (AgentCardAction) -> Unit,
    onUndo: () -> Unit,
) {
    val badgeColor = when (entry.kind) {
        AgentCardKind.DAILY_BRIEF -> accentColor
        AgentCardKind.HOMEWORK_ALERT -> Color(0xFFDC2626)
        AgentCardKind.REVIEW_REMINDER -> Color(0xFFD97706)
        AgentCardKind.CLASS_SUMMARY -> Color(0xFF059669)
    }

    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(22.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 18f,
        refractionAmountPx = 30f,
        chromaticAberration = chromatic,
        tint = badgeColor,
        tintAlpha = 0.06f,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(badgeColor.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(entry.badge, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = badgeColor)
                }
                Spacer(Modifier.weight(1f))
                Text(entry.timeHint, fontSize = 11.sp, color = subInkColor)
            }
            Text(entry.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor, lineHeight = 21.sp)
            Text(entry.body, fontSize = 13.sp, color = subInkColor, lineHeight = 19.sp)

            if (entry.handledLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                    Text(entry.handledLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF059669))
                    if (entry.canUndo) {
                        Text(
                            "撤销",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.clickable { onUndo() },
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entry.actions.forEach { action ->
                        PrismalGlassButton(
                            onClick = { onAction(action) },
                            backdrop = backdrop,
                            height = 36.dp,
                            blurRadius = 2.dp,
                            refractionHeight = 10.dp,
                            refractionAmount = 16.dp,
                            tint = if (action.isPrimary) badgeColor else Color.Unspecified,
                            tintAlpha = if (action.isPrimary) 0.16f else 0f,
                            specular = { PrismalSpecular.Ambient },
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Text(
                                action.label,
                                fontSize = 12.sp,
                                fontWeight = if (action.isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (action.isPrimary) badgeColor else inkColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubble(entry: ChatEntry.UserMessage, accentColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                .background(accentColor)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(entry.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun AgentBubble(
    entry: ChatEntry.AgentText,
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier.widthIn(max = 300.dp),
            shape = { PrismalRoundedRectangle(18.dp) },
            blurRadius = 3.dp,
            chromaticAberration = chromatic,
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(entry.text, color = inkColor, fontSize = 14.sp, lineHeight = 20.sp)
                if (entry.citationLabel != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                        Text("原文 [${entry.citationLabel}]", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerBar(
    backdrop: PrismalBackdrop,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    isRecording: Boolean,
    onToggleRecording: () -> Unit,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = { PrismalRoundedRectangle(24.dp) },
            blurRadius = 3.dp,
            chromaticAberration = chromatic,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (inputText.isEmpty()) {
                        Text("问问 Agent 或安排今晚……", fontSize = 14.sp, color = subInkColor)
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        singleLine = true,
                        textStyle = TextStyle(color = inkColor, fontSize = 14.sp),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (inputText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .clickable { onSend() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Right-side classroom recording capsule button
        PrismalGlassButton(
            onClick = onToggleRecording,
            backdrop = backdrop,
            height = 48.dp,
            blurRadius = 3.dp,
            refractionHeight = 12.dp,
            refractionAmount = 22.dp,
            chromaticAberration = chromatic,
            tint = if (isRecording) Color(0xFFDC2626) else accentColor,
            tintAlpha = if (isRecording) 0.18f else 0.12f,
            specular = { PrismalSpecular.Ambient },
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = if (isRecording) "结束录音" else "课堂录音",
                tint = if (isRecording) Color(0xFFDC2626) else accentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                if (isRecording) "结束" else "录音",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isRecording) Color(0xFFDC2626) else accentColor,
            )
        }
    }
}

@Composable
private fun ColumnScope.ArchivesTab(
    archives: List<ClassArchiveItem>,
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    chromatic: Float,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("课堂档案", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = inkColor)
        Text("按课程归档历史录音、精转文本、时间轴标记与抽取热词", fontSize = 13.sp, color = subInkColor)

        archives.forEach { item ->
            PrismalGlassSurface(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                shape = { PrismalRoundedRectangle(20.dp) },
                blurRadius = 3.dp,
                chromaticAberration = chromatic,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.courseName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                        Spacer(Modifier.weight(1f))
                        if (item.hasPendingTodo) {
                            Text("含待办", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDC2626))
                        }
                    }
                    Text(item.topic, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                    Text("${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个标记", fontSize = 12.sp, color = subInkColor)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ProfileTab(
    soul: AgentSoulConfig,
    backendHealth: BackendHealth,
    onRecheckBackend: () -> Unit,
    onSoulChange: (AgentSoulConfig) -> Unit,
    memories: List<MemoryItem>,
    onAddMemory: (MemoryType, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onForgetMemory: (String) -> Unit,
    rapport: RapportMetrics,
    backdrop: PrismalBackdrop,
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
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("我的", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = inkColor)

        PrismalGlassSurface(
            backdrop = backdrop,
            onClick = onRecheckBackend,
            modifier = Modifier.fillMaxWidth(),
            shape = { PrismalRoundedRectangle(18.dp) },
            blurRadius = 3.dp,
            tint = if (backendHealth.ok) Color(0xFF059669) else Color(0xFFD97706),
            tintAlpha = 0.08f,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (backendHealth.ok) Color(0xFF059669) else Color(0xFFD97706)),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(backendHealth.modelSummary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                    Text("点击重连 · ${ClassAgentApiClient.DEFAULT_BASE_URL}", fontSize = 11.sp, color = subInkColor)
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
            inkColor = inkColor,
            subInkColor = subInkColor,
            accentColor = accentColor,
        )

        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = { PrismalRoundedRectangle(20.dp) },
            blurRadius = 3.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("主动服务授权", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                SettingToggleRow("课前预习与作业提醒", enableClassReminder, onToggleClassReminder, backdrop, subInkColor)
                SettingToggleRow("每日晨间简报（07:30）", enableDailyBrief, onToggleDailyBrief, backdrop, subInkColor)
                SettingToggleRow("下课自动提取待办确认", enableHomeworkPrompt, onToggleHomeworkPrompt, backdrop, subInkColor)
            }
        }

        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = { PrismalRoundedRectangle(20.dp) },
            blurRadius = 3.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("外观与渲染（PrismalAGSL ${PrismalGlass.pipeline}）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                SettingToggleRow("深色外观", darkTheme, onToggleDark, backdrop, subInkColor)
                SettingToggleRow("RGB 棱镜色散", chromaticEnabled, onToggleChromatic, backdrop, subInkColor)
            }
        }

        PrismalGlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = { PrismalRoundedRectangle(20.dp) },
            blurRadius = 3.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Agent 主动动作日志", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
                actionLogs.take(6).forEach { log ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = inkColor)
                            Text(if (log.undone) "已撤销" else log.detail, fontSize = 12.sp, color = subInkColor)
                        }
                        if (!log.undone) {
                            Text(
                                "撤销",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.clickable { onUndoLog(log.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    textColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 14.sp, color = textColor, modifier = Modifier.weight(1f))
        PrismalGlassToggle(selected = { checked }, onSelect = onCheckedChange, backdrop = backdrop)
    }
}

@Composable
private fun MiniActionChip(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(0.8.dp, color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
