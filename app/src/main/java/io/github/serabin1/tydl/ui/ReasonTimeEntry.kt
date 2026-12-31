package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.ReasonTimeDraft
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.ui.theme.Mist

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
    onDismiss: () -> Unit,
    onStart: (reason: String, minutes: Int, lockIn: Boolean) -> Unit,
) {
    ReasonTimePopup(
        open = open,
        initialReason = initialReason,
        maxMinutes = maxMinutes,
        reasonLocked = true,
        lockInAllowed = true,
        onDismiss = onDismiss,
        onStart = onStart,
    )
}

/**
 * Shared reason+minutes popup chrome and validation. Task and leisure only diverge on their core
 * inputs: [lockInAllowed] for tasks and [leisureBalance] for leisure sessions.
 */
@Composable
internal fun ReasonTimePopup(
    open: Boolean,
    initialReason: String = "",
    maxMinutes: Int,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    reasonLocked: Boolean = false,
    lockInAllowed: Boolean = false,
    leisureBalance: Int? = null,
    confirmLabel: String = "Start",
    onDismiss: () -> Unit,
    onStart: (reason: String, minutes: Int, lockIn: Boolean) -> Unit,
) {
    var reasonText by remember(open) { mutableStateOf(initialReason) }
    var minutesText by remember(open) { mutableStateOf("") }
    var lockIn by remember(open) { mutableStateOf(false) }
    if (!open) return

    val draft =
        ReasonTimeDraft(
            reasonText = reasonText,
            minutesText = minutesText,
            reasonLocked = reasonLocked,
            minReasonWords = minReasonWords,
            maxMinutes = maxMinutes,
            leisureRemainingMinutes = leisureBalance,
        )

    ReasonTimeModal(onDismiss) {
        if (leisureBalance != null) {
            LeisureBalanceHeader(leisureBalance)
        }
        ReasonTimeFields(
            reasonText = reasonText,
            onReasonChange = { reasonText = it },
            reasonLocked = reasonLocked,
            minutesText = minutesText,
            onMinutesChange = { minutesText = it },
        )
        if (draft.exceedsLeisure) {
            LeisureExceededWarning(leisureBalance, draft.remainingMinutes)
        }
        if (lockInAllowed) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                LockInToggle(lockedIn = lockIn, onToggle = { lockIn = !lockIn })
            }
        }
        Spacer(Modifier.height(24.dp))
        ReasonTimeActions(
            canStart = draft.canStart,
            confirmLabel = confirmLabel,
            onDismiss = onDismiss,
            onConfirm = {
                val chosenReason = draft.reason
                val chosenMinutes = draft.minutes
                if (chosenReason != null && chosenMinutes != null) {
                    onStart(chosenReason, chosenMinutes, lockIn)
                    onDismiss()
                }
            },
        )
    }
}

@Composable
private fun ReasonTimeModal(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
        ) {
            Column(modifier = Modifier.padding(24.dp), content = content)
        }
    }
}

@Composable
private fun LeisureBalanceHeader(leisureBalance: Int) {
    val remaining = leisureBalance.coerceAtLeast(0)
    Text(
        text =
            if (leisureBalance < 0) {
                "${DurationFormat.minutes(-leisureBalance.toLong())} in debt"
            } else {
                "${DurationFormat.minutes(remaining.toLong())} left"
            },
        style = MaterialTheme.typography.bodyLarge,
        color = Mist,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun LeisureExceededWarning(
    leisureBalance: Int?,
    remainingMinutes: Int?,
) {
    val balance = leisureBalance ?: 0
    Spacer(Modifier.height(16.dp))
    Text(
        text =
            if (balance < 0) {
                "${DurationFormat.minutes(-balance.toLong())} in debt — do a task to earn more"
            } else {
                "Only ${DurationFormat.minutes((remainingMinutes ?: 0).toLong())} earned — do a task to earn more"
            },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun ReasonTimeActions(
    canStart: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = canStart,
            onClick = onConfirm,
        ) {
            Text(confirmLabel)
        }
    }
}

/** Placeholder-only reason/minutes inputs shared by the task and leisure popups. */
@Composable
internal fun ReasonTimeFields(
    reasonText: String,
    onReasonChange: (String) -> Unit,
    minutesText: String,
    onMinutesChange: (String) -> Unit,
    reasonLocked: Boolean = false,
) {
    OutlinedTextField(
        value = reasonText,
        onValueChange = onReasonChange,
        readOnly = reasonLocked,
        placeholder = { Text("Reason") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = minutesText,
        onValueChange = { onMinutesChange(it.filter(Char::isDigit).take(3)) },
        placeholder = { Text("Minutes") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
