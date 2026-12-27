package com.classagent.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.sp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle

/**
 * Muse-style left liquid-glass side drawer triggered by the top-left Search button.
 * Combines navigation tabs, learning shortcuts, live search over chat & memories,
 * and a bottom Settings / Search pill / Quick-compose dock.
 */
@Composable
fun GlassSideDrawerOverlay(
    visible: Boolean,
    backdrop: PrismalBackdrop,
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
    onQuickAction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle click-outside catcher on the right peeking area (keeps page bright!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (darkTheme) 0.24f else 0.06f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )

            // Sliding liquid-glass drawer panel (~80% width)
            val panelTint = if (darkTheme) Color(0xFF0F172A) else Color.White
            val hairline = if (darkTheme) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.80f)
                    .animateEnterExit(
                        enter = slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(220)),
                        exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(180)),
                    ),
            ) {
                val drawerShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)
                PrismalGlassSurface(
                    backdrop = backdrop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(drawerShape)
                        .border(0.6.dp, hairline, drawerShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = { PrismalRoundedRectangle(0.dp) },
                    blurRadius = 26.dp,
                    tint = panelTint,
                    tintAlpha = if (darkTheme) 0.84f else 0.82f,
                    chromaticAberration = 0.12f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    ) {
                        // Top header — explicit fixed height guarantees razor-sharp vertical centering
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = agentName,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = inkColor,
                                softWrap = false,
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                    .clickable { onDismiss() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭侧边栏", tint = inkColor, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Scrollable nav + shortcuts + live search matches
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (searchQuery.isNotBlank()) {
                                Text("搜索结果", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = subInkColor, modifier = Modifier.padding(bottom = 6.dp))
                                if (searchResults.isEmpty()) {
                                    Text("未找到相关对话或记忆", fontSize = 13.sp, color = subInkColor, modifier = Modifier.padding(vertical = 8.dp))
                                } else {
                                    searchResults.forEach { res ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Text(res, fontSize = 13.sp, color = inkColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                            } else {
                                Text("页面", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = subInkColor, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                                DrawerNavRow(Icons.Rounded.ChatBubbleOutline, "主对话", selectedTab == 0, darkTheme, inkColor, accentColor) {
                                    onSelectTab(0); onDismiss()
                                }
                                DrawerNavRow(Icons.Rounded.FolderOpen, "课堂档案", selectedTab == 1, darkTheme, inkColor, accentColor) {
                                    onSelectTab(1); onDismiss()
                                }
                                DrawerNavRow(Icons.Rounded.PersonOutline, "灵魂与记忆", selectedTab == 2, darkTheme, inkColor, accentColor) {
                                    onSelectTab(2); onDismiss()
                                }

                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = hairline)
                                Spacer(Modifier.height(10.dp))

                                Text("快捷学习", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = subInkColor, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                                DrawerShortcutRow(Icons.AutoMirrored.Rounded.MenuBook, "错题本重练（$wrongCount）", inkColor) {
                                    onQuickAction("retry_wrong"); onDismiss()
                                }
                                DrawerShortcutRow(Icons.Rounded.AutoGraph, "本周学习周报", inkColor) {
                                    onQuickAction("weekly_report"); onDismiss()
                                }
                                DrawerShortcutRow(Icons.Rounded.Timer, "25 分钟番茄钟", inkColor) {
                                    onQuickAction("pomodoro"); onDismiss()
                                }
                                DrawerShortcutRow(Icons.Rounded.Hub, "思维导图梳理", inkColor) {
                                    onQuickAction("mindmap"); onDismiss()
                                }
                                DrawerShortcutRow(Icons.Rounded.Quiz, "来 3 道 Python 选择题", inkColor) {
                                    onQuickAction("quiz_python"); onDismiss()
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Bottom docked Muse-style bar: Settings circle | Search pill | Quick-compose circle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                    .clickable { onSelectTab(2); onDismiss() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = inkColor, modifier = Modifier.size(20.dp))
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = subInkColor, modifier = Modifier.size(17.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text("搜索", fontSize = 14.sp, color = subInkColor)
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = TextStyle(color = inkColor, fontSize = 14.sp),
                                        cursorBrush = SolidColor(accentColor),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "清除",
                                        tint = subInkColor,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { onSearchQueryChange("") },
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                    .clickable {
                                        onSelectTab(0)
                                        onSearchQueryChange("")
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = "回到对话", tint = inkColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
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
    darkTheme: Boolean,
    inkColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) (if (darkTheme) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f))
                else Color.Transparent,
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (active) accentColor else inkColor, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 15.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, color = if (active) accentColor else inkColor)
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
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = inkColor.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
        Text(label, fontSize = 14.5.sp, color = inkColor)
    }
}
