package com.classagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

private val LATEX_COMMANDS = listOf(
    "\\Leftrightarrow" to "⇔",
    "\\leftrightarrow" to "↔",
    "\\Rightarrow" to "⇒",
    "\\rightarrow" to "→",
    "\\Leftarrow" to "⇐",
    "\\leftarrow" to "←",
    "\\mapsto" to "↦",
    "\\to" to "→",
    "\\leq" to "≤",
    "\\le" to "≤",
    "\\geq" to "≥",
    "\\ge" to "≥",
    "\\neq" to "≠",
    "\\ne" to "≠",
    "\\approx" to "≈",
    "\\equiv" to "≡",
    "\\notin" to "∉",
    "\\in" to "∈",
    "\\subseteq" to "⊆",
    "\\subset" to "⊂",
    "\\cup" to "∪",
    "\\cap" to "∩",
    "\\forall" to "∀",
    "\\exists" to "∃",
    "\\infty" to "∞",
    "\\partial" to "∂",
    "\\nabla" to "∇",
    "\\cdots" to "⋯",
    "\\ldots" to "…",
    "\\cdot" to "·",
    "\\times" to "×",
    "\\div" to "÷",
    "\\pm" to "±",
    "\\mp" to "∓",
    "\\sum" to "∑",
    "\\prod" to "∏",
    "\\int" to "∫",
    "\\alpha" to "α",
    "\\beta" to "β",
    "\\gamma" to "γ",
    "\\delta" to "δ",
    "\\epsilon" to "ε",
    "\\varepsilon" to "ε",
    "\\zeta" to "ζ",
    "\\eta" to "η",
    "\\theta" to "θ",
    "\\lambda" to "λ",
    "\\mu" to "μ",
    "\\nu" to "ν",
    "\\xi" to "ξ",
    "\\pi" to "π",
    "\\rho" to "ρ",
    "\\sigma" to "σ",
    "\\tau" to "τ",
    "\\phi" to "φ",
    "\\varphi" to "φ",
    "\\omega" to "ω",
    "\\Delta" to "Δ",
    "\\Gamma" to "Γ",
    "\\Theta" to "Θ",
    "\\Lambda" to "Λ",
    "\\Sigma" to "Σ",
    "\\Phi" to "Φ",
    "\\Omega" to "Ω",
    "\\left" to "",
    "\\right" to "",
    "\\quad" to "  ",
    "\\;" to " ",
    "\\," to " ",
)

private val UNICODE_SUB_MAP = mapOf(
    '₀' to '0', '₁' to '1', '₂' to '2', '₃' to '3', '₄' to '4',
    '₅' to '5', '₆' to '6', '₇' to '7', '₈' to '8', '₉' to '9',
    'ₙ' to 'n', 'ᵢ' to 'i', 'ⱼ' to 'j', 'ₖ' to 'k',
)

private val UNICODE_SUP_MAP = mapOf(
    '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
    '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
    'ⁿ' to 'n', '⁺' to '+', '⁻' to '-',
)

private val ROMAN_MATH_WORDS = setOf(
    "log", "ln", "lg", "sin", "cos", "tan", "cot", "lim", "max", "min", "exp", "mod",
)

// Auto-detects plain math snippets when the LLM omits $...$ delimiters (common in QuizCard & list items)
private val AUTO_MATH_RE = Regex(
    """(?<![A-Za-z0-9_])(O\([^)]+\)|e\^\{[^}]+\}|e\^[A-Za-z0-9_+\-]+|[A-Za-z]\^\{[^}]+\}|\([a-zA-Z0-9+\-]+,\s*[fghFGH]'?\([^)]+\)\)|[fghFGHφΦ](?:'+|′+)?\([^)]+\)(?:\s*[=<>≤≥≠]\s*(?:\|[^|]+\||(?:sin|cos|tan|log|ln)\s+[A-Za-z0-9_]+|(?:[A-Za-z0-9_₀-₉⁰-⁹ⁿ+\-*/^'′]|\{[^}]+\})+))?|[xyzabnk](?:\s*[=<>≤≥≠]\s*[A-Za-z0-9_₀-₉⁰-⁹ⁿ+\-]+)|\[(?:[-−]?\d+|[a-z]),\s*(?:[-−]?\d+|[a-z])\]|\((?:[-−]?\d+|[a-z]),\s*(?:[-−]?\d+|[a-z])\)|[a-zA-Z][₀-₉⁰-⁹ⁿ]+|\|[^|\s]{1,8}\||[α-ωΑ-ΩξφΦ]|(?<![A-Za-z])[xy](?=\s*轴))""",
)

