package com.phicdy.redraft.shared.llm

/** Android cannot run local commands such as the Codex CLI. */
internal actual val platformProviderConfigs: List<ProviderConfig> = emptyList()

internal actual fun platformAdapters(connectionSource: LlmConnectionSource): Map<ProviderKind, LlmAdapter> = emptyMap()
