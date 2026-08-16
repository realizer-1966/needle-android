package com.insytics.needle

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The agent loop, mirroring Python's `agent.run(query)`:
 *   1. complete(query) -> engine returns a JSON envelope.
 *   2. If the envelope has function_calls, execute each tool, feed results
 *      back, and complete() again.
 *   3. Stop when the engine stops asking for tool calls (or max_steps).
 */
class NeedleAgent(
    private val engine: NeedleEngine,
    private val tools: ToolRegistry
) {
    /** One (role, text) exchange for the transcript UI. */
    data class Message(val role: String, val text: String)

    var maxSteps: Int = 8
    var maxNewTokens: Int = 256

    private val history = mutableListOf<Message>()
    val transcript: List<Message> get() = history

    /**
     * Run a query through the tool-calling loop. Returns the final assistant
     * text. Tool executions are appended to the transcript as system messages.
     */
    suspend fun run(query: String): String = withContext(Dispatchers.Default) {
        history += Message("user", query)

        // First turn: ask the engine with the user's text.
        var response = engine.complete(query, maxNewTokens)
        val executed = mutableListOf<String>()

        repeat(maxSteps) {
            val parsed = parseEnvelope(response) ?: return@repeat
            val calls = parsed.optJSONArray("function_calls") ?: JSONArray()
            val type = parsed.optString("type", "")

            if (type != "call" || calls.length() == 0) {
                // Engine produced a final answer, not a tool call.
                val text = parsed.optString("text", response)
                history += Message("assistant", text)
                return@withContext text
            }

            // Execute each requested tool call.
            val results = JSONArray()
            for (i in 0 until calls.length()) {
                val call = calls.getJSONObject(i)
                val name = call.optString("name")
                val args = call.optJSONObject("arguments") ?: JSONObject()
                val result = tools.execute(name, args)
                results.put(JSONObject().put("tool", name).put("result", result))
                executed += "$name -> $result"
            }

            history += Message("system", executed.joinToString("\n"))
            executed.clear()

            // Feed tool results back; the engine may call more tools or answer.
            response = engine.complete(results.toString(), maxNewTokens)
        }

        // Loop exhausted without a final answer.
        val finalText = parseEnvelope(response)?.optString("text", "") ?: ""
        history += Message("assistant", finalText)
        finalText
    }

    fun reset() {
        engine.reset()
        history.clear()
    }

    private fun parseEnvelope(s: String): JSONObject? = try {
        if (s.isEmpty()) null else JSONObject(s)
    } catch (e: Exception) {
        null
    }
}
