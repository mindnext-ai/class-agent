package com.classagent.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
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
 * Muse-proportioned left liquid-glass side drawer triggered by the top-left Search button.
 * Matches Muse spacing, typography scale (24sp header / 13sp section / 16sp rows / 23dp icons),
 * monochrome active highlight, divider-free section rhythm, and 46dp bottom dock.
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
            // Subtle click-outside catcher on the right peeking area (keeps page bright)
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

            // Full-height straight-edge liquid-glass drawer panel (~80% width, matching Muse)
            val panelTint = if (darkTheme) Color(0xFF0D0F12) else Color.White
            val surfaceControl = if (darkTheme) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.055f)
            val activePill = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.065f)
            val edgeHairline = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.80f)
                    .animateEnterExit(
                        enter = slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(220)),
                        exit = slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(180)),
                    ),
            ) {
                PrismalGlassSurface(
                    backdrop = backdrop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = { PrismalRoundedRectangle(0.dp) },
                    blurRadius = 26.dp,
                    tint = panelTint,
                    tintAlpha = if (darkTheme) 0.88f else 0.86f,
                    chromaticAberration = 0.10f,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(top = 12.dp, bottom = 10.dp),
                        ) {
                            // Top header: 24sp brand title + 42dp circle button (exact Muse proportions)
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
                                    fontSize = 24.sp,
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
                                        Icons.Rounded.Close,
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
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = subInkColor,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                                    )
                                    if (searchResults.isEmpty()) {
                                        Text(
                                            text = "未找到相关对话或记忆",
                                            fontSize = 14.sp,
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
                                                        fontSize = 14.sp,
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
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = subInkColor,
                                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                                    )
                                    DrawerNavRow(
                                        icon = if (selectedTab == 0) Icons.Rounded.ChatBubble else Icons.Rounded.ChatBubbleOutline,
                                        label = "主对话",
                                        active = selectedTab == 0,
                                        activePill = activePill,
                                        inkColor = inkColor,
                                    ) { onSelectTab(0); onDismiss() }
                                    DrawerNavRow(
                                        icon = if (selectedTab == 1) Icons.Rounded.Folder else Icons.Rounded.FolderOpen,
                                        label = "课堂档案",
                                        active = selectedTab == 1,
                                        activePill = activePill,
                                        inkColor = inkColor,
                                    ) { onSelectTab(1); onDismiss() }
                                    DrawerNavRow(
                                        icon = if (selectedTab == 2) Icons.Rounded.Person else Icons.Rounded.PersonOutline,
                                        label = "灵魂与记忆",
                                        active = selectedTab == 2,
                                        activePill = activePill,
                                        inkColor = inkColor,
                                    ) { onSelectTab(2); onDismiss() }

                                    Spacer(Modifier.height(24.dp))

                                    Text(
                                        text = "更多",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = subInkColor,
                                        modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
                                    )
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
                                    DrawerShortcutRow(Icons.Rounded.Quiz, "随堂小测 · Python", inkColor) {
                                        onQuickAction("quiz_python"); onDismiss()
                                    }
                                    DrawerShortcutRow(Icons.Rounded.Psychology, "陪学引导模式", inkColor) {
                                        onQuickAction("study_mode"); onDismiss()
                                    }
                                    DrawerShortcutRow(Icons.Rounded.RecordVoiceOver, "费曼教学模式", inkColor) {
                                        onQuickAction("feynman_mode"); onDismiss()
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Bottom docked Muse-style bar: 46dp Settings | 46dp Search pill | 46dp Compose
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(surfaceControl)
                                        .clickable { onSelectTab(2); onDismiss() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = inkColor, modifier = Modifier.size(22.dp))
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
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = subInkColor, modifier = Modifier.size(20.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text("搜索", fontSize = 16.sp, color = subInkColor)
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = onSearchQueryChange,
                                            singleLine = true,
                                            textStyle = TextStyle(color = inkColor, fontSize = 16.sp),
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
                                    Icon(Icons.Rounded.EditNote, contentDescription = "回到对话", tint = inkColor, modifier = Modifier.size(21.dp))
                                }
                            }
                        }

                        // Subtle right edge hairline separator (matches Muse straight edge)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(0.6.dp)
                                .background(edgeHairline),
                        )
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
            fontSize = 16.sp,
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = inkColor,
        )
    }
}
