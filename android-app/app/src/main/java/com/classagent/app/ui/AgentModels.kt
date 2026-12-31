package com.classagent.app.ui

import androidx.compose.runtime.Immutable

enum class AgentCardKind {
    DAILY_BRIEF,
    HOMEWORK_ALERT,
    REVIEW_REMINDER,
    CLASS_SUMMARY,
}

@Immutable
data class AgentCardAction(
    val id: String,
    val label: String,
    val isPrimary: Boolean = false,
)

sealed interface ChatEntry {
    val id: String

    data class UserMessage(
        override val id: String,
        val text: String,
        val timeLabel: String,
        val attachmentLabel: String? = null,
    ) : ChatEntry

    data class AgentText(
        override val id: String,
        val text: String,
        val timeLabel: String,
        val citationLabel: String? = null,
        val audioEvidence: AudioEvidenceRef? = null,
        val suggestedMemory: String? = null,
        val memorySaved: Boolean = false,
        val failedRetryPrompt: String? = null,
    ) : ChatEntry

    data class ProactiveCard(
        override val id: String,
        val kind: AgentCardKind,
        val badge: String,
        val title: String,
        val body: String,
        val timeHint: String,
        val actions: List<AgentCardAction>,
        val handledLabel: String? = null,
        val canUndo: Boolean = false,
    ) : ChatEntry

    data class QuizCard(
        override val id: String,
        val title: String,
        val subtitle: String,
        val questions: List<QuizQuestion>,
        val selectedAnswers: Map<String, String> = emptyMap(),
        val openPrompt: String? = null,
        val openAnswer: String = "",
        val submitted: Boolean = false,
    ) : ChatEntry

    data class QuizResultCard(
        override val id: String,
        val title: String,
        val correctCount: Int,
        val totalCount: Int,
        val rows: List<QuizGradingRow>,
        val wrongExplanations: List<QuizExplanation>,
    ) : ChatEntry

    data class FocusTimerCard(
        override val id: String,
        val taskTitle: String,
        val totalSeconds: Int,
        val completed: Boolean = false,
    ) : ChatEntry

    data class WeeklyReportCard(
        override val id: String,
        val agentName: String,
        val rapportScore: Int,
        val archiveCount: Int,
        val memoryCount: Int,
        val wrongCount: Int,
        val summaryNote: String,
    ) : ChatEntry
}

@Immutable
data class AudioTranscriptSegment(
    val timestampSec: Int,
    val label: String,
    val text: String,
)

@Immutable
data class AudioEvidenceRef(
    val archiveId: String,
    val courseName: String,
    val timestampSec: Int,
    val timestampLabel: String,
    val excerpt: String,
)

@Immutable
data class ReviewQueueItem(
    val id: String,
    val courseId: String? = null,
    val courseName: String,
    val knowledgePointTitle: String,
    val questionPrompt: String,
    val options: List<QuizOption>,
    val correctKey: String,
    val explanation: String,
    val stageIndex: Int = 0, // 0=1天轮, 1=3天轮, 2=7天轮, 3=已巩固
    val dueLabel: String = "1天轮 · 今日到期",
    val completedCount: Int = 0,
    val lastReviewedLabel: String? = null,
)

data class ClassArchiveItem(
    val id: String,
    val courseName: String,
    val topic: String,
    val dateLabel: String,
    val durationLabel: String,
    val markerCount: Int,
    val hasPendingTodo: Boolean,
    val durationSeconds: Int = 2700,
    val audioFilePath: String? = null,
    val transcriptSegments: List<AudioTranscriptSegment> = emptyList(),
)

data class ActionLogItem(
    val id: String,
    val title: String,
    val detail: String,
    val undone: Boolean = false,
    val actionType: String = "info", // add_todo | add_schedule | enqueue_review | generate_quiz | add_calendar | info
    val targetCourseId: String? = null,
    val targetItemId: String? = null,
    val timestampLabel: String = "刚刚",
)

object LearningLoopEngine {
    private val bracketTimeRegex = Regex("""\[(\d{1,2}):(\d{2})\]""")
    private val timeColonRegex = Regex("""(\d{1,2}):(\d{2})""")
    private val timeCnRegex = Regex("""(\d{1,2})\s*分\s*(\d{1,2})\s*秒""")
    private val clockContextRegex = Regex("""(晚上|上午|下午|中午|早上|凌晨|今晚|明天|截止|点半|前提交|简报)\s*$""")

