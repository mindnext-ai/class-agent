package com.classagent.app.data

import com.classagent.app.ui.AgentSoulConfig
import com.classagent.app.ui.MemoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class BackendHealth(
    val ok: Boolean,
    val modelSummary: String,
)

data class BackendChatReply(
    val answer: String,
    val citationLabel: String?,
    val provider: String,
    val model: String,
)

/**
 * Lightweight zero-dependency HTTP client targeting FastAPI backend.
 * On Android Emulator, host localhost:8000 is reachable at http://10.0.2.2:8000.
 */
object ClassAgentApiClient {
    const val DEFAULT_BASE_URL = "http://10.0.2.2:8000/api/v1"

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
            val conn = (URL("$baseUrl/agent/chat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val text = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            val json = JSONObject(text)
            val citation = if (json.isNull("citation_label")) null else json.optString("citation_label")
            BackendChatReply(
                answer = json.getString("answer"),
                citationLabel = citation,
                provider = json.optString("provider", "local_fallback"),
                model = json.optString("model", "rule-persona"),
            )
        } catch (_: Exception) {
            null
        }
    }
}
