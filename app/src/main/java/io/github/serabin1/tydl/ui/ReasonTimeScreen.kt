package io.github.serabin1.tydl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Ink
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

fun promptMinutes(text: String): Int? =
    text.toIntOrNull()?.takeIf { it in Session.MIN_MINUTES..Session.MAX_MINUTES_PER_GRANT }

@Composable
fun ReasonTimeScreen(
    initialReason: String = "",
    onStart: (String, Int, Boolean, Boolean) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var reasonText by remember(initialReason) { mutableStateOf(initialReason) }
    var minutesText by remember { mutableStateOf("") }
    var addAsTask by remember { mutableStateOf(false) }
    var lockIn by remember { mutableStateOf(false) }

    val preFilled = initialReason.isNotBlank()
    val reason = Reasons.accepted(reasonText, preFilled = preFilled)
    val canAddAsTask = Reasons.canAddAsTask(preFilled = preFilled)
    val minutes = promptMinutes(minutesText)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TYDL",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 6.sp,
                color = Tide,
            )
            // Back icon (only shown when onBack is provided — i.e. reached via task selection).
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Canvas(Modifier.size(24.dp)) {
                        val s = size.minDimension
                        val stroke = s * 0.125f
                        val half = s / 2f
                        val offset = s * 0.28f
                        drawLine(
                            color = Tide,
                            start = Offset(s - offset, offset),
                            end = Offset(offset, half),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = Tide,
                            start = Offset(offset, half),
                            end = Offset(s - offset, s - offset),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "State your reason.",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = Foam,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Name the reason. Set the time. Then stick to it.",
            style = MaterialTheme.typography.bodyLarge,
            color = Mist,
        )
        Spacer(Modifier.height(36.dp))
        OutlinedTextField(
            value = reasonText,
            onValueChange = { reasonText = it },
            label = { Text("Reason") },
            supportingText = { Text("At least 4 words: why you're opening your phone.") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (canAddAsTask) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = addAsTask,
                    onCheckedChange = { addAsTask = it },
                )
                Column {
                    Text(
                        text = "Also add this reason as a task",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Foam,
                    )
                    Text(
                        text = "Saves it as an unchecked task in today's backlog.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Mist,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = minutesText,
            onValueChange = { minutesText = it.filter(Char::isDigit).take(3) },
            label = { Text("Minutes") },
            supportingText = {
                Text("${Session.MIN_MINUTES}-${Session.MAX_MINUTES_PER_GRANT} minutes")
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        // Lock-in toggle: timer-only session overlay instead of the usual R&T flow.
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            LockInToggle(lockedIn = lockIn, onToggle = { lockIn = !lockIn })
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val chosenReason = reason ?: return@Button
                val chosenMinutes = minutes ?: return@Button
                onStart(chosenReason, chosenMinutes, canAddAsTask && addAsTask, lockIn)
            },
            enabled = reason != null && minutes != null,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Tide,
                contentColor = Ink,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
        ) {
            Text(
                text = minutes?.let { "Start $it min" } ?: "Start",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "The clock starts when you tap Start.",
            style = MaterialTheme.typography.bodySmall,
            color = Mist,
        )
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * A bare padlock: locked and Tide-coloured when lock-in is on, open and Mist-coloured when off.
 * Sits directly above Start because it changes how the session starts, not something about the
 * reason itself.
 */
@Composable
private fun LockInToggle(lockedIn: Boolean, onToggle: () -> Unit) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier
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
