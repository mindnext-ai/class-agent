package com.classagent.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Lightweight native Jetpack Compose implementation of OpenUI Lang
 * (https://github.com/thesysdev/openui): line-oriented declarative UI DSL
 * parsed progressively into calm dual-tone interactive Compose components.
 */
sealed interface OpenUiExpr {
    data class Str(val value: String) : OpenUiExpr
    data class Num(val value: Double) : OpenUiExpr
    data class Bool(val value: Boolean) : OpenUiExpr
    data object Null : OpenUiExpr
    data class Ref(val name: String) : OpenUiExpr
    data class Arr(val items: List<OpenUiExpr>) : OpenUiExpr
    data class Obj(val entries: Map<String, OpenUiExpr>) : OpenUiExpr
    data class Action(val kind: String, val payload: String) : OpenUiExpr
    data class Call(val name: String, val args: List<OpenUiExpr>) : OpenUiExpr
}

data class OpenUiProgram(
    val env: Map<String, OpenUiExpr>,
    val rootName: String?,
)

private class OpenUiLexer(private val src: String) {
    private var i = 0
    val len = src.length

    fun skipWs() {
        while (i < len && (src[i] == ' ' || src[i] == '\t')) i++
    }

    fun peek(): Char? = if (i < len) src[i] else null
    fun eof(): Boolean = i >= len

    fun parseExpr(): OpenUiExpr {
        skipWs()
        if (eof()) return OpenUiExpr.Null
        val c = src[i]
        return when {
            c == '"' || c == '\'' -> OpenUiExpr.Str(parseString(c))
            c == '[' -> parseArray()
            c == '{' -> parseObject()
            c == '@' -> parseAction()
            c == '-' || c.isDigit() -> parseNumber()
            isIdentStart(c) -> parseIdentOrCall()
            else -> {
                i++
                OpenUiExpr.Null
            }
        }
    }

    private fun parseString(quote: Char): String {
        i++ // skip opening quote
        val sb = StringBuilder()
        while (i < len) {
            val ch = src[i++]
            if (ch == '\\' && i < len) {
                val esc = src[i++]
                when (esc) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    '"', '\'', '\\' -> sb.append(esc)
                    else -> sb.append(esc)
                }
            } else if (ch == quote) {
                break
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseNumber(): OpenUiExpr {
        val start = i
        if (src[i] == '-') i++
        while (i < len && (src[i].isDigit() || src[i] == '.')) i++
        val num = src.substring(start, i).toDoubleOrNull() ?: 0.0
        return OpenUiExpr.Num(num)
    }

    private fun parseArray(): OpenUiExpr {
        i++ // [
        val items = mutableListOf<OpenUiExpr>()
        while (i < len) {
            skipWs()
            if (peek() == ']') {
                i++
                break
            }
            items.add(parseExpr())
            skipWs()
            if (peek() == ',') {
                i++
            } else if (peek() == ']') {
                i++
                break
            } else {
                break
            }
        }
        return OpenUiExpr.Arr(items)
    }

    private fun parseObject(): OpenUiExpr {
        i++ // {
        val map = linkedMapOf<String, OpenUiExpr>()
        while (i < len) {
            skipWs()
            if (peek() == '}') {
                i++
                break
            }
            val key = if (peek() == '"' || peek() == '\'') parseString(src[i]) else parseIdent()
            skipWs()
            if (peek() == ':') i++
            val value = parseExpr()
            if (key.isNotEmpty()) map[key] = value
            skipWs()
            if (peek() == ',') {
                i++
            } else if (peek() == '}') {
                i++
                break
            } else {
                break
            }
        }
        return OpenUiExpr.Obj(map)
    }

    private fun parseAction(): OpenUiExpr {
        i++ // @
        val kind = parseIdent()
        skipWs()
        var payload = ""
        if (peek() == '(') {
            i++
            skipWs()
            val arg = parseExpr()
            payload = when (arg) {
                is OpenUiExpr.Str -> arg.value
                is OpenUiExpr.Ref -> arg.name
                else -> ""
            }
            skipWs()
            if (peek() == ')') i++
        }
        return OpenUiExpr.Action(kind, payload)
    }

    private fun parseIdentOrCall(): OpenUiExpr {
        val name = parseIdent()
        skipWs()
        return when {
            peek() == '(' -> {
                i++
                val args = mutableListOf<OpenUiExpr>()
                while (i < len) {
                    skipWs()
                    if (peek() == ')') {
                        i++
                        break
                    }
                    args.add(parseExpr())
                    skipWs()
                    if (peek() == ',') {
                        i++
                    } else if (peek() == ')') {
                        i++
                        break
                    } else {
                        break
                    }
                }
                OpenUiExpr.Call(name, args)
            }
            name == "true" -> OpenUiExpr.Bool(true)
            name == "false" -> OpenUiExpr.Bool(false)
            name == "null" -> OpenUiExpr.Null
            else -> OpenUiExpr.Ref(name)
        }
    }

    private fun parseIdent(): String {
        val start = i
        while (i < len && (src[i].isLetterOrDigit() || src[i] == '_' || src[i] == '$')) i++
        return src.substring(start, i)
    }

    private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_' || c == '$'
}

object OpenUiParser {
    private val ASSIGN_RE = Regex("""^([A-Za-z_$][A-Za-z0-9_$]*)\s*=\s*(.+)$""")

    fun parse(source: String): OpenUiProgram {
        val env = linkedMapOf<String, OpenUiExpr>()
        var firstKey: String? = null
        val normalized = source.replace("\r\n", "\n")
        for (rawLine in normalized.split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("#")) continue
            val m = ASSIGN_RE.matchEntire(line) ?: continue
            val key = m.groupValues[1]
            val rhs = m.groupValues[2].trim()
            val expr = runCatching { OpenUiLexer(rhs).parseExpr() }.getOrNull() ?: continue
            env[key] = expr
            if (firstKey == null) firstKey = key
        }
        val rootName = if (env.containsKey("root")) "root" else firstKey
        return OpenUiProgram(env, rootName)
    }
}

private fun OpenUiProgram.resolve(expr: OpenUiExpr?, seen: Set<String> = emptySet()): OpenUiExpr? {
    var cur = expr ?: return null
    val visited = seen.toMutableSet()
    while (cur is OpenUiExpr.Ref) {
        if (!visited.add(cur.name)) return null
        cur = env[cur.name] ?: return null
    }
    return cur
}

private fun OpenUiProgram.asStr(expr: OpenUiExpr?, default: String = ""): String =
    when (val v = resolve(expr)) {
        is OpenUiExpr.Str -> v.value
        is OpenUiExpr.Num -> if (v.value % 1.0 == 0.0) v.value.toInt().toString() else v.value.toString()
        is OpenUiExpr.Bool -> v.value.toString()
        else -> default
    }

private fun OpenUiProgram.asNum(expr: OpenUiExpr?, default: Double = 0.0): Double =
    when (val v = resolve(expr)) {
        is OpenUiExpr.Num -> v.value
        is OpenUiExpr.Str -> v.value.toDoubleOrNull() ?: default
        else -> default
    }

private fun OpenUiProgram.asBool(expr: OpenUiExpr?, default: Boolean = false): Boolean =
    when (val v = resolve(expr)) {
        is OpenUiExpr.Bool -> v.value
        else -> default
    }

private fun OpenUiProgram.asList(expr: OpenUiExpr?): List<OpenUiExpr> =
    when (val v = resolve(expr)) {
        is OpenUiExpr.Arr -> v.items
        else -> emptyList()
    }

private fun OpenUiProgram.asAction(expr: OpenUiExpr?): String? =
    when (val v = resolve(expr)) {
        is OpenUiExpr.Action -> v.payload.ifBlank { null }
        is OpenUiExpr.Str -> v.value.ifBlank { null }
        else -> null
    }

@Composable
fun OpenUiBlockView(
    source: String,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    isStreamingUnclosed: Boolean = false,
    onAction: ((String) -> Unit)? = null,
) {
    val subInk = if (darkTheme) Color(0xFF94A3B8) else Color(0xFF6B7280)
    val program = remember(source) { OpenUiParser.parse(source) }
    val rootExpr = program.rootName?.let { program.env[it] }

    if (isStreamingUnclosed && rootExpr == null) {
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
            Text("正在构建 OpenUI 互动视图……", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInk)
        }
        return
    }

    if (rootExpr == null) {
        Text(
            text = source.trim(),
            fontSize = MaterialTheme.typography.labelSmall.fontSize,
            fontFamily = FontFamily.Monospace,
            color = subInk,
        )
        return
    }

    OpenUiNode(
        program = program,
        expr = rootExpr,
        textColor = textColor,
        accentColor = accentColor,
        darkTheme = darkTheme,
        onAction = onAction,
        depth = 0,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenUiNode(
    program: OpenUiProgram,
    expr: OpenUiExpr?,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    onAction: ((String) -> Unit)?,
    depth: Int,
) {
    if (depth > 8) return
    val resolved = program.resolve(expr) ?: return
    val cardBg = if (darkTheme) Color(0xFF141416) else Color.White
    val softBg = if (darkTheme) Color(0xFF242426) else Color(0xFFF3F4F6)
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val subInk = if (darkTheme) Color(0xFF94A3B8) else Color(0xFF6B7280)

    when (resolved) {
        is OpenUiExpr.Str -> Text(resolved.value, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = textColor, lineHeight = MaterialTheme.typography.bodySmall.lineHeight)
        is OpenUiExpr.Num -> Text(
            if (resolved.value % 1.0 == 0.0) resolved.value.toInt().toString() else resolved.value.toString(),
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            color = textColor,
        )
        is OpenUiExpr.Call -> {
            val args = resolved.args
            when (resolved.name) {
                "Stack" -> {
                    val children = program.asList(args.getOrNull(0))
                    val dir = program.asStr(args.getOrNull(1), "col").lowercase()
                    val gap = program.asNum(args.getOrNull(2), 10.0).coerceIn(2.0, 24.0).dp
                    if (dir == "row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            children.forEach { child ->
                                Box(modifier = Modifier.weight(1f)) {
                                    OpenUiNode(program, child, textColor, accentColor, darkTheme, onAction, depth + 1)
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            children.forEach { child ->
                                OpenUiNode(program, child, textColor, accentColor, darkTheme, onAction, depth + 1)
                            }
                        }
                    }
                }

                "Card" -> {
                    val children = program.asList(args.getOrNull(0))
                    val title = program.asStr(args.getOrNull(1))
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
                            Text(title, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
                        }
                        children.forEach { child ->
                            OpenUiNode(program, child, textColor, accentColor, darkTheme, onAction, depth + 1)
                        }
                    }
                }

                "Text", "TextContent" -> {
                    val content = program.asStr(args.getOrNull(0))
                    val style = program.asStr(args.getOrNull(1), "body").lowercase()
                    val isTitle = style.contains("title") || style.contains("large") || style.contains("lg")
                    val isMuted = style.contains("muted") || style.contains("small") || style.contains("sm") || style.contains("caption")
                    Text(
                        text = content,
                        fontSize = when {
                            isTitle -> MaterialTheme.typography.titleMedium.fontSize
                            isMuted -> MaterialTheme.typography.labelSmall.fontSize
                            else -> MaterialTheme.typography.bodyLarge.fontSize
                        },
                        fontWeight = if (isTitle) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isMuted) subInk else textColor,
                        lineHeight = if (isMuted) MaterialTheme.typography.labelSmall.lineHeight else MaterialTheme.typography.bodyLarge.lineHeight,
                    )
                }

                "Callout" -> {
                    val title = program.asStr(args.getOrNull(0))
                    val body = program.asStr(args.getOrNull(1))
                    val tone = program.asStr(args.getOrNull(2), "info").lowercase()
                    val barColor = if (tone == "accent" || tone == "tip" || tone == "highlight") accentColor else subInk
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (tone == "accent" || tone == "tip") accentColor.copy(alpha = if (darkTheme) 0.14f else 0.07f) else softBg)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                            if (title.isNotBlank()) {
                                Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
                            }
                            if (body.isNotBlank()) {
                                Text(body, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.bodySmall.lineHeight)
                            }
                        }
                    }
                }

                "Badge" -> {
                    val label = program.asStr(args.getOrNull(0))
                    val highlight = program.asBool(args.getOrNull(1), false)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (highlight) accentColor.copy(alpha = if (darkTheme) 0.22f else 0.11f) else softBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = if (highlight) accentColor else textColor)
                    }
                }

                "Badges" -> {
                    val items = program.asList(args.getOrNull(0))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items.forEach { OpenUiNode(program, it, textColor, accentColor, darkTheme, onAction, depth + 1) }
                    }
                }

                "Button" -> {
                    val label = program.asStr(args.getOrNull(0))
                    val actionPrompt = program.asAction(args.getOrNull(1))
                    val primary = program.asBool(args.getOrNull(2), false)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (primary) accentColor else softBg)
                            .border(0.6.dp, if (primary) Color.Transparent else border, RoundedCornerShape(999.dp))
                            .clickable(enabled = onAction != null && actionPrompt != null) {
                                actionPrompt?.let { onAction?.invoke(it) }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (primary) Color.White else textColor,
                        )
                    }
                }

                "Buttons" -> {
                    val items = program.asList(args.getOrNull(0))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items.forEach { OpenUiNode(program, it, textColor, accentColor, darkTheme, onAction, depth + 1) }
                    }
                }

                "Tabs" -> OpenUiTabs(program, program.asList(args.getOrNull(0)), textColor, subInk, accentColor, softBg, darkTheme, onAction, depth)
                "Accordion" -> OpenUiAccordion(program, program.asList(args.getOrNull(0)), cardBg, border, textColor, subInk)
                "Carousel" -> OpenUiCarousel(program, program.asList(args.getOrNull(0)), textColor, accentColor, darkTheme, onAction, depth)
                "StatGrid" -> OpenUiStatGrid(program, program.asList(args.getOrNull(0)), softBg, border, textColor, subInk, accentColor)
                "ProgressRing" -> OpenUiProgressRing(
                    label = program.asStr(args.getOrNull(0)),
                    percent = program.asNum(args.getOrNull(1), 0.0).toFloat().coerceIn(0f, 100f),
                    subtitle = program.asStr(args.getOrNull(2)),
                    cardBg = cardBg,
                    softBg = softBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                    accentColor = accentColor,
                )
                "BarChart" -> OpenUiBarChart(
                    title = program.asStr(args.getOrNull(0)),
                    labels = program.asList(args.getOrNull(1)).map { program.asStr(it) },
                    values = program.asList(args.getOrNull(2)).map { program.asNum(it).toFloat() },
                    unit = program.asStr(args.getOrNull(3)),
                    cardBg = cardBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                )
                "LineChart" -> OpenUiLineChart(
                    title = program.asStr(args.getOrNull(0)),
                    labels = program.asList(args.getOrNull(1)).map { program.asStr(it) },
                    values = program.asList(args.getOrNull(2)).map { program.asNum(it).toFloat() },
                    unit = program.asStr(args.getOrNull(3)),
                    cardBg = cardBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                    accentColor = accentColor,
                )
                "DonutChart", "PieChart" -> OpenUiDonutChart(
                    title = program.asStr(args.getOrNull(0)),
                    items = program.asList(args.getOrNull(1)).mapNotNull { item ->
                        val c = program.resolve(item) as? OpenUiExpr.Call ?: return@mapNotNull null
                        program.asStr(c.args.getOrNull(0)) to program.asNum(c.args.getOrNull(1)).toFloat()
                    },
                    cardBg = cardBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                )
                "Timeline" -> OpenUiTimeline(program, program.asStr(args.getOrNull(0)), program.asList(args.getOrNull(1)), cardBg, border, textColor, subInk, accentColor)
                "SliderCalc" -> OpenUiSliderCalc(
                    title = program.asStr(args.getOrNull(0)),
                    label = program.asStr(args.getOrNull(1)),
                    min = program.asNum(args.getOrNull(2), 0.0).toFloat(),
                    max = program.asNum(args.getOrNull(3), 100.0).toFloat(),
                    initial = program.asNum(args.getOrNull(4), 50.0).toFloat(),
                    unit = program.asStr(args.getOrNull(5)),
                    note = program.asStr(args.getOrNull(6)),
                    cardBg = cardBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                    accentColor = accentColor,
                )
                "Steps" -> OpenUiSteps(program, program.asStr(args.getOrNull(0)), program.asList(args.getOrNull(1)), cardBg, softBg, border, textColor, subInk, accentColor)
                "Table" -> OpenUiTable(
                    title = program.asStr(args.getOrNull(0)),
                    headers = program.asList(args.getOrNull(1)).map { program.asStr(it) },
                    rows = program.asList(args.getOrNull(2)).map { row -> program.asList(row).map { program.asStr(it) } },
                    cardBg = cardBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                )
                "SegmentedCompare" -> OpenUiSegmentedCompare(
                    title = program.asStr(args.getOrNull(0)),
                    leftLabel = program.asStr(args.getOrNull(1), "方案 A"),
                    leftBody = program.asStr(args.getOrNull(2)),
                    rightLabel = program.asStr(args.getOrNull(3), "方案 B"),
                    rightBody = program.asStr(args.getOrNull(4)),
                    cardBg = cardBg,
                    softBg = softBg,
                    border = border,
                    textColor = textColor,
                    subInk = subInk,
                )
                else -> Unit
            }
        }
        else -> Unit
    }
}

