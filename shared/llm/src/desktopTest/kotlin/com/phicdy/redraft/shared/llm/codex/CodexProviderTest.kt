package com.phicdy.redraft.shared.llm.codex

import com.phicdy.redraft.shared.llm.LlmConnection
import com.phicdy.redraft.shared.llm.LlmConnectionSource
import com.phicdy.redraft.shared.llm.LlmProviders
import com.phicdy.redraft.shared.llm.ProviderKind
import com.phicdy.redraft.shared.llm.platformAdapters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CodexProviderTest {
    @Test
    fun desktopOffersTheCodexCli() {
        assertTrue(CodexDefaults.config in LlmProviders.all)
        assertEquals(CodexDefaults.config, LlmProviders.byId(CodexDefaults.CONFIG_ID))
    }

    @Test
    fun desktopHasAnAdapterForTheCodexCli() {
        val adapters = platformAdapters(LlmConnectionSource { LlmConnection(CodexDefaults.config, apiKey = null) })

        assertIs<CodexCliAdapter>(adapters[ProviderKind.CodexCli])
    }
}
