package com.classagent.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class BulletItem(val text: String) : MdBlock
    data class NumberedItem(val number: String, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class UiComponent(val json: String, val isClosed: Boolean) : MdBlock
    data class OpenUiComponent(val source: String, val isClosed: Boolean) : MdBlock
    data class DisplayMath(val latex: String) : MdBlock
    data class MarkdownTable(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

private val NUMBERED_RE = Regex("""^(\d+)\.\s+(.*)$""")
private val HEADING_RE = Regex("""^(#{1,3})\s+(.*)$""")
private val BULLET_RE = Regex("""^[-*•]\s+(.*)$""")
private val DIVIDER_RE = Regex("""^-{3,}$|^\*{3,}$|^_{3,}$""")
private val TABLE_SEP_RE = Regex("""^\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)+\|?$""")

private fun isTableRowLine(line: String): Boolean {
    val t = line.trim()
    return t.startsWith("|") && t.endsWith("|") && t.count { it == '|' } >= 3
}

private fun splitTableCells(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

@Composable
private fun StyledMarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    darkTheme: Boolean,
    textColor: Color,
    accentColor: Color,
    fontSize: TextUnit,
) {
    val cardBg = if (darkTheme) Color(0xFF0F172A) else Color.White
    val headerBg = if (darkTheme) Color(0xFF1E293B) else Color(0xFFF3F4F6)
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val colWidth = if (colCount <= 2) 150.dp else if (colCount == 3) 120.dp else 112.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(0.7.dp, border, RoundedCornerShape(14.dp))
            .horizontalScroll(rememberScrollState()),
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(headerBg)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (c in 0 until colCount) {
                    val cellText = headers.getOrElse(c) { "" }
                    Box(
                        modifier = Modifier
                            .width(colWidth)
                            .padding(horizontal = 10.dp),
                    ) {
                        Text(
                            text = formatMathText(cellText.replace("**", ""), textColor, FontWeight.SemiBold, autoDetectMath = true),
                            color = textColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = (fontSize.value + 5f).sp,
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = border)

            // Body rows
            rows.forEachIndexed { rIdx, row ->
                Row(
                    modifier = Modifier.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (c in 0 until colCount) {
                        val cellText = row.getOrElse(c) { "" }
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .padding(horizontal = 10.dp),
                        ) {
                            RichMathParagraphText(
                                text = cellText,
                                annotatedFallback = buildInlineAnnotated(
                                    text = cellText,
                                    appendCursor = false,
                                    textColor = textColor,
                                    accentColor = accentColor,
                                    inlineCodeBg = if (darkTheme) Color(0xFF334155) else Color(0xFFE2E8F0),
                                ),
                                textColor = textColor,
                                fontSize = fontSize,
                                lineHeight = (fontSize.value + 5f).sp,
                            )
                        }
                    }
                }
                if (rIdx < rows.lastIndex) {
                    HorizontalDivider(thickness = 0.4.dp, color = border)
                }
            }
        }
    }
}
private val CODE_KEYWORDS = setOf(
    "def", "return", "if", "else", "elif", "for", "in", "while", "break", "continue",
    "import", "from", "as", "class", "try", "except", "finally", "with", "lambda",
    "pass", "raise", "and", "or", "not", "is", "True", "False", "None", "print",
    "fun", "val", "var", "const", "let", "function", "int", "float", "str", "list", "dict",
)

/**
 * Lightweight, streaming-safe Markdown renderer for Agent chat bubbles & quiz prompts.
 * Handles headings, bold (**text**), inline code (`code`), bullet & numbered lists
 * with hanging indents, and ChatGPT-style code blocks with language header, copy button,
 * and syntax highlighting.
 */
@Composable
fun MarkdownText(
    markdown: String,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 22.sp,
    onUiNodeClick: ((String) -> Unit)? = null,
) {
    val hasCursor = markdown.endsWith("▍")
    val cleanInput = if (hasCursor) markdown.removeSuffix("▍") else markdown
    val blocks = parseMarkdownBlocks(cleanInput)
    val inlineCodeBg = if (darkTheme) Color(0xFF334155) else Color(0xFFE2E8F0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            val appendCursor = hasCursor && index == blocks.lastIndex
            when (block) {
                is MdBlock.Heading -> {
                    val hSize = when (block.level) {
                        1 -> 16.sp
                        2 -> 15.sp
                        else -> 14.5.sp
                    }
                    Text(
                        text = buildInlineAnnotated(block.text, appendCursor, textColor, accentColor, inlineCodeBg, FontWeight.SemiBold),
                        color = textColor,
                        fontSize = hSize,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = lineHeight,
                    )
                }

                is MdBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            color = textColor.copy(alpha = 0.65f),
                            fontSize = fontSize,
                            fontWeight = FontWeight.Bold,
                            lineHeight = lineHeight,
                        )
                        Spacer(Modifier.width(8.dp))
                        RichMathParagraphText(
                            text = block.text,
                            annotatedFallback = buildInlineAnnotated(block.text, appendCursor, textColor, accentColor, inlineCodeBg),
                            textColor = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MdBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.number}.",
                            color = textColor.copy(alpha = 0.75f),
                            fontSize = fontSize,
                            fontWeight = FontWeight.Medium,
                            lineHeight = lineHeight,
                        )
                        Spacer(Modifier.width(6.dp))
                        RichMathParagraphText(
                            text = block.text,
                            annotatedFallback = buildInlineAnnotated(block.text, appendCursor, textColor, accentColor, inlineCodeBg),
                            textColor = textColor,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MdBlock.CodeBlock -> {
                    StyledCodeBlockCard(
                        language = block.language,
                        code = if (appendCursor) "${block.code}▍" else block.code,
                        rawCodeToCopy = block.code,
                        darkTheme = darkTheme,
                        textColor = textColor,
                        accentColor = accentColor,
                    )
                }

                is MdBlock.UiComponent -> {
                    IntelligentUiBlockView(
                        jsonText = block.json,
                        textColor = textColor,
                        accentColor = accentColor,
                        darkTheme = darkTheme,
                        isStreamingUnclosed = !block.isClosed,
                        onNodeClick = onUiNodeClick,
                    )
                }

                is MdBlock.OpenUiComponent -> {
                    OpenUiBlockView(
                        source = block.source,
                        textColor = textColor,
                        accentColor = accentColor,
                        darkTheme = darkTheme,
                        isStreamingUnclosed = !block.isClosed,
                        onAction = onUiNodeClick,
                    )
                }

                is MdBlock.DisplayMath -> {
                    DisplayMathBlockView(
                        latex = block.latex,
                        textColor = textColor,
                        fontSize = (fontSize.value + 1.5f).sp,
                    )
                }

                is MdBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = if (darkTheme) Color.White.copy(alpha = 0.10f) else Color(0xFFE5E7EB),
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }

                is MdBlock.MarkdownTable -> {
                    StyledMarkdownTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        darkTheme = darkTheme,
                        textColor = textColor,
                        accentColor = accentColor,
                        fontSize = (fontSize.value - 1f).sp,
                    )
                }

                is MdBlock.Paragraph -> {
                    RichMathParagraphText(
                        text = block.text,
                        annotatedFallback = buildInlineAnnotated(block.text, appendCursor, textColor, accentColor, inlineCodeBg),
                        textColor = textColor,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                    )
                }
            }
        }
        if (blocks.isEmpty() && hasCursor) {
            Text(
                text = "▍",
                color = textColor,
                fontSize = fontSize,
                lineHeight = lineHeight,
            )
        }

        // Safety net driven by unit-tested QuizReplyClassifier (single source of truth):
        if (!hasCursor && onUiNodeClick != null) {
            val uiMode = remember(cleanInput) { QuizReplyClassifier.classify(cleanInput) }
            val hasPlainOptions = uiMode == QuizReplyUiMode.CHOICE_ONLY || uiMode == QuizReplyUiMode.BOTH
            val hasProofOrCalc = uiMode == QuizReplyUiMode.TEXTBOX_ONLY || uiMode == QuizReplyUiMode.BOTH

            if (hasPlainOptions) {
                var pickedOpt by remember(cleanInput.hashCode()) { mutableStateOf<String?>(null) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("快选：", fontSize = 12.sp, color = textColor.copy(alpha = 0.6f))
                    listOf("A", "B", "C", "D").forEach { key ->
                        val active = pickedOpt == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) accentColor
                                    else if (darkTheme) Color(0xFF334155) else Color(0xFFF3F4F6),
                                )
                                .clickable {
                                    pickedOpt = key
                                    onUiNodeClick("我选 $key")
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = key,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else textColor,
                            )
                        }
                    }
                }
            }

            if (hasProofOrCalc) {
                var draftAnswer by remember(cleanInput.hashCode()) { mutableStateOf("") }
                val boxBg = if (darkTheme) Color(0xFF0F172A) else Color(0xFFF8FAFC)
                val border = if (darkTheme) Color.White.copy(alpha = 0.10f) else Color(0xFFE5E7EB)
                val subInk = if (darkTheme) Color(0xFF94A3B8) else Color(0xFF6B7280)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(boxBg)
                        .border(0.7.dp, border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "作答 / 证明输入框",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                    ) {
                        if (draftAnswer.isEmpty()) {
                            Text(
                                text = "写下计算步骤、答案或证明思路……",
                                fontSize = 13.sp,
                                color = subInk.copy(alpha = 0.72f),
                            )
                        }
                        BasicTextField(
                            value = draftAnswer,
                            onValueChange = { draftAnswer = it },
                            textStyle = TextStyle(color = textColor, fontSize = 13.5.sp, lineHeight = 19.sp),
                            cursorBrush = SolidColor(accentColor),
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        val ready = draftAnswer.isNotBlank()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (ready) accentColor
                                    else if (darkTheme) Color(0xFF334155) else Color(0xFFE5E7EB),
                                )
                                .clickable(enabled = ready) {
                                    onUiNodeClick("我的解题/证明过程如下，请帮我批改：\n${draftAnswer.trim()}")
                                    draftAnswer = ""
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "提交给小研批改",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ready) Color.White else subInk,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyledCodeBlockCard(
    language: String,
    code: String,
    rawCodeToCopy: String,
    darkTheme: Boolean,
    textColor: Color,
    accentColor: Color,
) {
    val context = LocalContext.current
    val cardBg = if (darkTheme) Color(0xFF0F172A) else Color(0xFFF3F4F6)
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val headerInk = if (darkTheme) Color(0xFFCBD5E1) else Color(0xFF4B5563)
    val displayLang = when (language.lowercase()) {
        "py", "python" -> "Python"
        "kt", "kotlin" -> "Kotlin"
        "js", "javascript" -> "JavaScript"
        "ts", "typescript" -> "TypeScript"
        "sql" -> "SQL"
        "c", "cpp", "c++" -> language.uppercase()
        "" -> "Code"
        else -> language.replaceFirstChar { it.uppercase() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(0.6.dp, border, RoundedCornerShape(14.dp)),
    ) {
        // Header bar matching ChatGPT clean code card: </> Python ... Copy
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TablerIcons.Code,
                contentDescription = null,
                tint = headerInk,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = displayLang,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = headerInk,
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("code", rawCodeToCopy))
                        Toast.makeText(context, "已复制代码", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = TablerIcons.Copy,
                    contentDescription = "复制代码",
                    tint = headerInk,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "复制",
                    fontSize = 11.5.sp,
                    color = headerInk,
                )
            }
        }

        val codeScrollState = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(codeScrollState)
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp),
            ) {
                Text(
                    text = highlightCode(code, textColor, accentColor, darkTheme),
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 19.sp,
                )
            }
            if (codeScrollState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                0.86f to Color.Transparent,
                                1.0f to cardBg,
                            ),
                        ),
                )
            }
        }
    }
}

