package com.phicdy.redraft.shared.data.review

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class ReviewScheduleTest {
    private val now = Instant.parse("2026-12-19T00:00:00Z")
    private val new = ReviewSchedule.new(now)

    @Test
    fun goodGrowsTheInterval() {
        val first = new.next(ReviewGrade.Good, now)
        val second = first.next(ReviewGrade.Good, now)
        val third = second.next(ReviewGrade.Good, now)

        assertEquals(listOf(1, 3, 8), listOf(first, second, third).map { it.intervalDays })
        assertEquals(now + 8.days, third.dueAt)
        assertEquals(3, third.repetitions)
        assertEquals(ReviewSchedule.INITIAL_EASE, third.easePermille)
    }

    @Test
    fun easyGrowsFasterAndRaisesTheEase() {
        val first = new.next(ReviewGrade.Easy, now)
        val second = first.next(ReviewGrade.Easy, now)

        assertEquals(3, first.intervalDays)
        assertEquals(6, second.intervalDays)
        assertEquals(2800, second.easePermille)
        // 6 × 2.95 × 1.3 = 23.0
        assertEquals(23, second.next(ReviewGrade.Easy, now).intervalDays)
    }

    @Test
    fun againStartsOverSoonAndLowersTheEaseWithAFloor() {
        val learned = new.next(ReviewGrade.Good, now).next(ReviewGrade.Good, now)

        val forgotten = learned.next(ReviewGrade.Again, now)

        assertEquals(now + 10.minutes, forgotten.dueAt)
        assertEquals(0, forgotten.intervalDays)
        assertEquals(0, forgotten.repetitions)
        assertEquals(1, forgotten.lapses)
        assertEquals(2300, forgotten.easePermille)
        val floor = (1..10).fold(forgotten) { schedule, _ -> schedule.next(ReviewGrade.Again, now) }
        assertEquals(1300, floor.easePermille)
    }

    @Test
    fun intervalIsCappedAtAYear() {
        val long = new.copy(intervalDays = 300, repetitions = 5)

        assertEquals(365, long.next(ReviewGrade.Good, now).intervalDays)
    }
}
