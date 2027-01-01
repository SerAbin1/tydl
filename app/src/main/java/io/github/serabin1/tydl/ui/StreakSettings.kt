package io.github.serabin1.tydl.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.serabin1.tydl.data.TydlSettings

@Composable
internal fun StreakSettingsSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onStreakThresholdChange: (Int) -> Unit,
) {
    var pendingThreshold by remember { mutableStateOf<Int?>(null) }

    SettingsStepperRow(
        title = "Streak threshold",
        value = settings.streakThreshold,
        range = 1..99,
        unit = "tasks",
        onValueChange = { next ->
            if (next < settings.streakThreshold) {
                pendingThreshold = next
            } else {
                onStreakThresholdChange(next)
            }
        },
    )
    StreakReminderEditor(settings, onSettingsChange)

    pendingThreshold?.let { pending ->
        StreakResetDialog(
            currentThreshold = settings.streakThreshold,
            newThreshold = pending,
            onConfirm = {
                pendingThreshold = null
                onStreakThresholdChange(pending)
            },
            onDismiss = { pendingThreshold = null },
        )
    }
}

@Composable
internal fun StreakReminderEditor(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsToggleRow(
        title = "Streak reminder",
        checked = settings.streakReminderEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(streakReminderEnabled = it)) },
    )
    if (settings.streakReminderEnabled) {
        SettingsHourRow(
            title = "Reminder time",
            hour = settings.streakReminderHour,
            onHourChange = { hour -> onSettingsChange(settings.copy(streakReminderHour = hour)) },
        )
    }
}

@Composable
private fun StreakResetDialog(
    currentThreshold: Int,
    newThreshold: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset streak?") },
        text = {
            Text(
                "Lowering the threshold from $currentThreshold to $newThreshold resets " +
                    "your streak to 0. Counting starts again from tomorrow.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Reset streak") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
