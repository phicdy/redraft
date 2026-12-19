package com.phicdy.redraft.shared.data.report

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.coroutines.cancellation.CancellationException

/** Report preferences. */
interface ReportSettingsRepository {
    /** Whether last week's report is created automatically. On until the user turns it off. */
    val autoGenerate: Flow<Boolean>

    suspend fun setAutoGenerate(enabled: Boolean)
}

/** Stores [ReportSettingsRepository] values in the shared settings DataStore. */
class DataStoreReportSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : ReportSettingsRepository {
    override val autoGenerate: Flow<Boolean> = dataStore.data
        .catch { e ->
            if (e is CancellationException) throw e
            emit(emptyPreferences())
        }
        .map { preferences -> preferences[AUTO_GENERATE] ?: true }
        .distinctUntilChanged()

    override suspend fun setAutoGenerate(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[AUTO_GENERATE] = enabled }
    }

    private companion object {
        val AUTO_GENERATE: Preferences.Key<Boolean> = booleanPreferencesKey("auto_weekly_report")
    }
}
