package com.classagent.app.data

import android.content.Context
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.AgentSoulEngine
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseChapterItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseKnowledgePoint
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.CourseSampleData
import com.classagent.app.domain.model.CourseTimeSlot
import com.classagent.app.domain.model.CourseTodoItem
import com.classagent.app.domain.model.KnowledgeMastery
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.MemoryType
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.SoulPreset
import com.classagent.app.domain.model.WrongQuestionItem
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

data class PersistedAgentState(
    val soul: AgentSoulConfig,
    val memories: List<MemoryItem>,
    val archives: List<ClassArchiveItem>,
    val actionLogs: List<ActionLogItem>,
    val acceptedCount: Int,
    val undoneCount: Int,
    val dismissedCount: Int,
    val studyModeEnabled: Boolean,
    val backendBaseUrl: String,
    val courses: List<CourseScheduleItem> = emptyList(),
    val wrongQuestions: List<WrongQuestionItem> = emptyList(),
    val courseHubs: List<CourseHub> = CourseSampleData.initialCourses(),
    val reviewQueue: List<ReviewQueueItem> = AgentSampleData.initialReviewQueue(),
    val autonomyLevelKey: String = "standard",
    val agentPaused: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val monthlyCloudCalls: Int = 0,
    val cloudCallsMonthKey: String = "",
    val agentLedger: String = "",
    val enableClassReminder: Boolean = true,
    val enableDailyBrief: Boolean = true,
    val enableHomeworkPrompt: Boolean = true,
)

/**
 * Lightweight zero-dependency local persistence using atomic JSON file writes in filesDir.
 * Ensures Soul, Long-Term Memories, Class Archives, Action Logs, Courses, Wrong Questions,
 * Study Mode, and Rapport survive app restarts and device reboots cleanly.
 */
object AgentLocalStore {
    private const val FILE_NAME = "class_agent_state.json"

    fun load(context: Context): PersistedAgentState = files(context.filesDir).load()

    fun restoreBackup(context: Context): Result<Unit> = runCatching { files(context.filesDir).restoreBackup() }

    fun hasBackup(context: Context): Boolean = files(context.filesDir).hasBackup()

    fun save(context: Context, state: PersistedAgentState): Result<Unit> =
        runCatching { files(context.filesDir).save(state) }

    internal fun files(directory: File) = StateFiles(
        target = File(directory, FILE_NAME),
        empty = ::defaults,
        decode = ::decode,
        encode = ::encode,
    )

    // Schema 1 predated the ledger. Schema 2 always emitted these fields, so a missing
    // value or a type mismatch is corruption, not permission to synthesize empty data.
    private fun validateV2(root: JSONObject) {
        fun JSONObject.strings(vararg keys: String) {
            keys.forEach { key -> require(get(key) is String) { "Invalid text field: $key" } }
        }
        fun JSONObject.numbers(vararg keys: String) {
            keys.forEach { key -> require(get(key) is Number) { "Invalid numeric field: $key" } }
        }
        fun JSONObject.flags(vararg keys: String) {
            keys.forEach { key -> require(get(key) is Boolean) { "Invalid flag: $key" } }
        }
        fun JSONObject.rows(key: String, validate: (JSONObject) -> Unit) {
            val array = getJSONArray(key)
            for (i in 0 until array.length()) validate(array.getJSONObject(i))
        }
        fun checkNode(node: JSONObject) {
            node.strings("id", "title", "mastery")
            node.rows("children", ::checkNode)
        }
        root.strings("agentLedger", "autonomyLevelKey", "backendBaseUrl", "cloudCallsMonthKey")
        root.flags("agentPaused", "enableClassReminder", "enableDailyBrief", "enableHomeworkPrompt", "studyModeEnabled", "onboardingCompleted")
        root.numbers("acceptedCount", "dismissedCount", "undoneCount", "monthlyCloudCalls")
        root.getJSONObject("soul").strings("agentName", "userCallName", "preset", "customPrompt")
        root.rows("memories") {
            it.strings("id", "content", "type", "source")
            it.flags("pinned")
        }
        root.rows("archives") { archive ->
            archive.strings("id", "courseName", "topic", "dateLabel", "durationLabel")
            archive.numbers("durationSeconds", "markerCount")
            archive.flags("hasPendingTodo")
            if (archive.has("audioFilePath")) archive.strings("audioFilePath")
            archive.rows("transcriptSegments") {
                it.strings("label", "text")
                it.numbers("timestampSec")
            }
        }
        root.rows("actionLogs") {
            it.strings("id", "title", "detail", "actionType", "timestampLabel")
            it.flags("undone")
        }
        root.rows("courses") { it.strings("id", "title", "location", "dateKey", "startTime", "endTime") }
        root.rows("courseHubs") { course ->
            course.strings("id", "name", "teacher", "room", "timeRange", "credit", "semester", "examCountdown", "weekRange")
            course.numbers("scheduleDay", "startSlot", "endSlot", "colorIndex")
            course.flags("scheduleEnabled", "autoStudyMode")
            course.rows("extraSlots") {
                it.numbers("day", "startSlot", "endSlot")
                it.strings("room")
            }
            course.rows("todos") {
                it.strings("id", "title", "dueLabel", "sourceHint")
                it.flags("done")
                it.numbers("createdAt")
            }
            course.rows("knowledgePoints") {
                it.strings("id", "title", "summary", "mastery")
                it.numbers("importance")
            }
            course.rows("chapters") {
                it.strings("id", "title")
                it.flags("completed")
                it.numbers("keyPointsCount")
            }
            course.rows("notes") { it.strings("id", "title", "content", "dateLabel") }
            checkNode(course.getJSONObject("mindMap"))
        }
        root.rows("wrongQuestions") { question ->
            question.strings("id", "quizTitle", "prompt", "correctKey", "explanation")
            question.numbers("nextReviewDays")
            question.rows("options") { it.strings("key", "label") }
        }
        root.rows("reviewQueue") { review ->
            review.strings("id", "courseName", "knowledgePointTitle", "questionPrompt", "correctKey", "explanation", "dueLabel", "topicId", "goalId", "sourceId")
            review.numbers("stageIndex", "completedCount", "dueAt", "attempt", "mastery", "intervalDays", "difficulty")
            review.rows("options") { it.strings("key", "label") }
        }
    }

