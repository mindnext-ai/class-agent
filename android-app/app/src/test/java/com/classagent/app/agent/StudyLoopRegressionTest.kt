package com.classagent.app.agent

import com.classagent.app.agent.decision.AgentBudgetGovernor
import com.classagent.app.agent.decision.AgentPlanner
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.AgentToolRegistry
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.agent.perception.AgentEventBus
import com.classagent.app.agent.perception.InMemoryPerceptionStore
import com.classagent.app.agent.runtime.AgentRecordingPipeline
import com.classagent.app.agent.runtime.ComposeAgentWorkspaceGateway
import com.classagent.app.agent.runtime.StudyEvidence
import com.classagent.app.agent.trust.AgentRuntimeCoordinator
import com.classagent.app.agent.trust.AgentTrustConfig
import com.classagent.app.agent.trust.AutonomyLevel
import com.classagent.app.agent.verification.AgentVerifier
import com.classagent.app.domain.model.ActionLogItem
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.ClassArchiveItem
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.ReviewQueueItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyLoopRegressionTest {
    private class Fixture {
        var now = 1_800_000_000_000L
        var trust = AgentTrustConfig()
        var proposal: (suspend (String, String) -> String?)? = null
        val hub = CourseHub("c", "英语", "陈", "101", 2, 1, 2, "08:00-09:40", "2", mindMap = CourseMindMapNode("mm", "英语"))
        val hubs = mutableListOf(hub)
        val reviews = mutableListOf<ReviewQueueItem>()
        val archives = mutableListOf(ClassArchiveItem("rec-x", "英语", "课堂", "今天", "2m", 0, false, courseId = "c"))
        val feed = mutableListOf<ChatEntry>()
        val log = mutableListOf<ActionLogItem>()
        val bus = AgentEventBus(InMemoryPerceptionStore())
        val gateway = ComposeAgentWorkspaceGateway(hubs, reviews, feed, { _, _, _ -> true })
        lateinit var budget: AgentBudgetGovernor

        fun open(saved: String = ""): AgentRecordingPipeline {
            val registry = AgentToolRegistry(gateway)
            budget = AgentBudgetGovernor()
            val planner = AgentPlanner(registry, budget, llmClient = proposal)
            val coordinator = AgentRuntimeCoordinator(bus, registry, budget, planner, AgentVerifier(registry, budget))
            return AgentRecordingPipeline(
                coordinator, { log.add(it) }, clockMs = { now }, courses = hubs, reviews = reviews, archives = archives,
                feed = feed, gateway = gateway, liveTrust = { trust }, saved = saved,
            )
        }

        fun latest() = feed.filterIsInstance<ChatEntry.QuizCard>().last()

        fun answer(card: ChatEntry.QuizCard, correct: Boolean): ChatEntry.QuizCard {
            val answers = card.questions.associate { q ->
                q.id to if (correct) q.correctKey else q.options.first { it.key != q.correctKey }.key
            }
            return card.copy(selectedAnswers = answers)
        }
    }

    private suspend fun record(loop: AgentRecordingPipeline, text: String? = "今天学习主谓一致的基本规则。明天提交实验报告。") =
        loop.onRecordingCompleted("c", "英语", "随堂", text, 120f, sessionId = "rec-x")

    @Test
    fun wrongAnswerCreatesRealDueDateAndRecheckAdjustsIntervalAcrossRestart() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        assertTrue(record(loop).quizCreated)
        val card = f.latest()
        assertTrue(card.questions.all { it.explanation.contains("主谓一致") || it.explanation.contains("实验报告") })
        val first = card.questions.first()
        val original = f.answer(card, true)
        val graded = original.copy(selectedAnswers = original.selectedAnswers + (first.id to first.options.first { it.key != first.correctKey }.key))
        assertTrue(loop.submit(graded))
        assertTrue(loop.submit(graded))
        assertEquals(0.25, f.reviews.single().mastery, 0.0001)
        assertEquals(1, f.reviews.single().difficulty)
        assertEquals(f.now + 86_400_000L, f.reviews.single().dueAt)
        assertEquals(0.25, f.bus.mastery("c", f.reviews.single().topicId)!!.mastery, 0.0001)
        f.feed[0] = graded.copy(submitted = true)
        val saved = loop.serialize()
        f.feed.clear()
        val restored = f.open(saved)
        restored.reconcile(false)
        assertTrue(f.feed.isEmpty())
        f.now += 86_400_000L
        restored.reconcile(false)
        restored.reconcile(false)
        assertEquals(1, f.feed.size)
        assertEquals(2, f.latest().questions.single().options.size)
        assertTrue(restored.submit(f.answer(f.latest(), true)))
        assertEquals(3, f.reviews.single().intervalDays)
        assertEquals(f.now + 3 * 86_400_000L, f.reviews.single().dueAt)
        f.now = f.reviews.single().dueAt
        restored.reconcile(false)
        assertTrue(restored.submit(f.answer(f.latest(), false)))
        assertEquals(1, f.reviews.single().intervalDays)
        assertEquals(3, f.reviews.single().attempt)
    }

    @Test
    fun quietReviewPendingSurvivesRestartPauseResistsConfirmationAndDuplicateIsIgnored() = runBlocking {
        val f = Fixture()
        f.trust = AgentTrustConfig(AutonomyLevel.QUIET)
        val loop = f.open()
        record(loop)
        assertTrue(f.hubs.single().notes.isEmpty())
        assertEquals(3, loop.approvals.size)
        val after = f.open(loop.serialize())
        val key = after.approvals.single { it.call.toolName == "summarize_recording" }.call.idempotencyKey
        f.trust = f.trust.copy(paused = true)
        assertFalse(after.decide(key, true))
        after.reconcile(true)
        assertTrue(f.hubs.single().notes.isEmpty())
        f.trust = f.trust.copy(paused = false)
        assertTrue(after.decide(key, true))
        assertFalse(after.decide(key, true))
        after.approvals.forEach { assertTrue(after.decide(it.call.idempotencyKey, false)) }
        record(after)
        assertTrue(after.approvals.isEmpty())
        assertEquals(1, f.hubs.single().notes.size)
        assertTrue(f.feed.isEmpty())
    }

    @Test
    fun failedOrSilentRecordingCannotProduceActionsAndNegationCannotCreateHomework() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        record(loop, null)
        loop.reconcile(true)
        assertTrue(f.feed.isEmpty())
        assertTrue(f.hubs.single().notes.isEmpty())
        record(loop, "明天不上课，不用交作业。")
        assertTrue(f.hubs.single().todos.isEmpty())
        assertTrue(loop.approvals.isEmpty())
    }

    @Test
    fun pauseWhileModelIsThinkingHasNoWritesUntilReevaluated() = runBlocking {
        val f = Fixture()
        f.proposal = { _, snapshot ->
            assertFalse(snapshot.contains("主谓一致"))
            f.trust = AgentTrustConfig(paused = true)
            null
        }
        val loop = f.open()
        assertTrue(record(loop).deferredPaused)
        loop.replayOfflineActions(true)
        assertTrue(f.hubs.single().notes.isEmpty())
        f.trust = AgentTrustConfig()
        loop.reconcile(false)
        assertEquals(1, f.hubs.single().notes.size)
        assertEquals(1, f.hubs.single().todos.size)
    }

    @Test
    fun constrainedModelCanOrderStepsButCannotChooseAnotherCourseOrInventTools() = runBlocking {
        val f = Fixture()
        val order = """{"goals":[{"type":"ORGANIZE","title":"整理","reason":"课后","steps":[{"tool":"generate_quiz","params":{}},{"tool":"summarize_recording","params":{}},{"tool":"extract_assignments","params":{}}]}]}"""
        f.proposal = { _, _ -> order }
        record(f.open())
        assertTrue(f.log.first().reason.contains("llm"))
        assertTrue(f.log.first().title.contains("原文题"))
        val bad = Fixture()
        bad.proposal = { _, _ -> order.replace("{}", """{"courseId":"other"}""") }
        record(bad.open())
        assertTrue(bad.log.first().reason.contains("rule_fallback"))
        assertEquals(1, bad.hubs.single().notes.size)
    }

    @Test
    fun restartPreservesLimitsAndBudgetDeferredStepsRunOnceNextDay() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        repeat(10) { assertTrue(f.budget.consumeAction()) }
        record(loop)
        val restored = f.open(loop.serialize())
        assertFalse(f.budget.canExecuteAction())
        restored.reconcile(true)
        assertTrue(f.hubs.single().notes.isEmpty())
        f.now += 86_400_000L
        restored.reconcile(true)
        restored.reconcile(true)
        assertEquals(1, f.hubs.single().notes.size)
        assertEquals(3, f.budget.state.dailyActionsUsed)
    }

    @Test
    fun undoSurvivesRestartAndCannotDeleteLaterEdits() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        record(loop)
        val restored = f.open(loop.serialize())
        val hub = f.hubs.single()
        val note = hub.notes.single()
        val logId = f.log.single { it.targetItemId == note.id }.id
        f.hubs[0] = hub.copy(notes = listOf(note.copy(content = "用户刚刚编辑过")))
        assertFalse(restored.undo(logId))
        assertEquals("用户刚刚编辑过", f.hubs.single().notes.single().content)
        val other = f.log.single { it.targetItemId == hub.todos.single().id }.id
        assertTrue(restored.undo(other))
        assertFalse(restored.undo(other))
        assertTrue(f.hubs.single().todos.isEmpty())
    }

    @Test
    fun wrongCourseAndInvalidKeyFailClosedAndUndoInvalidatesIdempotencyKey() {
        val f = Fixture()
        val registry = AgentToolRegistry(f.gateway)
        val call = AgentToolCall("one", "create_todo", mapOf("courseId" to "c", "title" to "实验"))
        assertEquals(ToolExecutionStatus.FAILED, registry.execute(call.copy(params = call.params + ("courseId" to "no"))).status)
        assertTrue(f.hubs.single().todos.isEmpty())
        val first = registry.execute(call)
        assertEquals(ToolExecutionStatus.EXECUTED, first.status)
        assertTrue(registry.undo(first.undoToken!!))
        assertEquals(ToolExecutionStatus.EXECUTED, registry.execute(call).status)
        assertEquals(1, f.hubs.single().todos.size)
        val q = StudyEvidence.questions("c", "rec-x", "今天学习主谓一致的基本规则", 1).single()
        assertFalse(StudyEvidence.valid(q.copy(correctKey = "Z")))
        assertFalse(StudyEvidence.valid(q.copy(options = q.options + q.options.first())))
        assertTrue(StudyEvidence.questions("c", "rec-x", "短", 3).isEmpty())
    }

    @Test
    fun quizDraftSurvivesRestartWithAnswersAndFreeText() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        record(loop)
        val draft = f.answer(f.latest(), false).copy(openPrompt = "为什么", openAnswer = "我的思路")
        f.feed[0] = draft
        val saved = loop.serialize()
        f.feed.clear()
        val restored = f.open(saved)
        val logId = f.log.single { it.targetItemId == draft.id }.id
        assertFalse(restored.undo(logId))
        assertEquals(draft, f.latest())
    }

    @Test
    fun crashAfterSqliteGradeBeforeWorkspaceCommitDoesNotPenalizeTwice() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        record(loop)
        val draft = f.answer(f.latest(), false)
        val beforeCommit = loop.serialize()
        loop.acknowledgeSaved()
        assertTrue(loop.submit(draft))
        val savedScores = f.reviews.associate { it.topicId to it.mastery }
        assertTrue(savedScores.isNotEmpty())
        f.reviews.clear()
        f.feed.clear()
        f.now += 3 * 3_600_000L
        val recovered = f.open(beforeCommit)
        assertTrue(recovered.submit(draft))
        recovered.reconcile(false)
        assertEquals(savedScores, f.reviews.associate { it.topicId to it.mastery })
        assertTrue(f.reviews.all { it.attempt == 1 })
    }

    @Test
    fun reviewsRespectRemainingBudgetAndSortByDueDateThenMastery() = runBlocking {
        val f = Fixture()
        val loop = f.open()
        record(loop)
        assertTrue(loop.submit(f.answer(f.latest(), false)))
        val template = f.reviews.first()
        val planner = AgentPlanner(AgentToolRegistry(f.gateway), f.budget)
        val options = listOf(
            template.copy(id = "late", dueAt = f.now - 1, mastery = 0.10),
            template.copy(id = "stronger", dueAt = f.now - 2, mastery = 0.65),
            template.copy(id = "weak", dueAt = f.now - 2, mastery = 0.20),
            template.copy(id = "done", dueAt = f.now - 3, stageIndex = 3),
        )
        repeat(9 - f.budget.state.dailyActionsUsed) { assertTrue(f.budget.consumeAction()) }
        assertEquals("weak", planner.dueReviews(options, f.now, emptySet()).single().params["reviewId"])
        assertTrue(f.budget.consumeAction())
        assertTrue(planner.dueReviews(options, f.now, emptySet()).isEmpty())
    }

    @Test
    fun manualPracticeAndEveningSuggestionsRequireMatchingLiveSources() = runBlocking {
        val f = Fixture()
        assertTrue(StudyEvidence.evening(f.hubs, f.reviews, f.now).isEmpty())
        val loop = f.open()
        record(loop)
        assertTrue(loop.submit(f.answer(f.latest(), false)))
        val review = f.reviews.first()
        val wrong = "wq-" + StudyEvidence.key("c", review.sourceId, review.questionPrompt)
        assertEquals(null, StudyEvidence.retryItem(f.reviews, setOf(wrong), setOf("other")))
        assertEquals(review, StudyEvidence.retryItem(f.reviews, setOf(wrong), setOf("c")))
        val plan = StudyEvidence.evening(f.hubs, f.reviews, review.dueAt)
        assertTrue(plan.first().contains(review.knowledgePointTitle))
        assertTrue(plan.any { it.contains("实验报告") })
    }
}
