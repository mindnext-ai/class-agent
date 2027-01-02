package com.classagent.app.ui

import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.RapportMetrics
import com.classagent.app.domain.model.SoulPreset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.specular.PrismalSpecular

@Composable
fun SoulAndMemoryCards(
    soul: AgentSoulConfig,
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
) {
    var filterType by remember { mutableStateOf<MemoryType?>(null) }
    var newMemoryText by remember { mutableStateOf("") }
    var newMemoryType by remember { mutableStateOf(MemoryType.PROFILE) }

    // 1. 默契成长卡（内容层实色语义卡片，遵循 design-agent.md §3.2）
    ContentSurfaceCard(
        tokens = tokens,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = DesignRadii.card,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("与「${soul.agentName}」的默契", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .background(accentColor.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text("${rapport.level} · ${rapport.score} 分", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.15f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(rapport.score / 100f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("已记住 ${rapport.totalMemories} 条", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                Text("已学习惯 ${rapport.habitCount} 条", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                if (rapport.hasFeedback) {
                    Text("建议采纳率 ${rapport.acceptanceRatePercent}%", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                }
            }
        }
    }

    // 2. 培养它的灵魂卡（内容层实色语义卡片）
    ContentSurfaceCard(
        tokens = tokens,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = DesignRadii.card,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("培养它的灵魂", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                InlineEditField(
                    label = "助手名字",
                    value = soul.agentName,
                    onValueChange = { onSoulChange(soul.copy(agentName = it.replace(Regex("[\\r\\n]+"), ""))) },
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                InlineEditField(
                    label = "对你的称呼",
                    value = soul.userCallName,
                    onValueChange = { onSoulChange(soul.copy(userCallName = it.replace(Regex("[\\r\\n]+"), ""))) },
                    inkColor = inkColor,
                    subInkColor = subInkColor,
                    accentColor = accentColor,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SoulPreset.entries.forEach { preset ->
                    val active = soul.preset == preset
                    PrismalGlassButton(
                        onClick = { onSoulChange(soul.copy(preset = preset)) },
                        backdrop = backdrop,
                        height = 34.dp,
                        blurRadius = 2.dp,
                        refractionHeight = 8.dp,
                        refractionAmount = 14.dp,
                        tint = if (active) accentColor else Color.Unspecified,
                        tintAlpha = if (active) 0.18f else 0f,
                        specular = { PrismalSpecular.Ambient },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text(
                            preset.label,
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) accentColor else inkColor,
                        )
                    }
                }
            }
            Text(soul.preset.description, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)

            InlineEditField(
                label = "专属灵魂规则",
                value = soul.customPrompt,
                onValueChange = { onSoulChange(soul.copy(customPrompt = it)) },
                inkColor = inkColor,
                subInkColor = subInkColor,
                accentColor = accentColor,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // 3. 长期记忆管理卡（透明、可新增、可置顶、可遗忘；内容层实色语义卡片）
    ContentSurfaceCard(
        tokens = tokens,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = DesignRadii.card,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("长期记忆", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("全部", filterType == null, accentColor, subInkColor) { filterType = null }
                MemoryType.entries.forEach { t ->
                    FilterChip(t.label, filterType == t, accentColor, subInkColor) { filterType = t }
                }
            }

            val shown = if (filterType == null) memories else memories.filter { it.type == filterType }
            if (shown.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignRadii.media))
                        .background(accentColor.copy(alpha = 0.04f))
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "暂无该分类记忆，可在下方添加一条让小研记住。",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = subInkColor,
                    )
                }
            } else {
                shown.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = if (item.pinned) 0.08f else 0.04f))
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.content, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = inkColor, fontWeight = FontWeight.Medium)
                            Text("${item.type.label} · ${item.source}", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInkColor)
                        }
                        Box(
                            modifier = Modifier
                                .size(DesignTouchTargets.minTouch)
                                .clip(CircleShape)
                                .clickable { onTogglePin(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TablerIcons.Pin,
                                contentDescription = if (item.pinned) "取消置顶记忆" else "置顶记忆",
                                tint = if (item.pinned) accentColor else subInkColor.copy(alpha = 0.65f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(DesignTouchTargets.minTouch)
                                .clip(CircleShape)
                                .clickable { onForgetMemory(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TablerIcons.Trash,
                                contentDescription = "忘记这条记忆",
                                tint = subInkColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (newMemoryText.isEmpty()) {
                        Text("教它记住一件关于你的事……", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInkColor)
                    }
                    BasicTextField(
                        value = newMemoryText,
                        onValueChange = { newMemoryText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = inkColor, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PrismalGlassButton(
                    onClick = {
                        val trimmed = newMemoryText.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddMemory(newMemoryType, trimmed)
                            newMemoryText = ""
                        }
                    },
                    backdrop = backdrop,
                    height = 38.dp,
                    tint = accentColor,
                    tintAlpha = 0.14f,
                    specular = { PrismalSpecular.Ambient },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(TablerIcons.Plus, contentDescription = "添加记忆", tint = accentColor, modifier = Modifier.size(18.dp))
                    Text("记住", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
            }
        }
    }
}

@Composable
private fun InlineEditField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    singleLine: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = subInkColor)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(accentColor.copy(alpha = 0.06f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                textStyle = TextStyle(color = inkColor, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                cursorBrush = SolidColor(accentColor),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    subInkColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            label,
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accentColor else subInkColor,
        )
    }
}
