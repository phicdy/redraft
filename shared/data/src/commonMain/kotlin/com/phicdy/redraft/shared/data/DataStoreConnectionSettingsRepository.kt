package com.phicdy.redraft.shared.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.coroutines.cancellation.CancellationException

/**
 * Stores [ConnectionSettings] in a Preferences DataStore: the selected provider id, and a base URL
 * and model per provider (`<id>.base_url`, `<id>.model`) so switching providers keeps each one's values.
 *
 * Settings saved before provider selection existed (`base_url`, `model`) belong to
 * [LEGACY_PROVIDER_ID]; they are read as a fallback and moved to the new keys on the next save.
 */
class DataStoreConnectionSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : ConnectionSettingsRepository {
    private val preferences: Flow<Preferences> = dataStore.data.catch { e ->
        // An unreadable file (I/O error) falls back to the defaults instead of breaking every request.
        // Corrupted content is handled by the DataStore's corruption handler. Saving still reports errors.
        if (e is CancellationException) throw e
        emit(emptyPreferences())
    }

    override val settings: Flow<ConnectionSettings> = preferences
        .map { preferences ->
            val selected = preferences[PROVIDER_ID]
            preferences.read(selected ?: LEGACY_PROVIDER_ID).copy(providerId = selected)
        }
        .distinctUntilChanged()

    override suspend fun settingsFor(providerId: String): ConnectionSettings =
        preferences.first().read(providerId).copy(providerId = providerId)

    override suspend fun save(settings: ConnectionSettings) {
        val id = settings.providerId ?: LEGACY_PROVIDER_ID
        dataStore.edit { preferences ->
            preferences.setOrRemove(PROVIDER_ID, settings.providerId)
            preferences.setOrRemove(baseUrlKey(id), settings.baseUrl)
            preferences.setOrRemove(modelKey(id), settings.model)
            if (id == LEGACY_PROVIDER_ID) {
                preferences.remove(LEGACY_BASE_URL)
                preferences.remove(LEGACY_MODEL)
            }
        }
    }

    private fun Preferences.read(providerId: String): ConnectionSettings {
        val isLegacy = providerId == LEGACY_PROVIDER_ID
        return ConnectionSettings(
            baseUrl = this[baseUrlKey(providerId)] ?: this[LEGACY_BASE_URL].takeIf { isLegacy },
            model = this[modelKey(providerId)] ?: this[LEGACY_MODEL].takeIf { isLegacy },
        )
    }

    private fun MutablePreferences.setOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else set(key, value)
    }

    companion object {
        /** The OpenAI provider id (`OpenAiDefaults.CONFIG_ID`), owner of the settings saved before selection. */
        const val LEGACY_PROVIDER_ID: String = "openai"

        private val PROVIDER_ID: Preferences.Key<String> = stringPreferencesKey("provider_id")
        private val LEGACY_BASE_URL: Preferences.Key<String> = stringPreferencesKey("base_url")
        private val LEGACY_MODEL: Preferences.Key<String> = stringPreferencesKey("model")

        private fun baseUrlKey(providerId: String): Preferences.Key<String> = stringPreferencesKey("$providerId.base_url")

        private fun modelKey(providerId: String): Preferences.Key<String> = stringPreferencesKey("$providerId.model")
    }
}
