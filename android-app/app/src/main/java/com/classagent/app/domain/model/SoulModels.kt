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

    /** Returns an honest degraded message when cloud LLM service is unreachable. */
    fun craftReply(
        @Suppress("UNUSED_PARAMETER") question: String,
        soul: AgentSoulConfig,
        @Suppress("UNUSED_PARAMETER") memories: List<MemoryItem>,
    ): Pair<String, String?> {
        val call = soul.userCallName.ifBlank { "你" }
        return "${call}，当前无法连接云端智能体服务，暂时无法结合真实课堂记录回答。请检查网络或服务状态后点击「重试」。" to null
    }
}