    fun formatTimestampSec(sec: Int): String {
        val safe = sec.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return "%02d:%02d".format(m, s)
    }

    fun parseTimestampSec(text: String, allowUnbracketedClock: Boolean = false): Int? {
        bracketTimeRegex.find(text)?.let { match ->
            val m = match.groupValues[1].toIntOrNull() ?: return@let
            val s = match.groupValues[2].toIntOrNull() ?: return@let
            if (m in 0..180 && s in 0..59) return m * 60 + s
        }
        timeCnRegex.find(text)?.let { match ->
            val m = match.groupValues[1].toIntOrNull() ?: return@let
            val s = match.groupValues[2].toIntOrNull() ?: return@let
            if (m in 0..180 && s in 0..59) return m * 60 + s
        }
        timeColonRegex.findAll(text).forEach { match ->
            val m = match.groupValues[1].toIntOrNull() ?: return@forEach
            val s = match.groupValues[2].toIntOrNull() ?: return@forEach
            if (m !in 0..180 || s !in 0..59) return@forEach
            if (!allowUnbracketedClock) {
                val prefix = text.substring((match.range.first - 6).coerceAtLeast(0), match.range.first)
                if (clockContextRegex.containsMatchIn(prefix)) return@forEach
                if (s == 0 && m in 6..23) return@forEach
                if (s == 59 && m == 23) return@forEach
            }
            return m * 60 + s
        }
        return null
    }

    /**
     * Resolves an exact classroom audio evidence reference from explicit audio timestamps
     * (`[23:41]`, `23分41秒`) or semantic keyword matching across archive transcripts.
     * Wall-clock times such as `晚上 20:00` or `23:59` are ignored so they never hijack citations.
     */
    fun resolveAudioEvidence(
        replyText: String,
        citationLabel: String?,
        userQuestion: String?,
        archives: List<ClassArchiveItem>,
    ): AudioEvidenceRef? {
        if (archives.isEmpty()) return null

        val explicitSec = parseTimestampSec(citationLabel.orEmpty())
            ?: parseTimestampSec(userQuestion.orEmpty())
            ?: parseTimestampSec(replyText)
        val combinedQuery = listOfNotNull(userQuestion, citationLabel, replyText).joinToString(" ")

        // 1. Explicit timestamp match
        if (explicitSec != null) {
            val matchedArchive = archives.firstOrNull { arch ->
                combinedQuery.contains(arch.courseName) ||
                    arch.transcriptSegments.any { kotlin.math.abs(it.timestampSec - explicitSec) <= 30 }
            } ?: archives.firstOrNull { it.durationSeconds >= explicitSec && it.transcriptSegments.isNotEmpty() }
                ?: archives.first()
            val nearestSeg = matchedArchive.transcriptSegments.minByOrNull { kotlin.math.abs(it.timestampSec - explicitSec) }
            val safeSec = explicitSec.coerceIn(0, matchedArchive.durationSeconds.coerceAtLeast(1))
            return AudioEvidenceRef(
                archiveId = matchedArchive.id,
                courseName = matchedArchive.courseName,
                timestampSec = safeSec,
                timestampLabel = formatTimestampSec(safeSec),
                excerpt = nearestSeg?.text ?: matchedArchive.topic,
            )
        }

        // 2. Keyword match against transcript segments (prioritize user question)
        val qText = userQuestion.orEmpty()
        val keywords = listOf(
            "递归", "栈帧", "边界条件", "红黑树", "双红", "旋转", "实验报告", "复杂度",
            "拉格朗日", "中值定理", "辅助函数", "洛必达", "未定式",
            "TCP", "tcp", "慢启动", "拥塞", "快重传", "快恢复", "cwnd",
        )
        val hitKeywords = keywords.filter { kw ->
            qText.contains(kw, ignoreCase = true) || combinedQuery.contains(kw, ignoreCase = true)
        }
        if (hitKeywords.isNotEmpty()) {
            var bestScore = 0
            var bestArchive: ClassArchiveItem? = null
            var bestSegment: AudioTranscriptSegment? = null
            archives.forEach { arch ->
                arch.transcriptSegments.forEach { seg ->
                    val segBlob = "${arch.courseName} ${arch.topic} ${seg.label} ${seg.text}"
                    var score = 0
                    hitKeywords.forEach { kw ->
                        val count = Regex(Regex.escape(kw), RegexOption.IGNORE_CASE).findAll(segBlob).count()
                        if (count > 0) {
                            score += count * (if (qText.contains(kw, ignoreCase = true)) 4 else 2)
                        }
                    }
                    if (score > 0 && (seg.label.contains("重点") || seg.label.contains("核心") || seg.label.contains("作业"))) {
                        score += 2
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestArchive = arch
                        bestSegment = seg
                    }
                }
            }
            if (bestArchive != null && bestSegment != null) {
                return AudioEvidenceRef(
                    archiveId = bestArchive.id,
                    courseName = bestArchive.courseName,
                    timestampSec = bestSegment.timestampSec,
                    timestampLabel = formatTimestampSec(bestSegment.timestampSec),
                    excerpt = bestSegment.text,
                )
            }
        }
        return null
    }