    private fun decode(source: String): PersistedAgentState =
        JSONTokener(source).let { reader ->
            val json = reader.nextValue() as JSONObject
            require(reader.nextClean() == '\u0000') { "Trailing data in state" }
            val schema = if (json.has("schema")) json.get("schema") else 1
            require(schema == 1 || schema == 2) { "Unsupported state version" }
            if (schema == 2) validateV2(json) else require(!json.has("agentLedger")) { "Missing state version" }
            // A partially written or foreign document is never a first launch.
            json.getJSONObject("soul")
            val fields = listOf("memories", "archives", "actionLogs", "courses", "wrongQuestions", "courseHubs", "reviewQueue")
            fields.forEach { key ->
                if (json.has(key) || json.optInt("schema", 1) == 2 || key in setOf("memories", "archives", "actionLogs")) {
                    json.getJSONArray(key)
                }
            }

            val soulObj = json.optJSONObject("soul")
            val presetKey = soulObj?.optString("preset", SoulPreset.WARM_BUDDY.key) ?: SoulPreset.WARM_BUDDY.key
            val preset = SoulPreset.entries.firstOrNull { it.key == presetKey } ?: SoulPreset.WARM_BUDDY
            val soul = AgentSoulConfig(
                agentName = soulObj?.optString("agentName", "小研")?.replace(Regex("[\\r\\n]+"), "")?.trim()?.ifBlank { "小研" } ?: "小研",
                userCallName = soulObj?.optString("userCallName", "你")?.replace(Regex("[\\r\\n]+"), "")?.trim()?.ifBlank { "你" } ?: "你",
                preset = preset,
                customPrompt = soulObj?.optString("customPrompt", "先说最重要的一件事，别堆长篇大论。") ?: "",
            )

            val memories = buildList {
                val arr = json.optJSONArray("memories") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val typeName = o.optString("type", MemoryType.PROFILE.name)
                    val type = MemoryType.entries.firstOrNull { it.name == typeName } ?: MemoryType.PROFILE
                    add(
                        MemoryItem(
                            id = o.optString("id", "m-$i"),
                            type = type,
                            content = o.optString("content", ""),
                            source = o.optString("source", "本地记忆"),
                            pinned = o.optBoolean("pinned", false),
                        ),
                    )
                }
            }.filter { it.content.isNotBlank() }

