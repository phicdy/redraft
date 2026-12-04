package com.phicdy.redraft.shared.llm

/**
 * Sends each request to the adapter for the kind of the current connection, so the provider
 * chosen in settings applies from the next request without restarting.
 */
class ProviderRoutingAdapter(
    private val connectionSource: LlmConnectionSource,
    private val adapters: Map<ProviderKind, LlmAdapter>,
) : LlmAdapter {
    override suspend fun complete(request: LlmRequest): LlmResult<String> {
        val kind = connectionSource.current().config.kind
        val adapter = adapters[kind] ?: error("No adapter for provider kind $kind")
        return adapter.complete(request)
    }
}
