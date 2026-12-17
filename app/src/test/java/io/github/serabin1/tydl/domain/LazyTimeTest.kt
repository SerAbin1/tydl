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
        assertEquals(17, LazyTime.lazyPosition(0, 100, 10, 27).remainingMinutes)
        assertEquals(27, LazyTime.lazyPosition(0, 100, 0, 27).remainingMinutes)
        assertEquals(0, LazyTime.lazyPosition(0, 100, 27, 27).remainingMinutes)
        assertEquals(0, LazyTime.lazyPosition(0, 100, 40, 27).remainingMinutes) // overrun debt floors display at 0
        assertEquals(0, LazyTime.lazyPosition(0, 0, 5, 27).remainingMinutes)
    }

    @Test
    fun `signed remaining is earned minus spent and may go negative`() {
        // On-device repro: 69 productive earns 18 at 27%, but 66 lazy already spent
        // (an 11-minute break that overran to 66 recorded minutes) -> -48 signed,
        // while the floored display remaining stays 0.
        assertEquals(-48, LazyTime.lazyPosition(0, 69, 66, 27).signedRemaining)
        assertEquals(0, LazyTime.lazyPosition(0, 69, 66, 27).remainingMinutes)
        // In credit, signed equals the floored remaining.
        assertEquals(17, LazyTime.lazyPosition(0, 100, 10, 27).signedRemaining)
        assertEquals(LazyTime.lazyPosition(0, 100, 10, 27).remainingMinutes, LazyTime.lazyPosition(0, 100, 10, 27).signedRemaining)
        // Exactly spent-to-zero is 0 either way; beyond that signed tracks the debt.
        assertEquals(0, LazyTime.lazyPosition(0, 100, 27, 27).signedRemaining)
        assertEquals(-13, LazyTime.lazyPosition(0, 100, 40, 27).signedRemaining)
    }

    @Test
    fun `lazy position bundles earned spent and remaining for a day`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(100)
            .withLazySessionEnded(10)

        val position = LazyTime.lazyPosition(0, stats.totalMinutes, stats.lazyMinutes, 27)

        assertEquals(27, position.earnedMinutes)
        assertEquals(10, position.spentMinutes)
        assertEquals(17, position.remainingMinutes)
        assertEquals(17, position.signedRemaining)
    }

    @Test
    fun `lazy position signed remaining goes negative in debt`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(69)
            .withLazySessionEnded(66)

        val position = LazyTime.lazyPosition(0, stats.totalMinutes, stats.lazyMinutes, 27)

        assertEquals(18, position.earnedMinutes)
        assertEquals(66, position.spentMinutes)
        assertEquals(0, position.remainingMinutes)
        assertEquals(-48, position.signedRemaining)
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
        assertTrue(LazyTime.canAfford(LazyTime.lazyPosition(0, 100, 0, 27, elapsedMinutes = 20).extensionAvailable, 5))
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 100, 0, 27, elapsedMinutes = 20).extensionAvailable, 8))
        // Elapsed beyond earned leaves nothing.
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 100, 0, 27, elapsedMinutes = 30).extensionAvailable, 1))
        // Already spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        assertTrue(LazyTime.canAfford(LazyTime.lazyPosition(0, 100, 20, 27, elapsedMinutes = 0).extensionAvailable, 7))
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 100, 20, 27, elapsedMinutes = 0).extensionAvailable, 8))
    }

    @Test
    fun `extension availability is remaining minus elapsed, floored at zero`() {
        // On-device repro: 41 productive at 27% earns 11, nothing spent yet.
        // An 11-minute break has consumed all of it: 0 left to extend with.
        assertEquals(0, LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 11).extensionAvailable)
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 11).extensionAvailable, 10))
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 11).extensionAvailable, 1))
        // Partially used: 3 elapsed of 11 leaves 8 — 8 fits, 9 does not.
        assertEquals(8, LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 3).extensionAvailable)
        assertTrue(LazyTime.canAfford(LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 3).extensionAvailable, 8))
        assertFalse(LazyTime.canAfford(LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 3).extensionAvailable, 9))
        // Elapsed beyond remaining floors at zero, never negative.
        assertEquals(0, LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 30).extensionAvailable)
        // Already-spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        assertEquals(7, LazyTime.lazyPosition(0, 100, 20, 27, elapsedMinutes = 0).extensionAvailable)
        // Negative elapsed clamps to zero elapsed (full remaining available).
        assertEquals(11, LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = -5).extensionAvailable)
    }

    @Test
    fun `lazy position signed remaining adds carried balance to earned minus spent`() {
        assertEquals(17, LazyTime.lazyPosition(0, 100, 10, 27).signedRemaining) // 0 + 27 - 10
        assertEquals(34, LazyTime.lazyPosition(17, 100, 10, 27).signedRemaining) // 17 + 27 - 10
        assertEquals(17, LazyTime.lazyPosition(-10, 100, 0, 27).signedRemaining) // -10 + 27 - 0
        assertEquals(27, LazyTime.lazyPosition(0, 100, 0, 27).signedRemaining) // 0 + 27 - 0
    }

    @Test
    fun `lazy position remaining floors at zero but tracks debt via signed`() {
        // Overrun: 27 earned, 40 spent -> -13 signed, floored display 0.
        assertEquals(0, LazyTime.lazyPosition(0, 100, 40, 27).remainingMinutes)
        assertEquals(-13, LazyTime.lazyPosition(0, 100, 40, 27).signedRemaining)
        // Carried credit offsets today's overrun.
        assertEquals(7, LazyTime.lazyPosition(20, 100, 40, 27).remainingMinutes) // 20 + 27 - 40
        assertEquals(7, LazyTime.lazyPosition(20, 100, 40, 27).signedRemaining)
    }

    @Test
    fun `lazy position extension availability reserves elapsed and includes carried credit`() {
        // 100 productive earns 27, nothing spent, carried 17, 5 elapsed -> 39 left.
        assertEquals(39, LazyTime.lazyPosition(17, 100, 0, 27, elapsedMinutes = 5).extensionAvailable)
        // Carried 0: 41 productive earns 11, 11 elapsed -> 0 left.
        assertEquals(0, LazyTime.lazyPosition(0, 41, 0, 27, elapsedMinutes = 11).extensionAvailable)
        // Carried credit still available after today's earnings fully used.
        assertEquals(10, LazyTime.lazyPosition(10, 41, 0, 27, elapsedMinutes = 11).extensionAvailable) // 10 + 11 - 11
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

        assertEquals(2, stats.sessions)
        assertEquals(15, stats.lazyMinutes)
        assertEquals(0, stats.totalMinutes)
    }
}