            val sampleArchiveMap = AgentSampleData.initialArchives().associateBy { it.id }
            val archives = buildList {
                val arr = json.optJSONArray("archives") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id", "a-$i")
                    val parsedSegments = buildList {
                        val sArr = o.optJSONArray("transcriptSegments") ?: JSONArray()
                        for (j in 0 until sArr.length()) {
                            val s = sArr.getJSONObject(j)
                            add(
                                AudioTranscriptSegment(
                                    timestampSec = s.optInt("timestampSec", 0),
                                    label = s.optString("label", "课堂片段"),
                                    text = s.optString("text", ""),
                                ),
                            )
                        }
                    }
                    val fallbackSample = sampleArchiveMap[id]
                    val segments = if (parsedSegments.isNotEmpty()) parsedSegments else fallbackSample?.transcriptSegments.orEmpty()
                    add(
                        ClassArchiveItem(
                            id = id,
                            courseId = o.optString("courseId", "").ifBlank { null },
                            courseName = o.optString("courseName", "未分类课程"),
                            topic = o.optString("topic", "课堂记录"),
                            dateLabel = o.optString("dateLabel", "今天"),
                            durationLabel = o.optString("durationLabel", "00:00"),
                            markerCount = o.optInt("markerCount", 0),
                            hasPendingTodo = o.optBoolean("hasPendingTodo", false),
                            durationSeconds = o.optInt("durationSeconds", fallbackSample?.durationSeconds ?: 2700).coerceAtLeast(1),
                            audioFilePath = o.optString("audioFilePath", "").ifBlank { null },
                            transcriptSegments = segments,
                        ),
                    )
                }
            }

            val actionLogs = buildList {
                val arr = json.optJSONArray("actionLogs") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ActionLogItem(
                            id = o.optString("id", "l-$i"),
                            title = o.optString("title", ""),
                            detail = o.optString("detail", ""),
                            undone = o.optBoolean("undone", false),
                            actionType = o.optString("actionType", "info"),
                            targetCourseId = o.optString("targetCourseId", "").ifBlank { null },
                            targetItemId = o.optString("targetItemId", "").ifBlank { null },
                            timestampLabel = o.optString("timestampLabel", "刚刚"),
                            reason = o.optString("reason", ""),
                            resultSummary = o.optString("resultSummary", ""),
                            expectedSchedule = o.optString("expectedSchedule", "").ifBlank { null },
                        ),
                    )
                }
            }.filter { it.title.isNotBlank() }

            val reviewQueue = buildList {
                val arr = json.optJSONArray("reviewQueue") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val opts = buildList {
                        val oArr = o.optJSONArray("options") ?: JSONArray()
                        for (j in 0 until oArr.length()) {
                            val opt = oArr.getJSONObject(j)
                            add(QuizOption(opt.optString("key"), opt.optString("label")))
                        }
                    }
                    val kp = o.optString("knowledgePointTitle", "").trim()
                    if (kp.isEmpty()) continue
                    add(
                        ReviewQueueItem(
                            id = o.optString("id", "rq-$i"),
                            courseId = o.optString("courseId", "").ifBlank { null },
                            courseName = o.optString("courseName", "通用课程"),
                            knowledgePointTitle = kp,
                            questionPrompt = o.optString("questionPrompt", kp),
                            options = opts,
                            correctKey = o.optString("correctKey", opts.firstOrNull()?.key ?: "A"),
                            explanation = o.optString("explanation", ""),
                            stageIndex = o.optInt("stageIndex", 0).coerceIn(0, 3),
                            dueLabel = o.optString("dueLabel", "1天轮 · 今日到期"),
                            completedCount = o.optInt("completedCount", 0),
                            lastReviewedLabel = o.optString("lastReviewedLabel", "").ifBlank { null },
                            topicId = o.optString("topicId", ""),
                            goalId = o.optString("goalId", ""),
                            dueAt = o.optLong("dueAt", 0L),
                            attempt = o.optInt("attempt", 0),
                            sourceId = o.optString("sourceId", ""),
                            mastery = o.optDouble("mastery", 0.6),
                            intervalDays = o.optInt("intervalDays", 1),
                            difficulty = o.optInt("difficulty", 2).coerceIn(1, 3),
                        ),
                    )
                }
            }

            val courses = buildList {
                val arr = json.optJSONArray("courses") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        CourseScheduleItem(
                            id = o.optString("id", "c-$i"),
                            title = o.optString("title", ""),
                            location = o.optString("location", ""),
                            dateKey = o.optString("dateKey", ""),
                            startTime = o.optString("startTime", ""),
                            endTime = o.optString("endTime", ""),
                        ),
                    )
                }
            }.filter { it.title.isNotBlank() }

            val wrongQuestions = buildList {
                val arr = json.optJSONArray("wrongQuestions") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val opts = buildList {
                        val oArr = o.optJSONArray("options") ?: JSONArray()
                        for (j in 0 until oArr.length()) {
                            val opt = oArr.getJSONObject(j)
                            add(QuizOption(opt.optString("key"), opt.optString("label")))
                        }
                    }
                    if (opts.size >= 2) {
                        add(
                            WrongQuestionItem(
                                id = o.optString("id", "wq-$i"),
                                quizTitle = o.optString("quizTitle", "错题复习"),
                                prompt = o.optString("prompt", ""),
                                options = opts,
                                correctKey = o.optString("correctKey", opts.first().key),
                                explanation = o.optString("explanation", ""),
                                nextReviewDays = o.optInt("nextReviewDays", 1),
                            ),
                        )
                    }
                }
            }.filter { it.prompt.isNotBlank() }

            val courseHubs = buildList {
                val arr = json.optJSONArray("courseHubs") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    add(
                        CourseHub(
                            id = o.optString("id", "course-$i"),
                            name = name,
                            teacher = o.optString("teacher", "任课教师"),
                            room = o.optString("room", ""),
                            scheduleDay = o.optInt("scheduleDay", 1).coerceIn(1, 7),
                            scheduleEnabled = o.optBoolean("scheduleEnabled", true),
                            startSlot = o.optInt("startSlot", 1).coerceIn(1, 10),
                            endSlot = o.optInt("endSlot", 2).coerceIn(1, 10),
                            timeRange = o.optString("timeRange", "08:00-09:40"),
                            credit = o.optString("credit", "2.0 学分"),
                            semester = o.optString("semester", "2026学年第一学期"),
                            examCountdown = o.optString("examCountdown", ""),
                            colorIndex = o.optInt("colorIndex", i % 8).coerceIn(0, 7),
                            weekRange = o.optString("weekRange", "第 1-16 周"),
                            autoStudyMode = o.optBoolean("autoStudyMode", false),
                            extraSlots = parseExtraSlots(o.optJSONArray("extraSlots")),
                            todos = parseTodos(o.optJSONArray("todos")),
                            knowledgePoints = parseKnowledgePoints(o.optJSONArray("knowledgePoints")),
                            chapters = parseChapters(o.optJSONArray("chapters")),
                            mindMap = o.optJSONObject("mindMap")?.let { parseMindMapNode(it) }
                                ?: CourseMindMapNode("mm-$i", "$name 知识框架"),
                            notes = parseNotes(o.optJSONArray("notes")),
                        ),
                    )
                }
            }

            // Reject lossy parses (malformed rows used to be silently filtered out and
            // immediately persisted, destroying the last recoverable copy).
            val sizes = listOf(memories.size, archives.size, actionLogs.size, courses.size, wrongQuestions.size, courseHubs.size, reviewQueue.size)
            fields.zip(sizes).forEach { (key, count) ->
                require((json.optJSONArray(key)?.length() ?: 0) == count) { "Invalid row in $key" }
            }
            val ledger = json.optString("agentLedger", "")
            if (ledger.isNotBlank()) com.classagent.app.agent.runtime.StudyJournal(ledger, mutableListOf())
            PersistedAgentState(
                soul = soul,
                memories = memories,
                archives = archives,
                actionLogs = actionLogs,
                acceptedCount = json.optInt("acceptedCount", 3),
                undoneCount = json.optInt("undoneCount", 0),
                dismissedCount = json.optInt("dismissedCount", 1),
                studyModeEnabled = json.optBoolean("studyModeEnabled", false),
                backendBaseUrl = ClassAgentApiClient.normalizeHttpsBaseUrl(
                    json.optString("backendBaseUrl", ClassAgentApiClient.DEFAULT_BASE_URL),
                ),
                courses = courses,
                wrongQuestions = wrongQuestions,
                courseHubs = courseHubs,
                reviewQueue = if (json.has("reviewQueue")) reviewQueue else AgentSampleData.initialReviewQueue(),
                autonomyLevelKey = json.optString("autonomyLevelKey", "standard").ifBlank { "standard" },
                agentPaused = json.optBoolean("agentPaused", false),
                onboardingCompleted = json.optBoolean("onboardingCompleted", false),
                monthlyCloudCalls = json.optInt("monthlyCloudCalls", 0),
                cloudCallsMonthKey = json.optString("cloudCallsMonthKey", ""),
                agentLedger = json.optString("agentLedger", ""),
                enableClassReminder = json.optBoolean("enableClassReminder", true),
                enableDailyBrief = json.optBoolean("enableDailyBrief", true),
                enableHomeworkPrompt = json.optBoolean("enableHomeworkPrompt", true),
            )
        }

    private fun encode(state: PersistedAgentState): String =
        JSONObject().apply {
                put("schema", 2)
                put("agentLedger", state.agentLedger)
                put("enableClassReminder", state.enableClassReminder)
                put("enableDailyBrief", state.enableDailyBrief)
                put("enableHomeworkPrompt", state.enableHomeworkPrompt)
                put(
                    "soul",
                    JSONObject().apply {
                        put("agentName", state.soul.agentName)
                        put("userCallName", state.soul.userCallName)
                        put("preset", state.soul.preset.key)
                        put("customPrompt", state.soul.customPrompt)
                    },
                )
                put(
                    "memories",
                    JSONArray().apply {
                        state.memories.forEach { m ->
                            put(
                                JSONObject().apply {
                                    put("id", m.id)
                                    put("type", m.type.name)
                                    put("content", m.content)
                                    put("source", m.source)
                                    put("pinned", m.pinned)
                                },
                            )
                        }
                    },
                )
                put(
                    "archives",
                    JSONArray().apply {
                        state.archives.forEach { a ->
                            put(
                                JSONObject().apply {
                                    put("id", a.id)
                                    if (!a.courseId.isNullOrBlank()) put("courseId", a.courseId)
                                    put("courseName", a.courseName)
                                    put("topic", a.topic)
                                    put("dateLabel", a.dateLabel)
                                    put("durationLabel", a.durationLabel)
                                    put("markerCount", a.markerCount)
                                    put("hasPendingTodo", a.hasPendingTodo)
                                    put("durationSeconds", a.durationSeconds)
                                    if (!a.audioFilePath.isNullOrBlank()) put("audioFilePath", a.audioFilePath)
                                    put(
                                        "transcriptSegments",
                                        JSONArray().apply {
                                            a.transcriptSegments.forEach { s ->
                                                put(
                                                    JSONObject().apply {
                                                        put("timestampSec", s.timestampSec)
                                                        put("label", s.label)
                                                        put("text", s.text)
                                                    },
                                                )
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
                put(
                    "actionLogs",
                    JSONArray().apply {
                        state.actionLogs.forEach { l ->
                            put(
                                JSONObject().apply {
                                    put("id", l.id)
                                    put("title", l.title)
                                    put("detail", l.detail)
                                    put("undone", l.undone)
                                    put("actionType", l.actionType)
                                    if (!l.targetCourseId.isNullOrBlank()) put("targetCourseId", l.targetCourseId)
                                    if (!l.targetItemId.isNullOrBlank()) put("targetItemId", l.targetItemId)
                                    put("timestampLabel", l.timestampLabel)
                                    if (l.reason.isNotBlank()) put("reason", l.reason)
                                    if (l.resultSummary.isNotBlank()) put("resultSummary", l.resultSummary)
                                    if (!l.expectedSchedule.isNullOrBlank()) put("expectedSchedule", l.expectedSchedule)
                                },
                            )
                        }
                    },
                )
                put(
                    "reviewQueue",
                    JSONArray().apply {
                        state.reviewQueue.forEach { r ->
                            put(
                                JSONObject().apply {
                                    put("id", r.id)
                                    if (!r.courseId.isNullOrBlank()) put("courseId", r.courseId)
                                    put("courseName", r.courseName)
                                    put("knowledgePointTitle", r.knowledgePointTitle)
                                    put("questionPrompt", r.questionPrompt)
                                    put("correctKey", r.correctKey)
                                    put("explanation", r.explanation)
                                    put("stageIndex", r.stageIndex)
                                    put("dueLabel", r.dueLabel)
                                    put("completedCount", r.completedCount)
                                    if (!r.lastReviewedLabel.isNullOrBlank()) put("lastReviewedLabel", r.lastReviewedLabel)
                                    put("topicId", r.topicId)
                                    put("goalId", r.goalId)
                                    put("dueAt", r.dueAt)
                                    put("attempt", r.attempt)
                                    put("sourceId", r.sourceId)
                                    put("mastery", r.mastery)
                                    put("intervalDays", r.intervalDays)
                                    put("difficulty", r.difficulty)
                                    put(
                                        "options",
                                        JSONArray().apply {
                                            r.options.forEach { opt ->
                                                put(
                                                    JSONObject().apply {
                                                        put("key", opt.key)
                                                        put("label", opt.label)
                                                    },
                                                )
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
                put("acceptedCount", state.acceptedCount)
                put("undoneCount", state.undoneCount)
                put("dismissedCount", state.dismissedCount)
                put("studyModeEnabled", state.studyModeEnabled)
                put("backendBaseUrl", state.backendBaseUrl)
                put("autonomyLevelKey", state.autonomyLevelKey)
                put("agentPaused", state.agentPaused)
                put("onboardingCompleted", state.onboardingCompleted)
                put("monthlyCloudCalls", state.monthlyCloudCalls)
                put("cloudCallsMonthKey", state.cloudCallsMonthKey)
                put(
                    "courses",
                    JSONArray().apply {
                        state.courses.forEach { c ->
                            put(
                                JSONObject().apply {
                                    put("id", c.id)
                                    put("title", c.title)
                                    put("location", c.location)
                                    put("dateKey", c.dateKey)
                                    put("startTime", c.startTime)
                                    put("endTime", c.endTime)
                                },
                            )
                        }
                    },
                )
                put(
                    "wrongQuestions",
                    JSONArray().apply {
                        state.wrongQuestions.forEach { w ->
                            put(
                                JSONObject().apply {
                                    put("id", w.id)
                                    put("quizTitle", w.quizTitle)
                                    put("prompt", w.prompt)
                                    put("correctKey", w.correctKey)
                                    put("explanation", w.explanation)
                                    put("nextReviewDays", w.nextReviewDays)
                                    put(
                                        "options",
                                        JSONArray().apply {
                                            w.options.forEach { opt ->
                                                put(JSONObject().apply {
                                                    put("key", opt.key)
                                                    put("label", opt.label)
                                                })
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
                put(
                    "courseHubs",
                    JSONArray().apply {
                        state.courseHubs.forEach { c ->
                            put(
                                JSONObject().apply {
                                    put("id", c.id)
                                    put("name", c.name)
                                    put("teacher", c.teacher)
                                    put("room", c.room)
                                    put("scheduleDay", c.scheduleDay)
                                    put("scheduleEnabled", c.scheduleEnabled)
                                    put("startSlot", c.startSlot)
                                    put("endSlot", c.endSlot)
                                    put("timeRange", c.timeRange)
                                    put("credit", c.credit)
                                    put("semester", c.semester)
                                    put("examCountdown", c.examCountdown)
                                    put("colorIndex", c.colorIndex)
                                    put("weekRange", c.weekRange)
                                    put("autoStudyMode", c.autoStudyMode)
                                    put("extraSlots", encodeExtraSlots(c.extraSlots))
                                    put("todos", encodeTodos(c.todos))
                                    put("knowledgePoints", encodeKnowledgePoints(c.knowledgePoints))
                                    put("chapters", encodeChapters(c.chapters))
                                    put("mindMap", encodeMindMapNode(c.mindMap))
                                    put("notes", encodeNotes(c.notes))
                                },
                            )
                        }
                    },
                )
        }.toString()

    private fun parseExtraSlots(arr: JSONArray?): List<CourseTimeSlot> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                CourseTimeSlot(
                    day = o.optInt("day", 1).coerceIn(1, 7),
                    startSlot = o.optInt("startSlot", 1).coerceIn(1, 10),
                    endSlot = o.optInt("endSlot", 2).coerceIn(1, 10),
                    room = o.optString("room", ""),
                ),
            )
        }
    }

    private fun encodeExtraSlots(items: List<CourseTimeSlot>): JSONArray = JSONArray().apply {
        items.forEach { s ->
            put(
                JSONObject().apply {
                    put("day", s.day)
                    put("startSlot", s.startSlot)
                    put("endSlot", s.endSlot)
                    put("room", s.room)
                },
            )
        }
    }

    private fun parseTodos(arr: JSONArray?): List<CourseTodoItem> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "").trim()
            require(title.isNotEmpty())
            add(
                CourseTodoItem(
                    id = o.optString("id", "todo-$i"),
                    title = title,
                    dueLabel = o.optString("dueLabel", "待定"),
                    done = o.optBoolean("done", false),
                    sourceHint = o.optString("sourceHint", "手动添加"),
                    createdAt = o.optLong("createdAt", Regex("""\d{13}""").find(o.optString("id"))?.value?.toLongOrNull() ?: 0L),
                ),
            )
        }
    }

    private fun encodeTodos(items: List<CourseTodoItem>): JSONArray = JSONArray().apply {
        items.forEach { t ->
            put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("dueLabel", t.dueLabel)
                    put("done", t.done)
                    put("sourceHint", t.sourceHint)
                    put("createdAt", t.createdAt)
                },
            )
        }
    }

    private fun parseKnowledgePoints(arr: JSONArray?): List<CourseKnowledgePoint> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "").trim()
            require(title.isNotEmpty())
            val mastery = KnowledgeMastery.entries.firstOrNull { it.name == o.optString("mastery") }
                ?: KnowledgeMastery.LEARNING
            add(
                CourseKnowledgePoint(
                    id = o.optString("id", "kp-$i"),
                    title = title,
                    summary = o.optString("summary", ""),
                    mastery = mastery,
                    importance = o.optInt("importance", 2).coerceIn(1, 3),
                ),
            )
        }
    }

    private fun encodeKnowledgePoints(items: List<CourseKnowledgePoint>): JSONArray = JSONArray().apply {
        items.forEach { k ->
            put(
                JSONObject().apply {
                    put("id", k.id)
                    put("title", k.title)
                    put("summary", k.summary)
                    put("mastery", k.mastery.name)
                    put("importance", k.importance)
                },
            )
        }
    }

    private fun parseChapters(arr: JSONArray?): List<CourseChapterItem> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "").trim()
            require(title.isNotEmpty())
            add(
                CourseChapterItem(
                    id = o.optString("id", "ch-$i"),
                    title = title,
                    completed = o.optBoolean("completed", false),
                    keyPointsCount = o.optInt("keyPointsCount", 3),
                ),
            )
        }
    }

    private fun encodeChapters(items: List<CourseChapterItem>): JSONArray = JSONArray().apply {
        items.forEach { ch ->
            put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("title", ch.title)
                    put("completed", ch.completed)
                    put("keyPointsCount", ch.keyPointsCount)
                },
            )
        }
    }

    private fun parseMindMapNode(o: JSONObject): CourseMindMapNode {
        val mastery = KnowledgeMastery.entries.firstOrNull { it.name == o.optString("mastery") }
            ?: KnowledgeMastery.LEARNING
        val children = buildList {
            val arr = o.optJSONArray("children") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                add(parseMindMapNode(c))
            }
        }
        return CourseMindMapNode(
            id = o.optString("id", "mm-${System.nanoTime()}"),
            title = o.optString("title", "节点"),
            mastery = mastery,
            children = children,
        )
    }

    private fun encodeMindMapNode(node: CourseMindMapNode): JSONObject = JSONObject().apply {
        put("id", node.id)
        put("title", node.title)
        put("mastery", node.mastery.name)
        put(
            "children",
            JSONArray().apply {
                node.children.forEach { put(encodeMindMapNode(it)) }
            },
        )
    }

    private fun parseNotes(arr: JSONArray?): List<CourseNoteItem> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("title", "").trim()
            require(title.isNotEmpty())
            add(
                CourseNoteItem(
                    id = o.optString("id", "note-$i"),
                    title = title,
                    content = o.optString("content", ""),
                    dateLabel = o.optString("dateLabel", "今天"),
                ),
            )
        }
    }

    private fun encodeNotes(items: List<CourseNoteItem>): JSONArray = JSONArray().apply {
        items.forEach { n ->
            put(
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("content", n.content)
                    put("dateLabel", n.dateLabel)
                },
            )
        }
    }

    private fun defaults() = PersistedAgentState(
        soul = AgentSoulConfig(),
        memories = AgentSoulEngine.initialMemories(),
        archives = AgentSampleData.initialArchives(),
        actionLogs = AgentSampleData.initialLogs(),
        acceptedCount = 3,
        undoneCount = 0,
        dismissedCount = 1,
        studyModeEnabled = false,
        backendBaseUrl = ClassAgentApiClient.DEFAULT_BASE_URL,
        courseHubs = CourseSampleData.initialCourses(),
        reviewQueue = AgentSampleData.initialReviewQueue(),
    )
}
