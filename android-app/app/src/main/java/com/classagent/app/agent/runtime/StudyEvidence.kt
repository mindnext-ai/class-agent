package com.classagent.app.agent.runtime

import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.QuizQuestion
import com.classagent.app.domain.model.ReviewQueueItem
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** IDs are scoped to the course and the original evidence, never the position q1. */
internal object StudyEvidence {
    fun key(vararg parts: String): String = UUID.nameUUIDFromBytes(
        parts.joinToString("") { "${it.length}:$it" }.toByteArray(Charsets.UTF_8),
    ).toString()

    fun valid(question: QuizQuestion): Boolean =
        question.prompt.isNotBlank() && question.options.size >= 2 &&
            question.options.all { it.key.isNotBlank() && it.label.isNotBlank() } &&
            question.options.distinctBy { it.key }.size == question.options.size &&
            question.options.distinctBy { it.label.trim() }.size == question.options.size &&
            question.options.count { it.key == question.correctKey } == 1

    // Deterministic extractive cloze. All choices are spans of this recording.
    // Abstain if there is no unique continuation or no distinct distractor.
    fun questions(course: String, source: String, text: String, limit: Int): List<QuizQuestion> {
        val spans = text.split(Regex("[。！？；，,!?;\\n]+")).map { it.trim() }
            .filter { it.length in 6..160 }.distinct().take(80)
        val candidates = spans.flatMap { it.chunked(3) }.filter { it.length == 3 && it.none(Char::isWhitespace) }.distinct()
        val questions = mutableListOf<QuizQuestion>()
        for (sentence in spans) {
            if (questions.size >= limit) break
            val start = ((sentence.length - 3) / 2).coerceAtLeast(1)
            val answer = sentence.substring(start, start + 3)
            val stem = sentence.replaceRange(start, start + 3, "____")
            val others = candidates.filter { choice ->
                choice != answer && !text.contains(sentence.replaceRange(start, start + 3, choice))
            }.take(3)
            if (others.isEmpty() || answer.isBlank()) continue
            val id = key(course, source, sentence)
            val labels = (others + answer).sortedBy { (id + it).hashCode() }
            val options = labels.mapIndexed { i, label -> QuizOption(('A' + i).toString(), label) }
            questions += QuizQuestion(
                id, questions.size + 1, "根据本节原话补全「$stem」", options,
                options.single { it.label == answer }.key, "原文依据：$sentence",
            )
        }
        return questions
    }

    fun encode(q: QuizQuestion): String = JSONObject().apply {
        put("id", q.id)
        put("prompt", q.prompt)
        put("answer", q.correctKey)
        put("explanation", q.explanation)
        put("options", JSONArray().also { a ->
            q.options.forEach { a.put(JSONObject().put("key", it.key).put("label", it.label)) }
        })
    }.toString()

    fun decode(raw: String, index: Int = 1): QuizQuestion {
        val j = JSONObject(raw)
        val a = j.getJSONArray("options")
        return QuizQuestion(
            j.getString("id"), index, j.getString("prompt"),
            List(a.length()) {
                val o = a.getJSONObject(it)
                QuizOption(o.getString("key"), o.getString("label"))
            },
            j.getString("answer"), j.getString("explanation"),
        ).also { require(valid(it)) }
    }

    fun question(item: ReviewQueueItem) = QuizQuestion(
        item.topicId.ifBlank { item.id }, 1, item.questionPrompt, item.options, item.correctKey, item.explanation,
    )

    fun evening(hubs: List<CourseHub>, reviews: List<ReviewQueueItem>, now: Long): List<String> {
        val due = reviews.filter { item ->
            item.stageIndex < 3 && item.dueAt in 1L..now && hubs.any { it.id == item.courseId }
        }.sortedBy { it.dueAt }.map { "复测《${it.courseName}》${it.knowledgePointTitle}" }
        val todos = hubs.flatMap { hub ->
            hub.todos.filterNot { it.done }.map { "《${hub.name}》${it.title} · ${it.dueLabel}" }
        }
        return (due.take(2) + todos + due.drop(2)).distinct().take(5)
    }