// Matches full algebraic fraction tokens inside prose/lists: \frac{a}{b}, [a]/[b], (a)/(b), d²y/dx², dx/dt, 3t/2, 3/(4t), 1/ξ
private val INLINE_FRAC_RE = Regex(
    """\\frac\{([^{}]+)\}\{([^{}]+)\}|\[([^\[\]]+)\]\s*/\s*\[([^\[\]]+)\]|\(([^()]+)\)\s*/\s*\(([^()]+)\)|([A-Za-z0-9ξφ²³₀-₉]+(?:\^[A-Za-z0-9]+)?)\s*/\s*\(([^()]+)\)|([A-Za-z0-9ξφ²³₀-₉]+(?:\^[A-Za-z0-9]+)?)\s*/\s*([A-Za-z0-9ξφ²³₀-₉]+(?:\^[A-Za-z0-9]+)?)""",
)

private val SIMPLE_FRAC_RE = Regex("""^\\frac\{([^{}]+)\}\{([^{}]+)\}$""")

/**
 * Replaces LaTeX symbols, \frac{a}{b}, \sqrt{x}, and style wrappers with clean math text
 * while preserving `_{...}` and `^{...}` markers for true BaselineShift rendering.
 */
fun normalizeLatexMath(raw: String): String {
    var s = raw.trim()
    // Unwrap \text{...}, \mathrm{...}, \mathit{...}, \operatorname{...}
    val wrapRe = Regex("""\\(?:text|mathrm|mathit|operatorname|mathbf)\{([^{}]*)\}""")
    while (wrapRe.containsMatchIn(s)) {
        s = wrapRe.replace(s, "$1")
    }
    // Inline \frac{a}{b} -> (a)/(b) (display blocks stack fractions natively before calling this)
    val fracRe = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
    while (fracRe.containsMatchIn(s)) {
        s = fracRe.replace(s) { m ->
            val num = m.groupValues[1].trim()
            val den = m.groupValues[2].trim()
            val nPart = if (num.length <= 2) num else "($num)"
            val dPart = if (den.length <= 2) den else "($den)"
            "$nPart/$dPart"
        }
    }
    // \sqrt{x} -> √(x)
    val sqrtRe = Regex("""\\sqrt\{([^{}]+)\}""")
    while (sqrtRe.containsMatchIn(s)) {
        s = sqrtRe.replace(s) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.length <= 2) "√$inner" else "√($inner)"
        }
    }
    // Remove leading backslash from known math functions like \log, \sin, \lim
    for (fn in ROMAN_MATH_WORDS) {
        s = s.replace("\\$fn", fn)
    }
    for ((cmd, repl) in LATEX_COMMANDS) {
        s = s.replace(cmd, repl)
    }
    // Use typographic minus sign for binary subtraction spacing (` - ` -> ` − `)
    s = s.replace(" - ", " − ")
    s = s.replace(Regex("""\s{2,}"""), " ")
    return s
}

/**
 * Appends a single math expression in crisp ChatGPT-style serif typography:
 * - Variables in italic Serif with comfortable letter spacing
 * - Numbers, operators, brackets, and standard functions (log, sin, lim...) in upright Serif
 * - Real BaselineShift subscripts & superscripts at 0.72em
 */
