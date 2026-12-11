package io.github.serabin1.tydl.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.min
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.HabitGraphBars
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Alarm

@Composable
internal fun HabitGraphCard(bars: HabitGraphBars) {
    var reason by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("HABIT GRAPH", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
            Spacer(Modifier.height(12.dp))
            HabitBar(
                label = "PEAK",
                hours = bars.peakLabel,
                fill = if (bars.hasCheckOffs) Alarm else Mist,
                textColor = Edge,
                onClick = { bars.peakReason?.let { reason = it } },
            )
            Spacer(Modifier.height(10.dp))
            HabitBar(
                label = "DEAD",
                hours = bars.deadLabel,
                fill = Edge,
                textColor = Foam,
                onClick = { bars.deadReason?.let { reason = it } },
            )
        }
    }
    reason?.let { r ->
        AlertDialog(
            onDismissRequest = { reason = null },
            confirmButton = { TextButton(onClick = { reason = null }) { Text("OK") } },
            text = { Text(r) },
        )
    }
}


/** One full-width bar with its hours written inside, so nothing has to fit 24 hour labels. */
@Composable
private fun HabitBar(label: String, hours: String, fill: Color, textColor: Color, onClick: () -> Unit = {}) {
    Text(label, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = Mist)
    Spacer(Modifier.height(4.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick)
            .background(fill, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = hours,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
