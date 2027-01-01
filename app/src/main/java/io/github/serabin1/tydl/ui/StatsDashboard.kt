package io.github.serabin1.tydl.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.LeisureTime
import io.github.serabin1.tydl.domain.MetricSummary
import io.github.serabin1.tydl.domain.NullableMetricSummary
import io.github.serabin1.tydl.domain.SleepDisplaySummary
import io.github.serabin1.tydl.domain.StatsHistory
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import kotlin.math.roundToLong

@Composable
internal fun StatsDashboard(
    history: List<DailyStats>,
    daysWindow: Int,
    onDaysWindowChange: (Int) -> Unit,
    leisureTimeEnabled: Boolean,
    leisureCarryOverEnabled: Boolean = true,
    leisureCarriedOverMinutes: Int = 0,
) {
    val today = history.last()
    val tasks = StatsHistory.metricSummary(history) { it.checkedTasks.toDouble() }
    val sleep = StatsHistory.metricSummaryNullable(history) { it.sleepDurationHours() }
    val sleepDisplay = StatsHistory.sleepDisplaySummary(history)
    val minutes = StatsHistory.metricSummary(history) { it.focusMinutes.toDouble() }
    val allSessions = StatsHistory.metricSummary(history) { it.allSessions.toDouble() }
    val unlocks = StatsHistory.metricSummary(history) { it.unlocks.toDouble() }
    val extensions = StatsHistory.metricSummary(history) { it.extensionsCount.toDouble() }
    val leisureTime =
        if (leisureTimeEnabled) {
            LeisureTime.leisureTime(
                carriedOverMinutes = leisureCarriedOverMinutes,
                earnedMinutes = today.leisureEarnedMinutes,
                leisureSessionMinutes = today.leisureSessionMinutes,
                carryOverEnabled = leisureCarryOverEnabled,
            )
        } else {
            0
        }

    TodaySection(
        today = today,
        tasks = tasks,
        sleepDisplay = sleepDisplay,
        minutes = minutes,
        allSessions = allSessions,
        unlocks = unlocks,
        extensions = extensions,
        leisureTimeEnabled = leisureTimeEnabled,
        leisureTime = leisureTime,
    )

    Spacer(Modifier.height(20.dp))
    TrendsSection(
        history = history,
        daysWindow = daysWindow,
        onDaysWindowChange = onDaysWindowChange,
        leisureTimeEnabled = leisureTimeEnabled,
        tasks = tasks,
        sleep = sleep,
        minutes = minutes,
        unlocks = unlocks,
    )

    Spacer(Modifier.height(20.dp))
    Text("RECENT DAYS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    history.asReversed().forEach { day ->
        DayRow(day, leisureTimeEnabled = leisureTimeEnabled)
        Spacer(Modifier.height(8.dp))
    }
}

private data class StatCardSpec(
    val label: String,
    val value: String,
    val trend: String? = null,
    val trendTint: Color = Mist,
)

@Composable
private fun StatRow(
    left: StatCardSpec,
    right: StatCardSpec,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard(
            label = left.label,
            value = left.value,
            modifier = Modifier.weight(1f),
            trend = left.trend,
            trendTint = left.trendTint,
        )
        StatCard(
            label = right.label,
            value = right.value,
            modifier = Modifier.weight(1f),
            trend = right.trend,
            trendTint = right.trendTint,
        )
    }
}