fun AnnotatedString.Builder.appendMathSpan(
    rawExpr: String,
    textColor: Color,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    val expr = normalizeLatexMath(rawExpr)
    var i = 0
    val n = expr.length

    fun appendScript(content: String, isSuper: Boolean) {
        // Resolve nested ^2 / ^3 / _0 inside braced scripts so `e^{-x^2}` never leaks raw `^`
        var cleaned = content
        val nestedSupMap = mapOf(
            '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
            '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', 'n' to 'ⁿ',
        )
        val nestedSubMap = mapOf(
            '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
            '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        )
        cleaned = Regex("""\^([0-9n])""").replace(cleaned) { m -> nestedSupMap[m.groupValues[1][0]]?.toString() ?: m.value }
        cleaned = Regex("""_([0-9])""").replace(cleaned) { m -> nestedSubMap[m.groupValues[1][0]]?.toString() ?: m.value }
        cleaned = cleaned.replace("^", "").replace("{", "").replace("}", "")
        val shift = if (isSuper) BaselineShift.Superscript else BaselineShift.Subscript
        pushStyle(
            SpanStyle(
                fontFamily = FontFamily.Serif,
                fontStyle = if (cleaned.any { it.isLetter() }) FontStyle.Italic else FontStyle.Normal,
                fontSize = 0.72.em,
                letterSpacing = 0.02.em,
                baselineShift = shift,
                color = textColor,
                fontWeight = fontWeight,
            ),
        )
        append(cleaned)
        pop()
    }

    while (i < n) {
        val c = expr[i]
        // LaTeX subscript/superscript: _{...} or _x, ^{...} or ^x
        if ((c == '_' || c == '^') && i + 1 < n) {
            val isSuper = c == '^'
            if (expr[i + 1] == '{') {
                val end = expr.indexOf('}', startIndex = i + 2)
                if (end != -1) {
                    appendScript(expr.substring(i + 2, end), isSuper)
                    i = end + 1
                    continue
                }
            } else {
                appendScript(expr[i + 1].toString(), isSuper)
                i += 2
                continue
            }
        }
        // Unicode subscript/superscript -> true BaselineShift
        UNICODE_SUB_MAP[c]?.let {
            appendScript(it.toString(), isSuper = false)
            i++
            continue
        }
        UNICODE_SUP_MAP[c]?.let {
            appendScript(it.toString(), isSuper = true)
            i++
            continue
        }
        // Word token: check if standard upright math function (log, sin, lim...)
        if (c.isLetter()) {
            val start = i
            while (i < n && expr[i].isLetter()) i++
            val word = expr.substring(start, i)
            val upright = word in ROMAN_MATH_WORDS
            pushStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontStyle = if (upright) FontStyle.Normal else FontStyle.Italic,
                    letterSpacing = 0.04.em,
                    color = textColor,
                    fontWeight = fontWeight,
                ),
            )
            append(word)
            pop()
            // Italic Serif leans right: give extra visual clearance before `(` or `[` so f(x) / F(x) never cramp
            if (!upright && i < n && (expr[i] == '(' || expr[i] == '[')) {
                pushStyle(SpanStyle(fontSize = 0.24.em))
                append("\u200A")
                pop()
            }
            continue
        }
        // Prime symbols (single/double derivative): separate double primes clearly & add clearance before `(`
        if (c == '\'' || c == '′') {
            val pStart = i
            while (i < n && (expr[i] == '\'' || expr[i] == '′')) i++
            val count = i - pStart
            pushStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Normal,
                    letterSpacing = 0.06.em,
                    color = textColor,
                    fontWeight = fontWeight,
                ),
            )
            // Separate double primes with a hair space so they never merge into a thick blob
            append(List(count) { "′" }.joinToString("\u200A"))
            pop()
            if (i < n && (expr[i] == '(' || expr[i] == '[')) {
                pushStyle(SpanStyle(fontSize = 0.28.em))
                append("\u200A")
                pop()
            }
            continue
        }
        // Digits, operators, brackets, whitespace -> upright Serif
        pushStyle(
            SpanStyle(
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Normal,
                letterSpacing = 0.03.em,
                color = textColor,
                fontWeight = fontWeight,
            ),
        )
        append(c)
        pop()
        i++
    }
}

private fun Char.isCjkChar(): Boolean = this in '\u4E00'..'\u9FFF'

/**
 * Formats plain quiz options / explanations containing `$...$`, `\(...\)`, or implicit math
 * (like `f'(x₀) = 0`, `O(n log n)`, `O(n²)`, `f(x)=|x|`, `[-1,1]`) into crisp serif math typography
 * with subtle comfortable spacing at CJK/math boundaries.
 */
