package com.classagent.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/**
 * Renders a model-composed ```ui JSON block as a native interactive Jetpack Compose component.
 * Gives the LLM full freedom to mix prose + diagrams + pills + tables + layers + formulas
 * + interactive checklists + comparisons + flip flashcards in any single reply.
 */
@Composable
fun IntelligentUiBlockView(
    jsonText: String,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    isStreamingUnclosed: Boolean = false,
    onNodeClick: ((String) -> Unit)? = null,
) {
    val cardBg = if (darkTheme) Color(0xFF141416) else Color.White
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val subInk = if (darkTheme) Color(0xFF94A3B8) else Color(0xFF6B7280)

    if (isStreamingUnclosed) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (darkTheme) Color(0xFF141416) else Color(0xFFF3F4F6))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Text("正在生成互动视图……", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInk)
        }
        return
    }

    val obj = remember(jsonText) {
        runCatching { JSONObject(jsonText.trim()) }.getOrNull()
    }
    if (obj == null) {
        // Fallback: keep calm and show raw JSON neatly instead of crashing
        Text(
            text = jsonText.trim(),
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontFamily = FontFamily.Monospace,
            color = subInk,
        )
        return
    }

    when (obj.optString("type").lowercase()) {
        "pills" -> PillsBlock(obj, textColor, accentColor, darkTheme, onNodeClick)
        "flow" -> FlowDiagramBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme)
        "layers" -> LayersBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme)
        "table" -> TableBlock(obj, cardBg, border, textColor, subInk)
        "formula" -> FormulaBlock(obj, cardBg, border, textColor, subInk)
        "checklist" -> ChecklistBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme)
        "comparison" -> ComparisonBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme)
        "flashcard" -> FlashcardBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme)
        "mindmap" -> MindmapBlock(obj, cardBg, border, textColor, subInk, accentColor, darkTheme, onNodeClick)
        else -> Text(
            text = obj.optString("title", jsonText.trim()),
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            color = subInk,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PillsBlock(
    obj: JSONObject,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    onNodeClick: ((String) -> Unit)? = null,
) {
    val rawItems = obj.optJSONArray("items") ?: JSONArray()
    val parsedItems = remember(obj.toString()) {
        buildList {
            for (i in 0 until rawItems.length()) {
                val raw = rawItems.opt(i)
                val label: String
                val highlighted: Boolean
                if (raw is JSONObject) {
                    label = raw.optString("label")
                    highlighted = raw.optBoolean("highlight", false)
                } else {
                    label = raw.toString()
                    highlighted = false
                }
                if (label.isNotBlank()) add(label to highlighted)
            }
        }
    }
    val selected = remember(obj.toString()) { mutableStateListOf<String>() }
    val interactive = onNodeClick != null && parsedItems.isNotEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            parsedItems.forEach { (label, highlighted) ->
                val isPicked = label in selected
                val isAccent = isPicked || highlighted
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when {
                                isPicked -> accentColor
                                isAccent -> accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f)
                                darkTheme -> Color(0xFF2C2C2E)
                                else -> Color(0xFFE5E7EB).copy(alpha = 0.78f)
                            },
                        )
                        .border(
                            width = if (isPicked) 0.dp else 0.5.dp,
                            color = if (isPicked) Color.Transparent else if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f),
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable(enabled = interactive) {
                            if (isPicked) selected.remove(label) else selected.add(label)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isPicked -> Color.White
                            isAccent -> accentColor
                            else -> textColor.copy(alpha = 0.88f)
                        },
                    )
                }
            }
        }

        if (interactive && selected.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (darkTheme) 0.24f else 0.12f))
                        .clickable {
                            val summary = selected.joinToString("、")
                            onNodeClick("我选了：$summary")
                            selected.clear()
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (selected.size == 1) "确认选择：${selected.first()}" else "发送已选（${selected.size} 项）",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                    )
                }
                Text(
                    text = "清空",
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    color = textColor.copy(alpha = 0.55f),
                    modifier = Modifier.clickable { selected.clear() },
                )
            }
        }
    }
}

