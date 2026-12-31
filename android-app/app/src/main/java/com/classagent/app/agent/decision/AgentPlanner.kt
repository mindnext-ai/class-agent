package com.classagent.app.agent.decision

import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.LearnerStateSnapshot

/**
 * Minimal pure-Kotlin JSON parser so PlanSchemaValidator works identically on Android and JVM tests
 * without depending on stubbed android/org.json classes or extra third-party libraries.
 */
internal object MiniJsonParser {
    fun parse(input: String): Any? {
        val text = input.trim()
        if (text.isEmpty()) throw IllegalArgumentException("Empty JSON")
        val cursor = Cursor(text)
        val value = cursor.readValue()
        cursor.skipWs()
        if (!cursor.eof()) throw IllegalArgumentException("Trailing characters at pos ${cursor.pos}")
        return value
    }

    private class Cursor(val s: String, var pos: Int = 0) {
        fun eof() = pos >= s.length
        fun peek(): Char = s[pos]
        fun skipWs() {
            while (!eof() && s[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWs()
            if (eof()) throw IllegalArgumentException("Unexpected EOF")
            return when (peek()) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> expect("true", true)
                'f' -> expect("false", false)
                'n' -> expect("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected char '${peek()}' at $pos")
            }
        }

        private fun expect(lit: String, value: Any?): Any? {
            if (!s.startsWith(lit, pos)) throw IllegalArgumentException("Expected '$lit' at $pos")
            pos += lit.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (!eof() && peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (eof() || peek() != '"') throw IllegalArgumentException("Expected key string at $pos")
                val k = readString()
                skipWs()
                if (eof() || peek() != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                map[k] = readValue()
                skipWs()
                if (eof()) throw IllegalArgumentException("Unterminated object")
                if (peek() == '}') {
                    pos++
                    return map
                }
                if (peek() != ',') throw IllegalArgumentException("Expected ',' at $pos")
                pos++
            }
        }

        private fun readArray(): List<Any?> {
            pos++ // '['
            val list = mutableListOf<Any?>()
            skipWs()
            if (!eof() && peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += readValue()
                skipWs()
                if (eof()) throw IllegalArgumentException("Unterminated array")
                if (peek() == ']') {
                    pos++
                    return list
                }
                if (peek() != ',') throw IllegalArgumentException("Expected ',' at $pos")
                pos++
            }
        }

        private fun readString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (!eof()) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (eof()) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = s[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(pos, (pos + 4).coerceAtMost(s.length))
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (!eof() && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E' || s[pos] == '+' || s[pos] == '-')) {
                if (s[pos] == '-' && pos != start && s[pos - 1] != 'e' && s[pos - 1] != 'E') break
                pos++
            }
            val raw = s.substring(start, pos)
            return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) raw.toDouble() else raw.toLong()
        }
    }
}

/**
 * Validates structured LLM plan JSON strictly:
 * - goal type must be one of the 5 allowed types (REVIEW/PREVIEW/ASSIGNMENT/ORGANIZE/QUIZ)
 * - reason must be non-blank (goals without explicit data-backed reason are rejected)
 * - steps must contain 2..5 valid tool calls registered in AgentToolRegistry
 * - delete_data is forbidden inside autonomous plans
 */
class PlanSchemaValidator(
    private val knownTools: Set<String>,
) {
    @Suppress("UNCHECKED_CAST")
    fun validate(rawJson: String, eventId: String): PlanValidationResult {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = runCatching { MiniJsonParser.parse(cleaned) }.getOrElse {
            return PlanValidationResult.Invalid("JSON parse error: ${it.message}")
        }
        val rootMap = root as? Map<String, Any?>
            ?: return PlanValidationResult.Invalid("Root must be a JSON object")
        val rawGoals = rootMap["goals"] as? List<Any?>
            ?: return PlanValidationResult.Invalid("Missing 'goals' array")
        if (rawGoals.isEmpty()) return PlanValidationResult.Invalid("'goals' array cannot be empty")

        val goals = mutableListOf<AgentGoal>()
        rawGoals.forEachIndexed { gIdx, item ->
            val gMap = item as? Map<String, Any?>
                ?: return PlanValidationResult.Invalid("Goal[$gIdx] must be an object")
            val typeStr = (gMap["type"] as? String)?.trim()?.uppercase()
                ?: return PlanValidationResult.Invalid("Goal[$gIdx] missing 'type'")
            val type = AgentGoalType.entries.firstOrNull { it.name == typeStr }
                ?: return PlanValidationResult.Invalid("Goal[$gIdx] invalid type: $typeStr")
            val title = (gMap["title"] as? String)?.trim().orEmpty()
            if (title.isBlank()) return PlanValidationResult.Invalid("Goal[$gIdx] missing 'title'")
            val reason = (gMap["reason"] as? String)?.trim().orEmpty()
            if (reason.isBlank()) return PlanValidationResult.Invalid("Goal[$gIdx] missing required 'reason'")
            val priority = (gMap["priority"] as? Number)?.toInt() ?: (gIdx + 1)

            val rawSteps = gMap["steps"] as? List<Any?>
                ?: return PlanValidationResult.Invalid("Goal[$gIdx] missing 'steps' array")
            if (rawSteps.size !in 2..5) {
                return PlanValidationResult.Invalid("Goal[$gIdx] steps count must be 2..5, got ${rawSteps.size}")
            }

            val steps = mutableListOf<AgentToolCall>()
            rawSteps.forEachIndexed { sIdx, sItem ->
                val sMap = sItem as? Map<String, Any?>
                    ?: return PlanValidationResult.Invalid("Goal[$gIdx].steps[$sIdx] must be an object")
                val toolName = (sMap["tool"] as? String)?.trim().orEmpty()
                if (toolName !in knownTools) {
                    return PlanValidationResult.Invalid("Goal[$gIdx].steps[$sIdx] unknown tool: $toolName")
                }
                if (toolName == "delete_data") {
                    return PlanValidationResult.Invalid("Goal[$gIdx].steps[$sIdx] forbidden tool: delete_data")
                }
                val rawParams = sMap["params"] as? Map<String, Any?> ?: emptyMap()
                val params = rawParams.entries.associate { (k, v) -> k to (v?.toString() ?: "") }
                val confidence = (sMap["confidence"] as? Number)?.toDouble()?.coerceIn(0.0, 1.0) ?: 1.0
                val idemKey = (sMap["idempotencyKey"] as? String)?.takeIf { it.isNotBlank() }
                    ?: "$eventId-g$gIdx-s$sIdx-$toolName"
                steps += AgentToolCall(
                    idempotencyKey = idemKey,
                    toolName = toolName,
                    params = params,
                    confidence = confidence,
                    reason = reason,
                )
            }
            goals += AgentGoal(
                id = (gMap["id"] as? String)?.takeIf { it.isNotBlank() } ?: "goal-$eventId-$gIdx",
                type = type,
                title = title,
                reason = reason,
                priority = priority,
                steps = steps,
            )
        }
        return PlanValidationResult.Valid(goals)
    }
}

/**
 * Enforces daily autonomous budgets:
 * - max 3 parallel goals
 * - max 10 proactive actions per day
 * - max 3 push notifications per day
 */
class AgentBudgetGovernor(
    var config: AgentBudgetConfig = AgentBudgetConfig(),
    initialDayKey: String = "default",
) {
    var state: AgentBudgetState = AgentBudgetState(dayKey = initialDayKey)
        private set

    fun rollDayIfNeeded(dayKey: String) {
        if (state.dayKey != dayKey) {
            state = AgentBudgetState(dayKey = dayKey)
        }
    }

    fun canAcceptGoal(): Boolean = state.activeGoals < config.maxParallelGoals

    fun canExecuteAction(): Boolean = state.dailyActionsUsed < config.maxDailyActions

    fun canSendNotification(): Boolean = state.dailyNotificationsUsed < config.maxDailyNotifications

    fun consumeGoalSlot(): Boolean {
        if (!canAcceptGoal()) return false
        state = state.copy(activeGoals = state.activeGoals + 1)
        return true
    }

    fun releaseGoalSlot() {
        state = state.copy(activeGoals = (state.activeGoals - 1).coerceAtLeast(0))
    }

    fun consumeAction(): Boolean {
        if (!canExecuteAction()) return false
        state = state.copy(dailyActionsUsed = state.dailyActionsUsed + 1)
        return true
    }

    fun consumeNotification(): Boolean {
        if (!canSendNotification()) return false
        state = state.copy(dailyNotificationsUsed = state.dailyNotificationsUsed + 1)
        return true
    }

    fun tightenDailyActions(newCap: Int) {
        config = config.copy(maxDailyActions = newCap.coerceIn(1, config.maxDailyActions))
    }

    fun partitionGoals(goals: List<AgentGoal>): Pair<List<AgentGoal>, List<AgentGoal>> {
        val available = (config.maxParallelGoals - state.activeGoals).coerceAtLeast(0)
        val sorted = goals.sortedBy { it.priority }
        val accepted = sorted.take(available)
        val deferred = sorted.drop(available)
        return accepted to deferred
    }
}

/**
 * Deterministic zero-network fallback planner producing schema-valid 2-5 step plans
 * strictly grounded in real LearnerStateSnapshot + triggering AgentEvent (no fabricated data).
 */
class AgentRuleFallbackPlanner {
    fun plan(event: AgentEvent, snapshot: LearnerStateSnapshot): List<AgentGoal> {
        val courseId = event.courseId.ifBlank { snapshot.courses.firstOrNull()?.courseId ?: "general" }
        val courseName = event.courseName.ifBlank { snapshot.courses.firstOrNull()?.courseName ?: "当前课程" }

        return when (event.type) {
            AgentEventType.RECORDING_FINISHED -> {
                val topic = event.payload["topic"]?.ifBlank { "本节课堂记录" } ?: "本节课堂记录"
                val transcript = event.payload["transcript"]?.ifBlank { "课堂录音已保存，待补充转写正文。" } ?: "课堂录音已保存，待补充转写正文。"
                val assignmentTitle = event.payload["assignmentTitle"].orEmpty()
                val assignmentDue = event.payload["assignmentDue"] ?: "待核实"
                val extractConfidence = event.payload["assignmentConfidence"]?.toDoubleOrNull() ?: 0.90
                val steps = mutableListOf(
                    AgentToolCall(
                        idempotencyKey = "${event.id}-summarize",
                        toolName = "summarize_recording",
                        params = mapOf(
                            "courseId" to courseId,
                            "courseName" to courseName,
                            "title" to "$courseName · $topic",
                            "content" to transcript,
                        ),
                        confidence = 0.92,
                        reason = "录音结束触发整理闭环：《$courseName》共 ${transcript.length} 字待归档。",
                    ),
                )
                if (assignmentTitle.isNotBlank()) {
                    steps += AgentToolCall(
                        idempotencyKey = "${event.id}-extract",
                        toolName = "extract_assignments",
                        params = mapOf(
                            "courseId" to courseId,
                            "title" to assignmentTitle,
                            "dueLabel" to assignmentDue,
                        ),
                        confidence = extractConfidence,
                        reason = "从《$courseName》录音转写中识别到作业「$assignmentTitle」（截止：$assignmentDue）。",
                    )
                }
                steps += AgentToolCall(
                    idempotencyKey = "${event.id}-quiz",
                    toolName = "generate_quiz",
                    params = mapOf(
                        "courseId" to courseId,
                        "courseName" to courseName,
                        "topicTitle" to topic,
                        "questionCount" to "3",
                    ),
                    confidence = 1.0,
                    reason = "课后立即检测可提升 7 日留存率，为《$courseName》生成 3 道巩固题。",
                )
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-organize",
                        type = AgentGoalType.ORGANIZE,
                        title = "整理《$courseName》课堂录音与课后巩固",
                        reason = "检测到《$courseName》录音刚结束（$topic），自动归档笔记并生成 3 道巩固题。",
                        priority = 1,
                        steps = steps,
                    ),
                )
            }
            AgentEventType.MASTERY_BELOW_THRESHOLD -> {
                val topic = event.payload["topicTitle"]?.ifBlank { "薄弱知识点" } ?: "薄弱知识点"
                val masteryStr = event.payload["mastery"] ?: "<0.50"
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-review",
                        type = AgentGoalType.REVIEW,
                        title = "巩固《$courseName》薄弱点：$topic",
                        reason = "《$courseName》「$topic」掌握度跌至 $masteryStr（低于 0.50 阈值），排入 1 天轮复习。",
                        priority = 1,
                        steps = listOf(
                            AgentToolCall(
                                idempotencyKey = "${event.id}-rev",
                                toolName = "schedule_review",
                                params = mapOf(
                                    "courseId" to courseId,
                                    "courseName" to courseName,
                                    "topicTitle" to topic,
                                    "intervalDays" to "1",
                                ),
                                reason = "掌握度跌破 0.50，先按 1 天间隔安排复习。",
                            ),
                            AgentToolCall(
                                idempotencyKey = "${event.id}-quiz",
                                toolName = "generate_quiz",
                                params = mapOf(
                                    "courseId" to courseId,
                                    "courseName" to courseName,
                                    "topicTitle" to topic,
                                    "questionCount" to "3",
                                ),
                                reason = "生成 3 道巩固题验证「$topic」掌握度是否回升。",
                            ),
                        ),
                    ),
                )
            }
            AgentEventType.ASSIGNMENT_DUE_24H, AgentEventType.TODO_OVERDUE -> {
                val title = event.payload["title"]?.ifBlank { "临近作业" } ?: "临近作业"
                val due = event.payload["dueLabel"] ?: "24 小时内"
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-assign",
                        type = AgentGoalType.ASSIGNMENT,
                        title = "跟进《$courseName》待办：$title",
                        reason = "「$title」截止时间临近（$due），提醒并建立执行清单。",
                        priority = 1,
                        steps = listOf(
                            AgentToolCall(
                                idempotencyKey = "${event.id}-todo",
                                toolName = "create_todo",
                                params = mapOf(
                                    "courseId" to courseId,
                                    "title" to title,
                                    "dueLabel" to due,
                                    "sourceHint" to "临近截止提醒",
                                ),
                                reason = "临近截止（$due），确保待办项处于追踪状态。",
                            ),
                            AgentToolCall(
                                idempotencyKey = "${event.id}-notif",
                                toolName = "send_notification",
                                params = mapOf(
                                    "title" to "作业提醒：$courseName",
                                    "body" to "「$title」将于 $due 截止，请优先处理。",
                                ),
                                reason = "作业 24 小时内截止，发送一次主动提醒。",
                            ),
                        ),
                    ),
                )
            }
            AgentEventType.CLASS_BEFORE_30M -> {
                val weakCount = snapshot.courses.firstOrNull { it.courseId == courseId }?.weakTopics?.size ?: 0
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-preview",
                        type = AgentGoalType.PREVIEW,
                        title = "课前预习：《$courseName》",
                        reason = "距离《$courseName》开课 30 分钟，当前有 $weakCount 个薄弱点待回顾。",
                        priority = 2,
                        steps = listOf(
                            AgentToolCall(
                                idempotencyKey = "${event.id}-rev",
                                toolName = "schedule_review",
                                params = mapOf(
                                    "courseId" to courseId,
                                    "courseName" to courseName,
                                    "topicTitle" to "$courseName 课前回顾",
                                    "intervalDays" to "1",
                                ),
                                reason = "开课前 30 分钟关联上节薄弱内容。",
                            ),
                            AgentToolCall(
                                idempotencyKey = "${event.id}-notif",
                                toolName = "send_notification",
                                params = mapOf(
                                    "title" to "课前 30 分钟：《$courseName》",
                                    "body" to "当前有 $weakCount 个薄弱知识点建议课前浏览。",
                                ),
                                reason = "课前 30 分钟推送预习提醒。",
                            ),
                        ),
                    ),
                )
            }
            else -> {
                val due = snapshot.dueReviewCount
                val dead = snapshot.upcomingDeadlines.size
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-quiz",
                        type = AgentGoalType.QUIZ,
                        title = "《$courseName》阶段检测",
                        reason = "当前遗忘队列到期 $due 项、临近截止 $dead 项，安排轻量检测。",
                        priority = 3,
                        steps = listOf(
                            AgentToolCall(
                                idempotencyKey = "${event.id}-quiz",
                                toolName = "generate_quiz",
                                params = mapOf(
                                    "courseId" to courseId,
                                    "courseName" to courseName,
                                    "topicTitle" to "$courseName 综合巩固",
                                    "questionCount" to "3",
                                ),
                                reason = "阶段自测核查知识点掌握度。",
                            ),
                            AgentToolCall(
                                idempotencyKey = "${event.id}-notif",
                                toolName = "send_notification",
                                params = mapOf(
                                    "title" to "学习日结提醒",
                                    "body" to "到期复习 $due 项，临近截止 $dead 项。",
                                ),
                                reason = "日结汇总当前学习状态。",
                            ),
                        ),
                    ),
                )
            }
        }
    }
}

