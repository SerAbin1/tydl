package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.ui.theme.Alarm
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

@Composable
internal fun StatsSleepSection(
    settings: TydlSettings,
    lastReconcile: String?,
    onDeleteOlderNotes: () -> Unit,
    onReconcileNow: () -> Unit,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsSectionHeader("STATS & SLEEP")
    SettingsGroup {
        SettingsToggleRow(
            title = "Daily stats",
            checked = settings.dailyStatsEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(dailyStatsEnabled = it)) },
        )
    }
    if (!settings.dailyStatsEnabled) return
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        SettingsToggleRow(
            title = "Sleep tracking",
            checked = settings.sleepTrackingEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(sleepTrackingEnabled = it)) },
        )
        if (settings.sleepTrackingEnabled) {
            SettingsStepperRow(
                title = "Min sleep gap",
                value = settings.minSleepGapHours,
                range = 1..8,
                unit = "h",
                onValueChange = { onSettingsChange(settings.copy(minSleepGapHours = it)) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        StatsRetentionRow(
            selected = settings.dailyStatsRetentionDays,
            onSelect = { days -> onSettingsChange(settings.copy(dailyStatsRetentionDays = days)) },
        )
    }
    Spacer(Modifier.height(12.dp))
    StatsDataActions(lastReconcile, onDeleteOlderNotes, onReconcileNow)
}

@Composable
private fun StatsRetentionRow(
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
    ) {
        Text("Auto-delete stats older than", style = MaterialTheme.typography.bodyMedium, color = Foam)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            ToggleSegment(label = "Off", selected = selected == null, onClick = { onSelect(null) })
            Spacer(Modifier.width(4.dp))
            ToggleSegment(label = "7d", selected = selected == 7, onClick = { onSelect(7) })
            Spacer(Modifier.width(4.dp))
            ToggleSegment(label = "14d", selected = selected == 14, onClick = { onSelect(14) })
        }
    }
}

@Composable
private fun StatsDataActions(
    lastReconcile: String?,
    onDeleteOlderNotes: () -> Unit,
    onReconcileNow: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    SettingsGroup {
        SettingsActionRow(
            title = "Reconcile now",
            subtitle = "Rebuild daily stats from your Obsidian notes.",
            action = "Run",
            onClick = onReconcileNow,
        )
        SettingsActionRow(
            title = "Delete older notes",
            subtitle = "Remove notes outside the retention window.",
            action = "Delete",
            onClick = { confirmDelete = true },
            destructive = true,
        )
        if (lastReconcile != null) {
            Text(
                text = lastReconcile,
                style = MaterialTheme.typography.bodySmall,
                color = Mist,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
    if (confirmDelete) {
        DeleteNotesDialog(
            onConfirm = onDeleteOlderNotes,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DeleteNotesDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete older notes?") },
        text = { Text("Notes outside the retention window will be deleted from your vault.") },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
            ) { Text("Delete", color = Alarm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Tide) } },
    )
}
