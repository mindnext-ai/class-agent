package com.classagent.app.data

import com.classagent.app.agent.runtime.StudyJournal
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.AudioTranscriptSegment
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.ReviewQueueItem
import com.classagent.app.domain.model.WrongQuestionItem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AgentLocalStoreRegressionTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val options = listOf(QuizOption("A", "3"), QuizOption("B", "4"))

    @Test
    fun p003_fullQueueHistoryAndRecordingOwnershipSurviveColdStart() {
        val directory = temporary.newFolder()
        val files = AgentLocalStore.files(directory)
        val first = files.load().copy(
            actionLogs = List(51) { ActionLogItem("a$it", "撤销", "日程", expectedSchedule = "slot-$it") },
            reviewQueue = List(81) {
                ReviewQueueItem(
                    "r$it", "course", "数学", "概念$it", "2+2", options, "B", "4",
                    topicId = "t$it", goalId = "g$it", dueAt = 1_800_000_000_000L + it, attempt = 1,
                    sourceId = "s$it", mastery = 0.25, intervalDays = 3,
                )
            },
            wrongQuestions = List(61) { WrongQuestionItem("q$it", "数学", "2+2", options, "B", "4") },
            archives = List(2) {
                ClassArchiveItem(
                    "a$it", "数学", "课$it", "今天", "00:15", 1, false,
                    durationSeconds = 15,
                    audioFilePath = "/private/$it.wav",
                    transcriptSegments = listOf(AudioTranscriptSegment(3, "重要", "原句$it")),
                    courseId = "course-$it",
                )
            },
            agentLedger = StudyJournal("", mutableListOf()).let { it.encode(emptyList(), it.budget) },
            enableClassReminder = false,
            enableDailyBrief = false,
            enableHomeworkPrompt = false,
        )
        files.save(first)
        assertEquals(first, AgentLocalStore.files(directory).load())
    }

    @Test
    fun p004_badPrimaryCannotBeOverwrittenEvenWhenCallerAttemptsToSaveDefaults() {
        val dir = temporary.newFolder()
        val files = AgentLocalStore.files(dir)
        val empty = files.load()
        val old = empty.copy(acceptedCount = 7)
        files.save(old)
        files.save(old.copy(acceptedCount = 8))
        val target = File(dir, "class_agent_state.json")
        target.writeText("{\"soul\":")
        assertThrows(Exception::class.java) { files.load() }
        assertThrows(Exception::class.java) { files.save(empty) }
        assertEquals("{\"soul\":", target.readText())
        assertTrue(files.hasBackup())
        files.restoreBackup()
        assertEquals(old, files.load())
        assertEquals("{\"soul\":", dir.listFiles()!!.single { it.extension == "damaged" }.readText())
    }

    @Test
    fun p004_legacyReadMigratesAndLossyRowsAndUnknownVersionsStopPersistence() {
        val dir = temporary.newFolder()
        val files = AgentLocalStore.files(dir)
        val empty = files.load()
        files.save(empty)
        val target = File(dir, "class_agent_state.json")
        val legacy = JSONObject(target.readText()).apply { remove("schema"); remove("agentLedger") }
        target.writeText(legacy.toString())
        assertEquals(empty, files.load())
        files.save(empty)
        val good = target.readText()
        assertEquals(2, JSONObject(good).getInt("schema"))
        val malformed = JSONObject(good).apply { getJSONArray("reviewQueue").put(JSONObject()) }
        for (source in listOf("{}", malformed.toString(), JSONObject(good).put("schema", 999).toString(), good + "x")) {
            target.writeText(source)
            assertThrows(Exception::class.java) { files.load() }
            assertThrows(Exception::class.java) { files.save(empty) }
            assertEquals(source, target.readText())
        }
    }

    @Test
    fun p004_schemaTwoRejectsMissingOrMistypedNestedFieldsWithoutOverwritingEitherGeneration() {
        val dir = temporary.newFolder()
        val files = AgentLocalStore.files(dir)
        val empty = files.load()
        val course = CourseHub(
            "c", "数学", "教师", "教室", 1, 1, 2, "08:00-09:40", "3 学分",
            mindMap = CourseMindMapNode("mm", "数学"),
            notes = listOf(CourseNoteItem("n", "极限", "原始正文", "今天")),
        )
        files.save(empty)
        files.save(empty.copy(courseHubs = listOf(course)))
        val primary = File(dir, "class_agent_state.json")
        val backup = File(dir, "class_agent_state.json.bak")
        val good = primary.readText()
        val previous = backup.readText()
        fun corrupt(change: (JSONObject, JSONObject) -> Unit) {
            val json = JSONObject(good)
            change(json, json.getJSONArray("courseHubs").getJSONObject(0))
            val damaged = json.toString()
            primary.writeText(damaged)
            assertThrows(Exception::class.java) { files.load() }
            assertThrows(Exception::class.java) { files.save(empty) }
            assertEquals(damaged, primary.readText())
            assertEquals(previous, backup.readText())
        }
        corrupt { _, hub -> hub.put("notes", JSONObject()) }
        corrupt { _, hub -> hub.remove("todos") }
        corrupt { _, hub -> hub.getJSONArray("notes").getJSONObject(0).remove("content") }
        corrupt { _, hub -> hub.getJSONObject("mindMap").put("children", false) }
        corrupt { root, _ -> root.remove("agentLedger") }
        corrupt { root, _ -> root.put("agentLedger", 0) }
        corrupt { root, _ -> root.remove("schema") }
    }

    @Test
    fun p004_publishFailureIsObservableAndNeverReplacesCommittedBytes() {
        val dir = temporary.newFolder()
        val target = File(dir, "state")
        target.writeText("17")
        val files = StateFiles(target, { 0 }, { it.toInt() }, { it.toString() }) { tmp, dest ->
            if (dest == target) throw IOException("rename denied")
            tmp.copyTo(dest)
        }
        assertThrows(IOException::class.java) { files.save(24) }
        assertEquals(17, files.load())
        assertEquals("17", File(dir, "state.bak").readText())
    }

    @Test
    fun p004_unreadableFileOrInterruptedFirstSaveIsNotAnEmptyInstall() {
        val dir = temporary.newFolder()
        val target = File(dir, "state")
        val files = StateFiles(target, { 0 }, { it.toInt() }, { it.toString() })
        assertEquals(0, files.load())
        assertFalse(files.hasBackup())
        File(dir, "state.tmp").writeText("45")
        assertThrows(IOException::class.java) { files.load() }
        assertThrows(IOException::class.java) { files.save(0) }
        files.restoreBackup()
        assertEquals(45, files.load())
        val unreadable = StateFiles(dir, { 0 }, { it.toInt() }, { it.toString() })
        assertThrows(IOException::class.java) { unreadable.load() }
        assertThrows(IOException::class.java) { unreadable.save(0) }
    }
}
