package com.phicdy.redraft.shared.llm.codex

import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.ProviderKind

/**
 * The local Codex CLI as a provider (desktop only). It runs `codex exec`, which uses Codex's own
 * login and `~/.codex/config.toml` (model provider, proxy, auth), so Redraft stores no key or URL.
 */
object CodexDefaults {
    const val CONFIG_ID: String = "codex"

    /** Empty: Codex's configured model is used unless the user sets one. */
    const val MODEL: String = ""

    /** Recorded in history when Codex's configured model is used, since `codex exec` does not report it. */
    const val CONFIGURED_MODEL_LABEL: String = "codex"

    val config: ProviderConfig = ProviderConfig(
        id = CONFIG_ID,
        kind = ProviderKind.CodexCli,
        baseUrl = "",
        defaultModel = MODEL,
    )
}
