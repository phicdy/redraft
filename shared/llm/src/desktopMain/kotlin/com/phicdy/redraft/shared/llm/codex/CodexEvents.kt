package com.phicdy.redraft.shared.llm.codex

import com.phicdy.redraft.shared.llm.TokenUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** What Redraft needs from the JSON Lines events of `codex exec --json`. */
internal data class CodexEvents(
    val usage: TokenUsage?,
    val lastAgentMessage: String?,
    val failure: String?,
) {
    companion object {
        /**
         * Reads `turn.completed` (usage), `item.completed` agent messages and `turn.failed` / `error`
         * events. Lines that are not JSON objects (for example output of the user's shell profile)
         * and unknown event types are skipped, so CLI additions do not break parsing.
         */
        fun parse(lines: List<String>): CodexEvents {
            var usage: TokenUsage? = null
            var lastAgentMessage: String? = null
            var failure: String? = null
            lines.mapNotNull(::parseObject).forEach { event ->
                when (event.string("type")) {
                    "turn.completed" -> event.objectOrNull("usage")?.let { value ->
                        usage = TokenUsage(
                            inputTokens = value.int("input_tokens") ?: 0,
                            outputTokens = value.int("output_tokens") ?: 0,
                        )
                    }
                    "item.completed" -> event.objectOrNull("item")
                        ?.takeIf { it.string("type") == "agent_message" }
                        ?.string("text")
                        ?.let { lastAgentMessage = it }
                    "turn.failed" -> failure = event.objectOrNull("error")?.string("message") ?: failure
                    "error" -> failure = event.string("message") ?: failure
                }
            }
            return CodexEvents(usage = usage, lastAgentMessage = lastAgentMessage, failure = failure)
        }

        private fun parseObject(line: String): JsonObject? {
            val trimmed = line.trim()
            if (!trimmed.startsWith("{")) return null
            return try {
                Json.parseToJsonElement(trimmed) as? JsonObject
            } catch (e: IllegalArgumentException) {
                // SerializationException is an IllegalArgumentException.
                null
            }
        }

        private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

        private fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject
    }
}
