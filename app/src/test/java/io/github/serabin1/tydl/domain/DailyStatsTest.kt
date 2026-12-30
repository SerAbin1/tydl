package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyStatsTest {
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
}
