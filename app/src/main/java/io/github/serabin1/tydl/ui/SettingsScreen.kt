package io.github.serabin1.tydl.ui

import android.os.Build
import android.provider.Settings
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.TydlSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.LazyTime
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.Streak
import io.github.serabin1.tydl.guard.SessionSoundPlayer
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

/** Settings counterpart to [DaysWindowToggle]: off keeps every day, 7d/14d prune older ones. */
@Composable
private fun StatsRetentionToggle(
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ToggleSegment(label = "Off", selected = selected == null, onClick = { onSelect(null) })
        Spacer(Modifier.width(4.dp))
        ToggleSegment(label = "7d", selected = selected == 7, onClick = { onSelect(7) })
    }
}

@Composable
fun SettingsScreen(
    settings: TydlSettings,
    onReconcileNow: () -> Unit,
    onDeleteOlderNotes: () -> Unit,
    lastReconcile: String?,
    onPickVault: () -> Unit,
    onPickTemplate: () -> Unit,
    onAddTile: () -> Unit,
    onViewLogs: () -> Unit,
    onSettingsChange: (TydlSettings) -> Unit,
    batteryExempt: Boolean,
    onAllowBattery: () -> Unit,
    onTestUnlock: () -> Unit,
    onOpenQuotes: () -> Unit,
    debugBuild: Boolean,
    onDebugHardcodedTasksChange: (Boolean) -> Unit,
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("SETTINGS", style = MaterialTheme.typography.labelLarge, letterSpacing = 4.sp, color = Tide)
        Spacer(Modifier.height(24.dp))
        ObsidianSection(settings, onPickVault, onPickTemplate, onAddTile, onSettingsChange)
        BehaviourSection(settings, onSettingsChange)
        ProductivitySection(settings, onSettingsChange, onOpenQuotes)
        HabitInsightsSection(settings, onSettingsChange)
        DailyStatsSection(
            settings = settings,
            lastReconcile = lastReconcile,
            onDeleteOlderNotes = onDeleteOlderNotes,
            onReconcileNow = onReconcileNow,
            onSettingsChange = onSettingsChange,
        )
        DiagnosticsSection(
            onViewLogs = onViewLogs,
            batteryExempt = batteryExempt,
            onAllowBattery = onAllowBattery,
            onTestUnlock = onTestUnlock,
            debugBuild = debugBuild,
            debugHardcodedTasks = settings.debugHardcodedTasks,
            onDebugHardcodedTasksChange = onDebugHardcodedTasksChange,
        )
    }
}

