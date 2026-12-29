package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatsHistoryTest {
    private fun day(s: String) = DayKey.parse(s)

    private fun stats(
        date: String,
        tasks: Int = 0,
        sleepHrs: Double? = null,
        minutes: Int = 0,
        allSessions: Int = 0,
        unlocks: Int = 0,
        extensions: Int = 0,
    ): DailyStats {
        val base =
            DailyStats
                .forDate(day(date))
                .copy(
                    checkedTasks = tasks,
                    focusMinutes = minutes,
                    allSessions = allSessions,
                    unlocks = unlocks,
                    extensionsCount = extensions,
                )
        return if (sleepHrs != null) {
            val start = 1_000_000L
            base.withSleep(start, start + (sleepHrs * 60 * 60 * 1000).toLong())
        } else {
            base
        }
    }

    @Test
    fun `window fills missing days with empty stats`() {
        val today = LocalDate.of(2026, 11, 25)
        val history =
            StatsHistory.window(
                dates = listOf(day("2026-11-25"), day("2026-11-23")),
                lookup = { d ->
                    when (d) {
                        day("2026-11-25") -> stats("2026-11-25", tasks = 3)
                        day("2026-11-23") -> stats("2026-11-23", tasks = 1)
                        else -> DailyStats.forDate(d)
                    }
                },
                today = today,
                days = 3,
            )

        assertEquals(3, history.size)
        assertEquals(day("2026-11-23"), history[0].date)
        assertEquals(1, history[0].checkedTasks)
        assertEquals(day("2026-11-24"), history[1].date)
        assertEquals(0, history[1].checkedTasks) // missing filled
        assertEquals(day("2026-11-25"), history[2].date)
        assertEquals(3, history[2].checkedTasks)
    }

    @Test
    fun `trend detects increasing decreasing and flat`() {
        assertEquals(Trend.UP, StatsHistory.trend(listOf(1.0, 2.0, 3.0, 4.0)))
        assertEquals(Trend.DOWN, StatsHistory.trend(listOf(4.0, 3.0, 2.0, 1.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(2.0, 2.0, 2.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(2.0)))
        assertEquals(Trend.FLAT, StatsHistory.trend(emptyList()))
    }

    @Test
    fun `metricSummary computes total avg delta and trend`() {
        val days =
            listOf(
                stats("2026-11-23", tasks = 1),
                stats("2026-11-24", tasks = 2),
                stats("2026-11-25", tasks = 4),
            )
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(7.0, summary.total, 0.001)
        assertEquals(7.0 / 3.0, summary.average, 0.001)
        assertEquals(4.0, summary.latest, 0.001)
        assertEquals(2.0, summary.previous!!, 0.001)
        assertEquals(2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `metricSummary handles missing previous`() {
        val days = listOf(stats("2026-11-25", tasks = 4))
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(4.0, summary.latest, 0.001)
        assertNull(summary.previous)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `metricSummary trend follows positive delta`() {
        val days =
            listOf(
                stats("2026-11-23", tasks = 1),
                stats("2026-11-24", tasks = 2),
                stats("2026-11-25", tasks = 4),
            )
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `metricSummary trend follows negative delta`() {
        val days =
            listOf(
                stats("2026-11-23", tasks = 7),
                stats("2026-11-24", tasks = 7),
                stats("2026-11-25", tasks = 1),
            )
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(-6.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `metricSummary trend is flat when delta is zero`() {
        val days =
            listOf(
                stats("2026-11-23", tasks = 3),
                stats("2026-11-24", tasks = 3),
                stats("2026-11-25", tasks = 3),
            )
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(0.0, summary.delta!!, 0.001)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `metricSummary trend agrees with delta when whole window trend disagrees`() {
        // Regression: a productive mid-window followed by a drop made trend(values) report
        // UP while the displayed day-over-day delta was negative ("up arrow with -6").
        val days =
            listOf(
                stats("2026-11-19", tasks = 1),
                stats("2026-11-20", tasks = 1),
                stats("2026-11-21", tasks = 1),
                stats("2026-11-22", tasks = 1),
                stats("2026-11-23", tasks = 7),
                stats("2026-11-24", tasks = 7),
                stats("2026-11-25", tasks = 1),
            )
        val summary = StatsHistory.metricSummary(days) { it.checkedTasks.toDouble() }

        assertEquals(Trend.UP, StatsHistory.trend(summary.values)) // window direction really does disagree
        assertEquals(-6.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep summary ignores null sleep days for average but reports latest`() {
        val days =
            listOf(
                stats("2026-11-23", sleepHrs = 7.0),
                stats("2026-11-24"), // no sleep
                stats("2026-11-25", sleepHrs = 8.0),
            )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertEquals(8.0, summary.latest!!, 0.001)
        assertEquals(7.0, summary.previous!!, 0.001) // nearest prior day with data
        assertEquals(1.0, summary.delta!!, 0.001)
        assertEquals(7.5, summary.average!!, 0.001) // avg of days with data
        assertEquals(2, summary.countWithData)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `sleep summary trend agrees with delta when whole window trend disagrees`() {
        val days =
            listOf(
                stats("2026-11-21", sleepHrs = 7.0),
                stats("2026-11-22"), // no sleep data
                stats("2026-11-23", sleepHrs = 1.0),
                stats("2026-11-24", sleepHrs = 9.0),
                stats("2026-11-25", sleepHrs = 7.0),
            )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertEquals(9.0, summary.previous!!, 0.001)
        assertEquals(-2.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, StatsHistory.trend(summary.values.filterNotNull()))
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep summary trend is flat when previous data is missing`() {
        val days = listOf(stats("2026-11-25", sleepHrs = 8.0))
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    // sleepDisplaySummary semantics (see StatsHistory): the LAST day is today,
    // so it shows today's sleep (the night that woke today) vs yesterday's.
    // When today has no sleep yet the whole summary is null — the delta/trend
    // branches below are only reachable when today DOES have sleep.

    @Test
    fun `sleep display summary uses today's sleep with trend vs yesterday`() {
        // history: day-before-yesterday, yesterday, today
        val days =
            listOf(
                stats("2026-11-23"), // day before yesterday: no sleep
                stats("2026-11-24", sleepHrs = 7.0), // yesterday
                stats("2026-11-25", sleepHrs = 8.0), // today
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertEquals(1.0, summary.delta!!, 0.001)
        assertEquals(Trend.UP, summary.trend)
    }

    @Test
    fun `sleep display summary trend down when today's sleep is less than yesterday's`() {
        val days =
            listOf(
                stats("2026-11-24", sleepHrs = 9.0), // yesterday
                stats("2026-11-25", sleepHrs = 7.0), // today
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(7.0, summary.sleepHours!!, 0.001)
        assertEquals(-2.0, summary.delta!!, 0.001)
        assertEquals(Trend.DOWN, summary.trend)
    }

    @Test
    fun `sleep display summary trend flat when today's sleep equals yesterday's`() {
        val days =
            listOf(
                stats("2026-11-24", sleepHrs = 8.0), // yesterday
                stats("2026-11-25", sleepHrs = 8.0), // today
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertEquals(0.0, summary.delta!!, 0.001)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary has no trend when today's sleep is missing but yesterday has none either`() {
        // Today has sleep, yesterday has no sleep data: hours shown, no delta.
        val days =
            listOf(
                stats("2026-11-24"), // yesterday: no sleep
                stats("2026-11-25", sleepHrs = 8.0), // today
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary shows a lone today's sleep with no delta`() {
        val days = listOf(stats("2026-11-25", sleepHrs = 8.0))
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertEquals(8.0, summary.sleepHours!!, 0.001)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary returns null when today has no sleep yet`() {
        // Yesterday and day-before both have sleep, but today's is still
        // missing: the card shows nothing rather than yesterday's number.
        val days =
            listOf(
                stats("2026-11-23", sleepHrs = 9.0),
                stats("2026-11-24", sleepHrs = 7.0),
                stats("2026-11-25"), // today: no sleep yet
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary returns null when today has no sleep and yesterday is the only other day`() {
        val days =
            listOf(
                stats("2026-11-24", sleepHrs = 8.0),
                stats("2026-11-25"),
            )
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary returns null for a single day without sleep`() {
        val days = listOf(stats("2026-11-25"))
        val summary = StatsHistory.sleepDisplaySummary(days)

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `sleep display summary returns null for an empty history`() {
        val summary = StatsHistory.sleepDisplaySummary(emptyList())

        assertNull(summary.sleepHours)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `trend falls back to half-window averages when endpoints are equal`() {
        // First == last, so trend() compares avg(second half) vs avg(first half).
        assertEquals(Trend.UP, StatsHistory.trend(listOf(1.0, 3.0, 1.0))) // 1 vs (3+1)/2=2
        assertEquals(Trend.DOWN, StatsHistory.trend(listOf(3.0, 1.0, 3.0))) // 3 vs (1+3)/2=2
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(1.0, 2.0, 2.0, 1.0))) // 1.5 vs 1.5
    }

    @Test
    fun `trend treats a negligible endpoint delta as flat`() {
        assertEquals(Trend.FLAT, StatsHistory.trend(listOf(1.0, 1.00005)))
        assertEquals(Trend.UP, StatsHistory.trend(listOf(1.0, 1.0002)))
        assertEquals(Trend.DOWN, StatsHistory.trend(listOf(1.0, 0.9998)))
    }

    @Test
    fun `metricSummary of an empty window is all zero and flat`() {
        val summary = StatsHistory.metricSummary(emptyList()) { it.checkedTasks.toDouble() }

        assertEquals(0.0, summary.total, 0.001)
        assertEquals(0.0, summary.average, 0.001)
        assertEquals(0.0, summary.latest, 0.001)
        assertNull(summary.previous)
        assertNull(summary.delta)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `nullable summary with no data anywhere is fully null`() {
        val days =
            listOf(
                stats("2026-11-23"),
                stats("2026-11-24"),
            )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertNull(summary.latest)
        assertNull(summary.previous)
        assertNull(summary.delta)
        assertNull(summary.average)
        assertEquals(0, summary.countWithData)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `nullable summary with latest missing keeps previous but has no delta`() {
        val days =
            listOf(
                stats("2026-11-23", sleepHrs = 8.0),
                stats("2026-11-24"), // no sleep: latest is null
            )
        val summary = StatsHistory.metricSummaryNullable(days) { it.sleepDurationHours() }

        assertNull(summary.latest)
        assertEquals(8.0, summary.previous!!, 0.001)
        assertNull(summary.delta)
        assertEquals(8.0, summary.average!!, 0.001)
        assertEquals(1, summary.countWithData)
        assertEquals(Trend.FLAT, summary.trend)
    }

    @Test
    fun `window with zero days still returns today alone`() {
        val today = LocalDate.of(2026, 11, 25)
        val history =
            StatsHistory.window(
                dates = listOf(day("2026-11-25")),
                lookup = { stats("2026-11-25", tasks = 3) },
                today = today,
                days = 0,
            )

        assertEquals(1, history.size)
        assertEquals(day("2026-11-25"), history[0].date)
        assertEquals(3, history[0].checkedTasks)
    }

    @Test
    fun `window tolerates duplicate stored dates`() {
        val today = LocalDate.of(2026, 11, 25)
        val history =
            StatsHistory.window(
                dates = listOf(day("2026-11-25"), day("2026-11-25"), day("2026-11-24")),
                lookup = { d -> if (d == day("2026-11-25")) stats("2026-11-25", tasks = 2) else DailyStats.forDate(d) },
                today = today,
                days = 2,
            )

        assertEquals(listOf(day("2026-11-24"), day("2026-11-25")), history.map { it.date })
        assertEquals(2, history[1].checkedTasks)
    }
}