    fun retryItem(reviews: List<ReviewQueueItem>, wrongIds: Set<String>, courses: Set<String>): ReviewQueueItem? =
        reviews.filter { item ->
            val course = item.courseId ?: return@filter false
            course in courses && item.stageIndex < 3 && valid(question(item)) &&
                "wq-" + key(course, item.sourceId, item.questionPrompt) in wrongIds
        }.minWithOrNull(compareBy<ReviewQueueItem> { it.dueAt }.thenBy { it.mastery })

    fun practice(item: ReviewQueueItem, now: Long? = null): ChatEntry.QuizCard {
        val q = question(item)
        val early = now != null && now < item.dueAt
        val choices = if (item.difficulty == 1) {
            q.options.filter { it.key == q.correctKey } + q.options.filterNot { it.key == q.correctKey }.take(1)
        } else q.options
        // Never change the grading key. A missed item first gets a two-choice scaffold.
        val shown = choices.sortedBy { it.key }
        val base = "practice-${item.id}-${item.attempt}"
        return ChatEntry.QuizCard(
        id = if (early) "$base-early-$now" else base,
        title = "复测 · ${item.courseName}",
        subtitle = (if (early) "提前练习" else "${item.intervalDays} 天轮") +
            (if (item.difficulty == 1) " · 两项辨析" else " · 独立回忆"),
        questions = listOf(q.copy(options = shown)),
        courseId = item.courseId,
        reviewId = item.id,
        sourceId = item.sourceId,
        )
    }

    fun encodeCard(card: ChatEntry.QuizCard): JSONObject = JSONObject().apply {
        put("id", card.id)
        put("course", card.courseId)
        put("source", card.sourceId)
        put("review", card.reviewId)
        put("title", card.title)
        put("subtitle", card.subtitle)
        put("selected", JSONObject(card.selectedAnswers))
        put("openPrompt", card.openPrompt)
        put("openAnswer", card.openAnswer)
        put("questions", JSONArray(card.questions.map(::encode)))
    }

    fun decodeCard(j: JSONObject): ChatEntry.QuizCard {
        val qs = j.getJSONArray("questions")
        return ChatEntry.QuizCard(
            j.getString("id"), j.getString("title"), j.getString("subtitle"),
            List(qs.length()) { decode(qs.getString(it), it + 1) },
            selectedAnswers = j.optJSONObject("selected")?.let { answers ->
                answers.keys().asSequence().associateWith { answers.getString(it) }
            }.orEmpty(),
            openPrompt = if (j.isNull("openPrompt")) null else j.getString("openPrompt"),
            openAnswer = j.optString("openAnswer"),
            courseId = j.getString("course"), sourceId = j.getString("source"),
            reviewId = j.optString("review").takeIf { it.isNotBlank() },
        )
    }

    fun encodeReview(item: ReviewQueueItem): String = JSONObject().apply {
        put("id", item.id)
        put("course", item.courseId)
        put("name", item.courseName)
        put("title", item.knowledgePointTitle)
        put("question", encode(question(item)))
        put("stage", item.stageIndex)
        put("label", item.dueLabel)
        put("count", item.completedCount)
        put("last", item.lastReviewedLabel)
        put("topic", item.topicId)
        put("goal", item.goalId)
        put("due", item.dueAt)
        put("attempt", item.attempt)
        put("source", item.sourceId)
        put("score", item.mastery)
        put("days", item.intervalDays)
        put("difficulty", item.difficulty)
    }.toString()

    fun decodeReview(raw: String): ReviewQueueItem {
        val j = JSONObject(raw)
        val q = decode(j.getString("question"))
        return ReviewQueueItem(
            j.getString("id"), j.optString("course").ifBlank { null }, j.getString("name"),
            j.getString("title"), q.prompt, q.options, q.correctKey, q.explanation,
            j.getInt("stage"), j.getString("label"), j.getInt("count"),
            j.optString("last").ifBlank { null }, j.getString("topic"), j.getString("goal"),
            j.getLong("due"), j.getInt("attempt"), j.getString("source"), j.getDouble("score"), j.getInt("days"), j.optInt("difficulty", 2),
        )
    }
}
