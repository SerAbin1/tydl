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
    fun `signed remaining is earned minus spent and may go negative`() {
        // On-device repro: 69 productive earns 18 at 27%, but 66 lazy already spent
        // (an 11-minute break that overran to 66 recorded minutes) -> -48 signed,
        // while the floored display remaining stays 0.
        assertEquals(-48, LazyTime.signedRemainingMinutes(69, 66, 27))
        assertEquals(0, LazyTime.remainingMinutes(69, 66, 27))
        // In credit, signed equals the floored remaining.
        assertEquals(17, LazyTime.signedRemainingMinutes(100, 10, 27))
        assertEquals(LazyTime.remainingMinutes(100, 10, 27), LazyTime.signedRemainingMinutes(100, 10, 27))
        // Exactly spent-to-zero is 0 either way; beyond that signed tracks the debt.
        assertEquals(0, LazyTime.signedRemainingMinutes(100, 27, 27))
        assertEquals(-13, LazyTime.signedRemainingMinutes(100, 40, 27))
    }

    @Test
    fun `balance bundles earned spent and remaining for a day`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(100)
            .withLazySessionEnded(10)

        val balance = LazyTime.balance(stats, 27)

        assertEquals(27, balance.earnedMinutes)
        assertEquals(10, balance.spentMinutes)
        assertEquals(17, balance.remainingMinutes)
        assertEquals(17, balance.signedRemainingMinutes)
    }

    @Test
    fun `balance signed remaining goes negative in debt`() {
        val stats = DailyStats.forDate(DayKey.parse("2026-11-25"))
            .withSessionStarted(69)
            .withLazySessionEnded(66)

        val balance = LazyTime.balance(stats, 27)

        assertEquals(18, balance.earnedMinutes)
        assertEquals(66, balance.spentMinutes)
        assertEquals(0, balance.remainingMinutes)
        assertEquals(-48, balance.signedRemainingMinutes)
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
        assertTrue(LazyTime.canAffordExtension(100, 0, 27, elapsedMinutes = 20, extensionMinutes = 5))
        assertFalse(LazyTime.canAffordExtension(100, 0, 27, elapsedMinutes = 20, extensionMinutes = 8))
        // Elapsed beyond earned leaves nothing.
        assertFalse(LazyTime.canAffordExtension(100, 0, 27, elapsedMinutes = 30, extensionMinutes = 1))
        // Already spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        assertTrue(LazyTime.canAffordExtension(100, 20, 27, elapsedMinutes = 0, extensionMinutes = 7))
        assertFalse(LazyTime.canAffordExtension(100, 20, 27, elapsedMinutes = 0, extensionMinutes = 8))
    }

    @Test
    fun `extension availability is remaining minus elapsed, floored at zero`() {
        // On-device repro: 41 productive at 27% earns 11, nothing spent yet.
        // An 11-minute break has consumed all of it: 0 left to extend with.
        assertEquals(0, LazyTime.extensionAvailableMinutes(41, 0, 27, elapsedMinutes = 11))
        assertFalse(LazyTime.canAffordExtension(41, 0, 27, elapsedMinutes = 11, extensionMinutes = 10))
        assertFalse(LazyTime.canAffordExtension(41, 0, 27, elapsedMinutes = 11, extensionMinutes = 1))
        // Partially used: 3 elapsed of 11 leaves 8 — 8 fits, 9 does not.
        assertEquals(8, LazyTime.extensionAvailableMinutes(41, 0, 27, elapsedMinutes = 3))
        assertTrue(LazyTime.canAffordExtension(41, 0, 27, elapsedMinutes = 3, extensionMinutes = 8))
        assertFalse(LazyTime.canAffordExtension(41, 0, 27, elapsedMinutes = 3, extensionMinutes = 9))
        // Elapsed beyond remaining floors at zero, never negative.
        assertEquals(0, LazyTime.extensionAvailableMinutes(41, 0, 27, elapsedMinutes = 30))
        // Already-spent lazy time counts too: 27 earned, 20 spent, 0 elapsed -> 7 left.
        assertEquals(7, LazyTime.extensionAvailableMinutes(100, 20, 27, elapsedMinutes = 0))
        // Negative elapsed clamps to zero elapsed (full remaining available).
        assertEquals(11, LazyTime.extensionAvailableMinutes(41, 0, 27, elapsedMinutes = -5))
    }

    @Test
    fun `signed remaining with carry over adds carried balance to earned minus spent`() {
        assertEquals(17, LazyTime.signedRemainingMinutesWithCarryOver(0, 100, 10, 27)) // 0 + 27 - 10
        assertEquals(34, LazyTime.signedRemainingMinutesWithCarryOver(17, 100, 10, 27)) // 17 + 27 - 10
        assertEquals(17, LazyTime.signedRemainingMinutesWithCarryOver(-10, 100, 0, 27)) // -10 + 27 - 0
        assertEquals(27, LazyTime.signedRemainingMinutesWithCarryOver(0, 100, 0, 27)) // 0 + 27 - 0
    }

    @Test
    fun `remaining with carry over floors at zero but tracks debt via signed`() {
        // Overrun: 27 earned, 40 spent -> -13 signed, floored display 0.
        assertEquals(0, LazyTime.remainingMinutesWithCarryOver(0, 100, 40, 27))
        assertEquals(-13, LazyTime.signedRemainingMinutesWithCarryOver(0, 100, 40, 27))
        // Carried credit offsets today's overrun.
        assertEquals(7, LazyTime.remainingMinutesWithCarryOver(20, 100, 40, 27)) // 20 + 27 - 40
        assertEquals(7, LazyTime.signedRemainingMinutesWithCarryOver(20, 100, 40, 27))
    }

    @Test
    fun `extension availability with carry over reserves elapsed and includes carried credit`() {
        // 100 productive earns 27, nothing spent, carried 17, 5 elapsed -> 39 left.
        assertEquals(39, LazyTime.extensionAvailableMinutesWithCarryOver(17, 100, 0, 27, elapsedMinutes = 5))
        // Carried 0: 41 productive earns 11, 11 elapsed -> 0 left.
        assertEquals(0, LazyTime.extensionAvailableMinutesWithCarryOver(0, 41, 0, 27, elapsedMinutes = 11))
        // Carried credit still available after today's earnings fully used.
        assertEquals(10, LazyTime.extensionAvailableMinutesWithCarryOver(10, 41, 0, 27, elapsedMinutes = 11)) // 10 + 11 - 11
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
