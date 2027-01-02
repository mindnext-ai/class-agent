package com.classagent.app.agent.runtime

import com.classagent.app.agent.decision.AgentBudgetState
import com.classagent.app.agent.execution.AgentToolCall
import com.classagent.app.agent.execution.ToolExecutionResult
import com.classagent.app.agent.execution.ToolExecutionStatus
import com.classagent.app.domain.model.ChatEntry
import org.json.JSONArray
import org.json.JSONObject

data class StudyCommand(
    val call: AgentToolCall,
    val at: Long,
    val source: String,
    val approval: Boolean = false,
    val failures: Int = 0,
    val wakeAt: Long = 0,
)

internal data class StudyReceipt(val call: AgentToolCall, val result: ToolExecutionResult)

/** Persist this string in the SAME atomic file as the mutations and the audit trail. */
internal class StudyJournal(raw: String, feed: MutableList<ChatEntry>) {
    val jobs = linkedMapOf<String, StudyCommand>()
    val receipts = linkedMapOf<String, StudyReceipt>()
    val handled = linkedSetOf<String>()
    val recorded = linkedSetOf<String>()
    val answers = linkedMapOf<String, Long>()
    var budget = AgentBudgetState("default")
    var cloudOrigin = ""

    init {
        if (raw.isNotBlank()) {
            val j = JSONObject(raw)
            require(j.getInt("schema") == 1)
            val day = j.getString("day")
            budget = AgentBudgetState(day, dailyActionsUsed = j.getInt("actions"), dailyNotificationsUsed = j.getInt("push"))
            cloudOrigin = j.optString("origin")
            j.getJSONArray("handled").forEachIndex { a, i -> handled += a.getString(i) }
            j.getJSONArray("recorded").forEachIndex { a, i -> recorded += a.getString(i) }
            j.getJSONObject("answers").let { a -> a.keys().forEach { answers[it] = a.getLong(it) } }
            j.getJSONArray("jobs").forEachIndex { a, i ->
                val row = a.getJSONObject(i)
                val call = row.call()
                jobs[call.idempotencyKey] = StudyCommand(
                    call, row.getLong("at"), row.getString("source"),
                    row.getBoolean("approval"), row.getInt("failures"), row.getLong("wake"),
                )
            }
            j.getJSONArray("receipts").forEachIndex { a, i ->
                val row = a.getJSONObject(i)
                receipts[row.getString("log")] = StudyReceipt(
                    row.call(),
                    ToolExecutionResult(
                        ToolExecutionStatus.EXECUTED, row.getString("message"),
                        row.getJSONObject("output").strings(), row.optString("before").ifBlank { null },
                    ),
                )
            }
            j.getJSONArray("cards").forEachIndex { a, i ->
                val card = StudyEvidence.decodeCard(a.getJSONObject(i))
                if (feed.none { it.id == card.id }) feed.add(card)
            }
        }
    }

    fun encode(feed: List<ChatEntry>, daily: AgentBudgetState): String = JSONObject().apply {
        put("schema", 1)
        put("origin", cloudOrigin)
        put("day", daily.dayKey)
        put("actions", daily.dailyActionsUsed)
        put("push", daily.dailyNotificationsUsed)
        put("handled", JSONArray(handled.toList()))
        put("recorded", JSONArray(recorded.toList()))
        put("answers", JSONObject(answers.toMap()))
        put("jobs", JSONArray(jobs.values.map { job ->
            job.call.json().put("at", job.at).put("source", job.source)
                .put("approval", job.approval).put("failures", job.failures).put("wake", job.wakeAt)
        }))
        put("receipts", JSONArray(receipts.map { (log, receipt) ->
            // Never duplicate a recording in the undo log. Only the original target and version are required.
            val call = receipt.call
            call.copy(params = call.params.filterKeys { it == "courseId" || it == "sourceId" }).json()
                .put("log", log).put("message", receipt.result.message)
                .put("output", JSONObject(receipt.result.output)).put("before", receipt.result.preStateSnapshot)
        }))
        put("cards", JSONArray(feed.filterIsInstance<ChatEntry.QuizCard>()
            .filter { !it.submitted && !it.courseId.isNullOrBlank() && it.sourceId.isNotBlank() }
            .map(StudyEvidence::encodeCard)))
    }.toString()

    private fun JSONArray.forEachIndex(body: (JSONArray, Int) -> Unit) {
        for (i in 0 until length()) body(this, i)
    }

    private fun JSONObject.strings(): Map<String, String> = keys().asSequence().associateWith { getString(it) }

    private fun JSONObject.call() = AgentToolCall(
        getString("key"), getString("tool"), getJSONObject("params").strings(),
        getDouble("confidence"), getString("reason"),
    )

    private fun AgentToolCall.json() = JSONObject()
        .put("key", idempotencyKey).put("tool", toolName).put("params", JSONObject(params))
        .put("confidence", confidence).put("reason", reason)
}
