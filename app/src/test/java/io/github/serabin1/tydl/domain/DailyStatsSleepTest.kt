package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyStatsSleepTest {
    private val base = DailyStats.forDate(DayKey.parse("2026-11-25"))

    @Test
    fun `sleepDurationMs returns null when sleep start is missing`() {
        val stats = base.copy(wakeTime = 2_000_000L)

        assertNull(stats.sleepDurationMs())
        assertNull(stats.sleepDurationHours())
    }

    @Test
    fun `sleepDurationMs returns null when wake time is missing`() {
        val stats = base.copy(sleepStart = 1_000_000L)

        assertNull(stats.sleepDurationMs())
        assertNull(stats.sleepDurationHours())
    }

    @Test
    fun `a wake time before the sleep start yields no duration`() {
        val stats = base.withSleep(2_000_000L, 1_000_000L)

        assertNull(stats.sleepDurationMs())
        assertNull(stats.sleepDurationHours())
    }

    @Test
    fun `sleepDurationMs computes duration`() {
        val start = 1_000_000L
        val wake = start + 8 * 60 * 60 * 1000L
        val stats = base.withSleep(start, wake)

        assertEquals(8 * 60 * 60 * 1000L, stats.sleepDurationMs())
        assertEquals(8.0, stats.sleepDurationHours()!!, 0.001)
    }
}
