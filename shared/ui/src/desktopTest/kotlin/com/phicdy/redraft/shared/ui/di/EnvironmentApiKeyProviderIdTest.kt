package com.phicdy.redraft.shared.ui.di

import com.phicdy.redraft.shared.data.EnvironmentApiKeyStore
import com.phicdy.redraft.shared.llm.openai.OpenAiDefaults
import kotlin.test.Test
import kotlin.test.assertEquals

/** `shared/data` cannot see `shared/llm`, so the duplicated OpenAI provider id is checked here. */
class EnvironmentApiKeyProviderIdTest {
    @Test
    fun environmentVariableIsBoundToTheOpenAiProvider() {
        assertEquals(OpenAiDefaults.CONFIG_ID, EnvironmentApiKeyStore.OPENAI_PROVIDER_ID)
    }
}
