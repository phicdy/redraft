package com.phicdy.redraft.shared.data.report

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataStoreReportSettingsRepositoryTest {
    private val dir: File = Files.createTempDirectory("report-settings").toFile()

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun autoGenerateIsOnUntilTurnedOff(): TestResult = runTest {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { File(dir, "settings.preferences_pb") },
        )
        val repository = DataStoreReportSettingsRepository(dataStore)

        assertTrue(repository.autoGenerate.first())
        repository.setAutoGenerate(false)
        assertFalse(repository.autoGenerate.first())
        job.cancelAndJoin()
    }
}
