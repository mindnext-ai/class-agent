package com.classagent.app.agent.perception

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistence contract for Layer 1 Perception.
 * Backed by SQLite on Android and an in-memory double for pure JVM unit tests.
 */
interface AgentPerceptionStore {
    fun clear()
    fun upsertMastery(record: KnowledgeMasteryRecord)
    fun getMastery(courseId: String, topicId: String): KnowledgeMasteryRecord?
    fun listMastery(): List<KnowledgeMasteryRecord>

    fun upsertEvent(event: AgentEvent)
    fun listEvents(includeProcessed: Boolean = true): List<AgentEvent>
    fun findRecentEvent(dedupKey: String, sinceEpochMs: Long): AgentEvent?
    fun markEventProcessed(eventId: String)

    fun saveSnapshot(snapshot: LearnerStateSnapshot)
    fun loadLatestSnapshot(): LearnerStateSnapshot?
}

class InMemoryPerceptionStore : AgentPerceptionStore {
    override fun clear() {
        events.clear()
        mastery.clear()
        latestSnapshot = null
    }

    private val mastery = linkedMapOf<String, KnowledgeMasteryRecord>()
    private val events = linkedMapOf<String, AgentEvent>()
    private var latestSnapshot: LearnerStateSnapshot? = null

    private fun key(courseId: String, topicId: String) = "$courseId::$topicId"

    override fun upsertMastery(record: KnowledgeMasteryRecord) {
        mastery[key(record.courseId, record.topicId)] = record
    }

    override fun getMastery(courseId: String, topicId: String): KnowledgeMasteryRecord? =
        mastery[key(courseId, topicId)]

    override fun listMastery(): List<KnowledgeMasteryRecord> = mastery.values.toList()

    override fun upsertEvent(event: AgentEvent) {
        events[event.id] = event
    }

    override fun listEvents(includeProcessed: Boolean): List<AgentEvent> =
        events.values
            .filter { includeProcessed || !it.processed }
            .sortedByDescending { it.timestampEpochMs }

    override fun findRecentEvent(dedupKey: String, sinceEpochMs: Long): AgentEvent? =
        events.values
            .filter { !it.processed && it.dedupKey == dedupKey && it.timestampEpochMs >= sinceEpochMs }
            .maxByOrNull { it.timestampEpochMs }

    override fun markEventProcessed(eventId: String) {
        val current = events[eventId] ?: return
        events[eventId] = current.copy(processed = true)
    }

    override fun saveSnapshot(snapshot: LearnerStateSnapshot) {
        latestSnapshot = snapshot
    }

    override fun loadLatestSnapshot(): LearnerStateSnapshot? = latestSnapshot
}

/**
 * On-device SQLite persistence for learner mastery, event bus records, and state snapshots.
 */
class SqlitePerceptionStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION),
    AgentPerceptionStore {

    override fun clear() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            listOf("learner_snapshot", "learner_mastery", "agent_events").forEach { db.delete(it, null, null) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS learner_mastery (
                course_id TEXT NOT NULL,
                topic_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                topic_title TEXT NOT NULL,
                mastery REAL NOT NULL,
                last_updated_ms INTEGER NOT NULL,
                review_due_ms INTEGER,
                PRIMARY KEY (course_id, topic_id)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS agent_events (
                id TEXT PRIMARY KEY,
                type TEXT NOT NULL,
                category TEXT NOT NULL,
                course_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                dedup_key TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                merged_count INTEGER NOT NULL,
                suppressed_notification INTEGER NOT NULL,
                processed INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_agent_events_dedup_ts
            ON agent_events (dedup_key, timestamp_ms DESC)
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS learner_snapshot (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                generated_at_ms INTEGER NOT NULL,
                snapshot_json TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial schema version 1
    }

    override fun upsertMastery(record: KnowledgeMasteryRecord) {
        val values = ContentValues().apply {
            put("course_id", record.courseId)
            put("topic_id", record.topicId)
            put("course_name", record.courseName)
            put("topic_title", record.topicTitle)
            put("mastery", record.mastery)
            put("last_updated_ms", record.lastUpdatedEpochMs)
            if (record.reviewDueEpochMs != null) put("review_due_ms", record.reviewDueEpochMs)
            else putNull("review_due_ms")
        }
        writableDatabase.insertWithOnConflict(
            "learner_mastery",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun getMastery(courseId: String, topicId: String): KnowledgeMasteryRecord? {
        readableDatabase.query(
            "learner_mastery",
            null,
            "course_id = ? AND topic_id = ?",
            arrayOf(courseId, topicId),
            null,
            null,
            null,
            "1",
        ).use { c ->
            if (!c.moveToFirst()) return null
            return KnowledgeMasteryRecord(
                courseId = c.getString(c.getColumnIndexOrThrow("course_id")),
                courseName = c.getString(c.getColumnIndexOrThrow("course_name")),
                topicId = c.getString(c.getColumnIndexOrThrow("topic_id")),
                topicTitle = c.getString(c.getColumnIndexOrThrow("topic_title")),
                mastery = c.getDouble(c.getColumnIndexOrThrow("mastery")),
                lastUpdatedEpochMs = c.getLong(c.getColumnIndexOrThrow("last_updated_ms")),
                reviewDueEpochMs = if (c.isNull(c.getColumnIndexOrThrow("review_due_ms"))) null
                else c.getLong(c.getColumnIndexOrThrow("review_due_ms")),
            )
        }
    }

    override fun listMastery(): List<KnowledgeMasteryRecord> = buildList {
        readableDatabase.query("learner_mastery", null, null, null, null, null, "mastery ASC").use { c ->
            while (c.moveToNext()) {
                add(
                    KnowledgeMasteryRecord(
                        courseId = c.getString(c.getColumnIndexOrThrow("course_id")),
                        courseName = c.getString(c.getColumnIndexOrThrow("course_name")),
                        topicId = c.getString(c.getColumnIndexOrThrow("topic_id")),
                        topicTitle = c.getString(c.getColumnIndexOrThrow("topic_title")),
                        mastery = c.getDouble(c.getColumnIndexOrThrow("mastery")),
                        lastUpdatedEpochMs = c.getLong(c.getColumnIndexOrThrow("last_updated_ms")),
                        reviewDueEpochMs = if (c.isNull(c.getColumnIndexOrThrow("review_due_ms"))) null
                        else c.getLong(c.getColumnIndexOrThrow("review_due_ms")),
                    ),
                )
            }
        }
    }

    override fun upsertEvent(event: AgentEvent) {
        val payloadObj = JSONObject().apply {
            event.payload.forEach { (k, v) -> put(k, v) }
        }
        val values = ContentValues().apply {
            put("id", event.id)
            put("type", event.type.name)
            put("category", event.category.name)
            put("course_id", event.courseId)
            put("course_name", event.courseName)
            put("dedup_key", event.dedupKey)
            put("payload_json", payloadObj.toString())
            put("timestamp_ms", event.timestampEpochMs)
            put("merged_count", event.mergedCount)
            put("suppressed_notification", if (event.suppressedNotification) 1 else 0)
            put("processed", if (event.processed) 1 else 0)
        }
        writableDatabase.insertWithOnConflict(
            "agent_events",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun listEvents(includeProcessed: Boolean): List<AgentEvent> = buildList {
        val selection = if (includeProcessed) null else "processed = 0"
        readableDatabase.query(
            "agent_events",
            null,
            selection,
            null,
            null,
            null,
            "timestamp_ms DESC",
        ).use { c ->
            while (c.moveToNext()) {
                val type = AgentEventType.entries.firstOrNull {
                    it.name == c.getString(c.getColumnIndexOrThrow("type"))
                } ?: continue
                val payloadJson = runCatching {
                    JSONObject(c.getString(c.getColumnIndexOrThrow("payload_json")))
                }.getOrDefault(JSONObject())
                val payload = buildMap {
                    val keys = payloadJson.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, payloadJson.optString(k, ""))
                    }
                }
                add(
                    AgentEvent(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        type = type,
                        category = type.category,
                        courseId = c.getString(c.getColumnIndexOrThrow("course_id")),
                        courseName = c.getString(c.getColumnIndexOrThrow("course_name")),
                        dedupKey = c.getString(c.getColumnIndexOrThrow("dedup_key")),
                        payload = payload,
                        timestampEpochMs = c.getLong(c.getColumnIndexOrThrow("timestamp_ms")),
                        mergedCount = c.getInt(c.getColumnIndexOrThrow("merged_count")),
                        suppressedNotification = c.getInt(c.getColumnIndexOrThrow("suppressed_notification")) == 1,
                        processed = c.getInt(c.getColumnIndexOrThrow("processed")) == 1,
                    ),
                )
            }
        }
    }

    override fun findRecentEvent(dedupKey: String, sinceEpochMs: Long): AgentEvent? {
        readableDatabase.query(
            "agent_events",
            null,
            "dedup_key = ? AND timestamp_ms >= ? AND processed = 0",
            arrayOf(dedupKey, sinceEpochMs.toString()),
            null,
            null,
            "timestamp_ms DESC",
            "1",
        ).use { c ->
            if (!c.moveToFirst()) return null
            val type = AgentEventType.entries.firstOrNull {
                it.name == c.getString(c.getColumnIndexOrThrow("type"))
            } ?: return null
            val payloadJson = runCatching {
                JSONObject(c.getString(c.getColumnIndexOrThrow("payload_json")))
            }.getOrDefault(JSONObject())
            val payload = buildMap {
                val keys = payloadJson.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, payloadJson.optString(k, ""))
                }
            }
            return AgentEvent(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                type = type,
                category = type.category,
                courseId = c.getString(c.getColumnIndexOrThrow("course_id")),
                courseName = c.getString(c.getColumnIndexOrThrow("course_name")),
                dedupKey = c.getString(c.getColumnIndexOrThrow("dedup_key")),
                payload = payload,
                timestampEpochMs = c.getLong(c.getColumnIndexOrThrow("timestamp_ms")),
                mergedCount = c.getInt(c.getColumnIndexOrThrow("merged_count")),
                suppressedNotification = c.getInt(c.getColumnIndexOrThrow("suppressed_notification")) == 1,
                processed = c.getInt(c.getColumnIndexOrThrow("processed")) == 1,
            )
        }
    }

    override fun markEventProcessed(eventId: String) {
        val values = ContentValues().apply { put("processed", 1) }
        writableDatabase.update("agent_events", values, "id = ?", arrayOf(eventId))
    }

    override fun saveSnapshot(snapshot: LearnerStateSnapshot) {
        val coursesArr = JSONArray().apply {
            snapshot.courses.forEach { cs ->
                put(
                    JSONObject().apply {
                        put("courseId", cs.courseId)
                        put("courseName", cs.courseName)
                        put("noteCount", cs.noteCount)
                        put("recordingCount", cs.recordingCount)
                        put("pendingTodoCount", cs.pendingTodoCount)
                        if (cs.recentQuizAccuracy != null) put("recentQuizAccuracy", cs.recentQuizAccuracy)
                        if (cs.lastClassEpochMs != null) put("lastClassEpochMs", cs.lastClassEpochMs)
                        put(
                            "weakTopics",
                            JSONArray().apply {
                                cs.weakTopics.forEach { wt ->
                                    put(
                                        JSONObject().apply {
                                            put("topicId", wt.topicId)
                                            put("topicTitle", wt.topicTitle)
                                            put("mastery", wt.mastery)
                                    put("observed", wt.lastUpdatedEpochMs)
                                    wt.reviewDueEpochMs?.let { put("due", it) }
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }
        val json = JSONObject().apply {
            put("generatedAtEpochMs", snapshot.generatedAtEpochMs)
            put("remainingTodayCourses", snapshot.remainingTodayCourses)
            put("streakDays", snapshot.streakDays)
            put("dueReviewCount", snapshot.dueReviewCount)
            put("summaryLine", snapshot.summaryLine)
            put("upcomingDeadlines", JSONArray(snapshot.upcomingDeadlines))
            put("courses", coursesArr)
        }
        val values = ContentValues().apply {
            put("id", 1)
            put("generated_at_ms", snapshot.generatedAtEpochMs)
            put("snapshot_json", json.toString())
        }
        writableDatabase.insertWithOnConflict(
            "learner_snapshot",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    override fun loadLatestSnapshot(): LearnerStateSnapshot? {
        readableDatabase.query("learner_snapshot", null, "id = 1", null, null, null, null, "1").use { c ->
            if (!c.moveToFirst()) return null
            val json = runCatching {
                JSONObject(c.getString(c.getColumnIndexOrThrow("snapshot_json")))
            }.getOrNull() ?: return null
            val deadlines = buildList {
                val arr = json.optJSONArray("upcomingDeadlines") ?: JSONArray()
                for (i in 0 until arr.length()) add(arr.optString(i))
            }
            val courses = buildList {
                val arr = json.optJSONArray("courses") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cid = o.optString("courseId")
                    val cname = o.optString("courseName")
                    val weakArr = o.optJSONArray("weakTopics") ?: JSONArray()
                    val weak = buildList {
                        for (j in 0 until weakArr.length()) {
                            val w = weakArr.optJSONObject(j) ?: continue
                            add(
                                KnowledgeMasteryRecord(
                                    courseId = cid,
                                    courseName = cname,
                                    topicId = w.optString("topicId"),
                                    topicTitle = w.optString("topicTitle"),
                                    mastery = w.optDouble("mastery", 0.0),
                                    lastUpdatedEpochMs = w.optLong("observed", json.optLong("generatedAtEpochMs", 0L)),
                                reviewDueEpochMs = w.optLong("due", 0L).takeIf { it > 0 },
                                ),
                            )
                        }
                    }
                    add(
                        CourseStateSummary(
                            courseId = cid,
                            courseName = cname,
                            lastClassEpochMs = if (o.has("lastClassEpochMs")) o.optLong("lastClassEpochMs") else null,
                            noteCount = o.optInt("noteCount", 0),
                            recordingCount = o.optInt("recordingCount", 0),
                            pendingTodoCount = o.optInt("pendingTodoCount", 0),
                            recentQuizAccuracy = if (o.has("recentQuizAccuracy")) o.optDouble("recentQuizAccuracy") else null,
                            weakTopics = weak,
                        ),
                    )
                }
            }
            return LearnerStateSnapshot(
                generatedAtEpochMs = json.optLong("generatedAtEpochMs", 0L),
                courses = courses,
                remainingTodayCourses = json.optInt("remainingTodayCourses", 0),
                upcomingDeadlines = deadlines,
                streakDays = json.optInt("streakDays", 0),
                dueReviewCount = json.optInt("dueReviewCount", 0),
                summaryLine = json.optString("summaryLine", ""),
            )
        }
    }

    companion object {
        private const val DB_NAME = "class_agent_perception.db"
        private const val DB_VERSION = 1
    }
}

/**
 * Perception event bus with 2-hour deduplication/coalescing and quiet-window push suppression.
 */
class AgentEventBus(
    private val store: AgentPerceptionStore,
) {
    fun clear() = store.clear()

    fun mastery(courseId: String, topicId: String) = store.getMastery(courseId, topicId)

    fun saveMeasurement(record: KnowledgeMasteryRecord) {
        store.upsertMastery(record)
    }

    @Synchronized
    fun publish(
        event: AgentEvent,
        hourOfDay: Int,
        inClassNow: Boolean = false,
    ): AgentEvent {
        val suppress = event.suppressedNotification || QuietWindowPolicy.shouldSuppressPush(hourOfDay, inClassNow)
        val existing = store.findRecentEvent(
            dedupKey = event.dedupKey,
            sinceEpochMs = event.timestampEpochMs - MERGE_WINDOW_MS,
        )
        if (existing?.id == event.id) return existing
        val saved = if (existing != null && existing.timestampEpochMs <= event.timestampEpochMs &&
            event.payload.isEmpty() && existing.payload.isEmpty() && !existing.processed
        ) {
            existing.copy(
                payload = existing.payload + event.payload,
                timestampEpochMs = event.timestampEpochMs,
                mergedCount = existing.mergedCount + 1,
                suppressedNotification = suppress,
            )
        } else {
            event.copy(suppressedNotification = suppress)
        }
        store.upsertEvent(saved)
        return saved
    }

    /** A grade is immutable until the same workspace revision has been acknowledged. */
    fun pendingGrade(id: String): AgentEvent? =
        store.findRecentEvent(id, 0L)?.takeIf { it.id == id && it.type == AgentEventType.QUIZ_COMPLETED }

    fun pendingEvents(): List<AgentEvent> = store.listEvents(includeProcessed = false)

    fun allEvents(): List<AgentEvent> = store.listEvents(includeProcessed = true)

    fun markProcessed(eventId: String) = store.markEventProcessed(eventId)

    /**
     * Applies daily decay + answer delta to a knowledge point mastery record.
     * Automatically emits MASTERY_BELOW_THRESHOLD when mastery drops below 0.50.
     */
    fun recordMasteryOutcome(
        courseId: String,
        courseName: String,
        topicId: String,
        topicTitle: String,
        isCorrect: Boolean,
        nowEpochMs: Long,
        hourOfDay: Int,
        inClassNow: Boolean = false,
        defaultInitialMastery: Double = 0.60,
    ): KnowledgeMasteryRecord {
        val prev = store.getMastery(courseId, topicId)
        val elapsedDays = if (prev != null && nowEpochMs > prev.lastUpdatedEpochMs) {
            (nowEpochMs - prev.lastUpdatedEpochMs).toDouble() / DAY_MS
        } else 0.0
        val decayed = MasteryCalculator.applyDailyDecay(prev?.mastery ?: defaultInitialMastery, elapsedDays)
        val nextValue = if (isCorrect) {
            MasteryCalculator.onAnswerCorrect(decayed)
        } else {
            MasteryCalculator.onAnswerWrong(decayed)
        }
        val updated = KnowledgeMasteryRecord(
            courseId = courseId,
            courseName = courseName,
            topicId = topicId,
            topicTitle = topicTitle,
            mastery = nextValue,
            lastUpdatedEpochMs = nowEpochMs,
            reviewDueEpochMs = if (MasteryCalculator.isWeak(nextValue)) nowEpochMs + DAY_MS else null,
        )
        store.upsertMastery(updated)

        if (MasteryCalculator.isWeak(nextValue) && (prev == null || !MasteryCalculator.isWeak(prev.mastery))) {
            publish(
                event = AgentEvent(
                    id = "evt-mastery-$courseId-$topicId-$nowEpochMs",
                    type = AgentEventType.MASTERY_BELOW_THRESHOLD,
                    courseId = courseId,
                    courseName = courseName,
                    dedupKey = "${AgentEventType.MASTERY_BELOW_THRESHOLD.name}:$courseId:$topicId",
                    payload = mapOf(
                        "topicId" to topicId,
                        "topicTitle" to topicTitle,
                        "mastery" to "%.2f".format(nextValue),
                    ),
                    timestampEpochMs = nowEpochMs,
                ),
                hourOfDay = hourOfDay,
                inClassNow = inClassNow,
            )
        }
        return updated
    }

    fun buildSnapshot(
        courses: List<CourseStateSummary>,
        remainingTodayCourses: Int,
        upcomingDeadlines: List<String>,
        streakDays: Int,
        dueReviewCount: Int,
        nowEpochMs: Long,
    ): LearnerStateSnapshot {
        val masteryByCourse = store.listMastery()
            .map { record ->
                val elapsedDays = if (nowEpochMs > record.lastUpdatedEpochMs) {
                    (nowEpochMs - record.lastUpdatedEpochMs).toDouble() / DAY_MS
                } else 0.0
                record.copy(mastery = MasteryCalculator.applyDailyDecay(record.mastery, elapsedDays))
            }
            .filter { MasteryCalculator.isWeak(it.mastery) }
            .groupBy { it.courseId }

        val enrichedCourses = courses.map { cs ->
            val mergedWeak = (cs.weakTopics + masteryByCourse[cs.courseId].orEmpty())
                .distinctBy { it.topicId }
            cs.copy(weakTopics = mergedWeak)
        }
        val weakTotal = enrichedCourses.sumOf { it.weakTopics.size }
        val summary = when {
            enrichedCourses.isEmpty() -> "尚未录入课程，添加课程或开始录音后即可建立学习状态快照。"
            weakTotal > 0 || dueReviewCount > 0 || upcomingDeadlines.isNotEmpty() ->
                "当前跟踪 ${enrichedCourses.size} 门课：${upcomingDeadlines.size} 项临近截止、$dueReviewCount 项复习到期、$weakTotal 个薄弱知识点。"
            else -> "当前 ${enrichedCourses.size} 门课状态稳定，暂无逾期或薄弱告警。"
        }
        val snapshot = LearnerStateSnapshot(
            generatedAtEpochMs = nowEpochMs,
            courses = enrichedCourses,
            remainingTodayCourses = remainingTodayCourses,
            upcomingDeadlines = upcomingDeadlines,
            streakDays = streakDays,
            dueReviewCount = dueReviewCount,
            summaryLine = summary,
        )
        store.saveSnapshot(snapshot)
        return snapshot
    }

    companion object {
        const val MERGE_WINDOW_MS = 2L * 60L * 60L * 1000L // 2 hours
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