    fun reviewStageLabel(stageIndex: Int): String = when (stageIndex) {
        0 -> "1天轮"
        1 -> "3天轮"
        2 -> "7天轮"
        else -> "已巩固"
    }

    fun advanceReviewStage(item: ReviewQueueItem, todayLabel: String = "刚刚完成"): ReviewQueueItem {
        val nextStage = (item.stageIndex + 1).coerceAtMost(3)
        val nextDue = when (nextStage) {
            1 -> "3天轮 · 3天后到期"
            2 -> "7天轮 · 7天后到期"
            else -> "已巩固 · 7天留存达标"
        }
        return item.copy(
            stageIndex = nextStage,
            dueLabel = nextDue,
            completedCount = item.completedCount + 1,
            lastReviewedLabel = todayLabel,
        )
    }

    /**
     * Returns Triple(pendingCount, masteredCount, retentionPercent).
     * Baseline 35% (no spaced repetition) up to 96% when all stages are mastered.
     */
    fun computeRetentionStats(items: List<ReviewQueueItem>): Triple<Int, Int, Int> {
        if (items.isEmpty()) return Triple(0, 0, 88)
        val pending = items.count { it.stageIndex < 3 }
        val mastered = items.count { it.stageIndex >= 3 }
        val avgStageRatio = items.sumOf { it.stageIndex.coerceIn(0, 3) }.toFloat() / (items.size * 3f)
        val retention = (35f + avgStageRatio * 61f).toInt().coerceIn(35, 96)
        return Triple(pending, mastered, retention)
    }

