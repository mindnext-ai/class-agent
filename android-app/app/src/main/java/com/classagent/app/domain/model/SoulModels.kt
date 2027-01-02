package com.classagent.app.domain.model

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
    val hasFeedback: Boolean = false,
)

object AgentSoulEngine {
    const val DEMO_MODE_ENABLED = false

    fun initialMemories(): List<MemoryItem> =
        if (DEMO_MODE_ENABLED) demoMemories() else emptyList()

    fun demoMemories(): List<MemoryItem> = listOf(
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
        val rate = if (totalFeedback > 0) accepted.toFloat() / totalFeedback else 0f
        val habitCount = memories.count { it.type == MemoryType.HABIT }
        val score = (
            minOf(memories.size * 6, 40) +
                minOf(habitCount * 10, 25) +
                if (totalFeedback > 0) (rate * 35).toInt() else 0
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
            acceptanceRatePercent = if (totalFeedback > 0) (rate * 100).toInt() else 0,
            totalMemories = memories.size,
            habitCount = habitCount,
            hasFeedback = totalFeedback > 0,
        )
    }

    /** Returns an honest degraded message when cloud service is unreachable. */
    fun craftReply(
        @Suppress("UNUSED_PARAMETER") question: String,
        @Suppress("UNUSED_PARAMETER") soul: AgentSoulConfig,
        @Suppress("UNUSED_PARAMETER") memories: List<MemoryItem>,
    ): Pair<String, String?> {
        return "暂时连不上云端服务，检查网络后重试" to null
    }
}