fun formatMathText(
    text: String,
    textColor: Color,
    fontWeight: FontWeight = FontWeight.Normal,
    autoDetectMath: Boolean = true,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length

    fun appendWithBoundarySpace(rawMath: String, prevChar: Char?, nextChar: Char?) {
        if (prevChar != null && prevChar.isCjkChar()) {
            pushStyle(SpanStyle(fontSize = 0.35.em))
            append(" ")
            pop()
        }
        appendMathSpan(rawMath, textColor, fontWeight)
        if (nextChar != null && nextChar.isCjkChar()) {
            pushStyle(SpanStyle(fontSize = 0.35.em))
            append(" ")
            pop()
        }
    }

    fun flushPlainSegment(segment: String) {
        if (segment.isEmpty()) return
        if (!autoDetectMath) {
            append(segment)
            return
        }
        var last = 0
        for (m in AUTO_MATH_RE.findAll(segment)) {
            if (m.range.first > last) {
                append(segment.substring(last, m.range.first))
            }
            val prev = if (m.range.first > 0) segment[m.range.first - 1] else null
            val next = if (m.range.last + 1 < segment.length) segment[m.range.last + 1] else null
            appendWithBoundarySpace(m.value, prev, next)
            last = m.range.last + 1
        }
        if (last < segment.length) {
            append(segment.substring(last))
        }
    }

    val plainBuf = StringBuilder()
    while (i < n) {
        // Explicit inline LaTeX: \( ... \)
        if (i + 1 < n && text[i] == '\\' && text[i + 1] == '(') {
            val end = text.indexOf("\\)", startIndex = i + 2)
            if (end != -1) {
                flushPlainSegment(plainBuf.toString())
                plainBuf.clear()
                val prev = if (i > 0) text[i - 1] else null
                val next = if (end + 2 < n) text[end + 2] else null
                appendWithBoundarySpace(text.substring(i + 2, end), prev, next)
                i = end + 2
                continue
            }
        }
        // Explicit inline LaTeX: $ ... $
        if (text[i] == '$' && (i + 1 >= n || text[i + 1] != '$')) {
            val end = text.indexOf('$', startIndex = i + 1)
            if (end != -1 && end > i + 1) {
                val candidate = text.substring(i + 1, end)
                if (!candidate.contains('\n')) {
                    flushPlainSegment(plainBuf.toString())
                    plainBuf.clear()
                    val prev = if (i > 0) text[i - 1] else null
                    val next = if (end + 1 < n) text[end + 1] else null
                    appendWithBoundarySpace(candidate, prev, next)
                    i = end + 1
                    continue
                }
            }
        }
        plainBuf.append(text[i])
        i++
    }
    flushPlainSegment(plainBuf.toString())
}

private sealed interface EqSegment {
    data class Inline(val text: String) : EqSegment
    data class Fraction(val num: String, val den: String) : EqSegment
}

/**
 * Splits a display equation into inline runs and vertical stacked fractions.
 * Supports both `\frac{num}{den}` and balanced `(num) / (den)` / `term / term`.
 */
