package com.phicdy.redraft.shared.llm

import com.phicdy.redraft.shared.llm.anthropic.AnthropicDefaults
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults
import com.phicdy.redraft.shared.llm.prompt.Prompts
import com.phicdy.redraft.shared.llm.prompt.WritingContext
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProviderRoutingAdapterTest {
    private val request: LlmRequest = Prompts.proofread(input = "Hello.", context = WritingContext())

    private fun named(name: String): LlmAdapter = object : LlmAdapter {
        override suspend fun complete(request: LlmRequest): LlmResult<String> =
            LlmResult(output = name, usage = TokenUsage(inputTokens = 0, outputTokens = 0), model = name)
    }

    @Test
    fun followsTheCurrentConnectionOnEveryRequest(): TestResult = runTest {
        var config = OpenAiDefaults.config
        val router = ProviderRoutingAdapter(
            connectionSource = LlmConnectionSource { LlmConnection(config, "key") },
            adapters = mapOf(
                ProviderKind.OpenAiResponses to named("openai"),
                ProviderKind.AnthropicMessages to named("anthropic"),
            ),
        )

        assertEquals("openai", router.complete(request).output)
        config = AnthropicDefaults.config
        assertEquals("anthropic", router.complete(request).output)
    }

    @Test
    fun failsForAKindWithoutAdapter(): TestResult = runTest {
        val router = ProviderRoutingAdapter(
            connectionSource = LlmConnectionSource { LlmConnection(OpenAiDefaults.config, "key") },
            adapters = emptyMap(),
        )

        assertFailsWith<IllegalStateException> { router.complete(request) }
    }
}
