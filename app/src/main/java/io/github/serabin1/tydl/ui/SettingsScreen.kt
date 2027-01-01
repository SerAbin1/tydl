package io.github.serabin1.tydl.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import kotlinx.coroutines.launch

private enum class SettingsSection(
    val label: String,
) {
    OBSIDIAN("Obsidian"),
    FOCUS_GUARD("Focus guard"),
    STATS_SLEEP("Stats & sleep"),
    REMINDERS("Reminders"),
    HABIT_INSIGHTS("Habit insights"),
    SOUNDS("Sounds"),
    DIAGNOSTICS("Diagnostics"),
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
    onStreakThresholdChange: (Int) -> Unit,
    batteryExempt: Boolean,
    onAllowBattery: () -> Unit,
    onTestUnlock: () -> Unit,
    onOpenQuotes: () -> Unit,
) {
    val requesters = remember { SettingsSection.entries.associateWith { BringIntoViewRequester() } }
    val scope = rememberCoroutineScope()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        SettingsHeader { section ->
            scope.launch { requesters.getValue(section).bringIntoView() }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
        ) {
            SettingsBlock(requesters.getValue(SettingsSection.OBSIDIAN)) {
                ObsidianSection(settings, onPickVault, onPickTemplate, onAddTile, onSettingsChange)
            }
            SettingsBlock(requesters.getValue(SettingsSection.FOCUS_GUARD)) {
                FocusGuardSection(settings, onSettingsChange)
            }
            SettingsBlock(requesters.getValue(SettingsSection.STATS_SLEEP)) {
                StatsSleepSection(
                    settings = settings,
                    lastReconcile = lastReconcile,
                    onDeleteOlderNotes = onDeleteOlderNotes,
                    onReconcileNow = onReconcileNow,
                    onSettingsChange = onSettingsChange,
                )
            }
            SettingsBlock(requesters.getValue(SettingsSection.REMINDERS)) {
                RemindersSection(settings, onSettingsChange, onOpenQuotes)
            }
            SettingsBlock(requesters.getValue(SettingsSection.HABIT_INSIGHTS)) {
                HabitInsightsSection(settings, onSettingsChange, onStreakThresholdChange)
            }
            SettingsBlock(requesters.getValue(SettingsSection.SOUNDS)) {
                SessionSoundSection(settings, onSettingsChange)
            }
            SettingsBlock(requesters.getValue(SettingsSection.DIAGNOSTICS)) {
                DiagnosticsSection(onViewLogs, batteryExempt, onAllowBattery, onTestUnlock)
            }
        }
    }
}

@Composable
private fun SettingsHeader(onJump: (SettingsSection) -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("SETTINGS", style = MaterialTheme.typography.labelLarge, letterSpacing = 4.sp, color = Tide)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsSection.entries.forEach { section ->
                JumpChip(section.label) { onJump(section) }
            }
        }
    }
}

@Composable
private fun JumpChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Tide,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SettingsBlock(
    requester: BringIntoViewRequester,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(requester),
    ) {
        content()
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
    SettingsSectionHeader("OBSIDIAN")
    SettingsGroup {
        SettingsActionRow(
            title = "Daily notes folder",
            subtitle = settings.vaultUri ?: "Not selected",
            action = "Choose",
            onClick = onPickVault,
        )
        SettingsActionRow(
            title = "Template file",
            subtitle = settings.templateUri ?: "Not selected",
            action = "Choose",
            onClick = onPickTemplate,
        )
        SettingsTextField(
            label = "Daily note filename",
            value = settings.filenameFormat,
            supportingText = "Date tokens, e.g. DD-MM-YYYY",
            emptyFallback = TydlSettings.DEFAULT_FILENAME_FORMAT,
            onCommit = { format -> onSettingsChange(settings.copy(filenameFormat = format)) },
        )
        SettingsHourRow(
            title = "New day starts at",
            hour = settings.rolloverHour,
            onHourChange = { hour -> onSettingsChange(settings.copy(rolloverHour = hour)) },
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SettingsActionRow(
                title = "Daily note tile",
                subtitle = "Open today's note from Quick Settings, using Tydl's rollover hour.",
                action = "Add",
                onClick = onAddTile,
            )
        }
    }
}

@Composable
private fun DiagnosticsSection(
    onViewLogs: () -> Unit,
    batteryExempt: Boolean,
    onAllowBattery: () -> Unit,
    onTestUnlock: () -> Unit,
) {
    SettingsSectionHeader("DIAGNOSTICS")
    SettingsGroup {
        SettingsActionRow(
            title = "View logs",
            subtitle = "Every decision Tydl made: unlocks, rollovers, prompts, and errors.",
            action = "View",
            onClick = onViewLogs,
        )
        if (!batteryExempt) {
            SettingsActionRow(
                title = "Battery optimization",
                subtitle = "Exempt Tydl so your phone does not freeze the unlock guard.",
                action = "Allow",
                onClick = onAllowBattery,
            )
        }
        SettingsActionRow(
            title = "Test the unlock prompt",
            action = "Run",
            onClick = onTestUnlock,
        )
    }
    Spacer(Modifier.height(40.dp))
}
