package com.phicdy.redraft.shared.llm

/** Providers only this platform can use (the local Codex CLI on desktop). */
internal expect val platformProviderConfigs: List<ProviderConfig>

/** Adapters for [platformProviderConfigs]. */
internal expect fun platformAdapters(connectionSource: LlmConnectionSource): Map<ProviderKind, LlmAdapter>