    fun buildPostClassQuizQuestions(courseName: String, topic: String): List<QuizQuestion> = when {
        courseName.contains("高数") || courseName.contains("数学") -> listOf(
            QuizQuestion(
                id = "pq-1",
                index = 1,
                prompt = "使用拉格朗日中值定理证明等式时，最关键的第一步是？",
                options = listOf(
                    QuizOption("A", "直接对原函数求二阶导"),
                    QuizOption("B", "构造合适的辅助函数 φ(x)"),
                    QuizOption("C", "先对区间端点取无穷极限"),
                ),
                correctKey = "B",
                explanation = "拉格朗日中值定理题型核心在于根据目标结论反推并构造辅助函数 φ(x)，再验证闭连续、开可导。",
            ),
            QuizQuestion(
                id = "pq-2",
                index = 2,
                prompt = "下列哪种情形可以直接使用洛必达法则？",
                options = listOf(
                    QuizOption("A", "未定式 0/0 或 ∞/∞ 且满足邻域可导"),
                    QuizOption("B", "任意分式极限都可以直接求导"),
                    QuizOption("C", "仅限 x→0 的多项式函数"),
                ),
                correctKey = "A",
                explanation = "必须先判断是 0/0 或 ∞/∞ 型未定式，且分子分母在去心邻域内可导、导数之比极限存在（或为 ∞）。",
            ),
            QuizQuestion(
                id = "pq-3",
                index = 3,
                prompt = "《$courseName》课后复习中，以下哪种做法最符合主动回忆原则？",
                options = listOf(
                    QuizOption("A", "反复通读 PPT 划荧光笔"),
                    QuizOption("B", "合上书独立推导并口述适用条件"),
                    QuizOption("C", "只背最终结论公式"),
                ),
                correctKey = "B",
                explanation = "主动回忆与费曼口述能暴露证明条件遗漏，显著提升考场迁移能力。",
            ),
        )
        courseName.contains("网络") -> listOf(
            QuizQuestion(
                id = "pq-1",
                index = 1,
                prompt = "TCP 慢启动阶段，拥塞窗口 cwnd 在每经过一个 RTT 后如何变化？",
                options = listOf(
                    QuizOption("A", "线性增加 1 个 MSS"),
                    QuizOption("B", "近似翻倍（指数增长）"),
                    QuizOption("C", "保持不变直至超时"),
                ),
                correctKey = "B",
                explanation = "慢启动阶段每收到一个 ACK，cwnd 增加 1 MSS，因此每 RTT 翻倍增长，直至达到 ssthresh。",
            ),
            QuizQuestion(
                id = "pq-2",
                index = 2,
                prompt = "当发送端连续收到 3 个重复 ACK 时，会触发哪种机制？",
                options = listOf(
                    QuizOption("A", "慢启动重置 cwnd=1"),
                    QuizOption("B", "快重传与快恢复"),
                    QuizOption("C", "直接断开 TCP 连接"),
                ),
                correctKey = "B",
                explanation = "3 个冗余 ACK 说明后续报文仍能到达，因此无需回到 cwnd=1，而是执行快重传并减半恢复。",
            ),
            QuizQuestion(
                id = "pq-3",
                index = 3,
                prompt = "关于《$topic》，发送窗口 swnd 的上限由什么决定？",
                options = listOf(
                    QuizOption("A", "min(rwnd, cwnd)"),
                    QuizOption("B", "max(rwnd, cwnd)"),
                    QuizOption("C", "仅由 rwnd 决定"),
                ),
                correctKey = "A",
                explanation = "发送窗口同时受接收方流量控制 rwnd 与网络拥塞控制 cwnd 约束，取两者较小值。",
            ),
        )
        else -> listOf(
            QuizQuestion(
                id = "pq-1",
                index = 1,
                prompt = "编写递归算法时，若缺少明确终止条件会导致什么结果？",
                options = listOf(
                    QuizOption("A", "时间复杂度自动降为 O(1)"),
                    QuizOption("B", "调用栈帧不断压入导致栈溢出"),
                    QuizOption("C", "自动转为尾循环优化"),
                ),
                correctKey = "B",
                explanation = "每次递归调用都会分配新的栈帧保存局部变量与返回地址，缺少边界条件会触发 StackOverflowError。",
            ),
            QuizQuestion(
                id = "pq-2",
                index = 2,
                prompt = "红黑树插入新节点后出现「父红、叔红」双红冲突时，应首先执行？",
                options = listOf(
                    QuizOption("A", "将父节点与叔节点染黑、祖父节点染红"),
                    QuizOption("B", "立即删除祖父节点"),
                    QuizOption("C", "执行三次右旋"),
                ),
                correctKey = "A",
                explanation = "叔节点为红色时只需重新着色并将冲突上推至祖父节点，不需要旋转。",
            ),
            QuizQuestion(
                id = "pq-3",
                index = 3,
                prompt = "n 个节点的红黑树，其最坏情况查找时间复杂度是？",
                options = listOf(
                    QuizOption("A", "O(n)"),
                    QuizOption("B", "O(log n)"),
                    QuizOption("C", "O(n log n)"),
                ),
                correctKey = "B",
                explanation = "红黑树通过黑高平衡性质保证树高不超过 2 log2(n+1)，最坏查找仍为 O(log n)。",
            ),
        )
    }
}

