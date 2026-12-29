package io.github.serabin1.tydl.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.HabitCell
import io.github.serabin1.tydl.domain.HabitHourRow
import io.github.serabin1.tydl.domain.HabitRanking
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun HabitGraphCard(ranking: HabitRanking) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            if (ranking.rows.isEmpty()) {
                Text(
                    text = "No task check-offs yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                )
            } else {
                HabitHeader(columns = ranking.columns)
                Spacer(Modifier.height(10.dp))
                ranking.rows.forEachIndexed { index, row ->
                    HabitRow(row)
                    if (index != ranking.rows.lastIndex) Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun HabitHeader(columns: List<DayKey>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Hour",
            modifier = Modifier.width(44.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Mist,
        )
        columns.forEach { date ->
            Text(
                text = dayLabel(date),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = Mist,
                maxLines = 1,
            )
        }
        Text(
            text = "All",
            modifier = Modifier.width(30.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelSmall,
            color = Mist,
            maxLines = 1,
        )
    }
}

@Composable
private fun HabitRow(row: HabitHourRow) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = row.label,
            modifier = Modifier.width(44.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
        )
        row.cells.forEach { cell ->
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .aspectRatio(1f)
                        .background(cellColor(cell), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (cell.count > 0) {
                    Text(
                        text = cell.count.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Foam,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            text = row.total.toString(),
            modifier = Modifier.width(30.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
            color = Foam,
            maxLines = 1,
        )
    }
}

private fun dayLabel(date: DayKey): String = date.toLocalDate().dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

private fun cellColor(cell: HabitCell): Color =
    if (cell.count == 0) {
        Edge.copy(alpha = 0.45f)
    } else {
        Tide.copy(alpha = 0.18f + 0.42f * cell.shade)
    }