/**
 * Layer 3 Decision Planner:
 * Feeds LearnerStateSnapshot + triggering AgentEvent to LLM -> validates JSON schema ->
 * retries ONCE on validation failure -> falls back cleanly to AgentRuleFallbackPlanner ->
 * enforces parallel goal & daily action/notification budgets.
 */
class AgentPlanner(
    registry: AgentToolRegistry,
    val budget: AgentBudgetGovernor = AgentBudgetGovernor(),
    private val llmClient: (suspend (systemPrompt: String, userPrompt: String) -> String?)? = null,
    private val fallbackPlanner: AgentRuleFallbackPlanner = AgentRuleFallbackPlanner(),
) {
    private val validator = PlanSchemaValidator(registry.allSpecs().map { it.name }.toSet())

    suspend fun planForEvent(
        event: AgentEvent,
        snapshot: LearnerStateSnapshot,
    ): AgentPlan {
        var chosenGoals: List<AgentGoal>? = null
        var source = "rule_fallback"

        val client = llmClient
        if (client != null) {
            val sys = buildSystemPrompt()
            var user = buildUserPrompt(event, snapshot, retryError = null)
            repeat(2) { attempt ->
                if (chosenGoals != null) return@repeat
                val raw = runCatching { client.invoke(sys, user) }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    when (val check = validator.validate(raw, event.id)) {
                        is PlanValidationResult.Valid -> {
                            chosenGoals = check.goals
                            source = "llm"
                        }
                        is PlanValidationResult.Invalid -> {
                            if (attempt == 0) {
                                user = buildUserPrompt(event, snapshot, retryError = check.error)
                            }
                        }
                    }
                }
            }
        }

        val goals = chosenGoals ?: fallbackPlanner.plan(event, snapshot)
        val (accepted, deferred) = budget.partitionGoals(goals)
        accepted.forEach { budget.consumeGoalSlot() }
        return AgentPlan(
            eventId = event.id,
            goals = accepted,
            source = source,
            deferredGoals = deferred,
        )
    }

    private fun buildSystemPrompt(): String =
        "你是学习规划器。根据学习状态快照和触发事件输出严格 JSON：{\"goals\":[{\"type\":\"REVIEW|PREVIEW|ASSIGNMENT|ORGANIZE|QUIZ\",\"title\":\"...\",\"reason\":\"必须引用具体数据的理由\",\"priority\":1,\"steps\":[{\"tool\":\"...\",\"params\":{...}}]}]}。" +
            "每个目标 2-5 步，禁止使用 delete_data，无理由目标会被拒绝。"

    private fun buildUserPrompt(
        event: AgentEvent,
        snapshot: LearnerStateSnapshot,
        retryError: String?,
    ): String = buildString {
        appendLine("触发事件：${event.type.name} / 课程：${event.courseName} / 数据：${event.payload}")
        appendLine("状态摘要：${snapshot.summaryLine}")
        if (retryError != null) {
            appendLine("上一次 JSON 未通过校验：$retryError，请修正后只输出合法 JSON。")
        }
    }
}
