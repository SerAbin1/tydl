package io.github.serabin1.tydl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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

/**
 * The reason+time popup over the tasks list: pre-filled with a chosen task, lets the user
 * state a reason, pick minutes, and toggle lock-in before starting a session.
 *
 * Rendered as a dialog-shaped card inside the prompt's own window rather than an
 * `AlertDialog`: the prompt lives in a `TYPE_APPLICATION_OVERLAY` service window, and this
 * Compose version's (1.10) `DialogProperties` has no `windowType` override (added in 1.11),
 * so a platform dialog window cannot attach here. Tapping the scrim cancels, like a dialog.
 */
@Composable
fun ReasonTimeEntry(
    open: Boolean,
    initialReason: String = "",
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    onDismiss: () -> Unit,
    onStart: (reason: String, minutes: Int, lockIn: Boolean) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    var reasonText by remember(open) { mutableStateOf(initialReason) }
    var minutesText by remember { mutableStateOf("") }
    var lockIn by remember { mutableStateOf(false) }

    if (!open) return

    val preFilled = initialReason.isNotBlank()
    val reason = Reasons.accepted(reasonText, preFilled = preFilled, minWords = minReasonWords)
    val minutes = Session.promptMinutes(minutesText, maxMinutes)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                if (onBack != null) {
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
                    Spacer(Modifier.height(20.dp))
                }
                Text(
                    text = "State your reason.",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Foam,
                )
                Spacer(Modifier.height(36.dp))
                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Reason") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Minutes") },
                    supportingText = {
                        Text("${Session.MIN_MINUTES}-$maxMinutes minutes")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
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
                        onStart(chosenReason, chosenMinutes, lockIn)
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
    }
}
