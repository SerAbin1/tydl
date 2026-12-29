package io.github.serabin1.tydl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

/**
 * A bare padlock: locked and Tide-coloured when lock-in is on, open and Mist-coloured when off.
 * Sits directly above Start because it changes how the session starts, not something about the
 * reason itself.
 */
@Composable
internal fun LockInToggle(
    lockedIn: Boolean,
    onToggle: () -> Unit,
) {
    IconButton(
        onClick = onToggle,
        modifier =
            Modifier
                .size(48.dp)
                .semantics {
                    contentDescription = "Lock-in mode"
                    stateDescription = if (lockedIn) "On" else "Off"
                },
    ) {
        val color = if (lockedIn) Tide else Mist
        Canvas(Modifier.size(28.dp)) {
            val s = size.minDimension
            val stroke = s * 0.09f
            val bodyWidth = s * 0.56f
            val bodyTop = s * 0.52f
            val bodyHeight = s * 0.40f
            drawRoundRect(
                color = color,
                topLeft = Offset((s - bodyWidth) / 2f, bodyTop),
                size = Size(bodyWidth, bodyHeight),
                cornerRadius = CornerRadius(s * 0.09f),
                style = if (lockedIn) Fill else Stroke(width = stroke),
            )
            if (lockedIn) {
                // Closed shackle: a half circle whose legs meet the body.
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(s * 0.28f, s * 0.28f),
                    size = Size(s * 0.44f, s * 0.48f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            } else {
                // Open shackle: lifted and swung to the right, off the body.
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(s * 0.40f, s * 0.28f),
                    size = Size(s * 0.44f, s * 0.48f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
    }
}