private fun highlightCode(
    code: String,
    textColor: Color,
    accentColor: Color,
    darkTheme: Boolean,
): AnnotatedString = buildAnnotatedString {
    val keywordColor = if (darkTheme) Color(0xFF93C5FD) else accentColor
    val commentColor = if (darkTheme) Color(0xFF64748B) else Color(0xFF9CA3AF)
    val stringColor = if (darkTheme) Color(0xFFCBD5E1) else Color(0xFF334155)
    val numberColor = if (darkTheme) Color(0xFFBFDBFE) else Color(0xFF1D4ED8)

    var i = 0
    val n = code.length
    while (i < n) {
        val c = code[i]
        // Single-line comment (# or //)
        if (c == '#' || (c == '/' && i + 1 < n && code[i + 1] == '/')) {
            val end = code.indexOf('\n', startIndex = i).let { if (it == -1) n else it }
            pushStyle(SpanStyle(color = commentColor))
            append(code.substring(i, end))
            pop()
            i = end
            continue
        }
        // String literal ('...' or "...")
        if (c == '\'' || c == '"') {
            var end = i + 1
            while (end < n && code[end] != c) {
                if (code[end] == '\\' && end + 1 < n) end += 2 else end += 1
            }
            if (end < n) end += 1
            pushStyle(SpanStyle(color = stringColor, fontWeight = FontWeight.Medium))
            append(code.substring(i, end))
            pop()
            i = end
            continue
        }
        // Number literal
        if (c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit())) {
            var end = i + 1
            while (end < n && (code[end].isDigit() || code[end] == '.')) end += 1
            pushStyle(SpanStyle(color = numberColor))
            append(code.substring(i, end))
            pop()
            i = end
            continue
        }
        // Identifier / keyword
        if (c.isLetter() || c == '_') {
            var end = i + 1
            while (end < n && (code[end].isLetterOrDigit() || code[end] == '_')) end += 1
            val word = code.substring(i, end)
            if (word in CODE_KEYWORDS) {
                pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold))
                append(word)
                pop()
            } else {
                pushStyle(SpanStyle(color = textColor))
                append(word)
                pop()
            }
            i = end
            continue
        }
        pushStyle(SpanStyle(color = textColor))
        append(c)
        pop()
        i += 1
    }
}

