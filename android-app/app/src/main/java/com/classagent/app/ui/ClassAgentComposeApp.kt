package com.classagent.app.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.classagent.app.RecordingMarkerBus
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

@Composable
fun ClassAgentComposeApp(
    onRequestStartRecording: (onStarted: () -> Unit, onDenied: () -> Unit) -> Unit,
    onStopRecording: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var selectedTab by remember { mutableIntStateOf(1) }
    var darkTheme by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var consentAccepted by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var chromaticEnabled by remember { mutableStateOf(true) }
    val recentMarkers = remember { mutableStateListOf<String>() }

    // Direct native Kotlin event stream from RecordingForegroundService
    LaunchedEffect(Unit) {
        RecordingMarkerBus.events.collect { event ->
            val label = if (event.signalType == "confused") "没听懂" else "重要"
            val src = if (event.source == "headset") "耳机" else "通知栏"
            recentMarkers.add(0, "$label（来自$src）")
        }
    }

    val backdrop = rememberPrismalGlassLayer()
    val backdropPainter = remember(darkTheme) { AmbientBackdropPainter(darkTheme) }
    val inkColor = if (darkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val subInkColor = if (darkTheme) Color(0xCBE2E8F0) else Color(0xC21E293B)
    val accentColor = if (darkTheme) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val chromatic = if (chromaticEnabled) 0.35f else 0f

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
                        { isRecording = true },
                        { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
                    )
                }) { Text("已知晓并开始") }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("取消") }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live recorded backdrop layer sampled & refracted by all PrismalAGSL surfaces
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .prismalGlassLayer(backdrop)
        ) {
            backdropPainter.draw(drawContext.canvas.nativeCanvas, size.width, size.height, density)
        }

        // 2. Foreground pages using PrismalAGSL components
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (selectedTab) {
                0 -> CoursesTab(backdrop, inkColor, subInkColor, chromatic)
                1 -> RecordingTab(
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    isRecording = isRecording,
                    chromatic = chromatic,
                    recentMarkers = recentMarkers,
                    onToggleRecording = {
                        if (!isRecording) {
                            if (!consentAccepted) {
                                showConsentDialog = true
                            } else {
                                onRequestStartRecording(
                                    { isRecording = true },
                                    { Toast.makeText(context, "需要麦克风权限才能开始课堂录音", Toast.LENGTH_SHORT).show() },
                                )
                            }
                        } else {
                            onStopRecording()
                            isRecording = false
                        }
                    },
                    onManualMark = { label -> recentMarkers.add(0, "$label（应用内）") },
                )
                2 -> SimpleInfoTab(
                    pageTitle = "待办与日历",
                    cardTitle = "课堂提取待办",
                    cardBody = "Week 2 接入结构化记录自动提取、用户确认后写入系统日历并支持一键撤销。",
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    chromatic = chromatic,
                )
                3 -> SimpleInfoTab(
                    pageTitle = "每日简报与日志",
                    cardTitle = "今日学习简报",
                    cardBody = "汇总当日课程、待办截止与复习提示；所有主动动作写入 AgentActionLog 并支持撤销与关闭。",
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    chromatic = chromatic,
                )
                else -> SettingsTab(
                    backdrop = backdrop,
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    darkTheme = darkTheme,
                    chromaticEnabled = chromaticEnabled,
                    onToggleDark = { darkTheme = it },
                    onToggleChromatic = { chromaticEnabled = it },
                )
            }
        }

        // 3. Bottom floating PrismalGlassBottomTabs with draggable liquid selection droplet
        val tabIcons = remember {
            listOf(
                Icons.AutoMirrored.Rounded.MenuBook,
                Icons.Rounded.Mic,
                Icons.Rounded.Checklist,
                Icons.Rounded.AutoAwesome,
                Icons.Rounded.Tune,
            )
        }
        val tabLabels = remember { listOf("课程", "录音", "待办", "简报", "设置") }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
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
                refractionHeight = 16.dp,
                refractionAmount = 28.dp,
                dropletChromaticAberration = if (chromaticEnabled) 0.55f else 0f,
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
                            modifier = Modifier.size(21.dp),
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

