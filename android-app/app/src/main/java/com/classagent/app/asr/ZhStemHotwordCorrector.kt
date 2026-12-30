package com.classagent.app.asr

/**
 * Pure-Kotlin, zero-dependency academic STEM term post-processor for on-device Paraformer-zh output.
 * Mirrors the verified exact-homophone restorations from server/app/providers/asr_hotwords.py
 * without risking false positives on everyday speech.
 */
object ZhStemHotwordCorrector {
    private val cjkSpaceRegex = Regex("(?<=[\\u4e00-\\u9fff])\\s+(?=[\\u4e00-\\u9fff])")
    private val multiSpaceRegex = Regex("\\s{2,}")

    // Verified exact academic homophone restorations (longest-first ordering).
    private val exactReplacements: List<Pair<String, String>> = listOf(
        "拉格朗日终值定理" to "拉格朗日中值定理",
        "科西中值定理" to "柯西中值定理",
        "落臂打法则" to "洛必达法则",
        "落弊打法则" to "洛必达法则",
        "洛必打法则" to "洛必达法则",
        "单元最短路径" to "单源最短路径",
        "事物隔离级别" to "事务隔离级别",
        "马尔可夫练" to "马尔可夫链",
        "马尔可恋" to "马尔可夫链",
        "那层函数" to "内层函数",
        "拥色控制" to "拥塞控制",
        "拥色窗口" to "拥塞窗口",
        "雍瑟控制" to "拥塞控制",
        "练地址法" to "链地址法",
        "中序遍利" to "中序遍历",
        "中序便利" to "中序遍历",
        "狄杰斯特拉" to "迪杰斯特拉",
        "贝耶斯定理" to "贝叶斯定理",
        "贝叶思定理" to "贝叶斯定理",
        "负理液变换" to "傅里叶变换",
        "复理液变换" to "傅里叶变换",
        "拓铺排序" to "拓扑排序",
        "哈西表" to "哈希表",
        "未定时" to "未定式",
        "死所" to "死锁",
    ).sortedByDescending { it.first.length }

    fun normalize(raw: String, customAliases: Map<String, String> = emptyMap()): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""
        text = cjkSpaceRegex.replace(text, "")
        text = multiSpaceRegex.replace(text, " ")
        for ((wrong, right) in exactReplacements) {
            if (text.contains(wrong)) {
                text = text.replace(wrong, right)
            }
        }
        for ((wrong, right) in customAliases) {
            if (wrong.isNotEmpty() && text.contains(wrong)) {
                text = text.replace(wrong, right)
            }
        }
        return text.trim()
    }
}
