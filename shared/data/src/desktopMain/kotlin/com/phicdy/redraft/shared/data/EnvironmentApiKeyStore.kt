package com.phicdy.redraft.shared.data

/**
 * Reads API keys from environment variables first and falls back to [delegate].
 *
 * Meant for headless runs (for example a Linux server with only Xvfb) where no Keychain or
 * keyring is available: `REDRAFT_OPENAI_API_KEY=... ./gradlew :desktopApp:run` (or `REDRAFT_ANTHROPIC_API_KEY` for Claude). A key from the
 * environment is never written anywhere; [put] and [remove] only change [delegate].
 *
 * @param variableNames environment variable name per provider config id.
 */
class EnvironmentApiKeyStore(
    private val delegate: ApiKeyStore,
    private val variableNames: Map<String, String>,
    private val getenv: (String) -> String? = System::getenv,
) : ApiKeyStore {
    override suspend fun get(providerId: String): String? = environmentKey(providerId) ?: delegate.get(providerId)

    override suspend fun contains(providerId: String): Boolean =
        environmentKey(providerId) != null || delegate.contains(providerId)

    override suspend fun put(providerId: String, apiKey: String) {
        delegate.put(providerId, apiKey)
    }

    override suspend fun remove(providerId: String) {
        delegate.remove(providerId)
    }

    private fun environmentKey(providerId: String): String? =
        variableNames[providerId]?.let(getenv)?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        /** Provider config id of the built-in OpenAI connection (`OpenAiDefaults.CONFIG_ID`). */
        const val OPENAI_PROVIDER_ID: String = "openai"

        const val OPENAI_VARIABLE: String = "REDRAFT_OPENAI_API_KEY"

        /** Provider config id of the built-in Claude connection (`AnthropicDefaults.CONFIG_ID`). */
        const val ANTHROPIC_PROVIDER_ID: String = "anthropic"

        const val ANTHROPIC_VARIABLE: String = "REDRAFT_ANTHROPIC_API_KEY"

        /** Environment variable per provider id. */
        val VARIABLES: Map<String, String> = mapOf(
            OPENAI_PROVIDER_ID to OPENAI_VARIABLE,
            ANTHROPIC_PROVIDER_ID to ANTHROPIC_VARIABLE,
        )
    }
}
