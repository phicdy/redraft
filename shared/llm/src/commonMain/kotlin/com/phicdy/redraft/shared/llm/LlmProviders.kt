package com.phicdy.redraft.shared.llm

import com.phicdy.redraft.shared.llm.anthropic.AnthropicDefaults
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults

/** The providers the user can choose from in settings; one is used for the whole app. */
object LlmProviders {
    /** OpenAI and Claude everywhere, plus the Codex CLI on desktop. */
    val all: List<ProviderConfig> = listOf(OpenAiDefaults.config, AnthropicDefaults.config) + platformProviderConfigs

    /** Used until the user picks one, and for an id this version does not know. */
    val default: ProviderConfig = OpenAiDefaults.config

    fun byId(id: String?): ProviderConfig = all.firstOrNull { it.id == id } ?: default
}
