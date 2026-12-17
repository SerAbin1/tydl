package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.ui.theme.Mist

/**
 * The lazy-time popup over the prompt: spend earned minutes on a taskless break. Minutes must
 * be 1..60 and within [lazyTime.coerceAtLeast(0)], and the reason must satisfy [Reasons.typed]
 * (at least 4 words); otherwise Start stays disabled. State resets on every open.
 *
 * [lazyTime] is the signed balance (positive = credit, negative = debt).
 *
 * Rendered as a dialog-shaped card inside the prompt's own window rather than an
 * `AlertDialog`: the prompt lives in a `TYPE_APPLICATION_OVERLAY` service window, and this
 * Compose version's (1.10) `DialogProperties` has no `windowType` override (added in 1.11),
 * so a platform dialog window cannot attach here. Tapping the scrim cancels, like a dialog.
 */
@Composable
fun LazyTimeEntry(
    open: Boolean,
    lazyTime: Int,
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    maxExtensions: Int = Session.MAX_EXTENSIONS,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    onDismiss: () -> Unit,
    onStart: (minutes: Int, reason: String) -> Unit,
) {
    var minutesText by remember(open) { mutableStateOf("") }
    var reasonText by remember(open) { mutableStateOf("") }
    if (!open) return

    val remainingMinutes = lazyTime.coerceAtLeast(0)
    val minutes = Session.promptMinutes(minutesText, maxMinutes)
    val typedReason = Reasons.typed(reasonText, minReasonWords)
    val exceedsRemaining = minutes != null && minutes > remainingMinutes
    val canStart = minutes != null && typedReason != null &&
        remainingMinutes > 0 && !exceedsRemaining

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
                Text(
                    text = "Lazy time",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (lazyTime < 0) {
                        "${formatMinutes(-lazyTime)} in debt"
                    } else {
                        "${formatMinutes(remainingMinutes)} left"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = Mist,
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
                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Reason") },
                    supportingText = { Text(if (minReasonWords <= 0) "Optional: why you're taking a break." else "At least $minReasonWords words: why you're taking a break.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (exceedsRemaining) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (lazyTime < 0) {
                            "${formatMinutes(-lazyTime)} in debt — do a task to earn more"
                        } else {
                            "Only ${formatMinutes(remainingMinutes)} earned — do a task to earn more"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        enabled = canStart,
                        onClick = {
                            val chosenMinutes = minutes ?: return@TextButton
                            val chosenReason = typedReason ?: return@TextButton
                            onStart(chosenMinutes, chosenReason)
                            onDismiss()
                        },
                    ) {
                        Text("Start")
                    }
                }
            }
        }
    }
}