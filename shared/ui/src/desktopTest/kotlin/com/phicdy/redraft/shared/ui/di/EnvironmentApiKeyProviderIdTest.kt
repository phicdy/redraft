package com.phicdy.redraft.shared.ui.di

import com.phicdy.redraft.shared.data.DataStoreConnectionSettingsRepository
import com.phicdy.redraft.shared.data.EnvironmentApiKeyStore
import com.phicdy.redraft.shared.llm.anthropic.AnthropicDefaults
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults
import kotlin.test.Test
import kotlin.test.assertEquals

/** `shared/data` cannot see `shared/llm`, so the duplicated provider ids are checked here. */
class EnvironmentApiKeyProviderIdTest {
    @Test
    fun environmentVariableIsBoundToTheOpenAiProvider() {
        assertEquals(OpenAiDefaults.CONFIG_ID, EnvironmentApiKeyStore.OPENAI_PROVIDER_ID)
    }

    @Test
    fun environmentVariableIsBoundToTheClaudeProvider() {
        assertEquals(AnthropicDefaults.CONFIG_ID, EnvironmentApiKeyStore.ANTHROPIC_PROVIDER_ID)
    }

    @Test
    fun legacySettingsBelongToOpenAi() {
        assertEquals(OpenAiDefaults.CONFIG_ID, DataStoreConnectionSettingsRepository.LEGACY_PROVIDER_ID)
    }
}
