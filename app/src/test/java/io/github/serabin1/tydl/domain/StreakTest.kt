package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {

    private fun day(date: String, tasksDone: Int) =
        DailyStats.forDate(DayKey.parse(date)).copy(tasksDone = tasksDone)

    @Test
    fun `streak counts consecutive days at or above threshold`() {
        val days = listOf(
            day("2026-11-20", 0),
            day("2026-11-21", 2),
            day("2026-11-22", 1),
            day("2026-11-23", 3),
        )

        // Walking back from today: 23 -> 3 tasks, 22 -> 1 task, 21 -> 2 tasks; the 20th broke the run.
        assertEquals(3, Streak.compute(days, threshold = 1))
    }

    @Test
    fun `streak breaks at the first day below threshold`() {
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 0),
            day("2026-11-22", 1),
        )

        // Today still has its task, so the streak is 1; it broke yesterday.
        assertEquals(1, Streak.compute(days, threshold = 1))
    }

    @Test
    fun `streak resets when today is below threshold`() {
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 1),
            day("2026-11-22", 0),
        )

        assertEquals(0, Streak.compute(days, threshold = 1))
    }

    @Test
    fun `streak counts every day at or above a higher threshold`() {
        val days = listOf(
            day("2026-11-20", 2),
            day("2026-11-21", 3),
            day("2026-11-22", 2),
        )

        assertEquals(3, Streak.compute(days, threshold = 2))
    }
}
