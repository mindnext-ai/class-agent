package com.classagent.app.agent.decision

import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.perception.AgentEvent
import com.classagent.app.agent.perception.AgentEventType
import com.classagent.app.agent.perception.LearnerStateSnapshot
import com.classagent.app.domain.model.ReviewQueueItem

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
                val confidence = (sMap["confidence"] as? Number)?.toDouble()?.takeIf { it in 0.0..1.0 } ?: 0.0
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

    fun restore(saved: AgentBudgetState) {
        state = saved.copy(activeGoals = 0)
    }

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
        val courseId = event.courseId
        val courseName = event.courseName
        if (event.payload["status"] == "asr_failed" || courseId.isBlank()) return emptyList()
        return when (event.type) {
            AgentEventType.RECORDING_FINISHED -> {
                val topic = event.payload["topic"]?.ifBlank { "本节课堂记录" } ?: "本节课堂记录"
                val transcript = event.payload["transcript"]?.takeIf { it.isNotBlank() } ?: return emptyList()
                val assignmentTitle = event.payload["assignmentTitle"].orEmpty()
                val assignmentDue = event.payload["assignmentDue"] ?: "待核实"
                val extractConfidence = event.payload["assignmentConfidence"]?.toDoubleOrNull() ?: 0.0
                val steps = mutableListOf(
                    AgentToolCall(
                        idempotencyKey = "${event.id}-summarize",
                        toolName = "summarize_recording",
                        params = mapOf(
                            "courseId" to courseId,
                            "courseName" to courseName,
                            "title" to "$courseName · $topic",
                            "content" to transcript,
                            "sourceId" to event.id,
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
                        "sourceId" to event.id,
                        "evidence" to transcript,
                        "questionCount" to (if (snapshot.dueReviewCount >= 5) "1" else "3"),
                    ),
                    confidence = 1.0,
                    reason = "根据本节原文出题，当前另有 ${snapshot.dueReviewCount} 项复习到期。",
                )
                listOf(
                    AgentGoal(
                        id = "goal-${event.id}-organize",
                        type = AgentGoalType.ORGANIZE,
                        title = "整理《$courseName》课堂录音与课后巩固",
                        reason = "检测到《$courseName》录音刚结束（$topic），自动归档笔记并从原文生成巩固题。",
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
            // Completion facts and failures do not justify creating new assignments.
            else -> emptyList()
        }
    }

    fun reviewAfterAnswer(
        event: AgentEvent,
        correct: Boolean,
        prior: Boolean,
        days: Int,
        mastery: Double,
    ): AgentGoal? {
        if (correct && !prior) return null
        val reason = "本次" + (if (correct) "答对" else "答错") +
            "，掌握度 ${"%.2f".format(mastery)}，${days} 天后复测"
        return AgentGoal(
            "review-" + event.id, AgentGoalType.REVIEW, "调整下一轮复习", reason,
            steps = listOf(
                AgentToolCall(
                    event.id + "-review", "schedule_review",
                    event.payload + mapOf(
                        "courseId" to event.courseId,
                        "courseName" to event.courseName,
                        "intervalDays" to days.toString(),
                        "mastery" to mastery.toString(),
                        "answeredAt" to event.timestampEpochMs.toString(),
                    ),
                    reason = reason,
                ),
            ),
        )
    }
}

/** The model selects and orders locally evidenced actions. It never supplies write targets. */
class AgentPlanner(
    registry: AgentToolRegistry,
    val budget: AgentBudgetGovernor = AgentBudgetGovernor(),
    private val llmClient: (suspend (systemPrompt: String, userPrompt: String) -> String?)? = null,
    private val fallbackPlanner: AgentRuleFallbackPlanner = AgentRuleFallbackPlanner(),
) {
    private val validator = PlanSchemaValidator(registry.allSpecs().map { it.name }.toSet())

    /** Older due dates take priority. Break ties in favour of lower measured mastery. */
    fun dueReviews(reviews: List<ReviewQueueItem>, now: Long, excluded: Set<String>): List<AgentToolCall> {
        val available = (budget.config.maxDailyActions - budget.state.dailyActionsUsed).coerceAtLeast(0)
        return reviews.asSequence().filter {
            !it.courseId.isNullOrBlank() && it.stageIndex < 3 && it.dueAt in 1L..now &&
                "due-${it.id}-${it.attempt}" !in excluded
        }.sortedWith(compareBy<ReviewQueueItem> { it.dueAt }.thenBy { it.mastery })
            .take(available.coerceAtMost(3)).map { item ->
                AgentToolCall(
                    "due-${item.id}-${item.attempt}", "generate_quiz",
                    mapOf(
                        "courseId" to item.courseId.orEmpty(), "reviewId" to item.id,
                        "topicTitle" to item.knowledgePointTitle, "attempt" to item.attempt.toString(),
                        "sourceId" to item.sourceId,
                    ),
                    reason = "上次答题后的 ${item.intervalDays} 天复测已到期",
                )
            }.toList()
    }

    fun afterAnswer(event: AgentEvent, correct: Boolean, prior: Boolean, days: Int, mastery: Double) =
        fallbackPlanner.reviewAfterAnswer(event, correct, prior, days, mastery)

    suspend fun planForEvent(
        event: AgentEvent,
        snapshot: LearnerStateSnapshot,
        allowNetwork: Boolean = true,
    ): AgentPlan {
        val candidates = fallbackPlanner.plan(event, snapshot)
        val proposed = if (allowNetwork && candidates.size == 1) {
            selectPlan(candidates.single(), event, snapshot)
        } else null
        val (accepted, deferred) = budget.partitionGoals(proposed?.let { listOf(it) } ?: candidates)
        accepted.forEach { budget.consumeGoalSlot() }
        return AgentPlan(event.id, accepted, if (proposed != null) "llm" else "rule_fallback", deferred)
    }

    private suspend fun selectPlan(base: AgentGoal, event: AgentEvent, snapshot: LearnerStateSnapshot): AgentGoal? {
        val client = llmClient ?: return null
        val available = base.steps.associateBy { it.toolName }
        val system = """输出 JSON {"goals":[{"type":"${base.type}","title":"学习计划","reason":"说明依据","steps":[{"tool":"工具名","params":{}}]}]}。选择 2 到 5 个不重复的候选步骤并排序。保留原文归档与明确作业。只在复习积压时可省略测验。参数由设备绑定。"""
        val prompt = "事件=${event.type} 候选=${available.keys} 待复习=${snapshot.dueReviewCount} " +
            "临近截止=${snapshot.upcomingDeadlines.size} 剩余课程=${snapshot.remainingTodayCourses} " +
            "薄弱数=${snapshot.courses.sumOf { it.weakTopics.size }}"
        repeat(2) { attempt ->
            val raw = try {
                client(system, prompt + if (attempt > 0) " 上次计划无效，请按约束重试。" else "")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return null
            if (raw.length > 16000) return@repeat
            val valid = validator.validate(raw, event.id) as? PlanValidationResult.Valid ?: return@repeat
            val plan = valid.goals.singleOrNull() ?: return@repeat
            val names = plan.steps.map { it.toolName }
            if (plan.type != base.type || names.distinct().size != names.size ||
                names.any { it !in available } || plan.steps.any { it.params.isNotEmpty() }
            ) return@repeat
            val omitted = available.keys - names.toSet()
            if (omitted.isNotEmpty() && (omitted != setOf("generate_quiz") || snapshot.dueReviewCount < 5)) return@repeat
            return base.copy(
                reason = plan.reason.take(180),
                steps = names.map { available.getValue(it) },
            )
        }
        return null
    }
}
