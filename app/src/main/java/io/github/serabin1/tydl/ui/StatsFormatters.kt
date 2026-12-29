package io.github.serabin1.tydl.ui

import androidx.compose.ui.graphics.Color
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.MetricSummary
import io.github.serabin1.tydl.domain.SleepDisplaySummary
import io.github.serabin1.tydl.domain.Trend
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import kotlin.math.abs
import kotlin.math.roundToLong

internal fun formatCount(v: Double): String = if (v % 1.0 == 0.0) "%.0f".format(v) else "%.1f".format(v)

internal fun trendLabel(summary: MetricSummary): String {
    val delta = summary.delta ?: return arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatCount(abs(delta))}"
}

internal fun minutesTrendLabel(summary: MetricSummary): String {
    val delta = summary.delta ?: return arrow(summary.trend)
    return "${arrow(summary.trend)} ${DurationFormat.minutes(abs(delta).roundToLong())}"
}

internal fun sleepTrendLabel(summary: SleepDisplaySummary): String {
    val delta = summary.delta ?: return if (summary.sleepHours == null) "—" else arrow(summary.trend)
    return "${arrow(summary.trend)} ${DurationFormat.hours(abs(delta))}"
}

internal fun arrow(trend: Trend): String =
    when (trend) {
        Trend.UP -> "↑"
        Trend.DOWN -> "↓"
        Trend.FLAT -> "→"
    }

internal fun trendColor(trend: Trend): Color =
    when (trend) {
        Trend.UP -> Tide
        Trend.DOWN -> Color(0xFFF2B8A2)
        Trend.FLAT -> Mist
    }
