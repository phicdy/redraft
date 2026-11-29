package com.phicdy.redraft.shared.ui.e2e

import com.phicdy.redraft.shared.llm.LlmAdapter
import com.phicdy.redraft.shared.llm.LlmRequest
import com.phicdy.redraft.shared.llm.LlmResult
import com.phicdy.redraft.shared.llm.TokenUsage
import com.phicdy.redraft.shared.llm.di.llmJson
import com.phicdy.redraft.shared.model.ProofreadResult
import com.phicdy.redraft.shared.model.TranslationResult
import com.phicdy.redraft.shared.model.WeeklyReportNarrative
import com.phicdy.redraft.shared.ui.main.sampleProofread
import com.phicdy.redraft.shared.ui.main.sampleTranslation
import com.phicdy.redraft.shared.ui.report.sampleNarrative

/**
 * Answers every request with the preview sample for its schema, so the end-to-end test runs
 * offline. Everything above the adapter (JSON validation, history, reports) is the real code.
 */
internal class FakeLlmAdapter : LlmAdapter {
    override suspend fun complete(request: LlmRequest): LlmResult<String> {
        val output = when (request.schema.name) {
            "translation_result" -> llmJson.encodeToString(TranslationResult.serializer(), sampleTranslation)
            "proofread_result" -> llmJson.encodeToString(ProofreadResult.serializer(), sampleProofread)
            "weekly_report_narrative" ->
                llmJson.encodeToString(WeeklyReportNarrative.serializer(), sampleNarrative)
            else -> error("No fake answer for schema ${request.schema.name}")
        }
        return LlmResult(output = output, usage = TokenUsage(inputTokens = 1_000, outputTokens = 500), model = MODEL)
    }

    companion object {
        const val MODEL: String = "fake-e2e"
    }
}
