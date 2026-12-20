package com.phicdy.redraft.shared.data.review

import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Spaced repetition state of a card, scheduled with a simplified SM-2: a remembered card's
 * interval grows by its ease factor, a forgotten one starts over and gets a little harder.
 */
data class ReviewSchedule(
    val dueAt: Instant,
    val intervalDays: Int,
    /** Ease factor × 1000. */
    val easePermille: Int,
    val repetitions: Int,
    val lapses: Int,
) {
    /** The schedule after a review with [grade] at [now]. */
    fun next(grade: ReviewGrade, now: Instant): ReviewSchedule = when (grade) {
        ReviewGrade.Again -> copy(
            dueAt = now + RELEARN_DELAY,
            intervalDays = 0,
            easePermille = (easePermille - AGAIN_EASE_PENALTY).coerceAtLeast(MIN_EASE),
            repetitions = 0,
            lapses = lapses + 1,
        )

        ReviewGrade.Good -> {
            val count = repetitions + 1
            val interval = when (count) {
                1 -> 1
                2 -> 3
                else -> grow(easePermille / 1000.0)
            }
            copy(dueAt = now + interval.days, intervalDays = interval, repetitions = count)
        }

        ReviewGrade.Easy -> {
            val count = repetitions + 1
            val ease = easePermille + EASY_EASE_BONUS
            val interval = when (count) {
                1 -> 3
                2 -> 6
                else -> grow(ease / 1000.0 * EASY_INTERVAL_FACTOR)
            }
            copy(dueAt = now + interval.days, intervalDays = interval, easePermille = ease, repetitions = count)
        }
    }

    /** At least one day longer than now, and never more than a year. */
    private fun grow(factor: Double): Int =
        (intervalDays * factor).roundToInt().coerceAtLeast(intervalDays + 1).coerceAtMost(MAX_INTERVAL_DAYS)

    companion object {
        const val INITIAL_EASE: Int = 2500
        private const val MIN_EASE: Int = 1300
        private const val AGAIN_EASE_PENALTY: Int = 200
        private const val EASY_EASE_BONUS: Int = 150
        private const val EASY_INTERVAL_FACTOR: Double = 1.3
        private const val MAX_INTERVAL_DAYS: Int = 365
        private val RELEARN_DELAY = 10.minutes

        /** A new card, due right away. */
        fun new(now: Instant): ReviewSchedule = ReviewSchedule(
            dueAt = now,
            intervalDays = 0,
            easePermille = INITIAL_EASE,
            repetitions = 0,
            lapses = 0,
        )
    }
}