@Composable
private fun ObsidianSection(
    settings: TydlSettings,
    onPickVault: () -> Unit,
    onPickTemplate: () -> Unit,
    onAddTile: () -> Unit,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    Text("OBSIDIAN", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    SetupCard(
        title = "Daily notes folder",
        body = settings.vaultUri ?: "Not selected",
        action = "Choose",
        onClick = onPickVault,
    )
    Spacer(Modifier.height(10.dp))
    SetupCard(
        title = "Template file",
        body = settings.templateUri ?: "Not selected",
        action = "Choose",
        onClick = onPickTemplate,
    )
    Spacer(Modifier.height(16.dp))

    OutlinedTextField(
        value = settings.filenameFormat,
        onValueChange = { onSettingsChange(settings.copy(filenameFormat = it.ifBlank { TydlSettings.DEFAULT_FILENAME_FORMAT })) },
        label = { Text("Daily note filename format") },
        supportingText = { Text("Example: DD-MM-YYYY") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = settings.rolloverHour.toString(),
        onValueChange = { v ->
            val h = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 23) ?: settings.rolloverHour
            onSettingsChange(settings.copy(rolloverHour = h))
        },
        label = { Text("Rollover hour (0-23)") },
        supportingText = { Text("New day starts at this hour, e.g. 4 = 4 AM") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        SetupCard(
            title = "Daily note tile",
            body = "Open today's note from Quick Settings, using Tydl's rollover hour.",
            action = "Add tile",
            onClick = onAddTile,
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BehaviourSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    var radiusText by remember { mutableStateOf(settings.radiusMeters.toString()) }

    Spacer(Modifier.height(32.dp))
    Text("BEHAVIOUR", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Away mode",
        subtitle = "Silent when outside home radius",
        checked = settings.awayModeEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(awayModeEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    if (settings.awayModeEnabled) {
        SetupCard(
            title = "Set home to current location",
            body = "Location capture is not wired yet; it ships with Away mode. The radius below is saved.",
            action = "Set",
            onClick = { /* location picking handled by Away mode; stubbed for now */ },
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = radiusText,
            onValueChange = { v ->
                radiusText = v.filter(Char::isDigit)
                val r = radiusText.toIntOrNull()
                if (r != null && r in 50..5000) onSettingsChange(settings.copy(radiusMeters = r))
            },
            label = { Text("Away radius (meters)") },
            supportingText = { Text("Hysteresis: ~300 m in, ~400 m out") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }

    SettingsToggleRow(
        title = "Daily stats",
        subtitle = "Per-day usage record stored on device",
        checked = settings.dailyStatsEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(dailyStatsEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Sleep tracking",
        subtitle = "Detects sleep from screen-off gaps",
        checked = settings.sleepTrackingEnabled,
        enabled = settings.dailyStatsEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(sleepTrackingEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.maxSessionMinutes.toString(),
        onValueChange = { v ->
            val m = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 180) ?: settings.maxSessionMinutes
            onSettingsChange(settings.copy(maxSessionMinutes = m))
        },
        label = { Text("Max session minutes") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.maxExtensions.toString(),
        onValueChange = { v ->
            val e = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 5) ?: settings.maxExtensions
            onSettingsChange(settings.copy(maxExtensions = e))
        },
        label = { Text("Max extensions per session") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.quickPauseMinutes.toString(),
        onValueChange = { v ->
            val q = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 10) ?: settings.quickPauseMinutes
            onSettingsChange(settings.copy(quickPauseMinutes = q))
        },
        label = { Text("Quick pause minutes") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.minSleepGapHours.toString(),
        onValueChange = { v ->
            val h = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 8) ?: settings.minSleepGapHours
            onSettingsChange(settings.copy(minSleepGapHours = h))
        },
        label = { Text("Min sleep gap (hours)") },
        supportingText = { Text("Minimum screen-off gap to count as sleep (1-8, default 3)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.pauseMaxMinutes.toString(),
        onValueChange = { v ->
            val p = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 480) ?: settings.pauseMaxMinutes
            onSettingsChange(settings.copy(pauseMaxMinutes = p))
        },
        label = { Text("Pause max minutes") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Session end sound",
        subtitle = "Play a tick/cling when the session timer runs out",
        checked = settings.sessionEndSoundEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(sessionEndSoundEnabled = it)) },
    )
    if (settings.sessionEndSoundEnabled) {
        Spacer(Modifier.height(8.dp))
        val context = LocalContext.current
        Row(modifier = Modifier.fillMaxWidth()) {
            SessionEndSound.entries.forEach { sound ->
                ToggleSegment(
                    label = sound.label,
                    selected = settings.sessionEndSound == sound,
                    onClick = {
                        onSettingsChange(settings.copy(sessionEndSound = sound))
                        // Audition the pick right away.
                        SessionSoundPlayer.play(context, sound)
                    },
                )
                Spacer(Modifier.width(4.dp))
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ProductivitySection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onOpenQuotes: () -> Unit,
) {
    Text("PRODUCTIVITY REMINDERS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Lazy time",
        subtitle = "Earn break minutes from productive task time",
        checked = settings.lazyTimeEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(lazyTimeEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    if (settings.lazyTimeEnabled) {
        OutlinedTextField(
            value = settings.lazyTimeRatioPercent.toString(),
            onValueChange = { v ->
                val ratio = LazyTime.parseRatioPercent(v.filter(Char::isDigit))
                if (ratio != null) onSettingsChange(settings.copy(lazyTimeRatioPercent = ratio))
            },
            label = { Text("Lazy earn rate (%)") },
            supportingText = { Text("Percent of productive minutes earned as lazy time (0-200, default 27)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }

    SettingsToggleRow(
        title = "Dead slot reminders",
        subtitle = "Fires for hours with no task check-offs",
        checked = settings.deadSlotsEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(deadSlotsEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "End-of-day summary",
        subtitle = "Summary on rollover: today vs yesterday",
        checked = settings.endOfDaySummaryEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(endOfDaySummaryEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Quotes",
        subtitle = "Sends a random quote notification when a break session starts",
        checked = settings.quotesEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(quotesEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onOpenQuotes) { Text("Manage quotes", color = Tide) }

    Spacer(Modifier.height(16.dp))
    SettingsToggleRow(
        title = "Require reflection on end",
        subtitle = "Ask how it went when you end a session",
        checked = settings.doneTextRequired,
        onCheckedChange = { onSettingsChange(settings.copy(doneTextRequired = it)) },
    )
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
        value = settings.minReasonWords.toString(),
        onValueChange = { v ->
            val w = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 20) ?: settings.minReasonWords
            onSettingsChange(settings.copy(minReasonWords = w))
        },
        label = { Text("Min reason words") },
        supportingText = { Text("Minimum words for a typed reason (0 = optional, 1-20, default 4)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun HabitInsightsSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    Text("HABIT INSIGHTS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Streak",
        subtitle = "Consecutive days with tasks done",
        checked = settings.streakEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(streakEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Habit graph",
        subtitle = "Mini bar chart of task check-offs per hour",
        checked = settings.habitGraphEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(habitGraphEnabled = it)) },
    )
}

@Composable
private fun DailyStatsSection(
    settings: TydlSettings,
    lastReconcile: String?,
    onDeleteOlderNotes: () -> Unit,
    onReconcileNow: () -> Unit,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    Spacer(Modifier.height(24.dp))

    if (settings.dailyStatsEnabled) {
        Text("DAILY STATS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))

        Text("Auto-delete stats older than", style = MaterialTheme.typography.bodySmall, color = Mist)
        Spacer(Modifier.height(8.dp))
        StatsRetentionToggle(
            selected = settings.dailyStatsRetentionDays,
            onSelect = { days -> onSettingsChange(settings.copy(dailyStatsRetentionDays = days)) },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDeleteOlderNotes,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Delete Older Notes")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onReconcileNow,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Reconcile now")
        }
        lastReconcile?.let { reconcile ->
            Spacer(Modifier.height(4.dp))
            Text(reconcile, style = MaterialTheme.typography.bodySmall, color = Mist)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DiagnosticsSection(
    onViewLogs: () -> Unit,
    batteryExempt: Boolean,
    onAllowBattery: () -> Unit,
    onTestUnlock: () -> Unit,
    debugBuild: Boolean,
    debugHardcodedTasks: Boolean,
    onDebugHardcodedTasksChange: (Boolean) -> Unit,
) {
    Text("DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    SetupCard(
        title = "View logs",
        body = "Every decision Tydl made: unlocks, rollovers, prompts, and errors.",
        action = "View",
        onClick = onViewLogs,
    )
    Spacer(Modifier.height(10.dp))
    if (debugBuild) {
        SettingsToggleRow(
            title = "Hardcoded tasks (debug)",
            subtitle = "Skip the note read and show fixed tasks to time the overlay alone",
            checked = debugHardcodedTasks,
            onCheckedChange = onDebugHardcodedTasksChange,
        )
        Spacer(Modifier.height(12.dp))
    }
    if (!batteryExempt) {
        SetupCard(
            title = "Battery optimization",
            body = "Your phone is allowed to freeze Tydl to save power. Exempting it keeps the " +
                "unlock guard alive.",
            action = "Allow",
            onClick = onAllowBattery,
        )
        Spacer(Modifier.height(10.dp))
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = onTestUnlock,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Test the unlock prompt")
    }
    Spacer(Modifier.height(40.dp))
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Foam)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Mist)
        }
    }
}
