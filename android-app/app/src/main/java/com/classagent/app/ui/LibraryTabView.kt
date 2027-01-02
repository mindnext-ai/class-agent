package com.classagent.app.ui

import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseNoteItem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle

private data class LibraryNoteEntry(
    val courseId: String,
    val courseName: String,
    val note: CourseNoteItem,
)

/**
 * Tab 3 — Cross-course Library ("资料") with segmented "文件 | 影音内容" view.
 * Aggregates all course notes/documents and classroom audio recordings in one RAG-ready hub.
 */
@Composable
fun LibraryTabView(
    courseHubs: List<CourseHub>,
    archives: List<ClassArchiveItem>,
    onAddNoteToCourse: (courseId: String, title: String, content: String) -> Unit,
    onOpenArchive: (ClassArchiveItem) -> Unit,
    onAskAiAboutItem: (courseId: String?, prompt: String) -> Unit,
    backdrop: PrismalBackdrop,
    chromatic: Float,
    tokens: DesignColorTokens,
    darkTheme: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    // 0 = 文件, 1 = 影音内容
    var segment by remember { mutableIntStateOf(0) }
    var selectedCourseId by remember { mutableStateOf<String?>(null) }
    var showAddDoc by remember { mutableStateOf(false) }
    var docTitle by remember { mutableStateOf("") }
    var docContent by remember { mutableStateOf("") }
    var targetCourseId by remember(courseHubs.map { it.id }) {
        mutableStateOf(courseHubs.firstOrNull()?.id ?: "")
    }

    val allNotes = remember(courseHubs.toList()) {
        courseHubs.flatMap { hub ->
            hub.notes.map { LibraryNoteEntry(hub.id, hub.name, it) }
        }
    }
    val filteredNotes = remember(allNotes, selectedCourseId) {
        if (selectedCourseId == null) allNotes else allNotes.filter { it.courseId == selectedCourseId }
    }
    val filteredArchives = remember(archives.toList(), selectedCourseId, courseHubs.toList()) {
        if (selectedCourseId == null) {
            archives
        } else {
            val targetName = courseHubs.firstOrNull { it.id == selectedCourseId }?.name
            archives.filter { if (it.courseId != null) it.courseId == selectedCourseId else it.courseName == targetName }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("资料", fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text(
                        "${allNotes.size} 份笔记 · ${archives.size} 节录音 · 智能检索已就绪",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.size(8.dp))
                PrismalGlassSurface(
                    backdrop = backdrop,
                    onClick = { showAddDoc = !showAddDoc },
                    modifier = Modifier.height(DesignTouchTargets.minTouch),
                    shape = { PrismalRoundedRectangle(22.dp) },
                    blurRadius = 10.dp,
                    tint = if (showAddDoc) (if (darkTheme) Color(0xFF363739) else Color.White) else tokens.accent,
                    tintAlpha = if (showAddDoc) 0.78f else 0.90f,
                    chromaticAberration = chromatic,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (showAddDoc) TablerIcons.X else TablerIcons.Plus,
                            contentDescription = "新增资料",
                            tint = if (showAddDoc) tokens.textPrimary else tokens.onAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            if (showAddDoc) "收起" else "新增",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showAddDoc) tokens.textPrimary else tokens.onAccent,
                        )
                    }
                }
            }

            // Collapsible Add Note Document Form
            AnimatedVisibility(visible = showAddDoc) {
                ContentSurfaceCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("录入课程资料", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            courseHubs.forEach { hub ->
                                val active = targetCourseId == hub.id
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DesignRadii.pill))
                                        .background(if (active) tokens.accent else tokens.surfaceElevated)
                                        .clickable { targetCourseId = hub.id }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        hub.name,
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (active) tokens.onAccent else tokens.textSecondary,
                                    )
                                }
                            }
                        }
                        LibraryInputBox(docTitle, { docTitle = it }, "文档/笔记标题", tokens)
                        LibraryInputBox(docContent, { docContent = it }, "粘贴讲义摘要、定理或课堂重点", tokens)
                        val canSave = targetCourseId.isNotBlank() && docTitle.isNotBlank()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = DesignTouchTargets.minTouch)
                                .clip(RoundedCornerShape(DesignRadii.control))
                                .background(if (canSave) tokens.accent else tokens.surfaceElevated)
                                .clickable(enabled = canSave) {
                                    onAddNoteToCourse(targetCourseId, docTitle.trim(), docContent.trim())
                                    docTitle = ""
                                    docContent = ""
                                    showAddDoc = false
                                    segment = 0
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "保存到课程资料库",
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (canSave) tokens.onAccent else tokens.textTertiary,
                            )
                        }
                    }
                }
            }

            // Hide switcher, filter chips, and file list while the add form is expanded
            if (!showAddDoc) {
                // 2-segment capsule pill switcher ("文件 | 影音内容")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DesignRadii.pill))
                        .background(tokens.background)
                        .border(0.8.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("文件 (${filteredNotes.size})", "影音内容 (${filteredArchives.size})").forEachIndexed { idx, label ->
                        val active = segment == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(DesignRadii.pill))
                                .background(if (active) tokens.surface else Color.Transparent)
                                .clickable { segment = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) tokens.textPrimary else tokens.textSecondary,
                            )
                        }
                    }
                }

                // Course filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LibraryFilterChip("全部课程", selectedCourseId == null, tokens) { selectedCourseId = null }
                    courseHubs.forEach { hub ->
                        LibraryFilterChip(hub.name, selectedCourseId == hub.id, tokens) {
                            selectedCourseId = if (selectedCourseId == hub.id) null else hub.id
                        }
                    }
                }

                // Content list
                if (segment == 0) {
                    if (filteredNotes.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(TablerIcons.Folder, contentDescription = null, tint = tokens.textTertiary, modifier = Modifier.size(32.dp))
                            Text("暂无课程资料", style = MaterialTheme.typography.bodyLarge, color = tokens.textSecondary)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DesignRadii.pill))
                                    .background(tokens.surfaceElevated)
                                    .border(0.6.dp, tokens.border, RoundedCornerShape(DesignRadii.pill))
                                    .clickable { showAddDoc = true }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    "新增资料",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.textPrimary,
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filteredNotes.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onAskAiAboutItem(
                                                item.courseId,
                                                "请结合《${item.courseName}》的笔记「${item.note.title}」帮我梳理重点并出 2 道巩固题",
                                            )
                                        }
                                        .padding(horizontal = 4.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.surfaceElevated)
                                            .border(0.6.dp, tokens.border, RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("MD", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold, color = tokens.textSecondary)
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            item.note.title,
                                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            item.note.content.ifBlank { "点击让小研结合该资料展开梳理" },
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            color = tokens.textSecondary,
                                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${item.courseName} · ${item.note.dateLabel}",
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                            color = tokens.textTertiary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(DesignRadii.pill))
                                            .background(tokens.surfaceElevated)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text("问小研", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                    }
                                }
                                if (idx < filteredNotes.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 54.dp)
                                            .height(0.6.dp)
                                            .background(tokens.border),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (filteredArchives.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(TablerIcons.Microphone, contentDescription = null, tint = tokens.textTertiary, modifier = Modifier.size(32.dp))
                            Text("暂无课堂录音", style = MaterialTheme.typography.bodyLarge, color = tokens.textSecondary)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filteredArchives.forEachIndexed { idx, item ->
                                val linkedCourseId = courseHubs.firstOrNull { it.name == item.courseName }?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenArchive(item) }
                                        .padding(horizontal = 4.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.surfaceElevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            TablerIcons.Microphone,
                                            contentDescription = null,
                                            tint = tokens.textPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            item.topic,
                                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${item.courseName} · ${item.dateLabel} · ${item.durationLabel} · ${item.markerCount} 个标记",
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (item.hasPendingTodo) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(DesignRadii.pill))
                                                .background(tokens.warning.copy(alpha = 0.16f))
                                                .clickable {
                                                    onAskAiAboutItem(
                                                        linkedCourseId,
                                                        "请根据《${item.courseName}》「${item.topic}」的录音标记帮我整理待办清单",
                                                    )
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text("待办", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = tokens.warning)
                                        }
                                    }
                                }
                                if (idx < filteredArchives.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 54.dp)
                                            .height(0.6.dp)
                                            .background(tokens.border),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    tokens: DesignColorTokens,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(DesignRadii.pill))
            .background(if (selected) tokens.accent else tokens.surface)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.onAccent else tokens.textSecondary,
        )
    }
}

@Composable
private fun LibraryInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tokens: DesignColorTokens,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.surfaceElevated)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textTertiary)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = TextStyle(fontSize = MaterialTheme.typography.bodySmall.fontSize, color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
