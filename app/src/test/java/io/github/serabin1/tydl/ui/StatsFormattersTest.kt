package io.github.serabin1.tydl.ui

import io.github.serabin1.tydl.domain.MetricSummary
import io.github.serabin1.tydl.domain.SleepDisplaySummary
import io.github.serabin1.tydl.domain.Trend
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsFormattersTest {
    private fun summary(
        delta: Double,
        trend: Trend,
    ) = MetricSummary(
        values = emptyList(),
        total = 0.0,
        average = 0.0,
        latest = 0.0,
        previous = null,
        delta = delta,
        trend = trend,
    )

    @Test
    fun `count deltas drop the sign because the arrow shows direction`() {
        assertEquals("\u2191 3", trendLabel(summary(3.0, Trend.UP)))
        assertEquals("\u2193 2", trendLabel(summary(-2.0, Trend.DOWN)))
        assertEquals("\u2192 0", trendLabel(summary(0.0, Trend.FLAT)))
    }

    @Test
    fun `minute deltas render as durations without a sign`() {
        assertEquals("\u2191 1h 15m", minutesTrendLabel(summary(75.0, Trend.UP)))
        assertEquals("\u2193 48m", minutesTrendLabel(summary(-48.0, Trend.DOWN)))
        assertEquals("\u2193 1h", minutesTrendLabel(summary(-60.0, Trend.DOWN)))
    }

    @Test
    fun `sleep deltas render as durations without a sign`() {
        assertEquals("\u2191 30m", sleepTrendLabel(SleepDisplaySummary(7.5, 0.5, Trend.UP)))
        assertEquals("\u2193 1h", sleepTrendLabel(SleepDisplaySummary(7.0, -1.0, Trend.DOWN)))
        assertEquals("\u2192 0m", sleepTrendLabel(SleepDisplaySummary(7.0, 0.0, Trend.FLAT)))
    }

    @Test
    fun `sleep trend without data stays a dash`() {
        assertEquals("\u2014", sleepTrendLabel(SleepDisplaySummary(null, null, Trend.FLAT)))
        assertEquals("\u2191", sleepTrendLabel(SleepDisplaySummary(7.0, null, Trend.UP)))
    }

    @Test
    fun `count chart values keep whole and decimal formatting`() {
        assertEquals("3", formatCount(3.0))
        assertEquals("2.5", formatCount(2.5))
    }
}
