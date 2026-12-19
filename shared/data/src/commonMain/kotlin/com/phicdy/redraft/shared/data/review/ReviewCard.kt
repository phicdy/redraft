package com.phicdy.redraft.shared.data.review

import com.phicdy.redraft.shared.model.ErrorCategory
import com.phicdy.redraft.shared.model.TranslationResult
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/** A flashcard made from a translation's expression or grammar point. */
data class ReviewCard(
    val id: String,
    val entryId: String,
    val content: Content,
    val schedule: ReviewSchedule,
) {
    sealed interface Content {
        val example: String

        data class Expression(
            val expression: String,
            val meaning: String,
            val type: TranslationResult.ExpressionType,
            override val example: String,
        ) : Content

        data class GrammarPoint(
            val title: String,
            val explanation: String,
            val category: ErrorCategory,
            override val example: String,
        ) : Content
    }
}

/** How well the user remembered a card. */
enum class ReviewGrade {
    /** Forgotten: shown again soon. */
    Again,

    /** Remembered. */
    Good,

    /** Remembered without effort: the next interval grows faster. */
    Easy,
}

interface ReviewRepository {
    /** Makes cards from translations saved since the last import. Existing cards keep their schedule. */
    suspend fun importNewCards()

    /** Cards due at [now], most overdue first. */
    suspend fun dueCards(now: Instant, limit: Int): List<ReviewCard>

    /** When the next card becomes due after [now], or null when there is none. */
    suspend fun nextDueAfter(now: Instant): Instant?

    /** Number of cards due at [now], re-emitted on change. */
    fun observeDueCount(now: Instant): Flow<Int>

    /** Number of cards, due or not. */
    suspend fun countCards(): Int

    /** Records a review of [cardId] at [now] and schedules it again. Returns the new schedule, or null if the card is gone. */
    suspend fun record(cardId: String, grade: ReviewGrade, now: Instant): ReviewSchedule?
}
