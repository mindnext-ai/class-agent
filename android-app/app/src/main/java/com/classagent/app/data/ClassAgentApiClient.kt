package com.classagent.app.data

import android.content.Context
import com.classagent.app.BuildConfig
import com.classagent.app.asr.PcmWindows
import com.classagent.app.asr.TranscriptWindow
import com.classagent.app.domain.model.AgentSoulConfig
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.MemoryItem
import com.classagent.app.domain.model.QuizOption
import com.classagent.app.domain.model.QuizQuestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class BackendHealth(
    val ok: Boolean,
    val modelSummary: String,
)

data class BackendAsrResult(
    val text: String,
    val durationSec: Float,
    val elapsedMs: Long,
    val rtf: Float,
    val model: String,
    val windows: List<TranscriptWindow> = emptyList(),
)

data class RagDocPayload(
    val docId: String,
    val courseName: String,
    val sourceKind: String,
    val title: String,
    val content: String,
    val citationLabel: String,
    val scopeType: String = "course",
    val scopeId: String = "",
)

data class BackendChatReply(
    val answer: String,
    val citationLabel: String?,
    val provider: String,
    val model: String,
)

data class ChatHistoryItem(
    val role: String, // "user" | "assistant"
    val content: String,
)

sealed interface ChatStreamEvent {
    data class Meta(val provider: String, val model: String, val citationLabel: String?) : ChatStreamEvent
    data class Delta(val text: String) : ChatStreamEvent
    data class UiCard(val kind: String, val quizCard: ChatEntry.QuizCard?) : ChatStreamEvent
    data class Interrupted(val reason: String) : ChatStreamEvent
    data object Done : ChatStreamEvent
}

/**
 * Lightweight zero-dependency HTTP client targeting FastAPI backend.
 * Default points to the deployed production FastAPI backend; editable in-app under 「我的」.
 */
object ClassAgentApiClient {
    val DEFAULT_BASE_URL: String
        get() = BuildConfig.API_BASE_URL.trimEnd('/')

    fun normalizeHttpsBaseUrl(raw: String?): String {
        val cleaned = raw?.trim()?.trimEnd('/').orEmpty()
        return if (cleaned.startsWith("https://")) cleaned else DEFAULT_BASE_URL
    }

    @Volatile
    private var installation: InstallationIdentity? = null
    private val initializationLock = Any()

    private class Access(
        val base: String,
        val token: String,
        val expiresAt: Long,
        val refreshToken: String? = null,
    )

    private var access: Access? = null

    fun initialize(context: Context) {
        synchronized(initializationLock) {
            if (installation == null) installation = InstallationIdentity(context.applicationContext.noBackupFilesDir)
        }
    }

    @Synchronized
    private fun clearAccessToken() {
        access = null
    }

    @Synchronized
    private fun clearExpiredAccessTokenKeepingRefresh() {
        val current = access ?: return
        access = if (!current.refreshToken.isNullOrBlank()) {
            Access(current.base, "", 0L, current.refreshToken)
        } else {
            null
        }
    }

    private fun saveAccessFromJson(
        normalizedBase: String,
        expectedUsername: String,
        json: JSONObject,
        now: Long,
        fallbackRefreshToken: String? = null,
    ): String? {
        if (json.optBoolean("is_demo", true) || json.optString("username") != expectedUsername) return null
        val token = json.optString("access_token").trim().takeIf { it.isNotEmpty() } ?: return null
        val refresh = json.optString("refresh_token").trim().takeIf { it.isNotEmpty() } ?: fallbackRefreshToken
        val ttl = json.optLong("expires_in", 300L).coerceIn(1L, 604800L)
        access = Access(normalizedBase, token, now + (ttl - 30L).coerceAtLeast(0L) * 1000L, refresh)
        return token
    }

