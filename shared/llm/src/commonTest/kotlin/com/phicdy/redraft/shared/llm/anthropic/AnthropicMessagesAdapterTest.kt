package com.phicdy.redraft.shared.llm.anthropic

import com.phicdy.redraft.shared.llm.LlmConnection
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.llm.LlmException
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.ProviderKind
import com.phicdy.redraft.shared.llm.StructuredLlmClient
import com.phicdy.redraft.shared.llm.TokenUsage
import com.phicdy.redraft.shared.llm.di.llmOutputJson
import com.phicdy.redraft.shared.llm.prompt.Prompts
import com.phicdy.redraft.shared.llm.prompt.WritingContext
import com.phicdy.redraft.shared.model.ErrorCategory
import com.phicdy.redraft.shared.model.ProofreadResult
import com.phicdy.redraft.shared.model.Severity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnthropicMessagesAdapterTest {
    private val config = ProviderConfig(
        id = "work",
        kind = ProviderKind.AnthropicMessages,
        baseUrl = "https://proxy.example.com/anthropic/v1/",
        defaultModel = "claude-test",
        extraHeaders = mapOf("X-Team" to "redraft"),
    )

    private val request: LlmRequest = Prompts.proofread(
        input = "I look forward to see you.",
        context = WritingContext(),
    )

    private val validOutput = """
        {"corrected_text":"I look forward to seeing you.",
         "issues":[{"original":"to see","suggestion":"to seeing","category":"verb_form",
                    "severity":"error","explanation":"look forward to の後は動名詞です。"}],
         "natural_alternatives":[],
         "overall_comment":"全体的に伝わります。"}
    """.trimIndent()

    private val requests = mutableListOf<HttpRequestData>()

    private fun adapter(
        apiKey: String? = "sk-ant-test",
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): AnthropicMessagesAdapter {
        val engine = MockEngine { data ->
            requests += data
            handler(this, data)
        }
        return AnthropicMessagesAdapter(HttpClient(engine), LlmConnectionSource { LlmConnection(config, apiKey) })
    }

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    @Test
    fun sendsMessagesRequestWithStructuredOutput(): TestResult = runTest {
        var body: JsonObject? = null
        val adapter = adapter { data ->
            body = Json.parseToJsonElement(data.body.toByteArray().decodeToString()).jsonObject
            json(successResponse(validOutput))
        }

        adapter.complete(request)

        val sent = requests.single()
        assertEquals(HttpMethod.Post, sent.method)
        assertEquals("https://proxy.example.com/anthropic/v1/messages", sent.url.toString())
        val sentBody = checkNotNull(body)
        assertEquals("claude-test", sentBody["model"]?.jsonPrimitive?.content)
        assertEquals(request.maxOutputTokens, sentBody["max_tokens"]?.jsonPrimitive?.int)
        assertEquals(request.instructions, sentBody["system"]?.jsonPrimitive?.content)
        val message = checkNotNull(sentBody["messages"]).jsonArray.single().jsonObject
        assertEquals("user", message["role"]?.jsonPrimitive?.content)
        assertEquals("I look forward to see you.", message["content"]?.jsonPrimitive?.content)
        val format = checkNotNull(sentBody["output_config"]).jsonObject["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]?.jsonPrimitive?.content)
        assertEquals(request.schema.schema, format["schema"])
        assertNull(sentBody["temperature"])
    }

    @Test
    fun sendsKeyVersionAndExtraHeaders(): TestResult = runTest {
        val adapter = adapter { json(successResponse(validOutput)) }

        adapter.complete(request)

        val headers = requests.single().headers
        assertEquals("sk-ant-test", headers["x-api-key"])
        assertEquals(AnthropicDefaults.API_VERSION, headers["anthropic-version"])
        assertEquals("redraft", headers["X-Team"])
        assertNull(headers[HttpHeaders.Authorization])
    }

    @Test
    fun parsesSuccessResponse(): TestResult = runTest {
        val adapter = adapter { json(successResponse(validOutput)) }

        val result = adapter.complete(request)

        assertEquals(validOutput, result.output)
        assertEquals(TokenUsage(inputTokens = 900, outputTokens = 210), result.usage)
        assertEquals("claude-test-20261101", result.model)
    }

    @Test
    fun commonLayerDecodesEnumsRegardlessOfCase(): TestResult = runTest {
        val output = validOutput.replace("\"verb_form\"", "\"Verb_form\"").replace("\"error\"", "\"Error\"")
        val client = StructuredLlmClient(adapter { json(successResponse(output)) }, outputJson = llmOutputJson)

        val issue = client.generate(request, ProofreadResult.serializer()).output.issues.single()

        assertEquals(ErrorCategory.VerbForm, issue.category)
        assertEquals(Severity.Error, issue.severity)
        assertEquals(1, requests.size)
    }

    @Test
    fun refusalIsTypedError(): TestResult = runTest {
        val adapter = adapter { json(successResponse("I can't help with that.", stopReason = "refusal")) }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.Refused("I can't help with that."), error)
    }

    @Test
    fun maxTokensIsIncomplete(): TestResult = runTest {
        val adapter = adapter { json(successResponse("{\"corrected_text\":\"I look", stopReason = "max_tokens")) }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.Incomplete("max_tokens"), error)
    }

    @Test
    fun mapsUnauthorized(): TestResult = runTest {
        val adapter = adapter {
            json(errorBody("authentication_error", "invalid x-api-key"), HttpStatusCode.Unauthorized)
        }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.Unauthorized("invalid x-api-key"), error)
    }

    @Test
    fun mapsRateLimitWithRetryAfter(): TestResult = runTest {
        val adapter = adapter {
            respond(
                errorBody("rate_limit_error", "Rate limited."),
                HttpStatusCode.TooManyRequests,
                headersOf(
                    HttpHeaders.ContentType to listOf("application/json"),
                    HttpHeaders.RetryAfter to listOf("15"),
                ),
            )
        }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.RateLimited(retryAfterSeconds = 15, message = "Rate limited."), error)
    }

    @Test
    fun mapsOverloadedAsServerError(): TestResult = runTest {
        val adapter = adapter {
            json(errorBody("overloaded_error", "Overloaded"), HttpStatusCode.fromValue(529))
        }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.ServerError(529, "Overloaded"), error)
    }

    @Test
    fun missingKeyFailsWithoutCallingTheApi(): TestResult = runTest {
        val adapter = adapter(apiKey = " ") { json(successResponse(validOutput)) }

        val error = assertFailsWith<LlmException> { adapter.complete(request) }.error

        assertEquals(LlmError.MissingApiKey, error)
        assertTrue(requests.isEmpty())
    }

    private fun successResponse(text: String, stopReason: String = "end_turn"): String {
        val escaped = JsonPrimitive(text).toString()
        return """
            {"id":"msg_123","type":"message","role":"assistant","model":"claude-test-20261101",
             "content":[{"type":"text","text":$escaped}],
             "stop_reason":"$stopReason","stop_sequence":null,
             "usage":{"input_tokens":900,"output_tokens":210}}
        """.trimIndent()
    }

    private fun errorBody(type: String, message: String): String =
        """{"type":"error","error":{"type":"$type","message":"$message"}}"""
}
