package com.classagent.app.ui

import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.QuizExplanation
import com.classagent.app.domain.model.QuizGradingRow
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.QuizQuestion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

object QuizSampleData {
    fun lagrangeQuiz(id: String = "quiz-lagrange-${System.currentTimeMillis()}"): ChatEntry.QuizCard =
        ChatEntry.QuizCard(
            id = id,
            title = "拉格朗日中值定理 · 随堂小测",
            subtitle = "共 3 题，全部作答后提交自动批改",
            openPrompt = "选填：用自己的话解释为什么端点处不需要可导？",
            questions = listOf(
                QuizQuestion(
                    id = "q1",
                    index = 1,
                    prompt = "拉格朗日中值定理要求函数 f(x) 在区间 [a, b] 满足什么条件？",
                    options = listOf(
                        QuizOption("A", "闭区间可导、开区间连续"),
                        QuizOption("B", "闭区间连续、开区间可导"),
                        QuizOption("C", "闭区间必须单调递增"),
                        QuizOption("D", "端点函数值必须相等"),
                    ),
                    correctKey = "B",
                    explanation = "端点处不需要可导，只要闭区间 [a, b] 连续、开区间 (a, b) 可导即可。",
                ),
                QuizQuestion(
                    id = "q2",
                    index = 2,
                    prompt = "定理结论中的 f'(ξ) = (f(b) - f(a)) / (b - a) 在几何上表示什么？",
                    options = listOf(
                        QuizOption("A", "曲线在端点处的法线斜率"),
                        QuizOption("B", "曲线在区间上的面积平均值"),
                        QuizOption("C", "至少存在一点的切线平行于割线 AB"),
                        QuizOption("D", "曲线在区间中点处的二阶导数"),
                    ),
                    correctKey = "C",
                    explanation = "差商 (f(b)-f(a))/(b-a) 是割线 AB 的斜率，结论说明必有某点切线与之平行。",
                ),
                QuizQuestion(
                    id = "q3",
                    index = 3,
                    prompt = "若再附加条件 f(a) = f(b)，拉格朗日中值定理会退化为？",
                    options = listOf(
                        QuizOption("A", "罗尔定理"),
                        QuizOption("B", "洛必达法则"),
                        QuizOption("C", "泰勒展开"),
                        QuizOption("D", "零点定理"),
                    ),
                    correctKey = "A",
                    explanation = "当 f(a) = f(b) 时分子为 0，即 f'(ξ) = 0，正是罗尔定理。",
                ),
            ),
        )
}

