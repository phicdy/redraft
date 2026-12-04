package com.phicdy.redraft.shared.llm.anthropic

import com.phicdy.redraft.shared.llm.LlmAdapter
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.llm.LlmException
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.LlmResult
import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.TokenUsage
import com.phicdy.redraft.shared.llm.http.guardTransport
import io.ktor.client.HttpClient
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json

/**
 * Adapter for the Claude Messages API (`POST {baseUrl}/messages`).
 *
 * The prompt's instructions go to `system` and the input to a single user message. The JSON schema
 * is sent as structured output in `output_config.format`, so the reply's text block is JSON that
 * matches it. Like the OpenAI adapter, the connection is read once per request.
 */
class AnthropicMessagesAdapter(
    private val httpClient: HttpClient,
    private val connectionSource: LlmConnectionSource,
    private val json: Json = anthropicJson,
) : LlmAdapter {
    override suspend fun complete(request: LlmRequest): LlmResult<String> {
        val connection = connectionSource.current()
        val config = connection.config
        val apiKey = connection.apiKey
        if (apiKey.isNullOrBlank()) throw LlmException(LlmError.MissingApiKey)

        val model = request.model ?: config.defaultModel
        val body = json.encodeToString(MessagesRequest.serializer(), request.toMessagesRequest(model))
        val response = send(config, apiKey, body)
        val text = readBody(response)
        if (!response.status.isSuccess()) {
            throw LlmException(httpError(response, text))
        }
        val parsed = try {
            json.decodeFromString(MessagesResponse.serializer(), text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException.
            throw LlmException(LlmError.UnexpectedResponse(e.message), e)
        }
        return parsed.toResult(fallbackModel = model)
    }

    private suspend fun send(config: ProviderConfig, apiKey: String, body: String): HttpResponse = guardTransport {
        httpClient.post(endpoint(config)) {
            headers {
                set(API_KEY_HEADER, apiKey)
                set(VERSION_HEADER, AnthropicDefaults.API_VERSION)
                config.extraHeaders.forEach { (name, value) -> set(name, value) }
            }
            setBody(TextContent(body, ContentType.Application.Json))
        }
    }

    private suspend fun readBody(response: HttpResponse): String = guardTransport { response.bodyAsText() }

    private fun endpoint(config: ProviderConfig): String = config.baseUrl.trimEnd('/') + "/messages"

    private fun httpError(response: HttpResponse, body: String): LlmError {
        val message = errorMessage(body)
        val status = response.status.value
        return when {
            status == 401 || status == 403 -> LlmError.Unauthorized(message)
            status == 429 -> LlmError.RateLimited(
                retryAfterSeconds = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull(),
                message = message,
            )
            status == 408 -> LlmError.Timeout
            // 529 (overloaded) is in this range too.
            status in 500..599 -> LlmError.ServerError(status, message)
            else -> LlmError.HttpError(status, message)
        }
    }

    private fun errorMessage(body: String): String? = try {
        json.decodeFromString(MessagesErrorBody.serializer(), body).error?.message
    } catch (e: IllegalArgumentException) {
        body.takeIf { it.isNotBlank() }?.take(MAX_ERROR_MESSAGE_LENGTH)
    }

    private fun LlmRequest.toMessagesRequest(model: String): MessagesRequest = MessagesRequest(
        model = model,
        maxTokens = maxOutputTokens,
        system = instructions,
        messages = listOf(Message(role = "user", content = input)),
        outputConfig = OutputConfig(format = OutputFormat(type = "json_schema", schema = schema.schema)),
    )

    private companion object {
        const val API_KEY_HEADER = "x-api-key"
        const val VERSION_HEADER = "anthropic-version"
        const val MAX_ERROR_MESSAGE_LENGTH = 500
    }
}

/** Ignores fields this adapter does not model, so API additions do not break parsing. */
internal val anthropicJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

private fun MessagesResponse.toResult(fallbackModel: String): LlmResult<String> {
    val text = content.filter { it.type == "text" }.mapNotNull { it.text }.joinToString("")
    when (stopReason) {
        // With structured output a refusal's text may not match the schema, so it is reported as is.
        "refusal" -> throw LlmException(LlmError.Refused(text))
        "max_tokens", "model_context_window_exceeded", "pause_turn" ->
            throw LlmException(LlmError.Incomplete(stopReason))
    }
    if (text.isEmpty()) {
        throw LlmException(LlmError.UnexpectedResponse("The response has no text block"))
    }
    return LlmResult(
        output = text,
        usage = TokenUsage(
            inputTokens = usage?.inputTokens ?: 0,
            outputTokens = usage?.outputTokens ?: 0,
        ),
        model = model ?: fallbackModel,
    )
}