@Composable
private fun OpenUiTabs(
    program: OpenUiProgram,
    items: List<OpenUiExpr>,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    softBg: Color,
    darkTheme: Boolean,
    onAction: ((String) -> Unit)?,
    depth: Int,
) {
    val tabs = items.mapNotNull { expr ->
        val call = program.resolve(expr) as? OpenUiExpr.Call ?: return@mapNotNull null
        program.asStr(call.args.getOrNull(0)) to call.args.getOrNull(1)
    }
    if (tabs.isEmpty()) return
    var selected by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(softBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            tabs.forEachIndexed { idx, (label, _) ->
                val active = idx == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) (if (darkTheme) Color(0xFF141416) else Color.White) else Color.Transparent)
                        .clickable { selected = idx }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) textColor else subInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        AnimatedContent(targetState = selected, label = "openui-tab") { idx ->
            val contentExpr = tabs.getOrNull(idx)?.second
            if (contentExpr != null) {
                OpenUiNode(program, contentExpr, textColor, accentColor, darkTheme, onAction, depth + 1)
            }
        }
    }
}

@Composable
private fun OpenUiAccordion(
    program: OpenUiProgram,
    items: List<OpenUiExpr>,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
) {
    val rows = items.mapNotNull { expr ->
        val call = program.resolve(expr) as? OpenUiExpr.Call ?: return@mapNotNull null
        program.asStr(call.args.getOrNull(0)) to program.asStr(call.args.getOrNull(1))
    }
    if (rows.isEmpty()) return
    val openState = remember(rows.size) { mutableStateListOf<Boolean>().apply { repeat(rows.size) { add(it == 0) } } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp)),
    ) {
        rows.forEachIndexed { idx, (title, body) ->
            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = border)
            val isOpen = openState.getOrElse(idx) { false }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (idx < openState.size) openState[idx] = !isOpen }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))
                    Text(if (isOpen) "收起" else "展开", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk)
                }
                AnimatedVisibility(visible = isOpen) {
                    Text(
                        text = body,
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = subInk,
                        lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenUiCarousel(
    program: OpenUiProgram,
    items: List<OpenUiExpr>,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    onAction: ((String) -> Unit)?,
    depth: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item ->
            Box(modifier = Modifier.width(220.dp)) {
                OpenUiNode(program, item, textColor, accentColor, darkTheme, onAction, depth + 1)
            }
        }
    }
}

