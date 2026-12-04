package com.phicdy.redraft.shared.data

import kotlinx.coroutines.flow.Flow

/**
 * The non-secret, user-editable part of a provider connection.
 *
 * [providerId] is the provider used for the whole app; [baseUrl] and [model] belong to that provider.
 * A null field means "not set by the user"; the LLM layer's defaults apply then.
 * The data layer does not know those defaults because it must not depend on `shared/llm`.
 */
data class ConnectionSettings(
    val providerId: String? = null,
    val baseUrl: String? = null,
    val model: String? = null,
)

interface ConnectionSettingsRepository {
    /** The selected provider with its settings, re-emitted whenever they change. */
    val settings: Flow<ConnectionSettings>

    /** The settings stored for [providerId], whether or not it is selected. Each provider keeps its own. */
    suspend fun settingsFor(providerId: String): ConnectionSettings

    /** Selects [ConnectionSettings.providerId] (null selects the default) and stores its base URL and model. */
    suspend fun save(settings: ConnectionSettings)
}
