package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.data.TydlSettings

@Composable
internal fun StreakSettingsSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onStreakThresholdChange: (Int) -> Unit,
) {
    var thresholdText by remember(settings.streakThreshold) {
        mutableStateOf(settings.streakThreshold.toString())
    }
    var pendingThreshold by remember { mutableStateOf<Int?>(null) }

    StreakThresholdEditor(
        value = thresholdText,
        onValueChange = { thresholdText = it.filter(Char::isDigit).take(3) },
        onSet = {
            val parsed = thresholdText.toIntOrNull()
            when {
                parsed == null || parsed !in 1..99 -> thresholdText = settings.streakThreshold.toString()
                parsed < settings.streakThreshold -> pendingThreshold = parsed
                else -> onStreakThresholdChange(parsed)
            }
        },
    )
    Spacer(Modifier.height(8.dp))
    StreakReminderEditor(settings, onSettingsChange)

    pendingThreshold?.let { pending ->
        StreakResetDialog(
            currentThreshold = settings.streakThreshold,
            newThreshold = pending,
            onConfirm = {
                pendingThreshold = null
                thresholdText = pending.toString()
                onStreakThresholdChange(pending)
            },
            onDismiss = {
                pendingThreshold = null
                thresholdText = settings.streakThreshold.toString()
            },
        )
    }
}

@Composable
private fun StreakThresholdEditor(
    value: String,
    onValueChange: (String) -> Unit,
    onSet: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Streak task threshold") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(4.dp))
    OutlinedButton(
        onClick = onSet,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Set threshold")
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