    // All callers use Dispatchers.IO. Only one refresh/login/register operation can be in flight.
    @Synchronized
    private fun ensureAccessToken(baseUrl: String): String? {
        val normalizedBase = baseUrl.trimEnd('/')
        val now = android.os.SystemClock.elapsedRealtime()
        access?.takeIf { it.base == normalizedBase && it.token.isNotEmpty() && now < it.expiresAt }
            ?.let { return it.token }
        return try {
            val identity = installation?.credentials(normalizedBase) ?: return null
            val existingRefresh = access?.takeIf { it.base == normalizedBase }?.refreshToken
            if (!existingRefresh.isNullOrBlank()) {
                val conn = URL("$normalizedBase/auth/refresh").openConnection() as HttpURLConnection
                try {
                    conn.instanceFollowRedirects = false
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.connectTimeout = 5000
                    conn.readTimeout = 8000
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    val refreshPayload = JSONObject().put("refresh_token", existingRefresh)
                    conn.outputStream.bufferedWriter().use { it.write(refreshPayload.toString()) }
                    if (conn.responseCode in 200..299) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        saveAccessFromJson(normalizedBase, identity.username, json, now, existingRefresh)
                            ?.let { return it }
                    }
                    // Refresh failed or revoked; fall back to full credentials login below.
                    access = null
                } catch (_: Exception) {
                    access = null
                } finally {
                    conn.disconnect()
                }
            }
            val payload = JSONObject()
                .put("username", identity.username)
                .put("password", identity.password)
                .put("display_name", "同学")
            for (endpoint in listOf("login", "register")) {
                val conn = URL("$normalizedBase/auth/$endpoint").openConnection() as HttpURLConnection
                try {
                    conn.instanceFollowRedirects = false
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.connectTimeout = 5000
                    conn.readTimeout = 8000
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    conn.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                    if (conn.responseCode == 401 && endpoint == "login") continue
                    if (conn.responseCode !in 200..299) return null
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    return saveAccessFromJson(normalizedBase, identity.username, json, now)
                } finally {
                    conn.disconnect()
                }
            }
            null
        } catch (_: Exception) {
            // Corrupt credentials must not trigger a new account or an anonymous request.
            null
        }
    }

    suspend fun logout(baseUrl: String = DEFAULT_BASE_URL): Boolean = withContext(Dispatchers.IO) {
        val normalizedBase = baseUrl.trimEnd('/')
        val current = synchronized(this@ClassAgentApiClient) {
            val snapshot = access?.takeIf { it.base == normalizedBase }
            access = null
            snapshot
        } ?: return@withContext true
        if (current.token.isBlank()) return@withContext true
        val conn = URL("$normalizedBase/auth/logout").openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 5000
            conn.readTimeout = 8000
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Authorization", "Bearer ${current.token}")
            val body = JSONObject().apply {
                if (!current.refreshToken.isNullOrBlank()) put("refresh_token", current.refreshToken)
            }
            conn.outputStream.bufferedWriter().use { it.write(body.toString()) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    suspend fun checkHealth(baseUrl: String = DEFAULT_BASE_URL): BackendHealth = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("$baseUrl/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
            }
            val code = conn.responseCode
            val text = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
            conn.disconnect()
            if (code == 200) {
                val json = JSONObject(text)
                val ai = json.optJSONObject("ai")
                val model = ai?.optString("llm_strong_model", "agnes") ?: "agnes"
                BackendHealth(ok = true, modelSummary = "FastAPI 在线 · LLM: $model")
            } else {
                BackendHealth(ok = false, modelSummary = "HTTP $code")
            }
        } catch (e: Exception) {
            BackendHealth(ok = false, modelSummary = "未连接后端（使用本地演示）")
        }
    }

    suspend fun requestPlan(
        systemPrompt: String,
        userPrompt: String,
        baseUrl: String = DEFAULT_BASE_URL,
    ): String? = withContext(Dispatchers.IO) {
        val token = ensureAccessToken(baseUrl) ?: return@withContext null
        val conn = URL("$baseUrl/agent/plan").openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 4000
            conn.readTimeout = 10000
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Authorization", "Bearer $token")
            val request = JSONObject().put("instructions", systemPrompt).put("snapshot", userPrompt)
            conn.outputStream.bufferedWriter().use { it.write(request.toString()) }
            when (conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().use { it.readText() }
                401 -> {
                    clearAccessToken()
                    null
                }
                502 -> "{}" // Invalid model proposal. Let the planner try once more.
                else -> null
            }
        } catch (_: java.io.IOException) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun sendChat(
        question: String,
        soul: AgentSoulConfig,
        memories: List<MemoryItem>,
        baseUrl: String = DEFAULT_BASE_URL,
    ): BackendChatReply? = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("question", question)
                put(
                    "soul",
                    JSONObject().apply {
                        put("agent_name", soul.agentName)
                        put("user_call_name", soul.userCallName)
                        put("persona_preset", soul.preset.key)
                        put("custom_prompt", soul.customPrompt)
                    },
                )
                put(
                    "memories",
                    JSONArray().apply {
                        memories.sortedByDescending { it.pinned }.take(10).forEach { put(it.content) }
                    },
                )
            }
            for (attempt in 0..1) {
                val token = ensureAccessToken(baseUrl) ?: return@withContext null
                val conn = (URL("$baseUrl/agent/chat").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Authorization", "Bearer $token")
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                    }
                    val code = conn.responseCode
                    if (code == 401 && attempt == 0) {
                        clearExpiredAccessTokenKeepingRefresh()
                        continue
                    }
                    if (code == 401) clearAccessToken()
                    if (code !in 200..299) {
                        return@withContext null
                    }
                    val text = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val json = JSONObject(text)
                    val citation = if (json.isNull("citation_label")) null else json.optString("citation_label")
                    return@withContext BackendChatReply(
                        answer = json.getString("answer"),
                        citationLabel = citation,
                        provider = json.optString("provider", "local_fallback"),
                        model = json.optString("model", "rule-persona"),
                    )
                } finally {
                    conn.disconnect()
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun transcribeOfflineAudio(
        pcmFile: File,
        sampleRate: Int = 16000,
        baseUrl: String = DEFAULT_BASE_URL,
    ): BackendAsrResult? = withContext(Dispatchers.IO) {
        if (!pcmFile.isFile || sampleRate != 16000 || PcmWindows.payloadSize(pcmFile) <= 0L) return@withContext null
        val job = currentCoroutineContext()
        val start = System.currentTimeMillis()
        val duration = PcmWindows.payloadSize(pcmFile) / PcmWindows.BYTES_PER_SECOND.toFloat()
        var model = "server-paraformer-zh"
        try {
            val windows = PcmWindows.decode(pcmFile, { job.ensureActive() }) { pcm ->
                val response = uploadWindow(pcm, baseUrl)
                model = response.optString("model", model)
                check(!response.isNull("text"))
                response.getString("text")
            }
            val elapsed = System.currentTimeMillis() - start
            BackendAsrResult(
                text = windows.joinToString("\n") { it.text },
                durationSec = duration,
                elapsedMs = elapsed,
                rtf = elapsed / 1000f / duration,
                model = model,
                windows = windows,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null // Leave the recording and any completed checkpoints pending.
        }
    }

    private fun uploadWindow(pcm: ByteArray, baseUrl: String): JSONObject {
        require(baseUrl.startsWith("https://") && pcm.size <= PcmWindows.MAX_BYTES)
        val token = checkNotNull(ensureAccessToken(baseUrl)) { "Sign-in required" }
        val boundary = "----ClassAgentAsr${System.currentTimeMillis()}"
        val conn = URL("$baseUrl/asr/offline/transcribe").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.instanceFollowRedirects = false
            conn.doOutput = true
            conn.connectTimeout = 8000
            conn.readTimeout = 60000
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setChunkedStreamingMode(32 * 1024)
            DataOutputStream(conn.outputStream).use { out ->
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"use_default_glossary\"\r\n\r\n")
                out.writeBytes("true\r\n")
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"recording.wav\"\r\n")
                out.writeBytes("Content-Type: audio/wav\r\n\r\n")
                out.write(PcmWindows.header(pcm.size))
                out.write(pcm)
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            if (code == 401) clearAccessToken()
            check(code in 200..299) { "ASR failed ($code)" }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun syncRagDocuments(
        documents: List<RagDocPayload>,
        replacePrefix: String? = null,
        baseUrl: String = DEFAULT_BASE_URL,
    ): Boolean = withContext(Dispatchers.IO) {
        if (documents.isEmpty() && replacePrefix.isNullOrBlank()) return@withContext true
        val chunked = RagChunker.chunkDocuments(documents)
        val batches = RagChunker.partitionBatches(chunked)
        // Fail closed if the payload exceeds server staging limits or lacks an atomic prefix.
        if (batches.size > 50 || chunked.any { it.content.length > 8000 }) return@withContext false
        if (batches.size > 1 && replacePrefix.isNullOrBlank()) return@withContext false
        var conn: HttpURLConnection? = null
        try {
            val revision = if (!replacePrefix.isNullOrBlank()) {
                installation?.nextRevision(baseUrl) ?: return@withContext false
            } else {
                null
            }
            val batchId = if (batches.size > 1) UUID.randomUUID().toString() else null
            for ((index, batchDocs) in batches.withIndex()) {
                val payload = JSONObject().apply {
                    if (!replacePrefix.isNullOrBlank()) {
                        put("replace_prefix", replacePrefix)
                        put("replace_revision", revision)
                    }
                    if (batchId != null) {
                        put("batch_id", batchId)
                        put("batch_index", index)
                        put("batch_total", batches.size)
                    }
                    put(
                        "documents",
                        JSONArray().apply {
                            batchDocs.forEach { d ->
                                put(
                                    JSONObject().apply {
                                        put("doc_id", d.docId)
                                        put("course_name", d.courseName)
                                        put("source_kind", d.sourceKind)
                                        put("title", d.title)
                                        put("content", d.content)
                                        put("citation_label", d.citationLabel)
                                        put("scope_type", d.scopeType)
                                        put("scope_id", d.scopeId)
                                    },
                                )
                            }
                        },
                    )
                }
                var batchOk = false
                for (attempt in 0..1) {
                    val token = ensureAccessToken(baseUrl) ?: return@withContext false
                    conn = (URL("$baseUrl/rag/upsert").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        instanceFollowRedirects = false
                        doOutput = true
                        connectTimeout = 5000
                        readTimeout = 15000
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        setRequestProperty("Authorization", "Bearer $token")
                    }
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                    }
                    val code = conn.responseCode
                    conn.disconnect()
                    conn = null
                    if (code == 401 && attempt == 0) {
                        clearExpiredAccessTokenKeepingRefresh()
                        continue
                    }
                    if (code == 401) clearAccessToken()
                    batchOk = code in 200..299
                    break
                }
                if (!batchOk) return@withContext false
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    fun streamChat(
        question: String,
        soul: AgentSoulConfig,
        memories: List<MemoryItem>,
        history: List<ChatHistoryItem> = emptyList(),
        studyMode: Boolean = false,
        feynmanMode: Boolean = false,
        focusedCourseName: String? = null,
        focusedCourseId: String? = null,
        courseContext: String = "",
        baseUrl: String = DEFAULT_BASE_URL,
    ): Flow<ChatStreamEvent> = flow {
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("question", question)
                put("study_mode", studyMode)
                put("feynman_mode", feynmanMode)
                if (!focusedCourseName.isNullOrBlank()) {
                    put("focused_course_name", focusedCourseName)
                }
                if (!focusedCourseId.isNullOrBlank()) {
                    put("focused_course_id", focusedCourseId)
                }
                if (courseContext.isNotBlank()) {
                    put("course_context", courseContext.take(3800))
                }
                put(
                    "soul",
                    JSONObject().apply {
                        put("agent_name", soul.agentName)
                        put("user_call_name", soul.userCallName)
                        put("persona_preset", soul.preset.key)
                        put("custom_prompt", soul.customPrompt)
                    },
                )
                put(
                    "memories",
                    JSONArray().apply {
                        memories.sortedByDescending { it.pinned }.take(10).forEach { put(it.content) }
                    },
                )
                put(
                    "history",
                    JSONArray().apply {
                        history.takeLast(12).forEach { turn ->
                            put(
                                JSONObject().apply {
                                    put("role", turn.role)
                                    put("content", turn.content.take(3800))
                                },
                            )
                        }
                    },
                )
            }
            var connected = false
            for (attempt in 0..1) {
                val token = ensureAccessToken(baseUrl) ?: return@flow
                conn = (URL("$baseUrl/agent/chat/stream").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    doOutput = true
                    connectTimeout = 8000
                    readTimeout = 45000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "text/event-stream")
                    setRequestProperty("Authorization", "Bearer $token")
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload.toString())
                }
                val code = conn.responseCode
                if (code == 401 && attempt == 0) {
                    clearExpiredAccessTokenKeepingRefresh()
                    conn.disconnect()
                    conn = null
                    continue
                }
                if (code == 401) clearAccessToken()
                if (code !in 200..299) {
                    return@flow
                }
                connected = true
                break
            }
            if (!connected || conn == null) return@flow
            var sawDone = false
            var sawError = false
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val raw = line.removePrefix("data:").trim()
                    if (raw.isEmpty()) continue
                    val json = JSONObject(raw)
                    when (json.optString("type")) {
                        "meta" -> {
                            val citation = if (json.isNull("citation_label")) null else json.optString("citation_label")
                            emit(
                                ChatStreamEvent.Meta(
                                    provider = json.optString("provider", "llm_strong"),
                                    model = json.optString("model", "agnes"),
                                    citationLabel = citation,
                                ),
                            )
                        }
                        "delta" -> {
                            val delta = json.optString("text", "")
                            if (delta.isNotEmpty()) emit(ChatStreamEvent.Delta(delta))
                        }
                        "ui_card" -> {
                            val kind = json.optString("kind", "")
                            if (kind == "quiz") {
                                val cardJson = json.optJSONObject("payload")
                                val quizCard = cardJson?.let { parseQuizCard(it) }
                                if (quizCard != null) {
                                    emit(ChatStreamEvent.UiCard(kind, quizCard))
                                }
                            }
                        }
                        "error" -> {
                            sawError = true
                            emit(ChatStreamEvent.Interrupted(json.optString("message", "生成中断，内容可能不完整")))
                            break
                        }
                        "done" -> {
                            sawDone = true
                            emit(ChatStreamEvent.Done)
                            break
                        }
                    }
                }
            }
            if (!sawDone && !sawError) {
                emit(ChatStreamEvent.Interrupted("连接意外中断，内容可能不完整"))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            emit(ChatStreamEvent.Interrupted("网络中断，内容可能不完整"))
        } finally {
            conn?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun parseQuizCard(json: JSONObject): ChatEntry.QuizCard? {
        val qsArr = json.optJSONArray("questions") ?: return null
        val questions = mutableListOf<QuizQuestion>()
        for (i in 0 until qsArr.length()) {
            val qObj = qsArr.optJSONObject(i) ?: continue
            val optsArr = qObj.optJSONArray("options") ?: continue
            val options = mutableListOf<QuizOption>()
            for (j in 0 until optsArr.length()) {
                val oObj = optsArr.optJSONObject(j) ?: continue
                val key = oObj.optString("key", ('A' + j).toString())
                val label = oObj.optString("label", "")
                if (label.isNotEmpty()) options.add(QuizOption(key, label))
            }
            val prompt = qObj.optString("prompt", "")
            val answer = qObj.optString("correct_key", "").trim().uppercase()
            if (options.size != optsArr.length() || !isGradable(options.map { it.key }, answer)) continue
            if (prompt.isNotBlank()) {
                questions.add(
                    QuizQuestion(
                        id = qObj.optString("id", "q${i + 1}"),
                        index = qObj.optInt("index", i + 1),
                        prompt = prompt,
                        options = options,
                        correctKey = answer,
                        explanation = qObj.optString("explanation", "请结合定义与条件再核对一遍。"),
                    ),
                )
            }
        }
        if (questions.isEmpty()) return null
        val openPrompt = if (json.isNull("open_prompt")) null else json.optString("open_prompt").takeIf { it.isNotBlank() }
        return ChatEntry.QuizCard(
            id = "quiz-ai-${System.currentTimeMillis()}",
            title = json.optString("title", "随堂小测"),
            subtitle = json.optString("subtitle", "共 ${questions.size} 题，全部作答后提交自动批改"),
            questions = questions,
            openPrompt = openPrompt,
        )
    }
}