@Composable
private fun OpenUiStatGrid(
    program: OpenUiProgram,
    items: List<OpenUiExpr>,
    softBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
    val stats = items.mapNotNull { expr ->
        val c = program.resolve(expr) as? OpenUiExpr.Call ?: return@mapNotNull null
        Triple(program.asStr(c.args.getOrNull(0)), program.asStr(c.args.getOrNull(1)), program.asStr(c.args.getOrNull(2)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (label, value, delta) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(softBg)
                            .border(0.6.dp, border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(value, fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = textColor)
                        if (delta.isNotBlank()) {
                            Text(delta, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = accentColor)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OpenUiProgressRing(
    label: String,
    percent: Float,
    subtitle: String,
    cardBg: Color,
    softBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(62.dp)) {
                val stroke = 7.dp.toPx()
                drawArc(
                    color = softBg,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke),
                )
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = (percent / 100f) * 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Text("${percent.roundToInt()}%", fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Bold, color = textColor)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(label, fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.labelSmall.lineHeight)
            }
        }
    }
}

@Composable
private fun OpenUiBarChart(
    title: String,
    labels: List<String>,
    values: List<Float>,
    unit: String,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    if (values.isEmpty()) return
    val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val neutralBar = if (darkTheme) Color(0xFF475569) else Color(0xFFD1D5DB)
    val peakIdx = values.indexOfFirst { it == maxVal }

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
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
        ) {
            val count = values.size
            val slotW = size.width / count
            val barW = (slotW * 0.56f).coerceAtMost(32.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = ((v / maxVal) * (size.height - 8.dp.toPx())).coerceAtLeast(4.dp.toPx())
                val x = i * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = if (i == peakIdx) accentColor else neutralBar,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            values.forEachIndexed { i, v ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${if (v % 1f == 0f) v.toInt() else String.format("%.1f", v)}$unit",
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = if (i == peakIdx) accentColor else textColor,
                    )
                    Text(
                        text = labels.getOrElse(i) { "" },
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color = subInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenUiLineChart(
    title: String,
    labels: List<String>,
    values: List<Float>,
    unit: String,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
    if (values.size < 2) return
    val minVal = values.minOrNull() ?: 0f
    val maxVal = values.maxOrNull() ?: 1f
    val span = (maxVal - minVal).coerceAtLeast(1f)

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
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))
                Text("${values.last().roundToInt()}$unit", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = accentColor)
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val padY = 12.dp.toPx()
            val usableH = size.height - padY * 2
            val stepX = size.width / (values.size - 1)
            val pts = values.mapIndexed { i, v ->
                val y = padY + usableH * (1f - (v - minVal) / span)
                Offset(i * stepX, y)
            }
            val fillPath = Path().apply {
                moveTo(pts.first().x, size.height)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, size.height)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.22f), Color.Transparent)),
            )
            val linePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
            }
            drawPath(linePath, color = accentColor, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
            pts.forEach { p ->
                drawCircle(cardBg, radius = 5.dp.toPx(), center = p)
                drawCircle(accentColor, radius = 3.2.dp.toPx(), center = p)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { label ->
                Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, maxLines = 1)
            }
        }
    }
}

