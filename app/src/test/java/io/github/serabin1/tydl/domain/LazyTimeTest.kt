package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyTimeTest {

    @Test
    fun `earned is productive times percent, floored`() {
        assertEquals(27, LazyTime.earnedMinutes(100, 27))
        assertEquals(2, LazyTime.earnedMinutes(10, 27)) // 2.7 floors to 2
        assertEquals(0, LazyTime.earnedMinutes(3, 27)) // 0.81 floors to 0
        assertEquals(0, LazyTime.earnedMinutes(100, 0))
        assertEquals(0, LazyTime.earnedMinutes(0, 27))
        assertEquals(200, LazyTime.earnedMinutes(100, 200))
    }

    @Test
    fun `earned clamps out-of-range inputs`() {
        assertEquals(0, LazyTime.earnedMinutes(-50, 27))
        assertEquals(200, LazyTime.earnedMinutes(100, 999))
        assertEquals(0, LazyTime.earnedMinutes(100, -5))
    }

    @Test
    fun `remaining is earned minus spent and never negative`() {
        assertEquals(17, LazyTime.remainingMinutes(100, 10, 27))
        assertEquals(27, LazyTime.remainingMinutes(100, 0, 27))
        assertEquals(0, LazyTime.remainingMinutes(100, 27, 27))
        assertEquals(0, LazyTime.remainingMinutes(100, 40, 27)) // overrun debt floors display at 0
        assertEquals(0, LazyTime.remainingMinutes(0, 5, 27))
    }

    @Test
    fun `lazyTime is carried plus earned minus spent and may go negative`() {
        // No carry: 100 productive earns 27 at 27%, 10 lazy spent -> 17 credit
        assertEquals(17, LazyTime.lazyTime(0, 100, 10, 27))
        // No carry: 100 productive earns 27, 0 spent -> 27 credit
        assertEquals(27, LazyTime.lazyTime(0, 100, 0, 27))
        // No carry: 100 productive earns 27, 27 spent -> exactly zero
        assertEquals(0, LazyTime.lazyTime(0, 100, 27, 27))
        // No carry: 100 productive earns 27, 40 spent -> -13 debt
        assertEquals(-13, LazyTime.lazyTime(0, 100, 40, 27))
        // On-device repro: 69 productive earns 18 at 27%, 66 lazy spent -> -48 debt
        assertEquals(-48, LazyTime.lazyTime(0, 69, 66, 27))
        // With carried credit: 17 carried + 27 earned - 10 spent = 34 credit
        assertEquals(34, LazyTime.lazyTime(17, 100, 10, 27))
        // With carried debt: -10 carried + 27 earned - 0 spent = 17 credit
        assertEquals(17, LazyTime.lazyTime(-10, 100, 0, 27))
        // Carried credit offsets today's overrun: 20 carried + 27 earned - 40 spent = 7 credit
        assertEquals(7, LazyTime.lazyTime(20, 100, 40, 27))
    }

    @Test
    fun `lazyTime bundles earned spent and remaining for a day`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(100)
            .withLazySessionEnded(10)

        val lazyTime = LazyTime.lazyTime(0, stats.focusMinutes, stats.lazySessionMinutes, 27)

        assertEquals(27, LazyTime.earnedMinutes(stats.focusMinutes, 27))
        assertEquals(10, stats.lazySessionMinutes)
        assertEquals(17, lazyTime)
    }

    @Test
    fun `lazyTime signed goes negative in debt`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(69)
            .withLazySessionEnded(66)

        val lazyTime = LazyTime.lazyTime(0, stats.focusMinutes, stats.lazySessionMinutes, 27)

        assertEquals(18, LazyTime.earnedMinutes(stats.focusMinutes, 27))
        assertEquals(66, stats.lazySessionMinutes)
        assertEquals(-48, lazyTime)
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
        // 100 productive -> 27 earned, 0 spent: 20 elapsed leaves 7, a 5m extension fits, 8m does not.
        val lazyTime1 = LazyTime.lazyTime(0, 100, 0, 27)
        assertTrue(LazyTime.canAfford((lazyTime1 - 20).coerceAtLeast(0), 5))
        assertFalse(LazyTime.canAfford((lazyTime1 - 20).coerceAtLeast(0), 8))
        // Elapsed beyond earned leaves nothing.
        assertFalse(LazyTime.canAfford((lazyTime1 - 30).coerceAtLeast(0), 1))
        // Already spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        val lazyTime2 = LazyTime.lazyTime(0, 100, 20, 27)
        assertTrue(LazyTime.canAfford(lazyTime2.coerceAtLeast(0), 7))
        assertFalse(LazyTime.canAfford(lazyTime2.coerceAtLeast(0), 8))
    }

    @Test
    fun `extension availability is remaining minus elapsed, floored at zero`() {
        // On-device repro: 41 productive at 27% earns 11, nothing spent yet.
        // An 11-minute break has consumed all of it: 0 left to extend with.
        val lazyTime = LazyTime.lazyTime(0, 41, 0, 27)
        assertEquals(0, (lazyTime - 11).coerceAtLeast(0))
        assertFalse(LazyTime.canAfford((lazyTime - 11).coerceAtLeast(0), 10))
        assertFalse(LazyTime.canAfford((lazyTime - 11).coerceAtLeast(0), 1))
        // Partially used: 3 elapsed of 11 leaves 8 — 8 fits, 9 does not.
        assertEquals(8, (lazyTime - 3).coerceAtLeast(0))
        assertTrue(LazyTime.canAfford((lazyTime - 3).coerceAtLeast(0), 8))
        assertFalse(LazyTime.canAfford((lazyTime - 3).coerceAtLeast(0), 9))
        // Elapsed beyond remaining floors at zero, never negative.
        assertEquals(0, (lazyTime - 30).coerceAtLeast(0))
        // Already-spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        val lazyTime2 = LazyTime.lazyTime(0, 100, 20, 27)
        assertEquals(7, lazyTime2.coerceAtLeast(0))
        // Negative elapsed is caller's responsibility to clamp to 0 before subtracting.
        // Full remaining available when elapsed = 0.
        assertEquals(11, (lazyTime - 0).coerceAtLeast(0))
    }

    @Test
    fun `lazyTime adds carried balance to earned minus spent`() {
        assertEquals(17, LazyTime.lazyTime(0, 100, 10, 27)) // 0 + 27 - 10
        assertEquals(34, LazyTime.lazyTime(17, 100, 10, 27)) // 17 + 27 - 10
        assertEquals(17, LazyTime.lazyTime(-10, 100, 0, 27)) // -10 + 27 - 0
        assertEquals(27, LazyTime.lazyTime(0, 100, 0, 27)) // 0 + 27 - 0
    }

    @Test
    fun `lazyTime remaining floors at zero but tracks debt via signed`() {
        // Overrun: 27 earned, 40 spent -> -13 signed, floored display 0.
        assertEquals(-13, LazyTime.lazyTime(0, 100, 40, 27))
        assertEquals(0, LazyTime.lazyTime(0, 100, 40, 27).coerceAtLeast(0))
        // Carried credit offsets today's overrun.
        assertEquals(7, LazyTime.lazyTime(20, 100, 40, 27)) // 20 + 27 - 40
        assertEquals(7, LazyTime.lazyTime(20, 100, 40, 27).coerceAtLeast(0))
    }

    @Test
    fun `lazyTime extension availability reserves elapsed and includes carried credit`() {
        // 100 productive earns 27, nothing spent, carried 17, 5 elapsed -> 39 left.
        assertEquals(39, (LazyTime.lazyTime(17, 100, 0, 27) - 5).coerceAtLeast(0))
        // Carried 0: 41 productive earns 11, 11 elapsed -> 0 left.
        assertEquals(0, (LazyTime.lazyTime(0, 41, 0, 27) - 11).coerceAtLeast(0))
        // Carried credit still available after today's earnings fully used.
        assertEquals(10, (LazyTime.lazyTime(10, 41, 0, 27) - 11).coerceAtLeast(0)) // 10 + 11 - 11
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
    }
}