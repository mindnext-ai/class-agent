package com.classagent.app.ui

/**
 * Pure, zero-Compose classification & parsing rules shared by UI rendering and JUnit unit tests.
 * Keeping these rules outside @Composable functions lets us test every real LLM output format
 * automatically instead of guessing with ad-hoc regex patches.
 */
enum class QuizReplyUiMode {
    NONE,
    CHOICE_ONLY,
    TEXTBOX_ONLY,
    BOTH,
}

object QuizReplyClassifier {
    // Supports:
    // - Multi-line:      A. foo \n B. bar
    // - Bulleted/bolded: - A. foo \n - B. bar  /  • **A.** foo
    // - Same-line:       A. cos x  B. -cos x  C. -sin x  D. sin x
    private val MULTI_LINE_OPTIONS_RE = Regex(
        """(?m)^\s*(?:[-*•]\s*)?(?:\*\*)?A(?:\*\*)?\s*[.、)）]\s*.+[\s\S]{1,500}^\s*(?:[-*•]\s*)?(?:\*\*)?B(?:\*\*)?\s*[.、)）]\s*.+""",
    )
    private val SAME_LINE_OPTIONS_RE = Regex(
        """(?<![A-Za-z])A\s*[.、)）]\s*[^B]{1,80}\s+B\s*[.、)）]\s*[^C]{1,80}(?:\s+C\s*[.、)）]\s*)?""",
    )

    // Only keep textbox alongside choices when the prompt ALSO asks for a separate proof/derivation step
    private val EXPLICIT_PROOF_RE = Regex(
        """(【计算|【证明|证明题|证明：|求证：|求证:|试证明|写出.*(?:推导|证明|计算)?过程)""",
    )

    private val EXERCISE_RE = Regex(
        """(【计算|【证明|【练习|【例题|【解答|【填空|计算题|证明题|解答题|填空题|小练习|练习\s*[1-9一二三四]|题目\s*[1-9一二三四]|第\s*[1-9一二三四]\s*题|证明：|求证：|求证:|求满足|试证明|试求|求解|计算：|做完.*(?:发我|告诉我|提交)|我来批改|帮你批改|求\s*[fghFGHφΦ]|写出.*过程|请作答|请解答)""",
    )

    private val PURE_OFFER_RE = Regex(
        """(练习\s*[1-9一二三四]|题目\s*[1-9一二三四]|第\s*[1-9一二三四]\s*题|把答案发我|我来批改|帮你批改|【计算|【证明|【练习)""",
    )

    fun hasPlainOptions(text: String): Boolean =
        MULTI_LINE_OPTIONS_RE.containsMatchIn(text) || SAME_LINE_OPTIONS_RE.containsMatchIn(text)

    fun hasExplicitProof(text: String): Boolean =
        EXPLICIT_PROOF_RE.containsMatchIn(text)

    fun classify(text: String): QuizReplyUiMode {
        val choice = hasPlainOptions(text)
        val explicitProof = hasExplicitProof(text)
        val matchedExercise = EXERCISE_RE.containsMatchIn(text)
        val isJustOffering = text.contains("要不要") && !PURE_OFFER_RE.containsMatchIn(text)
        val needsBox = matchedExercise && !isJustOffering

        return when {
            choice && explicitProof -> QuizReplyUiMode.BOTH
            choice -> QuizReplyUiMode.CHOICE_ONLY
            needsBox -> QuizReplyUiMode.TEXTBOX_ONLY
            else -> QuizReplyUiMode.NONE
        }
    }

    /** Counts distinct double/triple primes cleanly for unit verification (`f''(x)` -> 2 primes). */
    fun countPrimesInCall(expr: String): Int {
        val m = Regex("""[fghFGHφΦ](['′]+)""").find(expr) ?: return 0
        return m.groupValues[1].length
    }
}
