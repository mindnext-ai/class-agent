package com.classagent.app.ui

import androidx.compose.runtime.Immutable

enum class SoulPreset(val key: String, val label: String, val description: String) {
    WARM_BUDDY("warm_buddy", "温暖搭子", "温柔鼓励，先共情再给清晰步骤"),
    STRICT_SENIOR("strict_senior", "严厉学长", "干脆利落，直击重点不拖延"),
    CALM_MENTOR("calm_mentor", "冷静导师", "理性拆解，强调方法与优先级"),
    SHARP_COACH("sharp_coach", "毒舌督学", "幽默吐槽拖延，再给实在方案"),
}

enum class MemoryType(val key: String, val label: String) {
    PROFILE("profile", "画像"),
    EPISODIC("episodic", "情景"),
    HABIT("habit", "习惯"),
}

@Immutable
data class AgentSoulConfig(
    val agentName: String = "小研",
    val userCallName: String = "你",
    val preset: SoulPreset = SoulPreset.WARM_BUDDY,
    val customPrompt: String = "先说最重要的一件事，别堆长篇大论。",
)

@Immutable
data class MemoryItem(
    val id: String,
    val type: MemoryType,
    val content: String,
    val source: String, // "你设定" | "课堂沉淀" | "互动学习"
    val pinned: Boolean = false,
)

@Immutable
data class RapportMetrics(
    val score: Int,
    val level: String,
    val acceptanceRatePercent: Int,
    val totalMemories: Int,
    val habitCount: Int,
)

object AgentSoulEngine {
    fun initialMemories(): List<MemoryItem> = listOf(
        MemoryItem("m1", MemoryType.PROFILE, "晚上 20:00 后专注度最高", "你设定", pinned = true),
        MemoryItem("m2", MemoryType.EPISODIC, "《高等数学 A》拉格朗日中值定理点了没听懂", "课堂沉淀", pinned = true),
        MemoryItem("m3", MemoryType.HABIT, "连续 2 次推迟早间复习，偏好改到晚间", "互动学习"),
        MemoryItem("m4", MemoryType.PROFILE, "《数据结构》偏好先写伪代码再敲实现", "你设定"),
    )

    fun computeRapport(
        memories: List<MemoryItem>,
        accepted: Int,
        undone: Int,
        dismissed: Int,
    ): RapportMetrics {
        val totalFeedback = accepted + undone + dismissed
        val rate = if (totalFeedback > 0) accepted.toFloat() / totalFeedback else 1f
        val habitCount = memories.count { it.type == MemoryType.HABIT }
        val score = (
            minOf(memories.size * 6, 40) +
                minOf(habitCount * 10, 25) +
                if (totalFeedback > 0) (rate * 35).toInt() else 10
            ).coerceIn(0, 100)
        val level = when {
            score >= 80 -> "心有灵犀"
            score >= 55 -> "渐入佳境"
            score >= 30 -> "初步熟悉"
            else -> "初识磨合"
        }
        return RapportMetrics(
            score = score,
            level = level,
            acceptanceRatePercent = (rate * 100).toInt(),
            totalMemories = memories.size,
            habitCount = habitCount,
        )
    }

    /** Generates a reply reflecting the user's cultivated Soul preset and active memories. */
    fun craftReply(
        question: String,
        soul: AgentSoulConfig,
        memories: List<MemoryItem>,
    ): Pair<String, String?> {
        val call = soul.userCallName.ifBlank { "你" }
        val topMemory = memories.firstOrNull { it.pinned } ?: memories.firstOrNull()
        val memHint = topMemory?.let { "（我记得「${it.content}」）" }.orEmpty()

        val coreBody = when {
            question.contains("作业") || question.contains("ddl", ignoreCase = true) ->
                "最急的是《数据结构》实验报告二（明天 23:59 截止，需附时间复杂度分析）。"
            question.contains("复习") || question.contains("没听懂") ->
                "优先复习「拉格朗日中值定理」，上次你点了没听懂，花 5 分钟过一遍原句和例题推导。"
            question.contains("今晚") || question.contains("安排") || question.contains("干嘛") ->
                "建议顺序：\n1. 19:30–20:30《数据结构》实验报告二\n2. 20:35–20:45 回顾「拉格朗日中值定理」"
            else ->
                "收到！接入后端 LLM 与 RAG 后，我会结合全部课堂原文与长期记忆来陪${call}拆解。"
        }

        val styled = when (soul.preset) {
            SoulPreset.WARM_BUDDY ->
                "${call}别慌，${coreBody}$memHint 一步一步来，我陪着${call}。"
            SoulPreset.STRICT_SENIOR ->
                "${call}，直接干重点：${coreBody}$memHint 现在就开始，别再往后拖。"
            SoulPreset.CALM_MENTOR ->
                "${call}，按优先级来看：${coreBody}$memHint 建议先定一个完成标准再动手。"
            SoulPreset.SHARP_COACH ->
                "${call}，再刷手机 DDL 可不会等你～${coreBody}$memHint 搞定它今晚就能安心摸鱼。"
        }
        val citation = if (question.contains("作业") || question.contains("高数")) "42:18" else null
        return styled to citation
    }
}
