package com.classagent.app

import com.classagent.app.domain.model.AgentSampleData
import com.classagent.app.domain.model.LearningLoopEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LearningLoopEngineTest {

    @Test
    fun resolveAudioEvidence_parsesExplicitTimestamp() {
        val archives = AgentSampleData.demoArchives()
        val ref = LearningLoopEngine.resolveAudioEvidence(
            replyText = "老师在 [23:41] 明确强调了递归边界条件与栈帧开销。",
            citationLabel = null,
            userQuestion = "上节课说了什么",
            archives = archives,
        )
        assertNotNull(ref)
        assertEquals("a1", ref!!.archiveId)
        assertEquals(1421, ref.timestampSec)
        assertEquals("23:41", ref.timestampLabel)
    }

    @Test
    fun resolveAudioEvidence_matchesRecursionKeywordTo2341() {
        val archives = AgentSampleData.demoArchives()
        val ref = LearningLoopEngine.resolveAudioEvidence(
            replyText = "递归调用会在调用栈上压入栈帧，必须先定义终止条件。",
            citationLabel = null,
            userQuestion = "老师上节课怎么讲递归的",
            archives = archives,
        )
        assertNotNull(ref)
        assertEquals("a1", ref!!.archiveId)
        assertEquals(1421, ref.timestampSec)
        assertEquals("23:41", ref.timestampLabel)
    }

    @Test
    fun resolveAudioEvidence_ignoresWallClockTimesInReply() {
        val archives = AgentSampleData.demoArchives()
        val ref = LearningLoopEngine.resolveAudioEvidence(
            replyText = "收到！（我记得「晚上 20:00 后专注度最高」）明天 23:59 前记得提交。",
            citationLabel = null,
            userQuestion = "老师上节课怎么讲递归的",
            archives = archives,
        )
        assertNotNull(ref)
        assertEquals("a1", ref!!.archiveId)
        assertEquals(1421, ref.timestampSec)
        assertEquals("23:41", ref.timestampLabel)
    }

    @Test
    fun resolveAudioEvidence_matchesLagrangeKeywordTo1820() {
        val archives = AgentSampleData.demoArchives()
        val ref = LearningLoopEngine.resolveAudioEvidence(
            replyText = "证明时先构造辅助函数再检查闭连续开可导。",
            citationLabel = null,
            userQuestion = "拉格朗日中值定理怎么证",
            archives = archives,
        )
        assertNotNull(ref)
        assertEquals("a2", ref!!.archiveId)
        assertEquals(1100, ref.timestampSec)
        assertEquals("18:20", ref.timestampLabel)
    }

    @Test
    fun advanceReviewStage_progressesThrough1d3d7dToMastered() {
        val initial = AgentSampleData.demoReviewQueue().first().copy(stageIndex = 0, completedCount = 0)
        val s1 = LearningLoopEngine.advanceReviewStage(initial)
        assertEquals(1, s1.stageIndex)
        assertEquals("3天轮", LearningLoopEngine.reviewStageLabel(s1.stageIndex))
        assertEquals(1, s1.completedCount)

        val s2 = LearningLoopEngine.advanceReviewStage(s1)
        assertEquals(2, s2.stageIndex)
        assertEquals("7天轮", LearningLoopEngine.reviewStageLabel(s2.stageIndex))

        val s3 = LearningLoopEngine.advanceReviewStage(s2)
        assertEquals(3, s3.stageIndex)
        assertEquals("已巩固", LearningLoopEngine.reviewStageLabel(s3.stageIndex))

        val s4 = LearningLoopEngine.advanceReviewStage(s3)
        assertEquals(3, s4.stageIndex)
    }

    @Test
    fun computeRetentionStats_reflectsMasteryProgress() {
        val base = AgentSampleData.demoReviewQueue()
        val (pending0, mastered0, pct0) = LearningLoopEngine.computeRetentionStats(base)
        assertEquals(3, pending0)
        assertEquals(0, mastered0)

        val allDone = base.map { it.copy(stageIndex = 3) }
        val (pending1, mastered1, pct1) = LearningLoopEngine.computeRetentionStats(allDone)
        assertEquals(0, pending1)
        assertEquals(3, mastered1)
        assertEquals(100, pct1)
        assertEquals(0, LearningLoopEngine.computeRetentionStats(emptyList()).third)
        assert(pct1 > pct0)
    }

    @Test
    fun buildPostClassQuizQuestions_returnsThreeQuestions() {
        val qs = LearningLoopEngine.buildPostClassQuizQuestions("数据结构", "递归与红黑树")
        assertEquals(3, qs.size)
    }
}
