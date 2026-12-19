package com.phicdy.redraft.shared.data.review

import com.phicdy.redraft.shared.data.history.HistorySamples
import com.phicdy.redraft.shared.data.history.RoomHistoryRepository
import com.phicdy.redraft.shared.data.history.db.inMemoryHistoryDatabase
import com.phicdy.redraft.shared.model.ErrorCategory
import com.phicdy.redraft.shared.model.TranslationResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class RoomReviewRepositoryTest {
    private val database = inMemoryHistoryDatabase()
    private var now: Instant = Instant.parse("2026-12-14T00:00:00Z")
    private val clock = object : Clock {
        override fun now(): Instant = now
    }
    private val history = RoomHistoryRepository(database.historyDao(), deviceIdProvider = { "device" }, clock = clock)
    private val reviews = RoomReviewRepository(database.reviewCardDao(), deviceIdProvider = { "device" }, clock = clock)

    @AfterTest
    fun tearDown() {
        database.close()
    }

    private suspend fun saveTranslation(): String = history.save(
        input = "会議を金曜日に移動できますか？",
        context = HistorySamples.context,
        result = HistorySamples.translation,
        model = "m",
        usage = HistorySamples.usage,
    ).id

    @Test
    fun importsExpressionsAndGrammarPointsOnce(): TestResult = runTest {
        val entryId = saveTranslation()
        history.save("I look forward to see you.", HistorySamples.context, HistorySamples.proofread, "m", HistorySamples.usage)

        reviews.importNewCards()
        reviews.importNewCards()

        val cards = reviews.dueCards(now, limit = 10)
        assertEquals(3, cards.size)
        assertEquals(3, reviews.countCards())
        val expression = cards.single { it.id == "$entryId/expression/0" }.content
        assertEquals(
            ReviewCard.Content.Expression(
                expression = "move the meeting",
                meaning = "会議を移動する",
                type = TranslationResult.ExpressionType.Phrase,
                example = "Can we move the meeting to 3 p.m.?",
            ),
            expression,
        )
        val grammar = cards.single { it.id == "$entryId/grammar_point/1" }.content
        assertEquals(ErrorCategory.Preposition, (grammar as ReviewCard.Content.GrammarPoint).category)
    }

    @Test
    fun laterTranslationsAreImportedAndReviewedCardsKeepTheirSchedule(): TestResult = runTest {
        val first = saveTranslation()
        reviews.importNewCards()
        val reviewed = "$first/expression/0"
        reviews.record(reviewed, ReviewGrade.Good, now)

        now += 1.days / 2
        saveTranslation()
        reviews.importNewCards()

        assertEquals(6, reviews.countCards())
        assertEquals(5, reviews.dueCards(now, limit = 10).size)
        assertEquals(now - 1.days / 2 + 1.days, reviews.nextDueAfter(now))
    }

    @Test
    fun recordSchedulesTheCard(): TestResult = runTest {
        val entryId = saveTranslation()
        reviews.importNewCards()
        val id = "$entryId/grammar_point/0"

        val schedule = reviews.record(id, ReviewGrade.Good, now)

        assertEquals(now + 1.days, schedule?.dueAt)
        assertEquals(2, reviews.observeDueCount(now).first())
        assertEquals(3, reviews.observeDueCount(now + 1.days).first())
        assertNull(reviews.record("missing", ReviewGrade.Good, now))
    }

    @Test
    fun cardsOfDeletedEntriesAreHidden(): TestResult = runTest {
        val entryId = saveTranslation()
        reviews.importNewCards()

        history.delete(entryId)

        assertEquals(0, reviews.dueCards(now, limit = 10).size)
        assertEquals(0, reviews.countCards())
    }
}
