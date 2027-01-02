package com.classagent.app.agent.runtime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.ui.ContentSurfaceCard
import com.classagent.app.ui.DesignColorTokens
import com.classagent.app.ui.DesignRadii
import com.classagent.app.ui.TablerIcons

/**
 * 3-step First-Launch Onboarding Overlay (strictly <= 3 steps):
 * 1. Import timetable (.ics) or quick-create first course
 * 2. Request Android 13+ notification permission (graceful Feed-only fallback on deny)
 * 3. Choose autonomy level (安静 / 标准 / 放手)
 */
@Composable
fun AgentOnboardingOverlay(
    tokens: DesignColorTokens,
    selectedAutonomy: AutonomyLevel,
    onImportIcs: () -> Unit,
    onQuickAddCourse: (name: String, dayOfWeek: Int, timeRange: String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectAutonomy: (AutonomyLevel) -> Unit,
    onFinish: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var courseName by remember { mutableStateOf("") }
    var courseTime by remember { mutableStateOf("14:30-16:05") }
    var selectedDay by remember {
        mutableIntStateOf(
            ClockScheduleCalculator.calendarDayToIso(
                java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK),
            ),
        )
    }
    val dayLabels = remember { listOf("一", "二", "三", "四", "五", "六", "日") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (idx <= step) tokens.accent else tokens.border),
                    )
                }
            }

            when (step) {
                0 -> {
                    Text("第 1/3 步 · 添加你的课表", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        "有课表后，小研才能在课前 30 分钟提醒预习、课后自动整理笔记与待办。",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = tokens.textSecondary,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    )
                    ContentSurfaceCard(tokens = tokens, cornerRadius = 18.dp) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("快速新建第一门课", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.background)
                                    .border(0.6.dp, tokens.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                if (courseName.isEmpty()) Text("课程名称，例如：数据结构", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textTertiary)
                                BasicTextField(
                                    value = courseName,
                                    onValueChange = { courseName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = tokens.textPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    cursorBrush = SolidColor(tokens.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.background)
                                    .border(0.6.dp, tokens.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                BasicTextField(
                                    value = courseTime,
                                    onValueChange = { courseTime = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = tokens.textPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    cursorBrush = SolidColor(tokens.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                dayLabels.forEachIndexed { idx, label ->
                                    val dayValue = idx + 1
                                    val selected = selectedDay == dayValue
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) tokens.accent else tokens.background)
                                            .border(0.6.dp, if (selected) tokens.accent else tokens.border, RoundedCornerShape(10.dp))
                                            .clickable { selectedDay = dayValue }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) tokens.onAccent else tokens.textSecondary,
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(DesignRadii.pill))
                                        .background(tokens.surfaceElevated)
                                        .clickable { onImportIcs() }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("导入 .ics", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(DesignRadii.pill))
                                        .background(tokens.accent)
                                        .clickable {
                                            if (courseName.isNotBlank()) {
                                                onQuickAddCourse(
                                                    courseName.trim(),
                                                    selectedDay,
                                                    courseTime.trim().ifBlank { "14:30-16:05" },
                                                )
                                            }
                                            step = 1
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(if (courseName.isNotBlank()) "添加并下一步" else "跳过先看", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.onAccent)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Text("第 2/3 步 · 开启克制的提醒", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        "每日主动推送严格不超过 3 条，且上课时段与深夜 23:00–07:00 自动静音。拒绝授权也不会反复弹窗，所有提醒仍可在「动态」页查看。",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = tokens.textSecondary,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(tokens.surface)
                                .border(0.6.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                                .clickable { step = 2 }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("暂不开启", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textSecondary, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(tokens.accent)
                                .clickable {
                                    onRequestNotificationPermission()
                                    step = 2
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("允许通知并继续", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.onAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                else -> {
                    Text("第 3/3 步 · 选择主动程度", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        "随时可以在「动态」页顶部一键暂停或切换档位。无论哪一档，删除数据永远禁止自主执行。",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = tokens.textSecondary,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AutonomyLevel.entries.forEach { level ->
                            val active = selectedAutonomy == level
                            ContentSurfaceCard(
                                tokens = tokens,
                                cornerRadius = 16.dp,
                                onClick = { onSelectAutonomy(level) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            if (active) 1.2.dp else 0.dp,
                                            if (active) tokens.accent else tokens.border,
                                            RoundedCornerShape(16.dp),
                                        )
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(level.shortLabel, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = if (active) tokens.accent else tokens.textPrimary)
                                        Text(level.label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = tokens.textSecondary)
                                    }
                                    if (active) {
                                        Icon(TablerIcons.Check, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.accent)
                            .clickable { onFinish() }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("进入 Class Agent", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.onAccent)
                    }
                }
            }
        }
    }
}

/**
 * Privacy & Monthly Cloud Usage Card for Settings ("隐私与数据主权").
 */
@Composable
fun AgentPrivacyAndUsageSection(
    tokens: DesignColorTokens,
    monthlyCloudCalls: Int,
    onExportAllData: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    var confirmDeleteAll by remember { mutableStateOf(false) }

    ContentSurfaceCard(tokens = tokens, cornerRadius = 18.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("隐私说明与云端用量", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(DesignRadii.tag))
                        .background(tokens.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text("本月云端调用 $monthlyCloudCalls 次", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.accent)
                }
            }
            Text(
                "仅存端侧（默认不出端）：学习状态快照、SQLite 事件总线、掌握度记录、审计与撤销日志、原始课堂录音。",
                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                color = tokens.textSecondary,
                lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
            )
            Text(
                "按需上云（脱敏摘要）：仅在你主动提问或开启云端决策/转写时发送必要问题片段与课程摘要，不含无关历史与身份信息。",
                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                color = tokens.textSecondary,
                lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
            )
            if (confirmDeleteAll) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.danger.copy(alpha = 0.08f))
                        .border(0.8.dp, tokens.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "确认清空全部本地课程、录音文件、感知事件、记忆与日志？此操作不可撤销。",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = tokens.danger,
                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(tokens.surfaceElevated)
                                .clickable { confirmDeleteAll = false }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("取消", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(tokens.danger)
                                .clickable {
                                    confirmDeleteAll = false
                                    onDeleteAllData()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("确认删除", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.onAccent)
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.surfaceElevated)
                            .clickable { onExportAllData() }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("导出数据摘要", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(DesignRadii.pill))
                            .background(tokens.danger.copy(alpha = 0.12f))
                            .clickable { confirmDeleteAll = true }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("删除全部数据", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.danger)
                    }
                }
            }
        }
    }
}
