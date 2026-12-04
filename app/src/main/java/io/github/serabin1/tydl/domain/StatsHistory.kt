package io.github.serabin1.tydl.domain

import java.time.LocalDate
import kotlin.math.abs

enum class Trend { UP, DOWN, FLAT }

data class MetricSummary(
    val values: List<Double>,
    val total: Double,
    val average: Double,
    val latest: Double,
    val previous: Double?,
    val delta: Double?,
    val trend: Trend,
)

data class NullableMetricSummary(
    val values: List<Double?>,
    val countWithData: Int,
    val average: Double?,
    val latest: Double?,
    val previous: Double?,
    val delta: Double?,
    val trend: Trend,
)

/** Result for the sleep display card: yesterday's sleep hours and trend vs day-before-yesterday. */
data class SleepDisplaySummary(
    val sleepHours: Double?,
    val delta: Double?,
    val trend: Trend,
)

/**
 * Pure helpers for shaping and summarizing daily stats history. No clock, no storage.
 */
object StatsHistory {

    private const val TREND_EPSILON = 0.0001

    /**
     * Direction of a signed delta, used for the arrow and colour shown next to it.
     * A missing or negligible delta is flat so the indicator never contradicts the number.
     */
    private fun trendFromDelta(delta: Double?): Trend = when {
        delta == null || abs(delta) <= TREND_EPSILON -> Trend.FLAT
        delta > 0 -> Trend.UP
        else -> Trend.DOWN
    }

    /** Returns [days] ending at [today], oldest-first, filling missing days with empty stats. */
    fun window(
        dates: List<DayKey>,
        lookup: (DayKey) -> DailyStats,
        today: LocalDate,
        days: Int,
    ): List<DailyStats> {
        val available = dates.toSet()
        val count = days.coerceAtLeast(1)
        return (count - 1 downTo 0).map { offset ->
            val date = DayKey.of(today.minusDays(offset.toLong()))
            if (date in available) lookup(date) else DailyStats.forDate(date)
        }
    }

    fun trend(values: List<Double>, epsilon: Double = TREND_EPSILON): Trend {
        if (values.size < 2) return Trend.FLAT
        val first = values.first()
        val last = values.last()
        val delta = last - first
        if (abs(delta) <= epsilon) {
            // check overall direction by comparing avg of second half vs first half
            val mid = values.size / 2
            val a = values.take(mid).average()
            val b = values.takeLast(values.size - mid).average()
            val d = b - a
            return when {
                d > epsilon -> Trend.UP
                d < -epsilon -> Trend.DOWN
                else -> Trend.FLAT
            }
        }
        return if (delta > 0) Trend.UP else Trend.DOWN
    }

    fun metricSummary(days: List<DailyStats>, value: (DailyStats) -> Double): MetricSummary {
        val values = days.map(value)
        val latest = values.lastOrNull() ?: 0.0
        val previous = if (values.size >= 2) values[values.size - 2] else null
        val delta = previous?.let { latest - it }
        return MetricSummary(
            values = values,
            total = values.sum(),
            average = if (values.isEmpty()) 0.0 else values.average(),
            latest = latest,
            previous = previous,
            delta = delta,
            trend = trendFromDelta(delta),
        )
    }

    fun metricSummaryNullable(days: List<DailyStats>, value: (DailyStats) -> Double?): NullableMetricSummary {
        val values = days.map(value)
        val present = values.filterNotNull()
        val latest = values.lastOrNull()
        // previous is the nearest prior day with data
        val previous = values.dropLast(1).lastOrNull { it != null }
        val delta = if (latest != null && previous != null) latest - previous else null
        return NullableMetricSummary(
            values = values,
            countWithData = present.size,
            average = if (present.isEmpty()) null else present.average(),
            latest = latest,
            previous = previous,
            delta = delta,
            trend = trendFromDelta(delta),
        )
    }

    /**
     * Computes the sleep summary for the dashboard display.
     * Shows yesterday's sleep (the sleep recorded at today's rollover) with trend
     * comparing yesterday vs day-before-yesterday.
     * Returns null sleepHours when yesterday doesn't exist or has no sleep data.
     */
    fun sleepDisplaySummary(days: List<DailyStats>): SleepDisplaySummary {
        // days is oldest-first; last is today, second-to-last is yesterday
        if (days.size < 2) {
            return SleepDisplaySummary(sleepHours = null, delta = null, trend = Trend.FLAT)
        }
        val yesterday = days[days.size - 2]
        val yesterdaySleep = yesterday.sleepDurationHours()
        if (yesterdaySleep == null) {
            return SleepDisplaySummary(sleepHours = null, delta = null, trend = Trend.FLAT)
        }
        // day-before-yesterday is third-to-last if it exists
        val dayBeforeYesterdaySleep = if (days.size >= 3) {
            days[days.size - 3].sleepDurationHours()
        } else null

        val delta = dayBeforeYesterdaySleep?.let { yesterdaySleep - it }
        return SleepDisplaySummary(
            sleepHours = yesterdaySleep,
            delta = delta,
            trend = trendFromDelta(delta),
        )
    }
}