@Composable
fun InteractiveQuizCardView(
    entry: ChatEntry.QuizCard,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onSelectOption: (questionId: String, optionKey: String) -> Unit,
    onOpenAnswerChange: (String) -> Unit = {},
    onSubmit: () -> Unit,
) {
    val cardBg = if (darkTheme) Color(0xFF242426) else Color.White
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val answeredCount = entry.selectedAnswers.size
    val totalCount = entry.questions.size
    val allAnswered = answeredCount == totalCount && totalCount > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(0.8.dp, border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row: title + progress pill (ChatGPT style)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.title,
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                )
                Text(
                    text = entry.subtitle,
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    color = subInkColor,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.10f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (entry.submitted) "已提交" else "$answeredCount/$totalCount 已作答",
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                )
            }
        }

        entry.questions.forEachIndexed { qIdx, q ->
            if (qIdx > 0) {
                HorizontalDivider(thickness = 0.5.dp, color = border)
            }
            val picked = entry.selectedAnswers[q.id]
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MarkdownText(
                    markdown = "${q.index}. ${q.prompt}",
                    textColor = inkColor,
                    accentColor = accentColor,
                    darkTheme = darkTheme,
                    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                )
                q.options.forEach { opt ->
                    val selected = picked == opt.key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) accentColor.copy(alpha = if (darkTheme) 0.14f else 0.06f)
                                else Color.Transparent,
                            )
                            .clickable(enabled = !entry.submitted) {
                                onSelectOption(q.id, opt.key)
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Crisp radio circle with filled inner dot when selected
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 5.dp else 1.5.dp,
                                    color = if (selected) accentColor else subInkColor.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                )
                                .background(
                                    if (selected) (if (darkTheme) Color(0xFF141416) else Color.White)
                                    else Color.Transparent,
                                ),
                        )
                        val optWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        Text(
                            text = formatMathText("${opt.key}. ${opt.label}", inkColor, optWeight, autoDetectMath = true),
                            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                            color = inkColor,
                            fontWeight = optWeight,
                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        )
                    }
                }
            }
        }

        // On-demand open-ended reasoning box (only shown for deeper / harder questions)
        if (!entry.openPrompt.isNullOrBlank()) {
            HorizontalDivider(thickness = 0.5.dp, color = border)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = entry.openPrompt,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (darkTheme) Color(0xFF141416) else Color(0xFFF8FAFC))
                        .border(0.7.dp, border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (entry.openAnswer.isEmpty()) {
                        Text(
                            text = if (entry.submitted) "未填写思路说明" else "写下你的思路或判断依据（选填）……",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = subInkColor.copy(alpha = 0.72f),
                        )
                    }
                    BasicTextField(
                        value = entry.openAnswer,
                        onValueChange = { if (!entry.submitted) onOpenAnswerChange(it) },
                        enabled = !entry.submitted,
                        textStyle = TextStyle(color = inkColor, fontSize = MaterialTheme.typography.bodySmall.fontSize, lineHeight = MaterialTheme.typography.bodySmall.lineHeight),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    )
                }
            }
        }

        // Full-width Submit button (disabled muted gray until all answered -> accent blue)
        val submitEnabled = allAnswered && !entry.submitted
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    when {
                        entry.submitted -> if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6)
                        submitEnabled -> accentColor
                        else -> if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF1F2F4)
                    },
                )
                .clickable(enabled = submitEnabled) { onSubmit() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    entry.submitted -> "已提交批改"
                    allAnswered -> "提交答案"
                    else -> "请先完成全部题目（$answeredCount/$totalCount）"
                },
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = if (submitEnabled) Color.White else subInkColor.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
fun QuizGradingResultCardView(
    entry: ChatEntry.QuizResultCard,
    darkTheme: Boolean,
    inkColor: Color,
    subInkColor: Color,
    accentColor: Color,
    onAskFollowUp: (String) -> Unit,
) {
    val cardBg = if (darkTheme) Color(0xFF242426) else Color.White
    val border = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFFE5E7EB)
    val score = if (entry.totalCount == 0) 0.0 else (entry.correctCount * 100.0 / entry.totalCount)
    val scoreText = String.format(Locale.US, "%d/%d，%.1f 分", entry.correctCount, entry.totalCount, score)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
            .border(0.8.dp, border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "${entry.title} · 批改结果",
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            fontWeight = FontWeight.SemiBold,
            color = inkColor,
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.10f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = scoreText,
                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
            )
        }

        // Clean 4-column grading table (ChatGPT style, restrained palette)
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("题目", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = subInkColor, modifier = Modifier.weight(1f))
                Text("你的答案", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = subInkColor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("正确答案", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = subInkColor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("结果", fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.SemiBold, color = subInkColor, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
            HorizontalDivider(thickness = 0.6.dp, color = border)

            entry.rows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("第 ${row.index} 题", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = inkColor, modifier = Modifier.weight(1f))
                    Text(row.userKey, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.Medium, color = inkColor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text(row.correctKey, fontSize = MaterialTheme.typography.bodySmall.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (row.isCorrect) accentColor.copy(alpha = if (darkTheme) 0.22f else 0.12f)
                                    else (if (darkTheme) Color(0xFF2C2C2E) else Color(0xFFF3F4F6)),
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = if (row.isCorrect) "正确" else "错误",
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (row.isCorrect) accentColor else inkColor,
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.4.dp, color = border)
            }
        }

        if (entry.wrongExplanations.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("错题讲解", fontSize = MaterialTheme.typography.bodyLarge.fontSize, fontWeight = FontWeight.SemiBold, color = inkColor)
                entry.wrongExplanations.forEach { ex ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (darkTheme) Color(0xFF141416) else Color(0xFFF8FAFC))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = formatMathText("第 ${ex.index} 题：${ex.prompt}", inkColor, FontWeight.Medium, autoDetectMath = true),
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = inkColor,
                        )
                        Text(
                            text = formatMathText("正确答案：${ex.correctKey}. ${ex.correctLabel}（你选了 ${ex.userKey}）", accentColor, FontWeight.SemiBold, autoDetectMath = true),
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                        )
                        Text(
                            text = formatMathText(ex.detail, subInkColor, FontWeight.Normal, autoDetectMath = true),
                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                            color = subInkColor,
                            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = if (darkTheme) 0.22f else 0.10f))
                        .clickable {
                            val wrongNums = entry.wrongExplanations.joinToString("、") { "第${it.index}题" }
                            onAskFollowUp("请再帮我通俗讲一遍「${entry.title}」里我做错的 $wrongNums，并举一个小例子。")
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "让小研再讲讲错题",
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                    )
                }
            }
        } else {
            Text(
                text = "全部答对！这个知识点已经稳了。",
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.Medium,
                color = accentColor,
            )
        }
    }
}
