package io.github.serabin1.tydl.ui

import androidx.compose.ui.graphics.Color
import io.github.serabin1.tydl.domain.MetricSummary
import io.github.serabin1.tydl.domain.NullableMetricSummary
import io.github.serabin1.tydl.domain.SleepDisplaySummary
import io.github.serabin1.tydl.domain.Trend
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

internal fun formatValue(v: Double, suffix: String): String {
    val num = when (suffix.trim()) {
        "h" -> "%.1f".format(v)
        else -> if (v % 1.0 == 0.0) "%.0f".format(v) else "%.1f".format(v)
    }
    return "$num$suffix"
}

internal fun trendLabel(summary: MetricSummary): String {
    val delta = summary.delta ?: return arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "")}"
}

internal fun sleepTrendLabel(summary: NullableMetricSummary): String {
    val delta = summary.delta ?: return if (summary.latest == null) "—" else arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "h")}"
}

internal fun sleepTrendLabel(summary: SleepDisplaySummary): String {
    val delta = summary.delta ?: return if (summary.sleepHours == null) "—" else arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "h")}"
}

internal fun arrow(trend: Trend): String = when (trend) {
    Trend.UP -> "↑"
    Trend.DOWN -> "↓"
    Trend.FLAT -> "→"
}

internal fun trendColor(trend: Trend): Color = when (trend) {
    Trend.UP -> Tide
    Trend.DOWN -> Color(0xFFF2B8A2)
    Trend.FLAT -> Mist
}

internal fun formatDelta(delta: Double?, unit: String): String {
    val d = delta ?: return "—"
    val sign = if (d > 0) "+" else ""
    val value = when (unit) {
        "h" -> "%.1f".format(d)
        else -> if (d % 1.0 == 0.0) "%.0f".format(d) else "%.1f".format(d)
    }
    return "$sign$value$unit"
}

internal fun formatMinutes(minutes: Int): String {
    // Negative balances (leisure debt) render as "-1h 15m", not via truncating division.
    if (minutes < 0) return "-${formatMinutes(-minutes)}"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

internal fun formatMinutesFromDouble(minutes: Double): String {
    val totalMinutes = Math.round(minutes).toInt()
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

internal fun formatHours(hours: Double): String = "%.1fh".format(hours)

internal fun formatHoursAsHm(hours: Double): String {
    val totalMinutes = Math.round(hours * 60).toInt()
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
