package com.classagent.app.data

import android.content.Context
import com.classagent.app.ui.ActionLogItem
import com.classagent.app.ui.AgentSampleData
import com.classagent.app.ui.AgentSoulConfig
import com.classagent.app.ui.AgentSoulEngine
import com.classagent.app.ui.ClassArchiveItem
import com.classagent.app.ui.MemoryItem
import com.classagent.app.ui.MemoryType
import com.classagent.app.ui.QuizOption
import com.classagent.app.ui.SoulPreset
import com.classagent.app.ui.WrongQuestionItem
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

            val archives = buildList {
                val arr = json.optJSONArray("archives") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ClassArchiveItem(
                            id = o.optString("id", "a-$i"),
                            courseName = o.optString("courseName", "未分类课程"),
                            topic = o.optString("topic", "课堂记录"),
                            dateLabel = o.optString("dateLabel", "今天"),
                            durationLabel = o.optString("durationLabel", "00:00"),
                            markerCount = o.optInt("markerCount", 0),
                            hasPendingTodo = o.optBoolean("hasPendingTodo", false),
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
                        ),
                    )
                }
            }.filter { it.title.isNotBlank() }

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

            PersistedAgentState(
                soul = soul,
                memories = if (memories.isEmpty()) AgentSoulEngine.initialMemories() else memories,
                archives = if (archives.isEmpty()) AgentSampleData.initialArchives() else archives,
                actionLogs = if (actionLogs.isEmpty()) AgentSampleData.initialLogs() else actionLogs,
                acceptedCount = json.optInt("acceptedCount", 3),
                undoneCount = json.optInt("undoneCount", 0),
                dismissedCount = json.optInt("dismissedCount", 1),
                studyModeEnabled = json.optBoolean("studyModeEnabled", false),
                backendBaseUrl = json.optString("backendBaseUrl", ClassAgentApiClient.DEFAULT_BASE_URL)
                    .ifBlank { ClassAgentApiClient.DEFAULT_BASE_URL }
                    .let { saved ->
                        if (saved == "http://10.0.2.2:8000/api/v1") ClassAgentApiClient.DEFAULT_BASE_URL else saved
                    },
                courses = courses,
                wrongQuestions = wrongQuestions,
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
            }
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val target = File(context.filesDir, FILE_NAME)
            tmp.writeText(root.toString(), Charsets.UTF_8)
            tmp.renameTo(target)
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
    )
}
