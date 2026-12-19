package com.phicdy.redraft.shared.ui.report

import com.phicdy.redraft.shared.data.report.ReportSettingsRepository
import com.phicdy.redraft.shared.data.report.ReportWeek
import com.phicdy.redraft.shared.data.report.WeeklyReport
import com.phicdy.redraft.shared.data.report.WeeklyReportRepository
import com.phicdy.redraft.shared.llm.LlmException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Creates last week's report on its own once the week is over, so a report is waiting on Monday.
 * Platforms call [runIfDue] periodically (desktop: while the app runs; Android: a daily background
 * job) and notify the user when it returns a report.
 */
class AutoWeeklyReport(
    private val generator: WeeklyReportGenerator,
    private val reportRepository: WeeklyReportRepository,
    private val settings: ReportSettingsRepository,
) {
    private val mutex = Mutex()

    /** Weeks already tried in this process, so a failing provider is not called again every hour. */
    private val attemptedWeeks = mutableSetOf<ReportWeek>()

    /**
     * Generates the last completed week's report when automatic reports are on, the week has no
     * report yet and has history. Returns the new report, or null when nothing was created.
     * LLM failures are not thrown: the user did not ask for this report, and the next process
     * (or the button on the report screen) tries again.
     */
    suspend fun runIfDue(): WeeklyReport? = mutex.withLock {
        if (!settings.autoGenerate.first()) return@withLock null
        val week = generator.weekFor(ReportTarget.LastWeek)
        if (week in attemptedWeeks) return@withLock null
        if (reportRepository.observeReports().first().any { it.week == week }) return@withLock null
        attemptedWeeks += week
        try {
            when (val result = generator.generate(ReportTarget.LastWeek)) {
                is GenerationResult.Generated -> result.report
                is GenerationResult.NoEntries -> null
            }
        } catch (e: LlmException) {
            null
        }
    }
}