object AgentSampleData {
    fun initialFeed(): List<ChatEntry> = listOf(
        ChatEntry.ProactiveCard(
            id = "brief-1",
            kind = AgentCardKind.DAILY_BRIEF,
            badge = "今日简报 · 07:30",
            title = "今天有 2 节课、1 项临近作业和 3 个待复习知识点",
            body = "上午 10:00《高等数学 A》、下午 14:00《数据结构》。我已按优先级替你排好了今晚的学习顺序，点我或直接回复就能调整。",
            timeHint = "刚刚",
            actions = listOf(
                AgentCardAction("plan_evening", "按建议安排今晚", isPrimary = true),
                AgentCardAction("dismiss", "知道了"),
            ),
        ),
        ChatEntry.ProactiveCard(
            id = "hw-1",
            kind = AgentCardKind.HOMEWORK_ALERT,
            badge = "作业提醒 · 剩 1 天",
            title = "《数据结构》实验报告二还没完成",
            body = "老师在上节课 [42:18] 强调：明天 23:59 前提交，需要附时间复杂度分析。",
            timeHint = "源自上节课录音",
            actions = listOf(
                AgentCardAction("add_calendar", "写入日历", isPrimary = true),
                AgentCardAction("mark_done", "标记已完成"),
                AgentCardAction("play_source", "回听原句"),
            ),
        ),
        ChatEntry.ProactiveCard(
            id = "rev-1",
            kind = AgentCardKind.REVIEW_REMINDER,
            badge = "复习提醒",
            title = "「拉格朗日中值定理」你上节课点了没听懂",
            body = "距离上课已过去 48 小时，建议趁现在花 5 分钟快速回顾原句与例题推导。",
            timeHint = "间隔复习触发",
            actions = listOf(
                AgentCardAction("start_review", "带我回顾", isPrimary = true),
                AgentCardAction("snooze", "今晚再提醒"),
            ),
        ),
        ChatEntry.AgentText(
            id = "welcome-1",
            text = "你可以直接问我：「老师上节课怎么讲递归的？」「上节课高数留了什么作业？」，也可以点输入框右侧的「录音」把这节课交给我盯着。",
            timeLabel = "现在",
        ),
    )

    fun initialArchives(): List<ClassArchiveItem> = listOf(
        ClassArchiveItem(
            id = "a1",
            courseName = "数据结构",
            topic = "递归与红黑树插入旋转推导",
            dateLabel = "12月25日",
            durationLabel = "45 分钟",
            markerCount = 6,
            hasPendingTodo = true,
            durationSeconds = 2700,
            transcriptSegments = listOf(
                AudioTranscriptSegment(
                    timestampSec = 728,
                    label = "引入 · 树的递归定义",
                    text = "今天我们先复习二叉树，所有树形遍历本质上都可以拆解成「根节点 + 左子树 + 右子树」的子问题结构。",
                ),
                AudioTranscriptSegment(
                    timestampSec = 1421,
                    label = "重点 · 递归边界与栈帧",
                    text = "讲递归大家一定记住两件事：第一，先写死递归边界条件，也就是 base case，否则程序一定会一直压栈；第二，每一次递归调用都会在调用栈上压入一个新的栈帧，存局部变量和返回地址。树高失衡的时候递归深度退化到 O(n)，很容易爆栈，这就是为什么我们接下来要引入红黑树把高度压到 O(log n)。",
                ),
                AudioTranscriptSegment(
                    timestampSec = 2010,
                    label = "核心 · 红黑树双红修正",
                    text = "插入新节点默认染红。如果父节点也是红的，先看叔节点颜色：叔节点是红的就直接变色上推；叔节点是黑的，就按 LL/RR/LR/RL 做旋转加变色。",
                ),
                AudioTranscriptSegment(
                    timestampSec = 2538,
                    label = "作业 · 实验报告二截止",
                    text = "最后强调一下作业：实验报告二明天晚上 23:59 前提交到课程平台，报告里必须附上递归与非递归两种实现的时间和空间复杂度分析，少这一段扣 15 分。",
                ),
            ),
        ),
        ClassArchiveItem(
            id = "a2",
            courseName = "高等数学 A",
            topic = "微分中值定理与洛必达法则",
            dateLabel = "12月24日",
            durationLabel = "48 分钟",
            markerCount = 4,
            hasPendingTodo = false,
            durationSeconds = 2880,
            transcriptSegments = listOf(
                AudioTranscriptSegment(
                    timestampSec = 1100,
                    label = "重点 · 拉格朗日辅助函数",
                    text = "拉格朗日中值定理证明题最容易卡壳的地方在第一步——怎么构造辅助函数 φ(x)。技巧是先把要证明的等式里的 ξ 换成 x，移项凑出某个已知函数的导数形式，然后验证闭区间连续、开区间可导。",
                ),
                AudioTranscriptSegment(
                    timestampSec = 2165,
                    label = "易错 · 洛必达法则前提",
                    text = "洛必达法则不是万能锤！用之前一定要先确认是不是 0/0 或者 ∞/∞ 型未定式，每次求导前都得重新检查，否则直接求导算出来的答案往往是错的。",
                ),
            ),
        ),
        ClassArchiveItem(
            id = "a3",
            courseName = "计算机网络",
            topic = "TCP 拥塞控制慢启动",
            dateLabel = "12月22日",
            durationLabel = "45 分钟",
            markerCount = 3,
            hasPendingTodo = false,
            durationSeconds = 2700,
            transcriptSegments = listOf(
                AudioTranscriptSegment(
                    timestampSec = 555,
                    label = "重点 · 慢启动指数增长",
                    text = "TCP 刚建连时拥塞窗口 cwnd 从 1 个 MSS 起步，每收到一个确认就加 1，所以经过一个 RTT 窗口大小翻倍，呈指数增长，直到触碰到慢启动门限 ssthresh。",
                ),
                AudioTranscriptSegment(
                    timestampSec = 1650,
                    label = "对比 · 快重传与快恢复",
                    text = "收到 3 个冗余 ACK 说明后面的报文段其实到了，只是中间丢了一个包，这时候进入快重传和快恢复，ssthresh 和 cwnd 减半，不用惨兮兮退回 1。",
                ),
            ),
        ),
    )