@Composable
private fun FlowDiagramBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    val title = obj.optString("title")
    val root = obj.optString("root")
    val footer = obj.optString("footer")
    val arrowLabel = obj.optString("arrow_label")
    val steps = obj.optJSONArray("steps")
    val branches = obj.optJSONArray("branches")
    val softAccentBg = accentColor.copy(alpha = if (darkTheme) 0.16f else 0.08f)
    val softNeutralBg = if (darkTheme) Color(0xFF242426) else Color(0xFFF3F4F6)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        if (root.isNotBlank()) {
            Text(
                text = root,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (branches != null && branches.length() > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (i in 0 until minOf(branches.length(), 2)) {
                    val b = branches.optJSONObject(i) ?: continue
                    val bTitle = b.optString("title")
                    val bItems = b.optJSONArray("items") ?: JSONArray()
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = TablerIcons.ArrowDown,
                            contentDescription = null,
                            tint = subInk,
                            modifier = Modifier.size(14.dp),
                        )
                        if (bTitle.isNotBlank()) {
                            Text(bTitle, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
                        }
                        for (j in 0 until bItems.length()) {
                            val stepText = bItems.optString(j)
                            if (stepText.isBlank()) continue
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (j == 0) (if (i == 0) softAccentBg else softNeutralBg) else cardBg)
                                    .border(0.6.dp, border, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(stepText, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = textColor, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        } else if (steps != null && steps.length() > 0) {
            for (i in 0 until steps.length()) {
                val s = steps.optJSONObject(i) ?: continue
                if (i > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(TablerIcons.ArrowDown, contentDescription = null, tint = subInk, modifier = Modifier.size(14.dp))
                        if (arrowLabel.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(arrowLabel, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk)
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (i % 2 == 0) softAccentBg else softNeutralBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val sTitle = s.optString("title")
                    if (sTitle.isNotBlank()) {
                        Text(sTitle, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
                    }
                    val sItems = s.optJSONArray("items") ?: JSONArray()
                    for (j in 0 until sItems.length()) {
                        Text("• ${sItems.optString(j)}", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = textColor.copy(alpha = 0.86f))
                    }
                }
            }
        }
        if (footer.isNotBlank()) {
            HorizontalDivider(thickness = 0.5.dp, color = border)
            Text(footer, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.labelSmall.lineHeight)
        }
    }
}

@Composable
private fun LayersBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    val title = obj.optString("title")
    val items = obj.optJSONArray("items") ?: JSONArray()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            if (i > 0) HorizontalDivider(thickness = 0.5.dp, color = border)
            val isHighlighted = it.optBoolean("highlight", false)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val label = it.optString("label")
                    val itemTitle = it.optString("title")
                    Text(
                        text = listOf(label, itemTitle).filter { s -> s.isNotBlank() }.joinToString("："),
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isHighlighted) accentColor else textColor,
                        modifier = Modifier.weight(1f),
                    )
                    val badge = it.optString("badge")
                    if (badge.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isHighlighted) accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f)
                                    else if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6),
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(badge, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = if (isHighlighted) accentColor else subInk)
                        }
                    }
                }
                val desc = it.optString("description")
                if (desc.isNotBlank()) {
                    Text(desc, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.bodySmall.lineHeight)
                }
            }
        }
    }
}

@Composable
private fun TableBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
) {
    val title = obj.optString("title")
    val headers = obj.optJSONArray("headers") ?: JSONArray()
    val rows = obj.optJSONArray("rows") ?: JSONArray()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        if (headers.length() > 0) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0 until headers.length()) {
                    Text(
                        text = headers.optString(c),
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk,
                        textAlign = if (c == 0) TextAlign.Start else if (c == headers.length() - 1) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = border)
        }
        for (r in 0 until rows.length()) {
            val row = rows.optJSONArray(r) ?: continue
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                for (c in 0 until row.length()) {
                    Text(
                        text = row.optString(c),
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = textColor,
                        fontWeight = if (c == row.length() - 1) FontWeight.Medium else FontWeight.Normal,
                        textAlign = if (c == 0) TextAlign.Start else if (c == row.length() - 1) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (r < rows.length() - 1) {
                HorizontalDivider(thickness = 0.4.dp, color = border)
            }
        }
    }
}

