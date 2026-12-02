package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyStatsSleepTest {

    @Test
    fun `sleepDurationMs returns null when no sleep`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
        assertNull(stats.sleepDurationMs())
        assertNull(stats.sleepDurationHours())
    }

    @Test
    fun `sleepDurationMs computes duration`() {
        val start = 1_000_000L
        val wake = start + 8 * 60 * 60 * 1000L
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25")).withSleep(start, wake)
        assertEquals(8 * 60 * 60 * 1000L, stats.sleepDurationMs())
        assertEquals(8.0, stats.sleepDurationHours()!!, 0.001)
    }
}
