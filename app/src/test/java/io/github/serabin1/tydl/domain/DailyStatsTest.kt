package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyStatsTest {
    @Test
    fun `fresh stats are empty`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))

        assertEquals(DayKey.parse("2026-11-25"), stats.date)
        assertEquals(0, stats.checkedTasks)
        assertEquals(0, stats.allSessions)
        assertEquals(0, stats.focusMinutes)
        assertEquals(0, stats.leisureSessionMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
        assertEquals(0, stats.leisureEarnedMinutes)
        assertEquals(0, stats.extensionsCount)
        assertEquals(0, stats.extensionsMinutes)
        assertEquals(0, stats.unlocks)
        assertNull(stats.sleepStart)
        assertNull(stats.wakeTime)
    }

    @Test
    fun `withSessionStarted increments sessions and total minutes`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSessionStarted(5)
                .withSessionStarted(10)

        assertEquals(2, stats.allSessions)
        assertEquals(15, stats.focusMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
    }

    @Test
    fun `withSessionStarted with a rate also credits leisure points`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSessionStarted(45, leisureRatePercent = 27)
                .withSessionStarted(10, leisureRatePercent = 50)

        assertEquals(2, stats.allSessions)
        assertEquals(55, stats.focusMinutes)
        assertEquals(45 * 27 + 10 * 50, stats.leisureEarnedPoints)
        assertEquals(17, stats.leisureEarnedMinutes)
    }

    @Test
    fun `withExtensionAdded increments extensions`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withExtensionAdded(5)
                .withExtensionAdded(10)

        assertEquals(2, stats.extensionsCount)
        assertEquals(15, stats.extensionsMinutes)
    }

    @Test
    fun `withTaskDone increments tasks done`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withTaskDone()
                .withTaskDone()
                .withTaskDone()

        assertEquals(3, stats.checkedTasks)
    }

    @Test
    fun `withUnlock increments unlocks`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withUnlock()
                .withUnlock()

        assertEquals(2, stats.unlocks)
    }

    @Test
    fun `withSleep sets sleep start and wake time`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSleep(sleepStart = 1_000_000L, wakeTime = 1_000_000L + 8 * Session.MINUTE_MS * 60)

        assertEquals(1_000_000L, stats.sleepStart)
        assertEquals(1_000_000L + 8 * Session.MINUTE_MS * 60, stats.wakeTime)
    }

    @Test
    fun `withSleepCleared removes sleep`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withSleep(sleepStart = 1_000_000L, wakeTime = 2_000_000L)
                .withSleepCleared()

        assertNull(stats.sleepStart)
        assertNull(stats.wakeTime)
        assertEquals(DayKey.parse("2026-11-25"), stats.date) // date unchanged
        assertEquals(emptyMap<Int, Int>(), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `task done at hour increments the hour count`() {
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withTaskDoneAtHour(14)
                .withTaskDoneAtHour(14)
                .withTaskDoneAtHour(15)

        assertEquals(2, stats.taskDoneCountAtHour(14))
        assertEquals(1, stats.taskDoneCountAtHour(15))
        assertEquals(0, stats.taskDoneCountAtHour(16))
    }

    @Test
    fun `a wake time before the sleep start yields no duration`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25")).withSleep(2_000_000L, 1_000_000L)

        assertNull(stats.sleepDurationMs())
        assertNull(stats.sleepDurationHours())
    }

    @Test
    fun `partial sleep data yields no duration either way round`() {
        val base = DailyStats.forDate(DayKey.parse("2026-11-25"))

        assertNull(base.copy(sleepStart = 1_000_000L).sleepDurationMs())
        assertNull(base.copy(wakeTime = 2_000_000L).sleepDurationMs())
    }

    @Test
    fun `out-of-range check-off hours are stored as given`() {
        // Current behaviour: the hour is not validated here. The store only
        // ever passes wall-clock hours (0..23), so this is unreachable there.
        val stats =
            DailyStats
                .forDate(DayKey.parse("2026-11-25"))
                .withTaskDoneAtHour(24)
                .withTaskDoneAtHour(-1)

        assertEquals(1, stats.taskDoneCountAtHour(24))
        assertEquals(1, stats.taskDoneCountAtHour(-1))
    }
}
