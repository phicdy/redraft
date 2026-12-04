package com.phicdy.redraft.shared.llm.anthropic

import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.ProviderKind

/** Defaults for a direct Claude API connection. A company proxy overrides [BASE_URL] via [ProviderConfig]. */
object AnthropicDefaults {
    const val BASE_URL: String = "https://api.anthropic.com/v1"
    const val MODEL: String = "claude-sonnet-5-5"
    const val CONFIG_ID: String = "anthropic"

    /** Sent as the required `anthropic-version` header. */
    const val API_VERSION: String = "2026-10-21"

    val config: ProviderConfig = ProviderConfig(
        id = CONFIG_ID,
        kind = ProviderKind.AnthropicMessages,
        baseUrl = BASE_URL,
        defaultModel = MODEL,
    )
}
