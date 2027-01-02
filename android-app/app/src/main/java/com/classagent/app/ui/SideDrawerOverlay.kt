package com.classagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Side drawer revealed underneath the main screen as the main screen
 * pushes right linearly and rounds its corners (0dp -> 28dp).
 */
@Composable
fun GlassSideDrawerContent(
    modifier: Modifier = Modifier,
    darkTheme: Boolean,
    agentName: String,
    selectedTab: Int,
    wrongCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchResults: List<String>,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onSelectTab: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onQuickAction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val panelBg = if (darkTheme) Color(0xFF050505) else Color(0xFFF7F7F7)
    val surfaceControl = if (darkTheme) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.055f)
    val activePill = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.90f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(panelBg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 10.dp),
        ) {
            // Top header: 24sp brand title + 42dp circle button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = agentName,
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                    softWrap = false,
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(surfaceControl)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        TablerIcons.X,
                        contentDescription = "关闭侧边栏",
                        tint = inkColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Scrollable nav + shortcuts + live search matches
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (searchQuery.isNotBlank()) {
                    Text(
                        text = "搜索结果",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.Normal,
                        color = subInkColor,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                    if (searchResults.isEmpty()) {
                        Text(
                            text = "未找到相关对话或记忆",
                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                            color = subInkColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            searchResults.forEach { res ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(surfaceControl)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        res,
                                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                        color = inkColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "学习空间",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.Normal,
                        color = subInkColor,
                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                    )
                    DrawerNavRow(
                        icon = if (selectedTab == 0) TablerIcons.MessageCircleFilled else TablerIcons.MessageCircle,
                        label = "主对话",
                        active = selectedTab == 0,
                        activePill = activePill,
                        inkColor = inkColor,
                    ) { onSelectTab(0); onDismiss() }
                    DrawerNavRow(
                        icon = TablerIcons.Clock,
                        label = "课程表",
                        active = selectedTab == 1,
                        activePill = activePill,
                        inkColor = inkColor,
                    ) { onSelectTab(1); onDismiss() }
                    DrawerNavRow(
                        icon = TablerIcons.Book,
                        label = "课程",
                        active = selectedTab == 2,
                        activePill = activePill,
                        inkColor = inkColor,
                    ) { onSelectTab(2); onDismiss() }
                    DrawerNavRow(
                        icon = if (selectedTab == 3) TablerIcons.FolderFilled else TablerIcons.Folder,
                        label = "资料",
                        active = selectedTab == 3,
                        activePill = activePill,
                        inkColor = inkColor,
                    ) { onSelectTab(3); onDismiss() }
                    DrawerNavRow(
                        icon = TablerIcons.Sparkles,
                        label = "动态",
                        active = selectedTab == 4,
                        activePill = activePill,
                        inkColor = inkColor,
                    ) { onSelectTab(4); onDismiss() }

                    Spacer(Modifier.height(24.dp))

                    Text(
                        text = "更多",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.Normal,
                        color = subInkColor,
                        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
                    )
                    DrawerShortcutRow(TablerIcons.User, "灵魂与记忆设置", inkColor) {
                        onOpenSettings(); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Book, "错题本重练（$wrongCount）", inkColor) {
                        onQuickAction("retry_wrong"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.ChartLine, "本周学习周报", inkColor) {
                        onQuickAction("weekly_report"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Sparkles, "OpenUI 互动看板", inkColor) {
                        onQuickAction("openui_dashboard"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Clock, "25 分钟番茄钟", inkColor) {
                        onQuickAction("pomodoro"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Topology, "思维导图梳理", inkColor) {
                        onQuickAction("mindmap"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.HelpSquare, "随堂小测 · Python", inkColor) {
                        onQuickAction("quiz_python"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Brain, "陪学引导模式", inkColor) {
                        onQuickAction("study_mode"); onDismiss()
                    }
                    DrawerShortcutRow(TablerIcons.Message2, "费曼教学模式", inkColor) {
                        onQuickAction("feynman_mode"); onDismiss()
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Bottom docked bar: 46dp Settings | 46dp Search pill | 46dp Compose
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(surfaceControl)
                        .clickable { onOpenSettings(); onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TablerIcons.Settings, contentDescription = "设置", tint = inkColor, modifier = Modifier.size(22.dp))
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(surfaceControl)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(TablerIcons.Search, contentDescription = null, tint = subInkColor, modifier = Modifier.size(20.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("搜索", fontSize = MaterialTheme.typography.bodyLarge.fontSize, color = subInkColor)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = inkColor, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                            cursorBrush = SolidColor(accentColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            TablerIcons.X,
                            contentDescription = "清除",
                            tint = subInkColor,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onSearchQueryChange("") },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(surfaceControl)
                        .clickable {
                            onSelectTab(0)
                            onSearchQueryChange("")
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TablerIcons.Edit, contentDescription = "回到对话", tint = inkColor, modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

@Composable
private fun DrawerNavRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activePill: Color,
    inkColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) activePill else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = inkColor, modifier = Modifier.size(23.dp))
        Text(
            text = label,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = inkColor,
        )
    }
}

@Composable
private fun DrawerShortcutRow(
    icon: ImageVector,
    label: String,
    inkColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = inkColor, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            fontWeight = FontWeight.Normal,
            color = inkColor,
        )
    }
}
