package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {

    private fun day(date: String, tasksDone: Int) =
        DailyStats.forDate(DayKey.parse(date)).copy(tasksDone = tasksDone)

    @Test
    fun streak_counts_consecutive_days_where_each_day_gte_preceding_day() {
        // day 1: 0, day 2: 2 (>=0), day 3: 1 (<2) -> streak = 2
        val days = listOf(
            day("2026-11-20", 0),
            day("2026-11-21", 2),
            day("2026-11-22", 1),
            day("2026-11-23", 3),
        )
        assertEquals(2, Streak.compute(days, threshold = 1))
    }

    @Test
    fun streak_breaks_at_first_day_below_preceding_day() {
        // day 1: 2, day 2: 0 (<2) -> streak = 1 (only the first day)
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 0),
            day("2026-11-22", 1),
        )
        assertEquals(1, Streak.compute(days, threshold = 1))
    }

    @Test
    fun streak_resets_when_day_is_below_preceding_day() {
        // day 1: 2, day 2: 1 (<2) -> streak = 1 (only the first day, since day 2 breaks)
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 1),
            day("2026-11-22", 0),
        )
        assertEquals(1, Streak.compute(days, threshold = 1))
    }

    @Test
    fun streak_counts_consecutive_days_at_or_above_higher_threshold_per_day() {
        // day 1: 2, day 2: 3 (>=2), day 3: 2 (<3) -> streak = 2
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 3),
            day("2026-11-22", 2),
        )
        assertEquals(2, Streak.compute(days, threshold = 2))
    }
}