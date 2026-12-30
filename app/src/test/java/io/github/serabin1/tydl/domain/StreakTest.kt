package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {
    private fun day(
        date: String,
        checkedTasks: Int,
    ) = DailyStats.forDate(DayKey.parse(date)).copy(checkedTasks = checkedTasks)

    @Test
    fun `empty history is zero`() {
        assertEquals(0, Streak.compute(emptyList(), threshold = 5))
    }

    @Test
    fun `single day meeting threshold counts as one`() {
        val days = listOf(day("2026-11-23", 5))
        assertEquals(1, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `single day below threshold is zero`() {
        val days = listOf(day("2026-11-23", 4))
        assertEquals(0, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `consecutive days at or above threshold ending today count`() {
        val days =
            listOf(
                day("2026-11-20", 5),
                day("2026-11-21", 6),
                day("2026-11-22", 5),
                day("2026-11-23", 7),
            )
        assertEquals(4, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `a day below threshold breaks the run`() {
        val days =
            listOf(
                day("2026-11-20", 5),
                day("2026-11-21", 4),
                day("2026-11-22", 5),
                day("2026-11-23", 5),
            )
        assertEquals(2, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `today below threshold keeps the run through yesterday`() {
        val days =
            listOf(
                day("2026-11-20", 5),
                day("2026-11-21", 5),
                day("2026-11-22", 5),
                day("2026-11-23", 4),
            )
        assertEquals(3, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `today qualifying after yesterday missed starts a new streak at one`() {
        val days =
            listOf(
                day("2026-11-20", 5),
                day("2026-11-21", 5),
                day("2026-11-22", 4),
                day("2026-11-23", 5),
            )
        assertEquals(1, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `today and yesterday both below threshold is zero`() {
        val days =
            listOf(
                day("2026-11-20", 5),
                day("2026-11-21", 5),
                day("2026-11-22", 4),
                day("2026-11-23", 3),
            )
        assertEquals(0, Streak.compute(days, threshold = 5))
    }

    @Test
    fun `an all-zero history has no streak`() {
        val days =
            listOf(
                day("2026-11-20", 0),
                day("2026-11-21", 0),
                day("2026-11-22", 0),
                day("2026-11-23", 0),
            )
        assertEquals(0, Streak.compute(days, threshold = 1))
    }

    @Test
    fun `lowering threshold resets the streak to zero on the same day`() {
        val days =
            listOf(
                day("2026-11-20", 10),
                day("2026-11-21", 10),
                day("2026-11-22", 10),
                day("2026-11-23", 8),
            )
        val reset =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 10,
                newThreshold = 5,
            )

        assertEquals(0, Streak.compute(days, threshold = 5, baseline = reset))
    }

    @Test
    fun `lowering threshold starts counting from tomorrow`() {
        val before =
            listOf(
                day("2026-11-20", 10),
                day("2026-11-21", 10),
                day("2026-11-22", 10),
                day("2026-11-23", 8),
            )
        val reset =
            Streak.baselineAfterThresholdChange(
                days = before,
                oldThreshold = 10,
                newThreshold = 5,
            )
        val after = before + day("2026-11-24", 5)

        assertEquals(1, Streak.compute(after, threshold = 5, baseline = reset))
    }

    @Test
    fun `lowering threshold stays at zero on a later day that misses it`() {
        val before =
            listOf(
                day("2026-11-20", 10),
                day("2026-11-21", 10),
                day("2026-11-22", 10),
                day("2026-11-23", 8),
            )
        val reset =
            Streak.baselineAfterThresholdChange(
                days = before,
                oldThreshold = 10,
                newThreshold = 5,
            )
        val after = before + day("2026-11-24", 4)

        assertEquals(0, Streak.compute(after, threshold = 5, baseline = reset))
    }

    @Test
    fun `raising threshold keeps the streak earned under the previous threshold`() {
        val days =
            listOf(
                day("2026-11-20", 3),
                day("2026-11-21", 4),
                day("2026-11-22", 3),
                day("2026-11-23", 2),
            )
        val baseline =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 3,
                newThreshold = 5,
            )

        assertEquals(3, Streak.compute(days, threshold = 5, baseline = baseline))
    }

    @Test
    fun `raising threshold lets today extend the preserved streak when it meets the new threshold`() {
        val days =
            listOf(
                day("2026-11-20", 3),
                day("2026-11-21", 4),
                day("2026-11-22", 3),
                day("2026-11-23", 5),
            )
        val baseline =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 3,
                newThreshold = 5,
            )

        assertEquals(4, Streak.compute(days, threshold = 5, baseline = baseline))
    }

    @Test
    fun `raising threshold carries no streak when yesterday missed the old threshold`() {
        val days =
            listOf(
                day("2026-11-20", 3),
                day("2026-11-21", 4),
                day("2026-11-22", 2),
                day("2026-11-23", 4),
            )
        val baseline =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 3,
                newThreshold = 5,
            )

        assertEquals(0, Streak.compute(days, threshold = 5, baseline = baseline))
    }

    @Test
    fun `raising threshold preserves the streak through later qualifying days`() {
        val days =
            listOf(
                day("2026-11-20", 3),
                day("2026-11-21", 4),
                day("2026-11-22", 3),
                day("2026-11-23", 5),
            )
        val baseline =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 3,
                newThreshold = 5,
            )
        val nextDay = days + day("2026-11-24", 5)

        assertEquals(5, Streak.compute(nextDay, threshold = 5, baseline = baseline))
    }

    @Test
    fun `an unchanged threshold keeps the existing baseline`() {
        val days = listOf(day("2026-11-22", 5), day("2026-11-23", 4))
        val baseline = Streak.Baseline(through = DayKey.parse("2026-11-22"), count = 4)

        val unchanged =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = 5,
                newThreshold = 5,
                oldBaseline = baseline,
            )

        assertEquals(baseline, unchanged)
    }
}