    fun initialReviewQueue(): List<ReviewQueueItem> = listOf(
        ReviewQueueItem(
            id = "rq-1",
            courseId = "course-ds",
            courseName = "数据结构",
            knowledgePointTitle = "递归边界条件与栈帧开销",
            questionPrompt = "树高退化为 n 时，递归遍历最容易引发什么问题？",
            options = listOf(
                QuizOption("A", "调用栈帧过深引发栈溢出"),
                QuizOption("B", "空间复杂度自动变为 O(1)"),
                QuizOption("C", "遍历顺序自动变为层序"),
            ),
            correctKey = "A",
            explanation = "每次递归都压入栈帧保存局部状态，深度为 n 时栈开销 O(n)，极端情况下爆栈。",
            stageIndex = 0,
            dueLabel = "1天轮 · 今日到期",
            completedCount = 0,
        ),
        ReviewQueueItem(
            id = "rq-2",
            courseId = "course-math",
            courseName = "高等数学 A",
            knowledgePointTitle = "拉格朗日中值定理辅助函数",
            questionPrompt = "证明含 f'(ξ) 与 f(ξ) 的中值等式时，通常先做什么？",
            options = listOf(
                QuizOption("A", "令 ξ = x 逆推并构造辅助函数 φ(x)"),
                QuizOption("B", "直接展开泰勒级数到 5 阶"),
                QuizOption("C", "跳过连续性检查直接套公式"),
            ),
            correctKey = "A",
            explanation = "还原辅助函数并验证闭连续、开可导是中值定理证明题的标准得分步骤。",
            stageIndex = 1,
            dueLabel = "3天轮 · 明日到期",
            completedCount = 1,
            lastReviewedLabel = "2天前已勾",
        ),
        ReviewQueueItem(
            id = "rq-3",
            courseId = "course-ds",
            courseName = "数据结构",
            knowledgePointTitle = "红黑树插入双红修正",
            questionPrompt = "当插入节点的父红、叔红时，首选修正操作是？",
            options = listOf(
                QuizOption("A", "父与叔染黑、祖父染红并上推"),
                QuizOption("B", "立刻对祖父执行双旋"),
                QuizOption("C", "删除新插入节点"),
            ),
            correctKey = "A",
            explanation = "叔红只需变色上推，无需旋转。",
            stageIndex = 2,
            dueLabel = "7天轮 · 后天到期",
            completedCount = 2,
            lastReviewedLabel = "5天前已勾",
        ),
    )

    fun initialLogs(): List<ActionLogItem> = listOf(
        ActionLogItem(
            id = "l1",
            title = "自动排入遗忘曲线",
            detail = "《数据结构》递归边界与栈帧开销 → 1天轮复习队列",
            actionType = "enqueue_review",
            targetCourseId = "course-ds",
            targetItemId = "rq-1",
            timestampLabel = "10分钟前",
        ),
        ActionLogItem(
            id = "l2",
            title = "自动创建作业待办",
            detail = "从《数据结构》[42:18] 识别「实验报告二」截止明天 23:59",
            actionType = "add_todo",
            targetCourseId = "course-ds",
            targetItemId = "ds-t1",
            timestampLabel = "昨天 16:10",
        ),
        ActionLogItem(
            id = "l3",
            title = "生成今日学习简报",
            detail = "汇总 2 节课、1 项临近作业、3 个复习点",
            actionType = "info",
            timestampLabel = "今天 07:30",
        ),
    )
}
