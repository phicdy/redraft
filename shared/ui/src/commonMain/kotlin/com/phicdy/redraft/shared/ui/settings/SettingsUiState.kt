package com.phicdy.redraft.shared.ui.settings

import com.phicdy.redraft.shared.llm.LlmProviders
import com.phicdy.redraft.shared.llm.ProviderConfig
import com.phicdy.redraft.shared.llm.ProviderKind

data class SettingsUiState(
    val isLoading: Boolean = true,
    /** The provider being edited; saving makes it the one used for the whole app. */
    val providerId: String = LlmProviders.default.id,
    /** What the user is typing. The stored key is never loaded into the UI. */
    val apiKeyInput: String = "",
    val hasSavedApiKey: Boolean = false,
    val baseUrl: String = LlmProviders.default.baseUrl,
    val model: String = LlmProviders.default.defaultModel,
    val apiKeyError: ApiKeyError? = null,
    val baseUrlError: BaseUrlError? = null,
    val modelError: ModelError? = null,
    val isSaving: Boolean = false,
    val message: SettingsMessage? = null,
) {
    /** Built-in defaults of [providerId], shown as hints. */
    val providerDefaults: ProviderConfig
        get() = LlmProviders.byId(providerId)

    /** The local Codex CLI: it uses Codex's own login and config, so there is no key or URL to edit. */
    val usesCodexCli: Boolean
        get() = providerDefaults.kind == ProviderKind.CodexCli

    val canSave: Boolean
        get() = !isLoading && !isSaving

    val canRemoveApiKey: Boolean
        get() = !isLoading && !isSaving && hasSavedApiKey && !usesCodexCli
}

/** Result of the last action, shown below the buttons. */
enum class SettingsMessage {
    Saved,
    ApiKeyRemoved,
    LoadFailed,
    SaveFailed,
    RemoveFailed,
}