@Composable
private fun RecordingTab(
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    isRecording: Boolean,
    chromatic: Float,
    recentMarkers: List<String>,
    onToggleRecording: () -> Unit,
    onManualMark: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("课堂记录", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = inkColor)
        Spacer(Modifier.weight(1f))
        StatusBadge(
            text = if (isRecording) "录音中" else "就绪",
            color = if (isRecording) Color(0xFFDC2626) else accentColor,
        )
    }

    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(24.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 24f,
        refractionAmountPx = 44f,
        chromaticAberration = chromatic,
        saturation = 1.35f,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("实时字幕", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
            Text(
                if (isRecording) "正在监听课堂语音……（原生前台服务与耳机按键已就绪，单击=重要，双击=没听懂）"
                else "点击下方按钮开始记录，支持锁屏通知栏与耳机按键快捷打点（单击=重要，双击=没听懂）。",
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = subInkColor,
            )

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PrismalGlassButton(
                    onClick = onToggleRecording,
                    backdrop = backdrop,
                    blurRadius = 2.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 28.dp,
                    chromaticAberration = chromatic,
                    specular = { PrismalSpecular.Ambient },
                    tint = if (isRecording) Color(0xFFDC2626) else accentColor,
                    tintAlpha = 0.16f,
                    contentPadding = PaddingValues(horizontal = 24.dp),
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isRecording) "结束记录" else "一键开始记录",
                        tint = if (isRecording) Color(0xFFDC2626) else accentColor,
                    )
                    Text(
                        if (isRecording) "结束记录" else "一键开始记录",
                        fontWeight = FontWeight.SemiBold,
                        color = inkColor,
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrismalGlassButton(
                    onClick = { onManualMark("没听懂") },
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    blurRadius = 2.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 24.dp,
                    chromaticAberration = chromatic,
                    specular = { PrismalSpecular.Ambient },
                ) {
                    Text("没听懂", fontWeight = FontWeight.Medium, color = inkColor)
                }
                PrismalGlassButton(
                    onClick = { onManualMark("重要") },
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    blurRadius = 2.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 24.dp,
                    chromaticAberration = chromatic,
                    specular = { PrismalSpecular.Ambient },
                ) {
                    Text("重要", fontWeight = FontWeight.Medium, color = inkColor)
                }
            }
        }
    }

    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(24.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 24f,
        refractionAmountPx = 44f,
        chromaticAberration = chromatic,
        saturation = 1.35f,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("时间轴标记", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
            if (recentMarkers.isEmpty()) {
                Text("暂无标记。课中 AI 信号与手动打点将按音频毫秒时间戳对齐。", fontSize = 14.sp, color = subInkColor)
            } else {
                recentMarkers.take(8).forEach { marker ->
                    Text("• $marker", fontSize = 14.sp, color = inkColor)
                }
            }
        }
    }
}

@Composable
private fun CoursesTab(
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    chromatic: Float,
) {
    SimpleInfoTab(
        pageTitle = "课程与热词",
        cardTitle = "课程列表（PrismalAGSL）",
        cardBody = "支持手动录入课程、.ics 课表导入、上传大纲/课件自动抽取 DashScope 热词表。",
        backdrop = backdrop,
        inkColor = inkColor,
        subInkColor = subInkColor,
        chromatic = chromatic,
    )
    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(24.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 24f,
        refractionAmountPx = 44f,
        chromaticAberration = chromatic,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("课程知识图谱 / 互动测验", color = inkColor, fontSize = 15.sp, modifier = Modifier.weight(1f))
            StatusBadge("复赛预留", Color(0xFF475569))
        }
    }
}

@Composable
private fun SimpleInfoTab(
    pageTitle: String,
    cardTitle: String,
    cardBody: String,
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    chromatic: Float,
) {
    Text(pageTitle, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = inkColor)
    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(24.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 24f,
        refractionAmountPx = 44f,
        chromaticAberration = chromatic,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(cardTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = inkColor)
            Text(cardBody, fontSize = 14.sp, lineHeight = 21.sp, color = subInkColor)
        }
    }
}

@Composable
private fun SettingsTab(
    backdrop: PrismalBackdrop,
    inkColor: Color,
    subInkColor: Color,
    darkTheme: Boolean,
    chromaticEnabled: Boolean,
    onToggleDark: (Boolean) -> Unit,
    onToggleChromatic: (Boolean) -> Unit,
) {
    Text("设置", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = inkColor)
    PrismalGlassSurface(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        shape = { PrismalRoundedRectangle(24.dp) },
        blurRadius = 4.dp,
        refractionHeightPx = 24f,
        refractionAmountPx = 44f,
        chromaticAberration = if (chromaticEnabled) 0.35f else 0f,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                "渲染管线：PrismalAGSL ${PrismalGlass.pipeline}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("深色外观", color = subInkColor, modifier = Modifier.weight(1f))
                PrismalGlassToggle(
                    selected = { darkTheme },
                    onSelect = onToggleDark,
                    backdrop = backdrop,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("RGB 棱镜色散", color = subInkColor, modifier = Modifier.weight(1f))
                PrismalGlassToggle(
                    selected = { chromaticEnabled },
                    onSelect = onToggleChromatic,
                    backdrop = backdrop,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}