@Composable
private fun OpenUiDonutChart(
    title: String,
    items: List<Pair<String, Float>>,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
    darkTheme: Boolean,
) {
    if (items.isEmpty()) return
    val total = items.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1f)
    // Dual-tone palette: accent blue + clean neutral slate ramp
    val palette = listOf(
        accentColor,
        if (darkTheme) Color(0xFF94A3B8) else Color(0xFF374151),
        if (darkTheme) Color(0xFF64748B) else Color(0xFF9CA3AF),
        if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFD1D5DB),
        accentColor.copy(alpha = 0.45f),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(92.dp)) {
                    val stroke = 14.dp.toPx()
                    var start = -90f
                    items.forEachIndexed { idx, (_, v) ->
                        val sweep = (v / total) * 360f
                        drawArc(
                            color = palette[idx % palette.size],
                            startAngle = start,
                            sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                            useCenter = false,
                            style = Stroke(width = stroke),
                        )
                        start += sweep
                    }
                }
                Text("${total.roundToInt()}", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = textColor)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                items.forEachIndexed { idx, (label, v) ->
                    val pct = ((v / total) * 100f).roundToInt()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(palette[idx % palette.size]),
                        )
                        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = textColor, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$pct%", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = subInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenUiTimeline(
    program: OpenUiProgram,
    title: String,
    items: List<OpenUiExpr>,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
    val entries = items.mapNotNull { expr ->
        val c = program.resolve(expr) as? OpenUiExpr.Call ?: return@mapNotNull null
        Triple(program.asStr(c.args.getOrNull(0)), program.asStr(c.args.getOrNull(1)), program.asStr(c.args.getOrNull(2)))
    }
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
        entries.forEachIndexed { idx, (time, heading, detail) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (idx == 0) accentColor else subInk.copy(alpha = 0.6f)),
                    )
                    if (idx < entries.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .height(34.dp)
                                .background(border),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (time.isNotBlank()) {
                            Text(time, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = if (idx == 0) accentColor else subInk)
                        }
                        Text(heading, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
                    }
                    if (detail.isNotBlank()) {
                        Text(detail, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.labelSmall.lineHeight)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenUiSliderCalc(
    title: String,
    label: String,
    min: Float,
    max: Float,
    initial: Float,
    unit: String,
    note: String,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
    val safeMax = if (max <= min) min + 100f else max
    var value by remember { mutableFloatStateOf(initial.coerceIn(min, safeMax)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = textColor)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = subInk, modifier = Modifier.weight(1f))
            Text("${value.roundToInt()}$unit", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.Bold, color = accentColor)
        }
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = min..safeMax,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = border,
            ),
        )
        if (note.isNotBlank()) {
            Text(note, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = subInk, lineHeight = MaterialTheme.typography.labelSmall.lineHeight)
        }
    }
}

