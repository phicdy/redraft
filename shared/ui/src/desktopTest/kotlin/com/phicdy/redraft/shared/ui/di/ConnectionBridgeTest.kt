package com.phicdy.redraft.shared.ui.di

import com.phicdy.redraft.shared.data.ConnectionSettings
import com.phicdy.redraft.shared.llm.ProviderKind
import com.phicdy.redraft.shared.llm.anthropic.AnthropicDefaults
import com.phicdy.redraft.shared.llm.codex.CodexDefaults
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults
import kotlin.test.Test
import kotlin.test.assertEquals

class ConnectionBridgeTest {
    @Test
    fun unsetFieldsUseOpenAiDefaults() {
        assertEquals(OpenAiDefaults.config, ConnectionSettings().toProviderConfig())
    }

    @Test
    fun savedFieldsOverrideDefaults() {
        val config = ConnectionSettings(baseUrl = "https://proxy.example.com/v1", model = "m").toProviderConfig()

        assertEquals("https://proxy.example.com/v1", config.baseUrl)
        assertEquals("m", config.defaultModel)
        assertEquals(OpenAiDefaults.CONFIG_ID, config.id)
        assertEquals(ProviderKind.OpenAiResponses, config.kind)
    }

    @Test
    fun selectedClaudeUsesClaudeDefaultsAndOverrides() {
        assertEquals(AnthropicDefaults.config, ConnectionSettings(providerId = AnthropicDefaults.CONFIG_ID).toProviderConfig())

        val config = ConnectionSettings(providerId = AnthropicDefaults.CONFIG_ID, model = "claude-opus-5-5")
            .toProviderConfig()

        assertEquals(ProviderKind.AnthropicMessages, config.kind)
        assertEquals(AnthropicDefaults.BASE_URL, config.baseUrl)
        assertEquals("claude-opus-5-5", config.defaultModel)
    }

    @Test
    fun unknownProviderFallsBackToOpenAi() {
        assertEquals(OpenAiDefaults.config, ConnectionSettings(providerId = "from-a-newer-version").toProviderConfig())
    }

    @Test
    fun codexUsesItsConfiguredModelUnlessOneIsSet() {
        assertEquals(CodexDefaults.config, ConnectionSettings(providerId = CodexDefaults.CONFIG_ID).toProviderConfig())
        assertEquals(
            "gpt-work",
            ConnectionSettings(providerId = CodexDefaults.CONFIG_ID, model = "gpt-work").toProviderConfig().defaultModel,
        )
    }
}