@Composable
private fun TodaySection(
    today: DailyStats,
    tasks: MetricSummary,
    sleepDisplay: SleepDisplaySummary,
    minutes: MetricSummary,
    allSessions: MetricSummary,
    unlocks: MetricSummary,
    extensions: MetricSummary,
    leisureTimeEnabled: Boolean,
    leisureTime: Int,
) {
    Text("TODAY", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    StatRow(
        StatCardSpec("Tasks done", today.checkedTasks.toString(), trendLabel(tasks), trendColor(tasks.trend)),
        StatCardSpec(
            "Sleep",
            sleepDisplay.sleepHours?.let { DurationFormat.hours(it) } ?: "—",
            sleepTrendLabel(sleepDisplay),
            trendColor(sleepDisplay.trend),
        ),
    )
    Spacer(Modifier.height(10.dp))
    StatRow(
        StatCardSpec(
            "Focus time",
            DurationFormat.minutes(today.focusMinutes.toLong()),
            minutesTrendLabel(minutes),
            trendColor(minutes.trend),
        ),
        StatCardSpec("Sessions", today.allSessions.toString(), trendLabel(allSessions), trendColor(allSessions.trend)),
    )
    Spacer(Modifier.height(10.dp))
    StatRow(
        StatCardSpec("Unlocks", today.unlocks.toString(), trendLabel(unlocks), trendColor(unlocks.trend)),
        StatCardSpec("Extensions", today.extensionsCount.toString(), trendLabel(extensions), trendColor(extensions.trend)),
    )
    if (leisureTimeEnabled) {
        Spacer(Modifier.height(10.dp))
        StatCard(
            "Leisure left",
            // Signed and carry-over aware: overrun debt reads as e.g. -48m, carried credit
            // from earlier Tydl days is included instead of resetting at rollover.
            DurationFormat.minutes(leisureTime.toLong()),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TrendsSection(
    history: List<DailyStats>,
    daysWindow: Int,
    onDaysWindowChange: (Int) -> Unit,
    leisureTimeEnabled: Boolean,
    tasks: MetricSummary,
    sleep: NullableMetricSummary,
    minutes: MetricSummary,
    unlocks: MetricSummary,
) {
    Text("$daysWindow-DAY TRENDS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    DaysWindowToggle(selected = daysWindow, onSelect = onDaysWindowChange)
    Spacer(Modifier.height(12.dp))
    TrendSummaryCard(tasks = tasks, sleep = sleep, minutes = minutes, daysWindow = daysWindow)

    Spacer(Modifier.height(12.dp))
    ChartCard("Tasks done", history.map { it.date.value }, tasks.values, Tide) { formatCount(it) }
    Spacer(Modifier.height(10.dp))
    ChartCard("Sleep", history.map { it.date.value }, sleep.values.map { it ?: 0.0 }, Color(0xFF8AB4F8)) { DurationFormat.hours(it) }
    Spacer(Modifier.height(10.dp))
    ChartCard(
        "Focus minutes",
        history.map { it.date.value },
        minutes.values,
        Color(0xFFF2B8A2),
    ) { DurationFormat.minutes(it.roundToLong()) }
    if (leisureTimeEnabled) {
        Spacer(Modifier.height(10.dp))
        ChartCard(
            "Leisure minutes",
            history.map { it.date.value },
            history.map { it.leisureSessionMinutes.toDouble() },
            Color(0xFFB7E28A),
        ) { DurationFormat.minutes(it.roundToLong()) }
    }
    Spacer(Modifier.height(10.dp))
    ChartCard("Unlocks", history.map { it.date.value }, unlocks.values, Color(0xFFB8C4FF)) { formatCount(it) }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    trend: String? = null,
    trendTint: Color = Mist,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Mist)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Foam)
            if (trend != null) {
                Spacer(Modifier.height(4.dp))
                Text(trend, style = MaterialTheme.typography.labelSmall, color = trendTint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TrendSummaryCard(
    tasks: MetricSummary,
    sleep: NullableMetricSummary,
    minutes: MetricSummary,
    daysWindow: Int,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("$daysWindow-day average", style = MaterialTheme.typography.titleSmall, color = Foam)
            Spacer(Modifier.height(8.dp))
            Text(
                "${daysWindow}d avg: ${"%.1f".format(
                    tasks.average,
                )} tasks • ${sleep.average?.let {
                    DurationFormat.hours(
                        it,
                    ) + " sleep"
                } ?: "sleep n/a"} • ${DurationFormat.minutes(minutes.average.roundToLong())} focus",
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
            )
        }
    }
}

@Composable
private fun ChartCard(
    title: String,
    labels: List<String>,
    values: List<Double>,
    barColor: Color,
    display: (Double) -> String,
) {
    var touchedIndex by remember { mutableStateOf<Int?>(null) }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Foam)
            Spacer(Modifier.height(12.dp))
            ChartBars(
                labels = labels,
                values = values,
                max = max,
                barColor = barColor,
                onBarClick = { touchedIndex = it },
            )
            Spacer(Modifier.height(10.dp))
            ChartTouchLabel(
                labels = labels,
                values = values,
                touchedIndex = touchedIndex,
                display = display,
            )
            Spacer(Modifier.height(4.dp))
            Text("Last ${values.size} days", style = MaterialTheme.typography.labelSmall, color = Mist)
        }
    }
}

@Composable
private fun ChartBars(
    labels: List<String>,
    values: List<Double>,
    max: Double,
    barColor: Color,
    onBarClick: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            ChartBar(
                label = labels.getOrNull(i)?.takeLast(2) ?: "",
                value = v,
                max = max,
                barColor = barColor,
                onClick = { onBarClick(i) },
            )
        }
    }
}

@Composable
private fun RowScope.ChartBar(
    label: String,
    value: Double,
    max: Double,
    barColor: Color,
    onClick: () -> Unit,
) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        val height = ((value / max).toFloat().coerceIn(0f, 1f) * 92).dp
        Box(
            Modifier
                .fillMaxWidth()
                .height(height.coerceAtLeast(if (value > 0.0) 4.dp else 2.dp))
                .background(if (value > 0.0) barColor else Edge, RoundedCornerShape(6.dp))
                .clickable(onClick = onClick),
        )
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Mist)
    }
}

@Composable
private fun ChartTouchLabel(
    labels: List<String>,
    values: List<Double>,
    touchedIndex: Int?,
    display: (Double) -> String,
) {
    touchedIndex?.let { i ->
        val v = values.getOrNull(i) ?: 0.0
        if (v > 0) {
            Text(
                "${labels.getOrNull(i)?.takeLast(2) ?: i}: ${display(v)}",
                style = MaterialTheme.typography.bodySmall,
                color = Foam,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun DayRow(
    day: DailyStats,
    leisureTimeEnabled: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(day.date.value, style = MaterialTheme.typography.bodyMedium, color = Foam, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${day.checkedTasks} tasks • ${DurationFormat.minutes(day.focusMinutes.toLong())} • ${day.allSessions} sessions" +
                        if (leisureTimeEnabled) " • ${DurationFormat.minutes(day.leisureSessionMinutes.toLong())} leisure" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Mist,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    day.sleepDurationHours()?.let { DurationFormat.hours(it) } ?: "no sleep",
                    style = MaterialTheme.typography.bodySmall,
                    color = Tide,
                )
                Text("${day.unlocks} unlocks", style = MaterialTheme.typography.labelSmall, color = Mist)
            }
        }
    }
}
