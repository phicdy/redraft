package com.phicdy.redraft.shared.ui.report

import com.phicdy.redraft.shared.data.report.ReportSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeReportSettings : ReportSettingsRepository {
    val state = MutableStateFlow(true)
    var failWrite = false
    override val autoGenerate: Flow<Boolean> = state

    override suspend fun setAutoGenerate(enabled: Boolean) {
        if (failWrite) throw IllegalStateException("disk full")
        state.value = enabled
    }
}
