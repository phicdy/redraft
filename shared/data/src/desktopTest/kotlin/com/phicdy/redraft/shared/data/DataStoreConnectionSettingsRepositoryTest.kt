package com.phicdy.redraft.shared.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DataStoreConnectionSettingsRepositoryTest {
    private val directory: File = Files.createTempDirectory("redraft-settings-test").toFile()
    private val file = File(directory, "connection_settings.preferences_pb")

    @AfterTest
    fun tearDown() {
        directory.deleteRecursively()
    }

    /** Each test cancels the scope before reopening, because one file may have only one active DataStore. */
    private fun openDataStore(): Pair<DataStore<Preferences>, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        return dataStore to job
    }

    @Test
    fun emptyStoreHasNoOverrides(): TestResult = runTest {
        val (dataStore, job) = openDataStore()
        val repository = DataStoreConnectionSettingsRepository(dataStore)

        assertEquals(ConnectionSettings(baseUrl = null, model = null), repository.settings.first())
        job.cancelAndJoin()
    }

    @Test
    fun savedSettingsSurviveReopening(): TestResult = runTest {
        val saved = ConnectionSettings(baseUrl = "https://proxy.example.com/openai/v1", model = "test-model")
        val (first, firstJob) = openDataStore()
        DataStoreConnectionSettingsRepository(first).save(saved)
        firstJob.cancelAndJoin()

        val (second, secondJob) = openDataStore()
        val reopened = DataStoreConnectionSettingsRepository(second)

        assertEquals(saved, reopened.settings.first())
        secondJob.cancelAndJoin()
    }

    @Test
    fun nullFieldsClearPreviousValues(): TestResult = runTest {
        val (dataStore, job) = openDataStore()
        val repository = DataStoreConnectionSettingsRepository(dataStore)
        repository.save(ConnectionSettings(baseUrl = "https://proxy.example.com/v1", model = "test-model"))

        repository.save(ConnectionSettings(baseUrl = null, model = "other-model"))

        assertEquals(ConnectionSettings(baseUrl = null, model = "other-model"), repository.settings.first())
        job.cancelAndJoin()
    }

    @Test
    fun eachProviderKeepsItsOwnSettings(): TestResult = runTest {
        val (dataStore, job) = openDataStore()
        val repository = DataStoreConnectionSettingsRepository(dataStore)
        val openAi = ConnectionSettings(providerId = "openai", baseUrl = "https://proxy.example.com/v1", model = "gpt")
        val claude = ConnectionSettings(providerId = "anthropic", baseUrl = null, model = "claude")

        repository.save(openAi)
        repository.save(claude)

        assertEquals(claude, repository.settings.first())
        assertEquals(openAi, repository.settingsFor("openai"))
        assertEquals(ConnectionSettings(providerId = "other"), repository.settingsFor("other"))
        job.cancelAndJoin()
    }

    @Test
    fun legacySettingsBelongToOpenAiAndMoveOnSave(): TestResult = runTest {
        val (dataStore, job) = openDataStore()
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("base_url")] = "https://legacy.example.com/v1"
            preferences[stringPreferencesKey("model")] = "legacy-model"
        }
        val repository = DataStoreConnectionSettingsRepository(dataStore)

        assertEquals(
            ConnectionSettings(baseUrl = "https://legacy.example.com/v1", model = "legacy-model"),
            repository.settings.first(),
        )
        assertEquals(ConnectionSettings(providerId = "anthropic"), repository.settingsFor("anthropic"))

        repository.save(ConnectionSettings(providerId = "openai", baseUrl = null, model = "new-model"))

        assertEquals(ConnectionSettings(providerId = "openai", model = "new-model"), repository.settings.first())
        val stored = dataStore.data.first()
        assertNull(stored[stringPreferencesKey("base_url")])
        assertNull(stored[stringPreferencesKey("model")])
        job.cancelAndJoin()
    }
}
