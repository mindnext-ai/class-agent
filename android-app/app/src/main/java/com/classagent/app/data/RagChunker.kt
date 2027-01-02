package com.classagent.app.data

/**
 * Pure document chunker and batch partitioner for atomic multi-batch RAG sync.
 *
 * Ensures long transcripts and notes are split deterministically with overlap under the
 * server's per-document limit, while keeping every chunk under the same docId prefix.
 */
object RagChunker {
    const val DEFAULT_MAX_CHARS = 3200
    const val DEFAULT_OVERLAP = 200
    const val MAX_BATCH_SIZE = 200

    private val BOUNDARY_CHARS = charArrayOf('\n', '。', '！', '？', '；', '.', '!', '?', ';', ' ')

    fun splitText(
        content: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlap: Int = DEFAULT_OVERLAP,
    ): List<String> {
        require(maxChars > 0) { "maxChars must be positive" }
        if (content.length <= maxChars) return listOf(content)
        val safeOverlap = overlap.coerceIn(0, maxChars - 1)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < content.length) {
            val hardEnd = (start + maxChars).coerceAtMost(content.length)
            if (hardEnd == content.length) {
                chunks.add(content.substring(start, hardEnd))
                break
            }
            val minCut = start + (maxChars / 2).coerceAtLeast(1)
            val paragraphBreak = content.lastIndexOf("\n\n", hardEnd - 1)
            val cut = when {
                paragraphBreak >= minCut -> paragraphBreak + 2
                else -> {
                    var found = -1
                    for (idx in hardEnd - 1 downTo minCut) {
                        if (content[idx] in BOUNDARY_CHARS) {
                            found = idx + 1
                            break
                        }
                    }
                    if (found > start) found else hardEnd
                }
            }
            chunks.add(content.substring(start, cut))
            val nextStart = (cut - safeOverlap).coerceAtLeast(start + 1)
            start = nextStart
        }
        return chunks
    }

    fun chunkDocuments(
        documents: List<RagDocPayload>,
        maxChars: Int = DEFAULT_MAX_CHARS,
        overlap: Int = DEFAULT_OVERLAP,
    ): List<RagDocPayload> {
        val result = mutableListOf<RagDocPayload>()
        for (doc in documents) {
            if (doc.content.length <= maxChars) {
                result.add(doc)
                continue
            }
            val parts = splitText(doc.content, maxChars = maxChars, overlap = overlap)
            val baseLabel = doc.citationLabel.ifBlank { doc.title }
            parts.forEachIndexed { index, part ->
                val suffix = " · 第${index + 1}/${parts.size}段"
                val citation = if (baseLabel.isBlank()) suffix.removePrefix(" · ") else "$baseLabel$suffix"
                result.add(
                    doc.copy(
                        docId = "${doc.docId}#c$index",
                        content = part,
                        citationLabel = citation,
                    ),
                )
            }
        }
        return result
    }

    fun partitionBatches(
        documents: List<RagDocPayload>,
        maxBatchSize: Int = MAX_BATCH_SIZE,
    ): List<List<RagDocPayload>> {
        require(maxBatchSize > 0) { "maxBatchSize must be positive" }
        if (documents.isEmpty()) return listOf(emptyList())
        return documents.chunked(maxBatchSize)
    }
}