@Composable
private fun OpenUiSteps(
    program: OpenUiProgram,
    title: String,
    items: List<OpenUiExpr>,
    cardBg: Color,
    softBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
    accentColor: Color,
) {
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
        items.forEachIndexed { idx, item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (idx == 0) accentColor else softBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${idx + 1}", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold, color = if (idx == 0) Color.White else textColor)
                }
                Text(
                    text = program.asStr(item),
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = textColor,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun OpenUiTable(
    title: String,
    headers: List<String>,
    rows: List<List<String>>,
    cardBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
) {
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
        if (headers.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                headers.forEachIndexed { c, h ->
                    Text(
                        text = h,
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk,
                        textAlign = if (c == 0) TextAlign.Start else if (c == headers.lastIndex) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = border)
        }
        rows.forEachIndexed { r, row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                row.forEachIndexed { c, cell ->
                    Text(
                        text = cell,
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        color = textColor,
                        textAlign = if (c == 0) TextAlign.Start else if (c == row.lastIndex) TextAlign.End else TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (r < rows.lastIndex) HorizontalDivider(thickness = 0.4.dp, color = border)
        }
    }
}

@Composable
private fun OpenUiSegmentedCompare(
    title: String,
    leftLabel: String,
    leftBody: String,
    rightLabel: String,
    rightBody: String,
    cardBg: Color,
    softBg: Color,
    border: Color,
    textColor: Color,
    subInk: Color,
) {
    var pick by remember { mutableIntStateOf(0) }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(softBg)
                .padding(3.dp),
        ) {
            listOf(leftLabel, rightLabel).forEachIndexed { idx, label ->
                val active = idx == pick
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) cardBg else Color.Transparent)
                        .clickable { pick = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, color = if (active) textColor else subInk)
                }
            }
        }
        AnimatedContent(targetState = pick, label = "openui-seg") { idx ->
            Text(
                text = if (idx == 0) leftBody else rightBody,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                color = textColor,
                lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
            )
        }
    }
}
