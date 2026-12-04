package com.phicdy.redraft.shared.llm.anthropic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Body of `POST {baseUrl}/messages`. Only the fields Redraft uses are modeled. */
@Serializable
internal data class MessagesRequest(
    @SerialName("model")
    val model: String,
    @SerialName("max_tokens")
    val maxTokens: Int,
    @SerialName("system")
    val system: String,
    @SerialName("messages")
    val messages: List<Message>,
    @SerialName("output_config")
    val outputConfig: OutputConfig,
)

@Serializable
internal data class Message(
    @SerialName("role")
    val role: String,
    @SerialName("content")
    val content: String,
)

@Serializable
internal data class OutputConfig(
    @SerialName("format")
    val format: OutputFormat,
)

/** Structured JSON output: `{"type": "json_schema", "schema": {...}}`. */
@Serializable
internal data class OutputFormat(
    @SerialName("type")
    val type: String,
    @SerialName("schema")
    val schema: JsonObject,
)

/** Response message. Unknown keys and content block types are ignored. */
@Serializable
internal data class MessagesResponse(
    @SerialName("model")
    val model: String? = null,
    @SerialName("content")
    val content: List<ContentBlock> = emptyList(),
    @SerialName("stop_reason")
    val stopReason: String? = null,
    @SerialName("usage")
    val usage: MessagesUsage? = null,
)

/** `text` blocks carry [text]; other block types (e.g. `thinking`) are skipped. */
@Serializable
internal data class ContentBlock(
    @SerialName("type")
    val type: String,
    @SerialName("text")
    val text: String? = null,
)

@Serializable
internal data class MessagesUsage(
    @SerialName("input_tokens")
    val inputTokens: Int = 0,
    @SerialName("output_tokens")
    val outputTokens: Int = 0,
)

/** Error body of a non-2xx response: `{"type": "error", "error": {"type": ..., "message": ...}}`. */
@Serializable
internal data class MessagesErrorBody(
    @SerialName("error")
    val error: MessagesError? = null,
)

@Serializable
internal data class MessagesError(
    @SerialName("type")
    val type: String? = null,
    @SerialName("message")
    val message: String? = null,
)
