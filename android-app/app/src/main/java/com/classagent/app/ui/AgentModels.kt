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

data class ClassArchiveItem(
    val id: String,
    val courseName: String,
    val topic: String,
    val dateLabel: String,
    val durationLabel: String,
    val markerCount: Int,
    val hasPendingTodo: Boolean,
)

data class ActionLogItem(
    val id: String,
    val title: String,
    val detail: String,
    val undone: Boolean = false,
)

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
            text = "你可以直接问我：「今晚我先干嘛？」「上节课高数留了什么作业？」，也可以点输入框右侧的「录音」把这节课交给我盯着。",
            timeLabel = "现在",
        ),
    )

    fun initialArchives(): List<ClassArchiveItem> = listOf(
        ClassArchiveItem("a1", "数据结构", "红黑树插入与旋转推导", "12月25日", "90 分钟", 6, true),
        ClassArchiveItem("a2", "高等数学 A", "微分中值定理与洛必达法则", "12月24日", "95 分钟", 4, false),
        ClassArchiveItem("a3", "计算机网络", "TCP 拥塞控制慢启动", "12月22日", "45 分钟", 3, false),
    )

    fun initialLogs(): List<ActionLogItem> = listOf(
        ActionLogItem("l1", "生成今日学习简报", "汇总 2 节课、1 项临近作业、3 个复习点"),
        ActionLogItem("l2", "提取作业待办", "从《数据结构》[42:18] 识别实验报告二截止时间"),
    )
}
