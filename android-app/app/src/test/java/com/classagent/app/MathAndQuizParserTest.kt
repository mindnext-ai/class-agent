package com.classagent.app

import androidx.compose.ui.graphics.Color
import com.classagent.app.ui.QuizReplyClassifier
import com.classagent.app.ui.QuizReplyUiMode
import com.classagent.app.ui.formatMathText
import com.classagent.app.ui.normalizeLatexMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test suite built directly from real user screenshots so every previously
 * reported rendering or classification bug is locked down and verified automatically.
 */
class MathAndQuizParserTest {

    @Test
    fun sameLineChoiceOptions_classifyAsChoiceOnly() {
        val sample = """
            第 1 题
            设 f(x) = cos x，则 f''(x) 等于?
            A. cos x  B. -cos x  C. -sin x  D. sin x

            第 2 题
            设 f(x) = sin x + cos x，则 f''(x) 等于?
            A. cos x - sin x  B. -sin x + cos x  C. -sin x - cos x  D. sin x + cos x

            直接回我两个字母（比如「B、C」），我来批改~
        """.trimIndent()

        assertTrue("Expected same-line A/B/C/D options to be detected", QuizReplyClassifier.hasPlainOptions(sample))
        assertEquals(QuizReplyUiMode.CHOICE_ONLY, QuizReplyClassifier.classify(sample))
    }

    @Test
    fun bulletedChoiceOptions_classifyAsChoiceOnly() {
        val sample = """
            题目：已知 f(x) = x · cos(2x)，求 f''(x)。
            选项：
            - A. -4sin(2x) - 4x·cos(2x)
            - B. -2sin(2x) - 2x·cos(2x)
            - C. -4sin(2x) + 4x·cos(2x)
            - D. -2sin(2x) - 4x·cos(2x)
            选好答案发给我，我来批改～
        """.trimIndent()

        assertEquals(QuizReplyUiMode.CHOICE_ONLY, QuizReplyClassifier.classify(sample))
    }

    @Test
    fun practiceExercisesWithoutOptions_classifyAsTextboxOnly() {
        val sample = """
            好嘞，两道二阶导小练习，用"剥洋葱"法一层层求，做完把答案发我，我来批改～
            练习 1
            设 f(x) = x⁴ - 2x³ + x，求 f''(1)。
            练习 2
            设 f(x) = x³ + 2x² - x，求 f''(2)。
        """.trimIndent()

        assertEquals(QuizReplyUiMode.TEXTBOX_ONLY, QuizReplyClassifier.classify(sample))
    }

    @Test
    fun offerToQuizWithoutActualQuestions_classifiesAsNone() {
        val sample = "要不要我再出两道类似的二阶导小练习，巩固一下这个感觉？"
        assertEquals(QuizReplyUiMode.NONE, QuizReplyClassifier.classify(sample))
    }

    @Test
    fun mixedChoiceAndExplicitProof_classifiesAsBoth() {
        val sample = """
            1. 罗尔定理要求哪个条件？
            A. 闭区间连续
            B. 闭区间可导
            【证明题】
            2. 设 f(x) 在 [0,1] 连续，证明：存在 ξ∈(0,1) 使 f'(ξ)=0。
        """.trimIndent()

        assertEquals(QuizReplyUiMode.BOTH, QuizReplyClassifier.classify(sample))
    }

    @Test
    fun doublePrimePreservedInFormatMathText() {
        val rendered = formatMathText("设 f(x) = cos x，则 f''(x) 等于？", Color.Black, autoDetectMath = true).text
        assertEquals("Double prime must preserve BOTH prime glyphs", 2, rendered.count { it == '′' })
        assertEquals(2, QuizReplyClassifier.countPrimesInCall("f''(x)"))
    }

    @Test
    fun latexAndBracedExponentsNormalizedCleanly() {
        val rendered = formatMathText("令 F(x) = e^{-x^2} f(x)，则 F(1) = e^{-1}。", Color.Black, autoDetectMath = true).text
        assertFalse("Raw `{` brace must not leak into output: $rendered", rendered.contains('{'))
        assertFalse("Raw `}` brace must not leak into output: $rendered", rendered.contains('}'))
        assertFalse("Raw `^` caret must not leak into output: $rendered", rendered.contains('^'))
    }

    @Test
    fun fractionNormalizationReplacesMinusWithTypographicMinus() {
        val norm = normalizeLatexMath("f'(ξ) = (f(b) - f(a)) / (b - a)")
        assertTrue("Expected typographic minus `−` in: $norm", norm.contains("−"))
    }
}
