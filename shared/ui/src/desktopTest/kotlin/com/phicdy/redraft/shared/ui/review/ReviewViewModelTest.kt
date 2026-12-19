package com.phicdy.redraft.shared.ui.review

import com.phicdy.redraft.shared.data.review.ReviewCard
import com.phicdy.redraft.shared.data.review.ReviewGrade
import com.phicdy.redraft.shared.data.review.ReviewRepository
import com.phicdy.redraft.shared.data.review.ReviewSchedule
import com.phicdy.redraft.shared.model.ErrorCategory
import com.phicdy.redraft.shared.model.TranslationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private val testExpressionCard: ReviewCard = ReviewCard(
    id = "entry-1/expression/0",
    entryId = "entry-1",
    content = ReviewCard.Content.Expression(
        expression = "move the meeting",
        meaning = "会議の日時を変更する",
        type = TranslationResult.ExpressionType.Phrase,
        example = "Could we move the meeting to Friday?",
    ),
    schedule = ReviewSchedule.new(Instant.parse("2026-12-19T00:00:00Z")),
)

private val testGrammarCard: ReviewCard = ReviewCard(
    id = "entry-1/grammar_point/0",
    entryId = "entry-1",
    content = ReviewCard.Content.GrammarPoint(
        title = "曜日の前置詞",
        explanation = "曜日の前には on を使います。",
        category = ErrorCategory.Preposition,
        example = "on Friday",
    ),
    schedule = ReviewSchedule.new(Instant.parse("2026-12-19T00:00:00Z")),
)

class ReviewViewModelTest {
    private val dispatcher: TestDispatcher = StandardTestDispatcher()
    private val now = Instant.parse("2026-12-19T00:00:00Z")
    private val repository = FakeReviewRepository()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(): ReviewViewModel = ReviewViewModel(
        repository = repository,
        clock = object : Clock {
            override fun now(): Instant = now
        },
    )

    @Test
    fun sessionImportsThenShowsFrontThenAnswer(): TestResult = runTest(dispatcher) {
        repository.due = mutableListOf(testExpressionCard, testGrammarCard)
        val viewModel = viewModel()

        viewModel.start()
        advanceUntilIdle()

        assertTrue(repository.imported)
        val front = assertIs<ReviewPhase.Reviewing>(viewModel.uiState.value.phase)
        assertEquals(testExpressionCard, front.card)
        assertEquals(2, front.remaining)

        viewModel.onGrade(ReviewGrade.Good)
        advanceUntilIdle()
        assertEquals(emptyList(), repository.recorded, "Grading needs the answer shown first")

        viewModel.onShowAnswer()
        assertTrue((viewModel.uiState.value.phase as ReviewPhase.Reviewing).isAnswerShown)
    }

    @Test
    fun gradingRecordsAndMovesOnUntilFinished(): TestResult = runTest(dispatcher) {
        repository.due = mutableListOf(testExpressionCard, testGrammarCard)
        repository.nextDue = now + 1.days
        val viewModel = viewModel()
        viewModel.start()
        advanceUntilIdle()

        viewModel.onShowAnswer()
        viewModel.onGrade(ReviewGrade.Good)
        advanceUntilIdle()
        val second = assertIs<ReviewPhase.Reviewing>(viewModel.uiState.value.phase)
        assertEquals(testGrammarCard, second.card)
        assertEquals(1, second.remaining)

        viewModel.onShowAnswer()
        viewModel.onGrade(ReviewGrade.Again)
        advanceUntilIdle()

        assertEquals(
            listOf(testExpressionCard.id to ReviewGrade.Good, testGrammarCard.id to ReviewGrade.Again),
            repository.recorded,
        )
        assertEquals(ReviewPhase.Finished(nextDueAt = now + 1.days, totalCards = 2), viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.reviewedCount)
    }

    @Test
    fun nothingDueShowsFinishedAndFailureCanBeRetried(): TestResult = runTest(dispatcher) {
        repository.failImport = true
        val viewModel = viewModel()
        viewModel.start()
        advanceUntilIdle()
        assertEquals(ReviewPhase.Failed, viewModel.uiState.value.phase)

        repository.failImport = false
        viewModel.start()
        advanceUntilIdle()

        assertEquals(ReviewPhase.Finished(nextDueAt = null, totalCards = 0), viewModel.uiState.value.phase)
    }

    private inner class FakeReviewRepository : ReviewRepository {
        var due = mutableListOf<ReviewCard>()
        var nextDue: Instant? = null
        var imported = false
        var failImport = false
        val recorded = mutableListOf<Pair<String, ReviewGrade>>()
        private var total = 0

        override suspend fun importNewCards() {
            if (failImport) throw IllegalStateException("disk")
            imported = true
            total = due.size
        }

        override suspend fun dueCards(now: Instant, limit: Int): List<ReviewCard> = due.toList()

        override suspend fun nextDueAfter(now: Instant): Instant? = nextDue

        override fun observeDueCount(now: Instant): Flow<Int> = flowOf(due.size)

        override suspend fun countCards(): Int = total

        override suspend fun record(cardId: String, grade: ReviewGrade, now: Instant): ReviewSchedule? {
            recorded += cardId to grade
            due.removeAll { it.id == cardId }
            return ReviewSchedule.new(now).next(grade, now)
        }
    }
}
