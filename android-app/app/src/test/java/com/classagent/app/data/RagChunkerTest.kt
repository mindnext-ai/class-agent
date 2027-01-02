package com.classagent.app.data

import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseNoteItem
import com.classagent.app.domain.model.buildRagDocsFromCourses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RagChunkerTest {
    private fun makeDoc(id: String, content: String, citation: String = "《高数》· 讲义") = RagDocPayload(
        docId = id,
        courseName = "高数",
        sourceKind = "note",
        title = "中值定理",
        content = content,
        citationLabel = citation,
    )

    @Test
    fun shortDocumentPassesThroughUnchanged() {
        val original = makeDoc("note:1", "拉格朗日中值定理是微积分的核心定理。")
        val result = RagChunker.chunkDocuments(listOf(original), maxChars = 3200, overlap = 200)
        assertEquals(listOf(original), result)
    }

    @Test
    fun longDocumentSplitsWithDeterministicIdsOverlapAndTailPreserved() {
        val head = "HEAD_MARKER " + "微积分与线性代数基础概念回顾。".repeat(120)
        val middle = "\n\nMID_MARKER " + "拉格朗日中值定理证明步骤详解。".repeat(120)
        val tail = "\n\nTAIL_MARKER " + "最终结论与考研常见陷阱总结。"
        val full = head + middle + tail
        assertTrue(full.length > 3600)

        val chunks = RagChunker.chunkDocuments(
            listOf(makeDoc("note:long", full)),
            maxChars = 1200,
            overlap = 150,
        )
        assertTrue(chunks.size >= 4)
        chunks.forEachIndexed { idx, chunk ->
            assertEquals("note:long#c$idx", chunk.docId)
            assertTrue(chunk.content.length <= 1200)
            assertTrue(chunk.citationLabel.contains("第${idx + 1}/${chunks.size}段"))
        }
        assertTrue(chunks.first().content.contains("HEAD_MARKER"))
        assertTrue(chunks.any { it.content.contains("MID_MARKER") })
        assertTrue(chunks.last().content.contains("TAIL_MARKER"))
        // Verify overlap between consecutive chunks.
        val tailOfFirst = chunks[0].content.takeLast(80)
        assertTrue(chunks[1].content.contains(tailOfFirst))
    }

    @Test
    fun partitionBatchesSplits250DocumentsInto200And50() {
        val docs = (0 until 250).map { makeDoc("hub:$it", "内容 $it") }
        val batches = RagChunker.partitionBatches(docs, maxBatchSize = 200)
        assertEquals(2, batches.size)
        assertEquals(200, batches[0].size)
        assertEquals(50, batches[1].size)
    }

    @Test
    fun partitionBatchesEmptyListReturnsSingleEmptyBatch() {
        val batches = RagChunker.partitionBatches(emptyList())
        assertEquals(1, batches.size)
        assertTrue(batches[0].isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun splitTextRejectsNonPositiveMaxChars() {
        RagChunker.splitText("abc", maxChars = 0)
    }

    @Test
    fun buildRagDocsPopulatesScopeIdAndChunkingPreservesIt() {
        val course = CourseHub(
            id = "course-spring-2026",
            name = "高等数学",
            teacher = "张老师",
            room = "A101",
            scheduleDay = 1,
            startSlot = 1,
            endSlot = 2,
            timeRange = "08:20-09:55",
            credit = "4.0 学分",
            notes = listOf(CourseNoteItem("n1", "中值定理", "证明推导过程。".repeat(250), "今天")),
            mindMap = CourseMindMapNode("mm1", "高等数学"),
        )
        val docs = buildRagDocsFromCourses(listOf(course))
        assertTrue(docs.isNotEmpty())
        assertTrue(docs.all { it.scopeId == "course-spring-2026" && it.scopeType == "course" })
        val chunked = RagChunker.chunkDocuments(docs, maxChars = 800, overlap = 100)
        assertTrue(chunked.size > docs.size)
        assertTrue(chunked.all { it.scopeId == "course-spring-2026" && it.scopeType == "course" })
    }
}
