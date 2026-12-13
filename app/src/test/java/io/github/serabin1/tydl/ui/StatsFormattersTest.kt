package io.github.serabin1.tydl.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsFormattersTest {

    @Test
    fun `formatMinutes renders whole hours and minutes`() {
        assertEquals("0m", formatMinutes(0))
        assertEquals("48m", formatMinutes(48))
        assertEquals("1h 9m", formatMinutes(69))
        assertEquals("1h 0m", formatMinutes(60))
    }

    @Test
    fun `formatMinutes renders negative balances with a leading minus`() {
        assertEquals("-48m", formatMinutes(-48))
        assertEquals("-1h 15m", formatMinutes(-75))
        assertEquals("-1h 0m", formatMinutes(-60))
    }
}