private fun splitEquationSegments(raw: String): List<EqSegment> {
    val segments = mutableListOf<EqSegment>()
    val buf = StringBuilder()
    var i = 0
    val s = raw.trim()
    val n = s.length

    fun flushBuf() {
        val t = buf.toString()
        if (t.isNotBlank()) segments.add(EqSegment.Inline(t.trim()))
        buf.clear()
    }

    fun readBraced(startIdx: Int): Pair<String, Int>? {
        if (startIdx >= n || s[startIdx] != '{') return null
        var depth = 0
        var j = startIdx
        while (j < n) {
            if (s[j] == '{') depth++
            else if (s[j] == '}') {
                depth--
                if (depth == 0) return s.substring(startIdx + 1, j) to (j + 1)
            }
            j++
        }
        return null
    }

    fun readBalancedBack(slashIdx: Int): Pair<Int, String>? {
        var j = slashIdx - 1
        while (j >= 0 && s[j].isWhitespace()) j--
        if (j < 0) return null
        if (s[j] == ')') {
            var depth = 0
            val end = j
            while (j >= 0) {
                if (s[j] == ')') depth++
                else if (s[j] == '(') {
                    depth--
                    if (depth == 0) return j to s.substring(j + 1, end).trim()
                }
                j--
            }
            return null
        }
        val end = j + 1
        while (j >= 0 && (s[j].isLetterOrDigit() || s[j] in "_^'′.")) j--
        val start = j + 1
        if (start >= end) return null
        return start to s.substring(start, end).trim()
    }

    val hasBalancedBracketFrac = { ch: Char -> ch == ')' || ch == ']' }
    fun readBalancedForward(slashIdx: Int): Pair<Int, String>? {
        var j = slashIdx + 1
        while (j < n && s[j].isWhitespace()) j++
        if (j >= n) return null
        if (s[j] == '(' || s[j] == '[') {
            val open = s[j]
            val close = if (open == '(') ')' else ']'
            var depth = 0
            val start = j + 1
            while (j < n) {
                if (s[j] == open) depth++
                else if (s[j] == close) {
                    depth--
                    if (depth == 0) return (j + 1) to s.substring(start, j).trim()
                }
                j++
            }
            return null
        }
        val start = j
        while (j < n && (s[j].isLetterOrDigit() || s[j] in "_^'′.ξφ")) j++
        if (j <= start) return null
        return j to s.substring(start, j).trim()
    }

    while (i < n) {
        // Explicit LaTeX \frac{num}{den}
        if (s.startsWith("\\frac{", startIndex = i)) {
            val numRes = readBraced(i + 5)
            val denRes = numRes?.let { readBraced(it.second) }
            if (numRes != null && denRes != null) {
                flushBuf()
                segments.add(EqSegment.Fraction(numRes.first.trim(), denRes.first.trim()))
                i = denRes.second
                continue
            }
        }
        // Horizontal slash division: `(f(b) - f(a)) / (b - a)`, `[f(b)-f(a)]/[g(b)-g(a)]`, or `a / b`
        if (s[i] == '/' && (i == 0 || s[i - 1] != '\\')) {
            val currentBuf = buf.toString()
            val leftOnBuf = run {
                var j = currentBuf.length - 1
                while (j >= 0 && currentBuf[j].isWhitespace()) j--
                if (j < 0) null
                else if (hasBalancedBracketFrac(currentBuf[j])) {
                    val close = currentBuf[j]
                    val open = if (close == ')') '(' else '['
                    var depth = 0
                    val end = j
                    var found: Pair<Int, String>? = null
                    while (j >= 0) {
                        if (currentBuf[j] == close) depth++
                        else if (currentBuf[j] == open) {
                            depth--
                            if (depth == 0) {
                                found = j to currentBuf.substring(j + 1, end).trim()
                                break
                            }
                        }
                        j--
                    }
                    found
                } else {
                    val end = j + 1
                    while (j >= 0 && (currentBuf[j].isLetterOrDigit() || currentBuf[j] in "_^'′.ξφ")) j--
                    val start = j + 1
                    if (start < end) start to currentBuf.substring(start, end).trim() else null
                }
            }
            val rightRes = readBalancedForward(i)
            if (leftOnBuf != null && rightRes != null) {
                val prefix = currentBuf.substring(0, leftOnBuf.first).trim()
                buf.clear()
                if (prefix.isNotEmpty()) segments.add(EqSegment.Inline(prefix))
                segments.add(EqSegment.Fraction(leftOnBuf.second, rightRes.second))
                i = rightRes.first
                continue
            }
        }
        buf.append(s[i])
        i++
    }
    flushBuf()
    return segments
}

/**
 * Renders prose/list text containing inline fractions (`(a)/(b)`, `[a]/[b]`, `1/ξ`, `\frac{a}{b}`)
 * as true vertical stacked fractions inline using Compose `InlineTextContent`.
 */
