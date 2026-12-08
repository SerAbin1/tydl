package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {

    private fun day(date: String, tasksDone: Int) =
        DailyStats.forDate(DayKey.parse(date)).copy(tasksDone = tasksDone)

    // Today (last day) is never counted; streak runs backward from the day before today.
    @Test
    fun streak_counts_days_before_today_today_excluded_when_below() {
        // day 1: 7, day 2: 2, day 3: 7, day 4: 4 (today, excluded) -> streak = 2 (days 2 and 3)
        val days = listOf(
            day("2026-11-20", 7),
            day("2026-11-21", 2),
            day("2026-11-22", 7),
            day("2026-11-23", 4),
        )
        assertEquals(2, Streak.compute(days))
    }

    @Test
    fun streak_breaks_when_a_day_has_fewer_tasks_than_the_next() {
        // day 1: 5, day 2: 3, day 3: 4 (today inclulded) -> 3->4 non-decreasing = 2, but 5->3 breaks
        val days = listOf(
            day("2026-11-20", 5),
            day("2026-11-21", 3),
            day("2026-11-22", 4),
        )
        assertEquals(2, Streak.compute(days))
    }

    @Test
    fun streak_counts_non_decreasing_run_ending_before_today() {
        // day 1: 1, day 2: 2, day 3: 3, day 4: 4 (today included) -> 1,2,3,4 non-decreasing = 4
        val days = listOf(
            day("2026-11-20", 1),
            day("2026-11-21", 2),
            day("2026-11-22", 3),
            day("2026-11-23", 4),
        )
        assertEquals(4, Streak.compute(days))
    }

    @Test
    fun streak_counts_zero_as_valid_day_not_a_break() {
        // day 1: 2, day 2: 0 (day before today), day 3: 1 (today included) -> 0 counts, 2 > 0 breaks -> streak = 2
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 0),
            day("2026-11-22", 1),
        )
        assertEquals(2, Streak.compute(days))
    }

    @Test
    fun streak_continues_when_yesterday_and_today_both_zero() {
        // day 1: 3, day 2: 0 (day before today), day 3: 0 (today included) -> 0 counts, 3 > 0 breaks -> streak = 2
        val days = listOf(
            day("2026-11-20", 3),
            day("2026-11-21", 0),
            day("2026-11-22", 0),
        )
        assertEquals(2, Streak.compute(days))
    }

    @Test
    fun streak_is_zero_with_only_today() {
        val days = listOf(day("2026-11-20", 5))
        assertEquals(0, Streak.compute(days))
    }

    @Test
    fun streak_is_zero_when_empty() {
        assertEquals(0, Streak.compute(emptyList()))
    }

    @Test
    fun streak_updates_live_when_today_meets_condition() {
        // 6th: 4, 7th: 10, 8th (today): 10 -> streak 3 (today extends the run live)
        val days = listOf(
            day("2026-11-06", 4),
            day("2026-11-07", 10),
            day("2026-11-08", 10),
        )
        assertEquals(3, Streak.compute(days))
    }

    @Test
    fun streak_does_not_count_today_when_below_yesterday() {
        // 6th: 4, 7th: 10, 8th (today): 5 -> streak stays 2
        val days = listOf(
            day("2026-11-06", 4),
            day("2026-11-07", 10),
            day("2026-11-08", 5),
        )
        assertEquals(2, Streak.compute(days))
    }
}
