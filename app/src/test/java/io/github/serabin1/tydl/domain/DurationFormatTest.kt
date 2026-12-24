package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {

    @Test
    fun `sub-hour durations stay in minutes`() {
        assertEquals("0m", DurationFormat.minutes(0))
        assertEquals("45m", DurationFormat.minutes(45))
    }

    @Test
    fun `whole hours drop the zero minutes`() {
        assertEquals("1h", DurationFormat.minutes(60))
        assertEquals("6h", DurationFormat.minutes(360))
    }

    @Test
    fun `hours and minutes combine as xh ym`() {
        assertEquals("1h 9m", DurationFormat.minutes(69))
        assertEquals("7h 5m", DurationFormat.minutes(425))
    }

    @Test
    fun `negative balances keep a leading minus`() {
        assertEquals("-48m", DurationFormat.minutes(-48))
        assertEquals("-1h 15m", DurationFormat.minutes(-75))
        assertEquals("-1h", DurationFormat.minutes(-60))
    }

    @Test
    fun `hours convert to minutes before formatting`() {
        assertEquals("7h 30m", DurationFormat.hours(7.5))
        assertEquals("6h", DurationFormat.hours(6.0))
        assertEquals("7h 5m", DurationFormat.hours(7 + 5 / 60.0))
        assertEquals("-1h 15m", DurationFormat.hours(-1.25))
    }
}
