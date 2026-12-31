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
)

/**
 * Lightweight zero-dependency local persistence using atomic JSON file writes in filesDir.
 * Ensures Soul, Long-Term Memories, Class Archives, Action Logs, Courses, Wrong Questions,
 * Study Mode, and Rapport survive app restarts and device reboots cleanly.
 */
object AgentLocalStore {
    private const val FILE_NAME = "class_agent_state.json"

    fun load(context: Context): PersistedAgentState {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return defaults()
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))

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
                    val o = arr.optJSONObject(i) ?: continue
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
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "a-$i")
                    val parsedSegments = buildList {
                        val sArr = o.optJSONArray("transcriptSegments") ?: JSONArray()
                        for (j in 0 until sArr.length()) {
                            val s = sArr.optJSONObject(j) ?: continue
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
                            courseName = o.optString("courseName", "未分类课程"),
                            topic = o.optString("topic", "课堂记录"),
                            dateLabel = o.optString("dateLabel", "今天"),
                            durationLabel = o.optString("durationLabel", "00:00"),
                            markerCount = o.optInt("markerCount", 0),
                            hasPendingTodo = o.optBoolean("hasPendingTodo", false),
                            durationSeconds = o.optInt("durationSeconds", fallbackSample?.durationSeconds ?: 2700),
                            audioFilePath = o.optString("audioFilePath", "").ifBlank { null },
                            transcriptSegments = segments,
                        ),
                    )
                }
            }

            val actionLogs = buildList {
                val arr = json.optJSONArray("actionLogs") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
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
                        ),
                    )
                }
            }.filter { it.title.isNotBlank() }

            val reviewQueue = buildList {
                val arr = json.optJSONArray("reviewQueue") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val opts = buildList {
                        val oArr = o.optJSONArray("options") ?: JSONArray()
                        for (j in 0 until oArr.length()) {
                            val opt = oArr.optJSONObject(j) ?: continue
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
                        ),
                    )
                }
            }

            val courses = buildList {
                val arr = json.optJSONArray("courses") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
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
                    val o = arr.optJSONObject(i) ?: continue
                    val opts = buildList {
                        val oArr = o.optJSONArray("options") ?: JSONArray()
                        for (j in 0 until oArr.length()) {
                            val opt = oArr.optJSONObject(j) ?: continue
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
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    add(
                        CourseHub(
                            id = o.optString("id", "course-$i"),
                            name = name,
                            teacher = o.optString("teacher", "任课教师"),
                            room = o.optString("room", ""),
                            scheduleDay = o.optInt("scheduleDay", 1).coerceIn(1, 7),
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

            PersistedAgentState(
                soul = soul,
                memories = if (memories.isEmpty()) AgentSoulEngine.initialMemories() else memories,
                archives = if (archives.isEmpty()) AgentSampleData.initialArchives() else archives,
                actionLogs = if (actionLogs.isEmpty()) AgentSampleData.initialLogs() else actionLogs,
                acceptedCount = json.optInt("acceptedCount", 3),
                undoneCount = json.optInt("undoneCount", 0),
                dismissedCount = json.optInt("dismissedCount", 1),
                studyModeEnabled = json.optBoolean("studyModeEnabled", false),
                backendBaseUrl = ClassAgentApiClient.normalizeHttpsBaseUrl(
                    json.optString("backendBaseUrl", ClassAgentApiClient.DEFAULT_BASE_URL),
                ),
                courses = courses,
                wrongQuestions = wrongQuestions,
                courseHubs = if (courseHubs.isEmpty()) CourseSampleData.initialCourses() else courseHubs,
                reviewQueue = if (json.has("reviewQueue")) reviewQueue else AgentSampleData.initialReviewQueue(),
                autonomyLevelKey = json.optString("autonomyLevelKey", "standard").ifBlank { "standard" },
                agentPaused = json.optBoolean("agentPaused", false),
                onboardingCompleted = json.optBoolean("onboardingCompleted", false),
                monthlyCloudCalls = json.optInt("monthlyCloudCalls", 0),
                cloudCallsMonthKey = json.optString("cloudCallsMonthKey", ""),
            )
        }.getOrElse { defaults() }
    }

    fun save(context: Context, state: PersistedAgentState) {
        runCatching {
            val root = JSONObject().apply {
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
                        state.actionLogs.take(50).forEach { l ->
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
                                },
                            )
                        }
                    },
                )
                put(
                    "reviewQueue",
                    JSONArray().apply {
                        state.reviewQueue.take(80).forEach { r ->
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
                        state.wrongQuestions.take(60).forEach { w ->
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
            }
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val target = File(context.filesDir, FILE_NAME)
            tmp.writeText(root.toString(), Charsets.UTF_8)
            tmp.renameTo(target)
        }
    }

    private fun parseExtraSlots(arr: JSONArray?): List<CourseTimeSlot> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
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
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isEmpty()) continue
            add(
                CourseTodoItem(
                    id = o.optString("id", "todo-$i"),
                    title = title,
                    dueLabel = o.optString("dueLabel", "待定"),
                    done = o.optBoolean("done", false),
                    sourceHint = o.optString("sourceHint", "手动添加"),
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
                },
            )
        }
    }

    private fun parseKnowledgePoints(arr: JSONArray?): List<CourseKnowledgePoint> = buildList {
        if (arr == null) return@buildList
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isEmpty()) continue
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
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isEmpty()) continue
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
                val c = arr.optJSONObject(i) ?: continue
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
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").trim()
            if (title.isEmpty()) continue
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