private fun parseMarkdownBlocks(input: String): List<MdBlock> {
    val lines = input.replace("\r\n", "\n").split("\n")
    val result = mutableListOf<MdBlock>()
    val paragraphBuf = mutableListOf<String>()
    var inCodeBlock = false
    var currentLang = ""
    val codeBuf = mutableListOf<String>()
    var inMathBlock = false
    val mathBuf = mutableListOf<String>()
    var skipUntil = -1

    fun flushParagraph() {
        if (paragraphBuf.isNotEmpty()) {
            result.add(MdBlock.Paragraph(paragraphBuf.joinToString("\n")))
            paragraphBuf.clear()
        }
    }

    for (idxLine in lines.indices) {
        if (idxLine < skipUntil) continue
        val rawLine = lines[idxLine]
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            if (inCodeBlock) {
                val langLower = currentLang.lowercase()
                if (langLower == "ui") {
                    result.add(MdBlock.UiComponent(codeBuf.joinToString("\n"), isClosed = true))
                } else if (langLower == "openui") {
                    result.add(MdBlock.OpenUiComponent(codeBuf.joinToString("\n"), isClosed = true))
                } else {
                    result.add(MdBlock.CodeBlock(currentLang, codeBuf.joinToString("\n")))
                }
                codeBuf.clear()
                currentLang = ""
                inCodeBlock = false
            } else {
                flushParagraph()
                currentLang = trimmed.removePrefix("```").trim()
                inCodeBlock = true
            }
            continue
        }
        if (inCodeBlock) {
            codeBuf.add(rawLine)
            continue
        }
        // Display math blocks: $$ ... $$ or \[ ... \] (single-line or multi-line)
        if (!inMathBlock && (trimmed.startsWith("$$") || trimmed.startsWith("\\["))) {
            flushParagraph()
            val openDelim = if (trimmed.startsWith("$$")) "$$" else "\\["
            val closeDelim = if (openDelim == "$$") "$$" else "\\]"
            val rest = trimmed.removePrefix(openDelim)
            if (rest.endsWith(closeDelim) && rest.length >= closeDelim.length) {
                val inner = rest.removeSuffix(closeDelim).trim()
                if (inner.isNotEmpty()) result.add(MdBlock.DisplayMath(inner))
            } else {
                inMathBlock = true
                if (rest.isNotBlank()) mathBuf.add(rest)
            }
            continue
        }
        if (inMathBlock) {
            val closeDelim = if (trimmed.endsWith("$$")) "$$" else if (trimmed.endsWith("\\]")) "\\]" else null
            if (closeDelim != null) {
                val inner = trimmed.removeSuffix(closeDelim).trim()
                if (inner.isNotEmpty()) mathBuf.add(inner)
                result.add(MdBlock.DisplayMath(mathBuf.joinToString(" ")))
                mathBuf.clear()
                inMathBlock = false
            } else {
                mathBuf.add(trimmed)
            }
            continue
        }
        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }
        if (DIVIDER_RE.matches(trimmed)) {
            flushParagraph()
            result.add(MdBlock.Divider)
            continue
        }
        // Standard GFM Markdown table: header row + `|---|---|` separator + body rows
        if (isTableRowLine(trimmed) && idxLine + 1 < lines.size && TABLE_SEP_RE.matches(lines[idxLine + 1].trim())) {
            flushParagraph()
            val headers = splitTableCells(trimmed)
            val rows = mutableListOf<List<String>>()
            var r = idxLine + 2
            while (r < lines.size && isTableRowLine(lines[r])) {
                rows.add(splitTableCells(lines[r]))
                r++
            }
            result.add(MdBlock.MarkdownTable(headers, rows))
            skipUntil = r
            continue
        }
        HEADING_RE.matchEntire(trimmed)?.let { m ->
            flushParagraph()
            result.add(MdBlock.Heading(m.groupValues[1].length, m.groupValues[2]))
            continue
        }
        BULLET_RE.matchEntire(trimmed)?.let { m ->
            flushParagraph()
            result.add(MdBlock.BulletItem(m.groupValues[1]))
            continue
        }
        NUMBERED_RE.matchEntire(trimmed)?.let { m ->
            flushParagraph()
            result.add(MdBlock.NumberedItem(m.groupValues[1], m.groupValues[2]))
            continue
        }
        paragraphBuf.add(rawLine.trimEnd())
    }

    if (inCodeBlock) {
        val langLower = currentLang.lowercase()
        if (langLower == "ui") {
            result.add(MdBlock.UiComponent(codeBuf.joinToString("\n"), isClosed = false))
        } else if (langLower == "openui") {
            result.add(MdBlock.OpenUiComponent(codeBuf.joinToString("\n"), isClosed = false))
        } else if (codeBuf.isNotEmpty()) {
            result.add(MdBlock.CodeBlock(currentLang, codeBuf.joinToString("\n")))
        }
    } else if (inMathBlock && mathBuf.isNotEmpty()) {
        result.add(MdBlock.DisplayMath(mathBuf.joinToString(" ")))
    } else {
        flushParagraph()
    }
    return result
}