@Composable
private fun FormulaBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
) {
    val expr = obj.optString("expression")
    val caption = obj.optString("caption")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DisplayMathBlockView(
            latex = expr,
            textColor = textColor,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
        )
        if (caption.isNotBlank()) {
            Text(caption, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ChecklistBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    val title = obj.optString("title", "行动清单")
    val rawItems = obj.optJSONArray("items") ?: JSONArray()
    val labels = remember(obj.toString()) {
        List(rawItems.length()) { rawItems.optString(it) }.filter { it.isNotBlank() }
    }
    val checkedStates = remember(obj.toString()) {
        mutableStateListOf<Boolean>().apply { repeat(labels.size) { add(false) } }
    }
    val doneCount = checkedStates.count { it }
    val progress = if (labels.isEmpty()) 0f else doneCount.toFloat() / labels.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))
            Text("$doneCount/${labels.size}", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
        }
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFE5E7EB),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
        labels.forEachIndexed { idx, label ->
            val checked = checkedStates[idx]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { checkedStates[idx] = !checked }
                    .padding(vertical = 5.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (checked) accentColor else Color.Transparent)
                        .border(1.5.dp, if (checked) accentColor else subInk.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Icon(TablerIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                Text(
                    text = label,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = if (checked) subInk else textColor,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ComparisonBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    val title = obj.optString("title")
    val left = obj.optJSONObject("left")
    val right = obj.optJSONObject("right")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(left, right).forEachIndexed { idx, side ->
                if (side != null) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (idx == 0) accentColor.copy(alpha = if (darkTheme) 0.14f else 0.07f)
                                else if (darkTheme) Color(0xFF242426) else Color(0xFFF3F4F6),
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(side.optString("title"), fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = if (idx == 0) accentColor else textColor)
                        val pts = side.optJSONArray("items") ?: JSONArray()
                        for (j in 0 until pts.length()) {
                            Text("• ${pts.optString(j)}", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = textColor.copy(alpha = 0.88f), lineHeight = MaterialTheme.typography.labelSmall.lineHeight)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    val title = obj.optString("title", "记忆闪卡")
    val rawCards = obj.optJSONArray("cards") ?: JSONArray()
    val cards = remember(obj.toString()) {
        buildList {
            for (i in 0 until rawCards.length()) {
                val c = rawCards.optJSONObject(i) ?: continue
                add(c.optString("front") to c.optString("back"))
            }
        }
    }
    if (cards.isEmpty()) return
    var index by remember(obj.toString()) { mutableIntStateOf(0) }
    var flipped by remember(obj.toString(), index) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))
            Text("${index + 1}/${cards.size}", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (flipped) accentColor.copy(alpha = if (darkTheme) 0.16f else 0.08f) else (if (darkTheme) Color(0xFF242426) else Color(0xFFF3F4F6)))
                .clickable { flipped = !flipped }
                .padding(horizontal = 16.dp, vertical = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(targetState = flipped, label = "flashcard-flip") { isBack ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isBack) cards[index].second else cards[index].first,
                        fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                        fontWeight = if (isBack) FontWeight.Normal else FontWeight.SemiBold,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(TablerIcons.Refresh, contentDescription = null, tint = subInk, modifier = Modifier.size(13.dp))
                        Text(if (isBack) "点击返回正面" else "点击翻看答案", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk)
                    }
                }
            }
        }
        if (cards.size > 1) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6))
                        .clickable { index = (index - 1 + cards.size) % cards.size }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("上一张", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = textColor)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.12f))
                        .clickable { index = (index + 1) % cards.size }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("下一张", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
                }
            }
        }
    }
}

@Composable
private fun MindmapBlock(
    obj: JSONObject,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
    onNodeClick: ((String) -> Unit)?,
) {
    val title = obj.optString("title", "知识关系图")
    val nodes = obj.optJSONArray("nodes") ?: JSONArray()
    val expanded = remember(obj.toString()) {
        mutableStateListOf<Boolean>().apply { repeat(nodes.length()) { add(true) } }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        for (i in 0 until nodes.length()) {
            val node = nodes.optJSONObject(i) ?: continue
            val label = node.optString("label")
            val children = node.optJSONArray("children") ?: JSONArray()
            val isOpen = expanded.getOrElse(i) { true }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (darkTheme) Color(0xFF242426) else Color(0xFFF3F4F6))
                    .clickable {
                        if (i < expanded.size) expanded[i] = !isOpen
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isOpen) "▾ $label" else "▸ $label",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${children.length()} 项", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk)
                }
                if (isOpen) {
                    for (j in 0 until children.length()) {
                        val childText = children.optString(j)
                        if (childText.isBlank()) continue
                        Text(
                            text = "• $childText",
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            color = textColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = onNodeClick != null) {
                                    onNodeClick?.invoke("请展开讲讲「$title - $label - $childText」")
                                }
                                .padding(vertical = 3.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
