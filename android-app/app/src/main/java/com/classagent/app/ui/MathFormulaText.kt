package com.classagent.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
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
import androidx.compose.ui.unit.sp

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

// Auto-detects plain math snippets when the LLM omits $...$ delimiters (common in QuizCard JSON)
private val AUTO_MATH_RE = Regex(
    """(?<![A-Za-z0-9_])(O\([^)]+\)|\([a-zA-Z0-9+\-]+,\s*[fghFGH]'?\([^)]+\)\)|[fghFGH]'?\([^)]+\)(?:\s*[=<>≤≥≠]\s*(?:\|[^|]+\||(?:sin|cos|tan|log|ln)\s+[A-Za-z0-9_]+|[A-Za-z0-9_₀-₉⁰-⁹ⁿ+\-*/^]+))?|[xyzabn](?:\s*[=<>≤≥≠]\s*[A-Za-z0-9_₀-₉⁰-⁹ⁿ+\-]+)|\[(?:[-−]?\d+|[a-z]),\s*(?:[-−]?\d+|[a-z])\]|\((?:[-−]?\d+|[a-z]),\s*(?:[-−]?\d+|[a-z])\)|[a-zA-Z][₀-₉⁰-⁹ⁿ]+|\|[^|\s]{1,8}\||[α-ωΑ-Ωξ]|(?<![A-Za-z])[xy](?=\s*轴))""",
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
    // Inline \frac{a}{b} -> (a)/(b)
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
    // Remove remaining lone braces only if not attached to _ or ^
    s = s.replace("  ", " ")
    return s
}

/**
 * Appends a single math expression in crisp ChatGPT-style serif typography:
 * - Variables in italic Serif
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
        val shift = if (isSuper) BaselineShift.Superscript else BaselineShift.Subscript
        pushStyle(
            SpanStyle(
                fontFamily = FontFamily.Serif,
                fontStyle = if (content.any { it.isLetter() }) FontStyle.Italic else FontStyle.Normal,
                fontSize = 0.72.em,
                baselineShift = shift,
                color = textColor,
                fontWeight = fontWeight,
            ),
        )
        append(content)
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
                    color = textColor,
                    fontWeight = fontWeight,
                ),
            )
            append(word)
            pop()
            continue
        }
        // Digits, operators, brackets, whitespace -> upright Serif
        pushStyle(
            SpanStyle(
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Normal,
                color = textColor,
                fontWeight = fontWeight,
            ),
        )
        append(c)
        pop()
        i++
    }
}

/**
 * Formats plain quiz options / explanations containing `$...$`, `\(...\)`, or implicit math
 * (like `f'(x₀) = 0`, `O(n log n)`, `O(n²)`, `f(x)=|x|`, `[-1,1]`) into crisp serif math typography.
 */
fun formatMathText(
    text: String,
    textColor: Color,
    fontWeight: FontWeight = FontWeight.Normal,
    autoDetectMath: Boolean = true,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length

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
            appendMathSpan(m.value, textColor, fontWeight)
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
                appendMathSpan(text.substring(i + 2, end), textColor, fontWeight)
                i = end + 2
                continue
            }
        }
        // Explicit inline LaTeX: $ ... $
        if (text[i] == '$' && (i + 1 >= n || text[i + 1] != '$')) {
            val end = text.indexOf('$', startIndex = i + 1)
            if (end != -1 && end > i + 1) {
                val candidate = text.substring(i + 1, end)
                // Avoid matching bare prices like "$5 and $10" containing CJK spaces without math signs
                if (!candidate.contains('\n')) {
                    flushPlainSegment(plainBuf.toString())
                    plainBuf.clear()
                    appendMathSpan(candidate, textColor, fontWeight)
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

/**
 * Centered ChatGPT-style display math block (`$$ ... $$` or `\[ ... \]`).
 * Renders standalone `\frac{num}{den}` as a true stacked fraction with a crisp horizontal bar.
 */
@Composable
fun DisplayMathBlockView(
    latex: String,
    textColor: Color,
    fontSize: TextUnit = 16.sp,
) {
    val trimmed = latex.trim()
    val fracMatch = SIMPLE_FRAC_RE.matchEntire(trimmed)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (fracMatch != null) {
            val num = fracMatch.groupValues[1]
            val den = fracMatch.groupValues[2]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = buildAnnotatedString { appendMathSpan(num, textColor) },
                    fontSize = (fontSize.value * 0.92f).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Box(
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .height(1.dp)
                        .background(textColor.copy(alpha = 0.85f)),
                )
                Text(
                    text = buildAnnotatedString { appendMathSpan(den, textColor) },
                    fontSize = (fontSize.value * 0.92f).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        } else {
            Text(
                text = buildAnnotatedString { appendMathSpan(trimmed, textColor) },
                fontSize = fontSize,
                lineHeight = (fontSize.value * 1.45f).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