@Composable
fun RichMathParagraphText(
    text: String,
    annotatedFallback: AnnotatedString,
    textColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
) {
    // Quick exit: no slash or \frac -> zero overhead plain Text
    if (!text.contains('/') && !text.contains("\\frac")) {
        Text(
            text = annotatedFallback,
            color = textColor,
            fontSize = fontSize,
            lineHeight = lineHeight,
            modifier = modifier,
        )
        return
    }

    val fracMatches = INLINE_FRAC_RE.findAll(text).filter { m ->
        // Skip URLs like https:// or http://
        val before = if (m.range.first > 0) text.substring(maxOf(0, m.range.first - 6), m.range.first) else ""
        !before.contains("http") && !before.endsWith(":")
    }.toList()

    if (fracMatches.isEmpty()) {
        Text(
            text = annotatedFallback,
            color = textColor,
            fontSize = fontSize,
            lineHeight = lineHeight,
            modifier = modifier,
        )
        return
    }

    val inlineContent = mutableMapOf<String, InlineTextContent>()
    var boldActive = false

    fun AnnotatedString.Builder.appendBoldAwareText(segment: String) {
        var idx = 0
        val len = segment.length
        while (idx < len) {
            val star = segment.indexOf("**", startIndex = idx)
            if (star == -1) {
                val tail = segment.substring(idx)
                if (tail.isNotEmpty()) {
                    val w = if (boldActive) FontWeight.Bold else FontWeight.Normal
                    if (boldActive) pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = textColor))
                    append(formatMathText(tail, textColor, w, autoDetectMath = true))
                    if (boldActive) pop()
                }
                break
            }
            if (star > idx) {
                val head = segment.substring(idx, star)
                val w = if (boldActive) FontWeight.Bold else FontWeight.Normal
                if (boldActive) pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = textColor))
                append(formatMathText(head, textColor, w, autoDetectMath = true))
                if (boldActive) pop()
            }
            boldActive = !boldActive
            idx = star + 2
        }
    }

    val built = buildAnnotatedString {
        var last = 0
        fracMatches.forEachIndexed { idx, m ->
            if (m.range.first > last) {
                appendBoldAwareText(text.substring(last, m.range.first))
            }
            val num: String
            val den: String
            when {
                m.groupValues[1].isNotEmpty() -> { num = m.groupValues[1]; den = m.groupValues[2] }
                m.groupValues[3].isNotEmpty() -> { num = m.groupValues[3]; den = m.groupValues[4] }
                m.groupValues[5].isNotEmpty() -> { num = m.groupValues[5]; den = m.groupValues[6] }
                m.groupValues[7].isNotEmpty() -> { num = m.groupValues[7]; den = m.groupValues[8] }
                else -> { num = m.groupValues[9]; den = m.groupValues[10] }
            }
            val fracWeight = if (boldActive) FontWeight.Bold else FontWeight.Normal
            val maxChars = maxOf(num.length, den.length)
            val widthEm = (maxChars * 0.64f + 1.0f).coerceIn(1.9f, 9.5f).em
            val heightEm = 2.45.em
            val id = "frac_$idx"
            inlineContent[id] = InlineTextContent(
                placeholder = Placeholder(
                    width = widthEm,
                    height = heightEm,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = buildAnnotatedString { appendMathSpan(num.trim(), textColor, fracWeight) },
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.025.em,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 1.dp)
                            .height(0.9.dp)
                            .background(textColor.copy(alpha = 0.85f)),
                    )
                    Text(
                        text = buildAnnotatedString { appendMathSpan(den.trim(), textColor, fracWeight) },
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.025.em,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            pushStyle(SpanStyle(fontSize = 0.30.em))
            append(" ")
            pop()
            appendInlineContent(id, "$num/$den")
            pushStyle(SpanStyle(fontSize = 0.30.em))
            append(" ")
            pop()
            last = m.range.last + 1
        }
        if (last < text.length) {
            appendBoldAwareText(text.substring(last))
        }
    }

    Text(
        text = built,
        inlineContent = inlineContent,
        color = textColor,
        fontSize = fontSize,
        lineHeight = lineHeight,
        modifier = modifier,
    )
}

/**
 * Centered ChatGPT-style display math block (`$$ ... $$`, `\[ ... \]`, or FormulaBlock).
 * Automatically stacks BOTH `\frac{num}{den}` AND `(num) / (den)` into crisp vertical fractions
 * with comfortable horizontal spacing.
 */
@Composable
fun DisplayMathBlockView(
    latex: String,
    textColor: Color,
    fontSize: TextUnit = MaterialTheme.typography.bodyLarge.fontSize,
) {
    val segments = splitEquationSegments(latex)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            segments.forEach { seg ->
                when (seg) {
                    is EqSegment.Inline -> {
                        Text(
                            text = buildAnnotatedString { appendMathSpan(seg.text, textColor) },
                            fontSize = fontSize,
                            letterSpacing = 0.03.em,
                            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                        )
                    }
                    is EqSegment.Fraction -> {
                        Column(
                            modifier = Modifier.width(IntrinsicSize.Max),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = buildAnnotatedString { appendMathSpan(seg.num, textColor) },
                                style = MaterialTheme.typography.bodySmall,
                                letterSpacing = 0.025.em,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(min = 36.dp)
                                    .height(1.dp)
                                    .background(textColor.copy(alpha = 0.85f)),
                            )
                            Text(
                                text = buildAnnotatedString { appendMathSpan(seg.den, textColor) },
                                style = MaterialTheme.typography.bodySmall,
                                letterSpacing = 0.025.em,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
