package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyTimeTest {

    @Test
    fun `earnedPoints multiplies productive minutes by the session's rate`() {
        assertEquals(2700, LazyTime.earnedPoints(100, 27))
        assertEquals(270, LazyTime.earnedPoints(10, 27))
        assertEquals(81, LazyTime.earnedPoints(3, 27))
        assertEquals(0, LazyTime.earnedPoints(100, 0))
        assertEquals(0, LazyTime.earnedPoints(0, 27))
        assertEquals(20_000, LazyTime.earnedPoints(100, 200))
    }

    @Test
    fun `earnedPoints clamps out-of-range inputs`() {
        assertEquals(0, LazyTime.earnedPoints(-50, 27))
        assertEquals(20_000, LazyTime.earnedPoints(100, 999))
        assertEquals(0, LazyTime.earnedPoints(100, -5))
    }

    @Test
    fun `earnedMinutesFromPoints floors minute-percent points`() {
        assertEquals(12, LazyTime.earnedMinutesFromPoints(1215)) // 45m * 27%
        assertEquals(2, LazyTime.earnedMinutesFromPoints(270)) // 10m * 27%
        assertEquals(0, LazyTime.earnedMinutesFromPoints(81)) // 3m * 27%
        assertEquals(0, LazyTime.earnedMinutesFromPoints(-100))
    }

    @Test
    fun `earnedMinutes is productive times percent, floored`() {
        assertEquals(27, LazyTime.earnedMinutes(100, 27))
        assertEquals(2, LazyTime.earnedMinutes(10, 27)) // 2.7 floors to 2
        assertEquals(0, LazyTime.earnedMinutes(3, 27)) // 0.81 floors to 0
        assertEquals(0, LazyTime.earnedMinutes(100, 0))
        assertEquals(200, LazyTime.earnedMinutes(100, 200))
        assertEquals(0, LazyTime.earnedMinutes(-50, 27))
        assertEquals(200, LazyTime.earnedMinutes(100, 999))
    }

    @Test
    fun `lazyTime is carried plus already-earned minus spent and may go negative`() {
        assertEquals(17, LazyTime.lazyTime(0, 27, 10))
        assertEquals(27, LazyTime.lazyTime(0, 27, 0))
        assertEquals(0, LazyTime.lazyTime(0, 27, 27))
        assertEquals(-13, LazyTime.lazyTime(0, 27, 40))
        assertEquals(-48, LazyTime.lazyTime(0, 18, 66))
        assertEquals(34, LazyTime.lazyTime(17, 27, 10))
        assertEquals(17, LazyTime.lazyTime(-10, 27, 0))
        assertEquals(7, LazyTime.lazyTime(20, 27, 40))
    }

    @Test
    fun `remainingMinutes is earned minus spent and never negative`() {
        assertEquals(17, LazyTime.remainingMinutes(27, 10))
        assertEquals(27, LazyTime.remainingMinutes(27, 0))
        assertEquals(0, LazyTime.remainingMinutes(27, 27))
        assertEquals(0, LazyTime.remainingMinutes(27, 40))
        assertEquals(0, LazyTime.remainingMinutes(0, 5))
    }

    @Test
    fun `lazyTime uses stored daily earned minutes rather than recomputing from focus and rate`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(100, lazyRatePercent = 27)
            .withLazySessionEnded(10)

        assertEquals(2700, stats.lazyEarnedPoints)
        assertEquals(27, stats.lazyEarnedMinutes)
        assertEquals(10, stats.lazySessionMinutes)
        assertEquals(17, LazyTime.lazyTime(0, stats.lazyEarnedMinutes, stats.lazySessionMinutes))
    }

    @Test
    fun `different session rates accumulate as points before the daily floor`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(3, lazyRatePercent = 27) // 81 points
            .withSessionStarted(7, lazyRatePercent = 27) // 189 points => 2m total
            .withSessionStarted(4, lazyRatePercent = 50) // 200 points => 4m total

        assertEquals(470, stats.lazyEarnedPoints)
        assertEquals(4, stats.lazyEarnedMinutes)
    }

    @Test
    fun `lazyTime signed goes negative in debt`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(69, lazyRatePercent = 27)
            .withLazySessionEnded(66)

        assertEquals(18, stats.lazyEarnedMinutes)
        assertEquals(66, stats.lazySessionMinutes)
        assertEquals(-48, LazyTime.lazyTime(0, stats.lazyEarnedMinutes, stats.lazySessionMinutes))
    }

    @Test
    fun `canAfford requires a positive request within remaining`() {
        assertTrue(LazyTime.canAfford(12, 12))
        assertTrue(LazyTime.canAfford(12, 1))
        assertFalse(LazyTime.canAfford(12, 13))
        assertFalse(LazyTime.canAfford(0, 1))
        assertFalse(LazyTime.canAfford(12, 0))
    }

    @Test
    fun `extension affordability subtracts elapsed so far`() {
        val lazyTime1 = LazyTime.lazyTime(0, 27, 0)
        assertTrue(LazyTime.canAfford((lazyTime1 - 20).coerceAtLeast(0), 5))
        assertFalse(LazyTime.canAfford((lazyTime1 - 20).coerceAtLeast(0), 8))
        assertFalse(LazyTime.canAfford((lazyTime1 - 30).coerceAtLeast(0), 1))

        val lazyTime2 = LazyTime.lazyTime(0, 27, 20)
        assertTrue(LazyTime.canAfford(lazyTime2.coerceAtLeast(0), 7))
        assertFalse(LazyTime.canAfford(lazyTime2.coerceAtLeast(0), 8))
    }

    @Test
    fun `lazyTime adds carried balance to earned minus spent`() {
        assertEquals(17, LazyTime.lazyTime(0, 27, 10))
        assertEquals(34, LazyTime.lazyTime(17, 27, 10))
        assertEquals(17, LazyTime.lazyTime(-10, 27, 0))
        assertEquals(27, LazyTime.lazyTime(0, 27, 0))
    }

    @Test
    fun `lazyTime remaining floors at zero but tracks debt via signed`() {
        assertEquals(-13, LazyTime.lazyTime(0, 27, 40))
        assertEquals(0, LazyTime.lazyTime(0, 27, 40).coerceAtLeast(0))
        assertEquals(7, LazyTime.lazyTime(20, 27, 40))
        assertEquals(7, LazyTime.lazyTime(20, 27, 40).coerceAtLeast(0))
    }

    @Test
    fun `lazyTime extension availability reserves elapsed and includes carried credit`() {
        assertEquals(39, (LazyTime.lazyTime(17, 27, 0) - 5).coerceAtLeast(0))
        assertEquals(0, (LazyTime.lazyTime(0, 11, 0) - 11).coerceAtLeast(0))
        assertEquals(10, (LazyTime.lazyTime(10, 11, 0) - 11).coerceAtLeast(0))
    }

    @Test
    fun `parseRatioPercent accepts in-range integers only`() {
        assertEquals(27, LazyTime.parseRatioPercent("27"))
        assertEquals(27, LazyTime.parseRatioPercent(" 27 "))
        assertEquals(0, LazyTime.parseRatioPercent("0"))
        assertEquals(200, LazyTime.parseRatioPercent("200"))
        assertNull(LazyTime.parseRatioPercent("201"))
        assertNull(LazyTime.parseRatioPercent("-1"))
        assertNull(LazyTime.parseRatioPercent(""))
        assertNull(LazyTime.parseRatioPercent("abc"))
        assertNull(LazyTime.parseRatioPercent("27.5"))
    }

    @Test
    fun `withLazySessionEnded increments sessions and lazy minutes only`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withLazySessionEnded(5)
            .withLazySessionEnded(10)

        assertEquals(2, stats.allSessions)
        assertEquals(15, stats.lazySessionMinutes)
        assertEquals(0, stats.focusMinutes)
        assertEquals(0, stats.lazyEarnedPoints)
    }
}
