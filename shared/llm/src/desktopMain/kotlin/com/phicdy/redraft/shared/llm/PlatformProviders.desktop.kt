package com.phicdy.redraft.shared.llm

import com.phicdy.redraft.shared.llm.codex.CodexCliAdapter
import com.phicdy.redraft.shared.llm.codex.CodexDefaults

internal actual val platformProviderConfigs: List<ProviderConfig> = listOf(CodexDefaults.config)

internal actual fun platformAdapters(connectionSource: LlmConnectionSource): Map<ProviderKind, LlmAdapter> =
    mapOf(ProviderKind.CodexCli to CodexCliAdapter(connectionSource = connectionSource))