private fun buildInlineAnnotated(
    text: String,
    appendCursor: Boolean,
    textColor: Color,
    accentColor: Color,
    inlineCodeBg: Color,
    baseWeight: FontWeight = FontWeight.Normal,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    val plainBuf = StringBuilder()

    fun flushPlain() {
        if (plainBuf.isNotEmpty()) {
            append(formatMathText(plainBuf.toString(), textColor, baseWeight, autoDetectMath = true))
            plainBuf.clear()
        }
    }

    while (i < n) {
        // Bold **...** (also cleanly handles unclosed ** during streaming)
        if (i + 1 < n && text[i] == '*' && text[i + 1] == '*') {
            flushPlain()
            val end = text.indexOf("**", startIndex = i + 2)
            if (end != -1) {
                val content = text.substring(i + 2, end)
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = textColor))
                append(formatMathText(content, textColor, FontWeight.SemiBold, autoDetectMath = true))
                pop()
                i = end + 2
                continue
            } else {
                pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = textColor))
                append(formatMathText(text.substring(i + 2), textColor, FontWeight.SemiBold, autoDetectMath = true))
                pop()
                break
            }
        }
        // Inline code `...`
        if (text[i] == '`') {
            val end = text.indexOf('`', startIndex = i + 1)
            if (end != -1) {
                flushPlain()
                val content = text.substring(i + 1, end)
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = inlineCodeBg,
                        fontSize = 13.sp,
                        color = accentColor,
                    ),
                )
                append(" $content ")
                pop()
                i = end + 1
                continue
            }
        }
        plainBuf.append(text[i])
        i += 1
    }
    flushPlain()
    if (appendCursor) {
        append("▍")
    }
}
