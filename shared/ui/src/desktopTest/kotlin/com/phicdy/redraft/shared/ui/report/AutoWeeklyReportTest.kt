package com.phicdy.redraft.shared.ui.report

import com.phicdy.redraft.shared.llm.LlmError
import com.phicdy.redraft.shared.ui.history.FakeHistoryRepository
import com.phicdy.redraft.shared.ui.main.FakeLlmClient
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoWeeklyReportTest {
    private val history = FakeHistoryRepository()
    private val reports = FakeWeeklyReportRepository()
    private val llm = FakeLlmClient()
    private val settings = FakeReportSettings()
    private val auto = AutoWeeklyReport(generator(history, reports, llm), reports, settings)

    @Test
    fun createsLastWeeksReportOnce(): TestResult = runTest {
        history.aggregations[LAST_WEEK.startInstant(TOKYO)] = aggregation(translate = 1, proofread = 2)

        val report = auto.runIfDue()

        assertEquals(LAST_WEEK, report?.week)
        assertNull(auto.runIfDue(), "The week already has a report")
        assertEquals(1, llm.requests.size)
    }

    @Test
    fun skipsAWeekThatAlreadyHasAReport(): TestResult = runTest {
        history.aggregations[LAST_WEEK.startInstant(TOKYO)] = aggregation(translate = 1, proofread = 0)
        generator(history, reports, llm).generate(ReportTarget.LastWeek)
        llm.requests.clear()

        assertNull(AutoWeeklyReport(generator(history, reports, llm), reports, settings).runIfDue())
        assertEquals(0, llm.requests.size)
    }

    @Test
    fun doesNothingWhenTurnedOffOrTheWeekIsEmpty(): TestResult = runTest {
        settings.state.value = false
        history.aggregations[LAST_WEEK.startInstant(TOKYO)] = aggregation(translate = 1, proofread = 0)
        assertNull(auto.runIfDue())

        settings.state.value = true
        history.aggregations.clear()
        assertNull(auto.runIfDue())
        assertEquals(0, llm.requests.size)
    }

    @Test
    fun llmFailureIsSwallowedAndNotRetriedInTheSameProcess(): TestResult = runTest {
        history.aggregations[LAST_WEEK.startInstant(TOKYO)] = aggregation(translate = 1, proofread = 0)
        llm.llmError = LlmError.Timeout

        assertNull(auto.runIfDue())
        llm.llmError = null
        assertNull(auto.runIfDue())

        assertEquals(0, reports.reports.value.size)
    }

    @Test
    fun notificationNamesTheWeek(): TestResult = runTest {
        history.aggregations[LAST_WEEK.startInstant(TOKYO)] = aggregation(translate = 1, proofread = 0)

        val notification = auto.runIfDueForNotification()

        assertEquals("週次レポートを作成しました", notification?.title)
        assertEquals(true, notification?.message?.startsWith("11/16〜11/22"))
    }
}
