package io.github.serabin1.tydl.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import kotlin.math.min

@Composable
internal fun StreakCircle(
    streak: Int,
    todayTasks: Int,
    yesterdayTasks: Int,
    modifier: Modifier = Modifier,
) {
    val level by animateFloatAsState(
        targetValue = if (yesterdayTasks > 0) todayTasks.coerceAtMost(yesterdayTasks) / yesterdayTasks.toFloat() else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
    )

    Box(
        modifier = modifier.size(100.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier.size(72.dp),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = min(size.width, size.height) / 2f
            val trackWidth = 8f

            // Faint background track (no fill color — circle only)
            drawArc(
                color = Mist.copy(alpha = 0.5f),
                startAngle = 270f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = trackWidth),
            )

            // Water fill arc — sweeps up from the bottom based on level
            val sweepAngle = 360f * level
            if (sweepAngle > 0) {
                drawArc(
                    color = Tide.copy(alpha = 0.6f),
                    startAngle = 270f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = trackWidth),
                )
            }
        }

        Text(
            text = streak.toString(),
            style =
                MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                ),
            color = Foam,
        )
    }
}
